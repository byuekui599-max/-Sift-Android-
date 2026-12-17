package com.phonespace.core.impl

import android.os.Environment
import com.phonespace.core.common.PageRequest
import com.phonespace.core.contract.AccuracyLevel
import com.phonespace.core.contract.BreadcrumbItem
import com.phonespace.core.contract.ContractErrorCode
import com.phonespace.core.contract.DataSourceKind
import com.phonespace.core.contract.DeleteFilesResult
import com.phonespace.core.contract.DirectoryEntry
import com.phonespace.core.contract.DirectoryListing
import com.phonespace.core.contract.FolderExplanation
import com.phonespace.core.contract.PendingSystemAction
import com.phonespace.core.contract.ScanStage
import com.phonespace.core.contract.StorageFileCategory
import com.phonespace.core.contract.StorageOverviewFacade
import com.phonespace.core.contract.StorageOverviewSnapshot
import com.phonespace.core.contract.TaskState
import com.phonespace.core.impl.db.FileIndexDao
import com.phonespace.core.impl.knowledge.KnowledgeAssetRepository
import com.phonespace.core.impl.reconcile.CategoryTotal
import com.phonespace.core.impl.reconcile.ReconciliationCalculator
import com.phonespace.core.impl.scanner.MediaStoreQuickScanner
import com.phonespace.core.impl.scanner.PublicStorageScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 真实全盘可视化门面：协调“MediaStore 秒级首屏 + 后台多线程校准 + Room 原子切换 + UID 去重对账”。
 */
