package com.phonespace.core.impl.scanner

import android.system.Os
import android.system.OsConstants
import com.phonespace.core.contract.StorageFileCategory
import com.phonespace.core.impl.LocalLogStore
import com.phonespace.core.impl.db.DirSummaryEntity
import com.phonespace.core.impl.db.FileIndexDao
import com.phonespace.core.impl.db.FileIndexEntity
import com.phonespace.core.impl.db.ScanMetaEntity
import com.phonespace.core.impl.reconcile.CategoryTotal
import com.phonespace.core.impl.reconcile.StoragePathRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * 阶段 B 后台精准遍历输出结果。
 */
data class FullScanResult(
    val generation: Long,
    val totalFileCount: Int,
    val categoryTotals: List<CategoryTotal>,
    val elapsedMillis: Long,
)

/**
 * 阶段 B 公共存储全盘校准扫描器。
 *
 * 工程防坑设计：
 * 1. 有限并发（6 线程）：通过固定 6 个工作协程消费目录队列，不随目录数膨胀线程，不卡死主线程；
 * 2. 防死循环与稀疏虚胖：使用 Os.lstat() 跳过符号链接，结合 st_blocks * 512 校准 .thumbdata 稀疏文件真实占坑大小；
 * 3. 不重算私有目录：强制跳过 /Android/data 与 /Android/obb；
 * 4. 低内存分批落库：每凑满 800 条开启单个 Room 事务插入，最后原子切换 scanGeneration。
 */