class RealStorageOverviewFacade(
    private val fileIndexDao: FileIndexDao,
    private val quickScanner: MediaStoreQuickScanner,
    private val fullScanner: PublicStorageScanner,
    private val appSpaceFacade: RealAppSpaceFacade,
    private val systemStatusFacade: RealSystemStatusFacade,
    private val knowledgeRepo: KnowledgeAssetRepository,
    private val fileOperationsEngine: PublicFileOperationsEngine,
    private val logStore: LocalLogStore,
) : StorageOverviewFacade {

    private val _overviewState = MutableStateFlow<TaskState<StorageOverviewSnapshot>>(TaskState.Idle)
    override val overviewState: StateFlow<TaskState<StorageOverviewSnapshot>> = _overviewState.asStateFlow()

    // 使用独立于页面生命周期的后台作用域，避免用户切换页签时中断阶段 B 全盘校准
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val scanMutex = Mutex()
    private var activeCalibrationJob: Job? = null

    init {
        // 只要任一入口删除了公共文件，就基于最新 Room 汇总立即重算一次宏观对账结果
        fileOperationsEngine.addOnFilesDeletedListener {
            refreshSnapshotAfterFileMutation()
        }
    }

    override suspend fun startOrRefreshScan(forceFullRecalibration: Boolean) {
        val rootDir = Environment.getExternalStorageDirectory()
        val rootPath = rootDir.absolutePath.trimEnd('/', '\\')

        scanMutex.withLock {
            if (!forceFullRecalibration && activeCalibrationJob?.isActive == true) {
                return
            }

            val permissions = systemStatusFacade.refreshPermissions()
            val existingMeta = withContext(Dispatchers.IO) { fileIndexDao.getScanMeta() }

            // 1. 读取已安装的 App 统计与设备容量
            val collectedStorage = appSpaceFacade.collectSystemStorage()

            // 2. 如果 Room 里已有上次校准过的完整索引且本次不是强制重扫，直接秒出上次精准结果
            if (!forceFullRecalibration && existingMeta != null && existingMeta.activeGeneration > 0L) {
                val categoryRows = withContext(Dispatchers.IO) {
                    fileIndexDao.queryCategoryTotals(existingMeta.activeGeneration)
                }
                val categoryTotals = categoryRows.mapNotNull { row ->
                    runCatching { StorageFileCategory.valueOf(row.category) }.getOrNull()?.let { cat ->
                        CategoryTotal(cat, row.totalSizeBytes, row.fileCount)
                    }
                }
                val output = ReconciliationCalculator.compute(
                    totalBytes = collectedStorage.totalBytes,
                    freeBytes = collectedStorage.freeBytes,
                    hasUsageStatsPermission = collectedStorage.hasUsageStatsPermission,
                    uidStats = collectedStorage.uidStats,
                    packageStats = collectedStorage.packageStats,
                    categoryTotals = categoryTotals,
                    scanStage = ScanStage.CALIBRATED,
                    scannedFileCount = existingMeta.totalScannedFiles,
                    rootDirectoryPath = rootPath,
                    scanGeneration = existingMeta.activeGeneration,
                    lastCalibratedAtMillis = existingMeta.calibratedAtMillis,
                )
                appSpaceFacade.publishComputedStats(output.appSummary, output.appItems)
                _overviewState.value = TaskState.Success(output.snapshot)
                return
            }

            // 3. 阶段 A：首次扫描或强制重扫，先跑 MediaStore 秒级首屏
            if (_overviewState.value is TaskState.Idle) {
                _overviewState.value = TaskState.Loading(message = "正在快速读取媒体与软件概览…")
            }

            val quickResult = quickScanner.scan(rootPath)
            val quickOutput = ReconciliationCalculator.compute(
                totalBytes = collectedStorage.totalBytes,
                freeBytes = collectedStorage.freeBytes,
                hasUsageStatsPermission = collectedStorage.hasUsageStatsPermission,
                uidStats = collectedStorage.uidStats,
                packageStats = collectedStorage.packageStats,
                categoryTotals = quickResult.categoryTotals,
                scanStage = if (permissions.allFilesAccess.name == "GRANTED") {
                    ScanStage.FULL_CALIBRATING
                } else {
                    ScanStage.QUICK_MEDIASTORE
                },
                scannedFileCount = quickResult.totalItemCount,
                rootDirectoryPath = rootPath,
                scanGeneration = existingMeta?.activeGeneration ?: 0L,
                lastCalibratedAtMillis = existingMeta?.calibratedAtMillis,
            )
            appSpaceFacade.publishComputedStats(quickOutput.appSummary, quickOutput.appItems)
            _overviewState.value = TaskState.Success(quickOutput.snapshot)

            // 没有“所有文件访问权限”时停留在阶段 A 估算态，不越界尝试直接遍历文件树
            if (permissions.allFilesAccess.name != "GRANTED") {
                logStore.log("Overview", "未开启所有文件权限，保持阶段 A MediaStore 估算态")
                return
            }

            // 4. 阶段 B：后台有限并发（6 线程）完整遍历校准并原子切换 Room
            activeCalibrationJob?.cancel()
            activeCalibrationJob = backgroundScope.launch {
                runCatching {
                    val fullResult = fullScanner.scanAndCommit(rootDir) { count ->
                        val current = (_overviewState.value as? TaskState.Success)?.data
                        if (current != null) {
                            _overviewState.value = TaskState.Success(
                                current.copy(
                                    scanStage = ScanStage.FULL_CALIBRATING,
                                    scannedFileCount = count,
                                )
                            )
                        }
                    }

                    // 遍历结束后再同步一次最新的 App 统计并做最终精确对账
                    val latestStorage = appSpaceFacade.collectSystemStorage()
                    val finalOutput = ReconciliationCalculator.compute(
                        totalBytes = latestStorage.totalBytes,
                        freeBytes = latestStorage.freeBytes,
                        hasUsageStatsPermission = latestStorage.hasUsageStatsPermission,
                        uidStats = latestStorage.uidStats,
                        packageStats = latestStorage.packageStats,
                        categoryTotals = fullResult.categoryTotals,
                        scanStage = ScanStage.CALIBRATED,
                        scannedFileCount = fullResult.totalFileCount,
                        rootDirectoryPath = rootPath,
                        scanGeneration = fullResult.generation,
                        lastCalibratedAtMillis = System.currentTimeMillis(),
                    )
                    logStore.log(
                        tag = "Reconcile",
                        message = "对账完成: total=${latestStorage.totalBytes}, used=${finalOutput.snapshot.reconciliation.usedBytes}, " +
                            "apps=${finalOutput.snapshot.reconciliation.appsTotalBytes}, " +
                            "public=${finalOutput.snapshot.reconciliation.publicFilesTotalBytes}, " +
                            "rawDiff=${finalOutput.rawSystemDiscrepancyBytes}",
                    )
                    appSpaceFacade.publishComputedStats(finalOutput.appSummary, finalOutput.appItems)
                    _overviewState.value = TaskState.Success(finalOutput.snapshot)
                }.onFailure { err ->
                    logStore.log("FullScan", "阶段 B 校准异常: ${err.message}")
                }
            }
        }
    }

    override suspend fun listDirectory(
        path: String,
        page: PageRequest,
        topNCollapseLimit: Int?,
    ): TaskState<DirectoryListing> = withContext(Dispatchers.IO) {
        val meta = fileIndexDao.getScanMeta()
        if (meta == null || meta.activeGeneration <= 0L) {
            return@withContext TaskState.Error(
                code = ContractErrorCode.PERMISSION_REQUIRED,
                userMessage = "尚未完成公共目录索引校准，请先授予“所有文件访问权限”并刷新扫描。",
                recoverable = true,
            )
        }

        val normalizedPath = path.trimEnd('/', '\\')
        val totalEntries = fileIndexDao.countDirectChildren(meta.activeGeneration, normalizedPath)

        // 当传了 Top-N 折叠阈值时，限制单页不超过 N 并把超出部分统计为“其余 N 项”
        val effectiveLimit = if (topNCollapseLimit != null && page.offset == 0) {
            minOf(page.limit, topNCollapseLimit)
        } else {
            page.limit
        }

        val rows = fileIndexDao.queryDirectoryChildren(
            generation = meta.activeGeneration,
            parentPath = normalizedPath,
            limit = effectiveLimit,
            offset = page.offset,
        )

        val collapsedCount = if (topNCollapseLimit != null && totalEntries > topNCollapseLimit) {
            totalEntries - topNCollapseLimit
        } else {
            0
        }
        val collapsedBytes = if (collapsedCount > 0 && topNCollapseLimit != null) {
            fileIndexDao.sumCollapsedChildrenBytes(meta.activeGeneration, normalizedPath, topNCollapseLimit)
        } else {
            0L
        }

        val hasMore = if (topNCollapseLimit != null && page.offset == 0) {
            false
        } else {
            page.offset + rows.size < totalEntries
        }

        val entries = rows.map { row ->
            DirectoryEntry(
                path = row.path,
                name = row.name,
                isDirectory = row.isDirectory,
                sizeBytes = row.sizeBytes,
                logicalBytes = row.logicalBytes,
                itemCount = row.itemCount,
                modifiedAtMillis = row.modifiedAtMillis,
                dataSource = DataSourceKind.TRAVERSED,
                accuracy = AccuracyLevel.EXACT,
                isTrashed = row.isTrashed,
            )
        }

        TaskState.Success(
            DirectoryListing(
                currentPath = normalizedPath,
                breadcrumbs = buildBreadcrumbs(meta.rootPath, normalizedPath),
                entries = entries,
                collapsedOtherCount = collapsedCount,
                collapsedOtherBytes = collapsedBytes,
                totalEntries = totalEntries,
                hasMore = hasMore,
                scanGeneration = meta.activeGeneration,
            )
        )
    }

    private fun buildBreadcrumbs(rootPath: String, currentPath: String): List<BreadcrumbItem> {
        val cleanRoot = rootPath.trimEnd('/', '\\')
        val cleanCurrent = currentPath.trimEnd('/', '\\')
        val list = mutableListOf(BreadcrumbItem(name = "手机存储", path = cleanRoot))
        if (cleanCurrent.length <= cleanRoot.length || !cleanCurrent.startsWith(cleanRoot)) {
            return list
        }
        val relative = cleanCurrent.removePrefix(cleanRoot).trimStart('/')
        if (relative.isEmpty()) return list

        var accPath = cleanRoot
        for (segment in relative.split('/')) {
            if (segment.isEmpty()) continue
            accPath = "$accPath/$segment"
            list.add(BreadcrumbItem(name = segment, path = accPath))
        }
        return list
    }

    override suspend fun explainFolder(folderNameOrPath: String): FolderExplanation {
        return knowledgeRepo.explainFolder(folderNameOrPath)
    }

    override suspend fun deletePublicFiles(paths: List<String>): TaskState<DeleteFilesResult> {
        return fileOperationsEngine.deletePublicFiles(paths)
    }

    override suspend fun createOpenFileAction(path: String): TaskState<PendingSystemAction> {
        return fileOperationsEngine.createOpenFileAction(path)
    }

    override suspend fun createShareFilesAction(paths: List<String>): TaskState<PendingSystemAction> {
        return fileOperationsEngine.createShareFilesAction(paths)
    }

    /**
     * 在公共文件被删除后，利用已经同步扣减过的 Room 索引重算宏观总账快照，避免用户等待全盘重扫。
     */
    private suspend fun refreshSnapshotAfterFileMutation() {
        val current = (_overviewState.value as? TaskState.Success)?.data ?: return
        if (current.scanStage != ScanStage.CALIBRATED) return

        val meta = withContext(Dispatchers.IO) { fileIndexDao.getScanMeta() } ?: return
        if (meta.activeGeneration <= 0L) return

        val categoryRows = withContext(Dispatchers.IO) {
            fileIndexDao.queryCategoryTotals(meta.activeGeneration)
        }
        val categoryTotals = categoryRows.mapNotNull { row ->
            runCatching { StorageFileCategory.valueOf(row.category) }.getOrNull()?.let { cat ->
                CategoryTotal(cat, row.totalSizeBytes, row.fileCount)
            }
        }
        val collectedStorage = appSpaceFacade.collectSystemStorage()
        val output = ReconciliationCalculator.compute(
            totalBytes = collectedStorage.totalBytes,
            freeBytes = collectedStorage.freeBytes,
            hasUsageStatsPermission = collectedStorage.hasUsageStatsPermission,
            uidStats = collectedStorage.uidStats,
            packageStats = collectedStorage.packageStats,
            categoryTotals = categoryTotals,
            scanStage = ScanStage.CALIBRATED,
            scannedFileCount = meta.totalScannedFiles,
            rootDirectoryPath = meta.rootPath,
            scanGeneration = meta.activeGeneration,
            lastCalibratedAtMillis = meta.calibratedAtMillis,
        )
        appSpaceFacade.publishComputedStats(output.appSummary, output.appItems)
        _overviewState.value = TaskState.Success(output.snapshot)
    }
}