class PublicStorageScanner(
    private val fileIndexDao: FileIndexDao,
    private val logStore: LocalLogStore,
) {

    private class DirMutableStats(
        val path: String,
        val parentPath: String,
        val name: String,
        val modifiedAtMillis: Long,
        var directFileBytes: Long = 0L,
        var directLogicalBytes: Long = 0L,
        var directFileCount: Int = 0,
        var directItemCount: Int = 0,
        var directTrashedBytes: Long = 0L,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun scanAndCommit(
        rootDir: File,
        onProgress: (scannedFileCount: Int) -> Unit,
    ): FullScanResult = withContext(Dispatchers.IO.limitedParallelism(WORKER_COUNT)) {
        val startMs = System.currentTimeMillis()
        val rootPath = rootDir.absolutePath.trimEnd('/', '\\')
        val generation = System.currentTimeMillis()

        val dirChannel = Channel<File>(Channel.UNLIMITED)
        val pendingDirs = AtomicInteger(1)
        val scannedCount = AtomicInteger(0)
        val lastProgressTime = AtomicLong(0L)

        // 仅在内存保存“目录级”汇总，不保存数十万个单文件对象
        val dirStatsMap = ConcurrentHashMap<String, DirMutableStats>()
        val categoryTotalsMap = ConcurrentHashMap<StorageFileCategory, Pair<AtomicLong, AtomicInteger>>()
        StorageFileCategory.entries.forEach { cat ->
            categoryTotalsMap[cat] = AtomicLong(0L) to AtomicInteger(0)
        }

        val batchMutex = Mutex()
        val pendingFileEntities = ArrayList<FileIndexEntity>(BATCH_INSERT_SIZE)

        suspend fun flushBatch(force: Boolean = false) {
            val snapshot: List<FileIndexEntity> = batchMutex.withLock {
                if (pendingFileEntities.isEmpty() || (!force && pendingFileEntities.size < BATCH_INSERT_SIZE)) {
                    emptyList()
                } else {
                    ArrayList(pendingFileEntities).also { pendingFileEntities.clear() }
                }
            }
            if (snapshot.isNotEmpty()) {
                fileIndexDao.insertFiles(snapshot)
            }
        }

        suspend fun enqueueFileEntity(entity: FileIndexEntity) {
            val toInsert: List<FileIndexEntity>? = batchMutex.withLock {
                pendingFileEntities.add(entity)
                if (pendingFileEntities.size >= BATCH_INSERT_SIZE) {
                    ArrayList(pendingFileEntities).also { pendingFileEntities.clear() }
                } else {
                    null
                }
            }
            if (toInsert != null) {
                fileIndexDao.insertFiles(toInsert)
            }
        }

        dirChannel.trySend(rootDir)

        try {
            coroutineScope {
                repeat(WORKER_COUNT) {
                    launch {
                        for (dir in dirChannel) {
                            try {
                                val dirPath = dir.absolutePath.trimEnd('/', '\\')
                                val dirParent = dir.parentFile?.absolutePath?.trimEnd('/', '\\') ?: ""
                                val currentDirStat = dirStatsMap.getOrPut(dirPath) {
                                    DirMutableStats(
                                        path = dirPath,
                                        parentPath = dirParent,
                                        name = dir.name.ifEmpty { rootPath },
                                        modifiedAtMillis = dir.lastModified(),
                                    )
                                }

                                val children = dir.listFiles() ?: emptyArray()
                                var directSubDirs = 0
                                for (child in children) {
                                    val childPath = child.absolutePath
                                    if (StoragePathRules.shouldSkipPublicPath(rootPath, childPath)) {
                                        continue
                                    }

                                    // 使用 lstat 而不跟进软链接，防止厂商或系统目录中软链互指导致死循环
                                    val stat = runCatching { Os.lstat(childPath) }.getOrNull() ?: continue
                                    if (OsConstants.S_ISLNK(stat.st_mode)) {
                                        continue
                                    }

                                    if (OsConstants.S_ISDIR(stat.st_mode)) {
                                        directSubDirs++
                                        dirStatsMap.putIfAbsent(
                                            childPath,
                                            DirMutableStats(
                                                path = childPath,
                                                parentPath = dirPath,
                                                name = child.name,
                                                modifiedAtMillis = child.lastModified(),
                                            ),
                                        )
                                        pendingDirs.incrementAndGet()
                                        dirChannel.trySend(child)
                                    } else if (OsConstants.S_ISREG(stat.st_mode)) {
                                        val logicalBytes = maxOf(0L, stat.st_size)
                                        val blockBytes = maxOf(0L, stat.st_blocks) * 512L
                                        val diskBytes = StoragePathRules.resolveDiskSizeBytes(
                                            logicalBytes = logicalBytes,
                                            blockBytes = blockBytes,
                                        )
                                        val name = child.name
                                        val isTrashed = StoragePathRules.isTrashedName(name)
                                        val ext = StoragePathRules.extractExtension(name)
                                        val category = StoragePathRules.classifyExtension(
                                            extension = ext,
                                            mimeType = null,
                                            isTrashed = isTrashed,
                                        )

                                        currentDirStat.directFileBytes += diskBytes
                                        currentDirStat.directLogicalBytes += logicalBytes
                                        currentDirStat.directFileCount += 1
                                        if (isTrashed) {
                                            currentDirStat.directTrashedBytes += diskBytes
                                        }

                                        categoryTotalsMap[category]?.let { (sumAtomic, countAtomic) ->
                                            sumAtomic.addAndGet(diskBytes)
                                            countAtomic.incrementAndGet()
                                        }

                                        enqueueFileEntity(
                                            FileIndexEntity(
                                                scanGeneration = generation,
                                                path = childPath,
                                                parentPath = dirPath,
                                                name = name,
                                                extension = ext,
                                                category = category.name,
                                                sizeBytes = diskBytes,
                                                logicalBytes = logicalBytes,
                                                modifiedAtMillis = child.lastModified(),
                                                isTrashed = isTrashed,
                                                mediaStoreId = null,
                                            )
                                        )

                                        val nowCount = scannedCount.incrementAndGet()
                                        val nowMs = System.currentTimeMillis()
                                        val prevMs = lastProgressTime.get()
                                        if (nowMs - prevMs >= 500L && lastProgressTime.compareAndSet(prevMs, nowMs)) {
                                            onProgress(nowCount)
                                        }
                                    }
                                }
                                currentDirStat.directItemCount = directSubDirs + currentDirStat.directFileCount
                            } finally {
                                if (pendingDirs.decrementAndGet() == 0) {
                                    dirChannel.close()
                                }
                            }
                        }
                    }
                }
            }

            // 刷写最后一批未满 800 条的文件记录
            flushBatch(force = true)

            // 自底向上按路径深度降序汇总每个目录的递归大小（不把 rootDir 自身当作子项写入 dir_summary）
            val sortedDirs = dirStatsMap.values.sortedByDescending { stats ->
                stats.path.count { it == '/' }
            }
            val recursiveDisk = HashMap<String, Long>(sortedDirs.size)
            val recursiveLogical = HashMap<String, Long>(sortedDirs.size)
            val recursiveFiles = HashMap<String, Int>(sortedDirs.size)
            val recursiveTrashed = HashMap<String, Long>(sortedDirs.size)

            val dirEntities = ArrayList<DirSummaryEntity>(sortedDirs.size)
            for (dirStat in sortedDirs) {
                val totalDisk = dirStat.directFileBytes + (recursiveDisk[dirStat.path] ?: 0L)
                val totalLogical = dirStat.directLogicalBytes + (recursiveLogical[dirStat.path] ?: 0L)
                val totalFiles = dirStat.directFileCount + (recursiveFiles[dirStat.path] ?: 0)
                val totalTrashed = dirStat.directTrashedBytes + (recursiveTrashed[dirStat.path] ?: 0L)

                if (dirStat.path != rootPath && dirStat.parentPath.isNotEmpty()) {
                    recursiveDisk[dirStat.parentPath] = (recursiveDisk[dirStat.parentPath] ?: 0L) + totalDisk
                    recursiveLogical[dirStat.parentPath] = (recursiveLogical[dirStat.parentPath] ?: 0L) + totalLogical
                    recursiveFiles[dirStat.parentPath] = (recursiveFiles[dirStat.parentPath] ?: 0) + totalFiles
                    recursiveTrashed[dirStat.parentPath] = (recursiveTrashed[dirStat.parentPath] ?: 0L) + totalTrashed

                    dirEntities.add(
                        DirSummaryEntity(
                            scanGeneration = generation,
                            path = dirStat.path,
                            parentPath = dirStat.parentPath,
                            name = dirStat.name,
                            totalSizeBytes = totalDisk,
                            logicalSizeBytes = totalLogical,
                            fileCount = totalFiles,
                            directItemCount = dirStat.directItemCount,
                            trashedSizeBytes = totalTrashed,
                            modifiedAtMillis = dirStat.modifiedAtMillis,
                        )
                    )
                }
            }

            // 分批写入目录汇总表并原子提交切换活跃代数
            dirEntities.chunked(BATCH_INSERT_SIZE).forEach { chunk ->
                fileIndexDao.insertDirSummaries(chunk)
            }

            val categoryList = categoryTotalsMap.entries
                .map { (cat, pair) ->
                    CategoryTotal(
                        category = cat,
                        sizeBytes = pair.first.get(),
                        fileCount = pair.second.get(),
                    )
                }
                .filter { it.fileCount > 0 || it.sizeBytes > 0L }

            val publicTotal = categoryList
                .filter { it.category != StorageFileCategory.TRASHED }
                .sumOf { it.sizeBytes }
            val trashedTotal = categoryList
                .firstOrNull { it.category == StorageFileCategory.TRASHED }
                ?.sizeBytes ?: 0L

            val calibratedAt = System.currentTimeMillis()
            fileIndexDao.commitGeneration(
                ScanMetaEntity(
                    activeGeneration = generation,
                    rootPath = rootPath,
                    calibratedAtMillis = calibratedAt,
                    totalScannedFiles = scannedCount.get(),
                    publicFilesTotalBytes = publicTotal,
                    trashedTotalBytes = trashedTotal,
                )
            )

            val elapsed = calibratedAt - startMs
            logStore.log(
                tag = "FullScan",
                message = "阶段 B 校准完成: generation=$generation, 文件数=${scannedCount.get()}, 目录数=${dirEntities.size}, 耗时=${elapsed}ms",
            )

            FullScanResult(
                generation = generation,
                totalFileCount = scannedCount.get(),
                categoryTotals = categoryList,
                elapsedMillis = elapsed,
            )
        } catch (t: Throwable) {
            // 扫描被取消或异常中断时，清掉未提交的半成品代数数据
            runCatching { fileIndexDao.cleanupGeneration(generation) }
            throw t
        }
    }

    private companion object {
        // 限定 6 线程，兼顾多核吞吐与手机发热控制
        const val WORKER_COUNT = 6
        const val BATCH_INSERT_SIZE = 800
    }
}
