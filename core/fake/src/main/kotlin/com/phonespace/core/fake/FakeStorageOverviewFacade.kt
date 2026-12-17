package com.phonespace.core.fake

import com.phonespace.core.common.PageRequest
import com.phonespace.core.contract.AccuracyLevel
import com.phonespace.core.contract.BreadcrumbItem
import com.phonespace.core.contract.ContractErrorCode
import com.phonespace.core.contract.DataSourceKind
import com.phonespace.core.contract.DeleteFilesResult
import com.phonespace.core.contract.DirectoryEntry
import com.phonespace.core.contract.DirectoryListing
import com.phonespace.core.contract.FolderExplanation
import com.phonespace.core.contract.FolderRiskLevel
import com.phonespace.core.contract.OwnershipNode
import com.phonespace.core.contract.PendingSystemAction
import com.phonespace.core.contract.ReconciliationSummary
import com.phonespace.core.contract.ScanStage
import com.phonespace.core.contract.StorageOverviewFacade
import com.phonespace.core.contract.StorageOverviewSnapshot
import com.phonespace.core.contract.StorageSegment
import com.phonespace.core.contract.TaskState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 纯 Kotlin 假数据全盘可视化门面：用于阶段 1/3 脱离真机调试极端容量状态与多级目录浏览。
 */
class FakeStorageOverviewFacade(
    initialPreset: FakePreset = FakePreset.NORMAL,
    private val sharedFileState: FakePublicFileState = FakePublicFileState(),
) : StorageOverviewFacade {

    private var currentPreset: FakePreset = initialPreset

    private val _overviewState = MutableStateFlow<TaskState<StorageOverviewSnapshot>>(
        TaskState.Success(buildSnapshot(initialPreset))
    )
    override val overviewState: StateFlow<TaskState<StorageOverviewSnapshot>> = _overviewState.asStateFlow()

    fun switchPreset(preset: FakePreset) {
        currentPreset = preset
        sharedFileState.reset()
        _overviewState.value = TaskState.Success(buildSnapshot(preset))
    }

    override suspend fun startOrRefreshScan(forceFullRecalibration: Boolean) {
        _overviewState.value = TaskState.Success(buildSnapshot(currentPreset))
    }

    override suspend fun listDirectory(
        path: String,
        page: PageRequest,
        topNCollapseLimit: Int?,
    ): TaskState<DirectoryListing> {
        if (currentPreset == FakePreset.ALL_DENIED) {
            return TaskState.Error(
                code = ContractErrorCode.PERMISSION_REQUIRED,
                userMessage = "【模拟模式】未授予所有文件权限，暂不能浏览真实目录树",
                recoverable = true,
            )
        }

        val cleanPath = path.trimEnd('/')
        val allItems = when (cleanPath) {
            FAKE_ROOT -> listOf(
                dir("/storage/emulated/0/DCIM", "DCIM", 34_200_000_000L, 4210),
                dir("/storage/emulated/0/Download", "Download", 14_800_000_000L, 286),
                dir("/storage/emulated/0/Pictures", "Pictures", 8_600_000_000L, 1940),
                dir("/storage/emulated/0/Movies", "Movies", 5_200_000_000L, 42),
                dir("/storage/emulated/0/Documents", "Documents", 2_400_000_000L, 610),
                dir("/storage/emulated/0/Music", "Music", 1_100_000_000L, 180),
                dir("/storage/emulated/0/Android", "Android", 120_000_000L, 12),
                dir("/storage/emulated/0/MIUI", "MIUI", 85_000_000L, 95),
            )

            "/storage/emulated/0/DCIM" -> listOf(
                dir("/storage/emulated/0/DCIM/Camera", "Camera", 26_100_000_000L, 3120),
                dir("/storage/emulated/0/DCIM/Screenshots", "Screenshots", 5_400_000_000L, 980),
                dir("/storage/emulated/0/DCIM/.thumbnails", ".thumbnails", 1_900_000_000L, 45),
                file("/storage/emulated/0/DCIM/travel_4k.mp4", "travel_4k.mp4", 800_000_000L),
            )

            "/storage/emulated/0/Download" -> listOf(
                file("/storage/emulated/0/Download/wechat_8.0.50.apk", "wechat_8.0.50.apk", 268_000_000L),
                file("/storage/emulated/0/Download/game_assets_backup.zip", "game_assets_backup.zip", 4_300_000_000L),
                file("/storage/emulated/0/Download/2026财务报表.pdf", "2026财务报表.pdf", 42_000_000L),
            )

            "/storage/emulated/0/HugeCache" -> (1..5000).map { idx ->
                file(
                    path = "/storage/emulated/0/HugeCache/item_${idx.toString().padStart(4, '0')}.dat",
                    name = "item_${idx.toString().padStart(4, '0')}.dat",
                    size = (5_001L - idx) * 1_000L,
                )
            }

            else -> listOf(
                file("$cleanPath/IMG_20261212_001.jpg", "IMG_20261212_001.jpg", 6_400_000L),
                file("$cleanPath/IMG_20261212_002.jpg", "IMG_20261212_002.jpg", 5_800_000L),
                file("$cleanPath/.trashed-1734000000-old.jpg", ".trashed-1734000000-old.jpg", 4_100_000L, isTrashed = true),
            )
        }.let { items ->
            if (currentPreset == FakePreset.HUGE_DIRECTORY && cleanPath == FAKE_ROOT) {
                listOf(dir("/storage/emulated/0/HugeCache", "HugeCache（含5000项模拟目录）", 12_502_500_000L, 5000)) + items
            } else {
                items
            }
        }.filter { entry ->
            // 同步过滤已在“找文件”或“目录透视”中被删除的模拟文件
            entry.isDirectory || entry.path !in sharedFileState.deletedPaths
        }.map { entry ->
            if (!entry.isDirectory) {
                entry
            } else {
                val (deletedBytes, deletedCount) = sharedFileState.deletedStatsUnderDirectory(entry.path)
                if (deletedBytes > 0L || deletedCount > 0) {
                    entry.copy(
                        sizeBytes = maxOf(0L, entry.sizeBytes - deletedBytes),
                        logicalBytes = maxOf(0L, entry.logicalBytes - deletedBytes),
                        itemCount = maxOf(0, entry.itemCount - deletedCount),
                    )
                } else {
                    entry
                }
            }
        }

        val total = allItems.size
        val effectiveLimit = if (topNCollapseLimit != null && page.offset == 0) {
            minOf(page.limit, topNCollapseLimit)
        } else {
            page.limit
        }
        val from = page.offset.coerceAtMost(total)
        val to = (from + effectiveLimit).coerceAtMost(total)
        val slice = allItems.subList(from, to)

        val collapsedCount = if (topNCollapseLimit != null && total > topNCollapseLimit) {
            total - topNCollapseLimit
        } else {
            0
        }
        val collapsedBytes = if (collapsedCount > 0 && topNCollapseLimit != null) {
            allItems.drop(topNCollapseLimit).sumOf { it.sizeBytes }
        } else {
            0L
        }

        return TaskState.Success(
            DirectoryListing(
                currentPath = cleanPath,
                breadcrumbs = buildBreadcrumbs(cleanPath),
                entries = slice,
                collapsedOtherCount = collapsedCount,
                collapsedOtherBytes = collapsedBytes,
                totalEntries = total,
                hasMore = if (topNCollapseLimit != null && page.offset == 0) false else to < total,
                scanGeneration = 1001L,
            )
        )
    }

    private fun buildBreadcrumbs(currentPath: String): List<BreadcrumbItem> {
        val list = mutableListOf(BreadcrumbItem("手机存储", FAKE_ROOT))
        val rel = currentPath.removePrefix(FAKE_ROOT).trimStart('/')
        if (rel.isEmpty()) return list
        var acc = FAKE_ROOT
        for (part in rel.split('/')) {
            acc = "$acc/$part"
            list += BreadcrumbItem(part, acc)
        }
        return list
    }

    private fun dir(path: String, name: String, size: Long, count: Int) = DirectoryEntry(
        path = path,
        name = name,
        isDirectory = true,
        sizeBytes = size,
        logicalBytes = size,
        itemCount = count,
        modifiedAtMillis = 1_765_500_000_000L,
        dataSource = DataSourceKind.TRAVERSED,
        accuracy = AccuracyLevel.EXACT,
    )

    private fun file(path: String, name: String, size: Long, isTrashed: Boolean = false) = DirectoryEntry(
        path = path,
        name = name,
        isDirectory = false,
        sizeBytes = size,
        logicalBytes = size,
        itemCount = 1,
        modifiedAtMillis = 1_765_500_000_000L,
        dataSource = DataSourceKind.TRAVERSED,
        accuracy = AccuracyLevel.EXACT,
        isTrashed = isTrashed,
    )

    private fun buildSnapshot(preset: FakePreset): StorageOverviewSnapshot {
        return when (preset) {
            FakePreset.ALL_DENIED -> {
                val total = 228_000_000_000L
                val free = 64_000_000_000L
                val used = total - free
                val publicFiles = 42_000_000_000L
                val systemAndOther = used - publicFiles
                StorageOverviewSnapshot(
                    scanStage = ScanStage.QUICK_MEDIASTORE,
                    scannedFileCount = 6_420,
                    reconciliation = ReconciliationSummary(
                        totalBytes = total,
                        usedBytes = used,
                        freeBytes = free,
                        appsTotalBytes = 0L,
                        publicFilesTotalBytes = publicFiles,
                        trashedTotalBytes = 0L,
                        systemAndOtherBytes = systemAndOther,
                        isPartitionOnlyEstimate = true,
                        overallAccuracy = AccuracyLevel.ESTIMATED,
                        explanationText = "【模拟未授权】未授予使用情况访问权限，暂按可用存储分区估算；授予权限后可展示完整 256 GB 总账。",
                    ),
                    macroSegments = listOf(
                        StorageSegment("pub_est", "公共媒体估算", publicFiles, DataSourceKind.INFERRED, AccuracyLevel.ESTIMATED),
                        StorageSegment("sys_est", "系统、应用与未授权部分", systemAndOther, DataSourceKind.INFERRED, AccuracyLevel.ESTIMATED),
                        StorageSegment("free", "剩余可用", free, DataSourceKind.STATS_SYNTHESIZED, AccuracyLevel.ESTIMATED),
                    ),
                    ownershipRoot = OwnershipNode(
                        id = "root",
                        label = "可用分区存储（估算）",
                        sizeBytes = total,
                        dataSource = DataSourceKind.INFERRED,
                        accuracy = AccuracyLevel.ESTIMATED,
                        isPrivateLocked = false,
                        description = "请授予使用情况与所有文件权限获取精确结构",
                    ),
                    rootDirectoryPath = FAKE_ROOT,
                    scanGeneration = 0L,
                    lastCalibratedAtMillis = null,
                )
            }

            FakePreset.STORAGE_CRITICAL -> buildCalibratedSnapshot(
                total = 256_000_000_000L,
                free = 4_800_000_000L,
                appsTotal = 148_200_000_000L,
                publicFiles = 69_400_000_000L,
                trashed = 3_600_000_000L,
                notePrefix = "【模拟 98% 告急】",
            )

            FakePreset.NORMAL,
            FakePreset.HUGE_DIRECTORY,
            FakePreset.MINI_BILL_3DAYS,
            FakePreset.MULTI_WEEK_BILLS,
            FakePreset.TRASH_EXPIRING -> buildCalibratedSnapshot(
                total = 256_000_000_000L,
                free = 72_500_000_000L,
                appsTotal = 94_200_000_000L,
                publicFiles = 66_300_000_000L,
                trashed = 1_800_000_000L,
                notePrefix = "【模拟健康手机】",
            )
        }
    }

    override suspend fun explainFolder(folderNameOrPath: String): FolderExplanation {
        val key = folderNameOrPath.trimEnd('/', '\\').substringAfterLast('/')
        return when (key.lowercase()) {
            "dcim" -> FolderExplanation(
                folderKey = "DCIM",
                displayName = "相机与截图 (DCIM)",
                whatIsInside = "原相机拍的照片、录像以及大部分手机的屏幕截图和缩略图。",
                commonSource = "系统相机、系统截屏",
                deleteImpact = "千万别整文件夹删除，会丢失全部自拍和生活照；请进滑卡页逐张挑选清理。",
                riskLevel = FolderRiskLevel.SAFE_TO_INSPECT,
                isExactMatch = true,
            )

            "download" -> FolderExplanation(
                folderKey = "Download",
                displayName = "下载目录 (Download)",
                whatIsInside = "浏览器、微信/QQ 下载的安装包 (.apk)、压缩包、PDF 文档与临时残留。",
                commonSource = "浏览器、微信、网盘",
                deleteImpact = "里面大多是下载过的副本或废弃安装包，可结合清理清单放心释放。",
                riskLevel = FolderRiskLevel.SAFE_TO_INSPECT,
                isExactMatch = true,
            )

            "android" -> FolderExplanation(
                folderKey = "Android",
                displayName = "软件数据总区 (Android)",
                whatIsInside = "应用私有数据与游戏大型资源包，系统已对其中的 data/obb 目录上锁保护。",
                commonSource = "系统及各已安装应用",
                deleteImpact = "系统保护区域，请勿随意删除。",
                riskLevel = FolderRiskLevel.SYSTEM_PROTECTED,
                isExactMatch = true,
            )

            else -> FolderExplanation(
                folderKey = key,
                displayName = "$key（模拟百科词条）",
                whatIsInside = "存放第三方软件产生的公共缓存、下载资源或用户导出文件。",
                commonSource = "手机里已安装的应用程序",
                deleteImpact = "删除前请点进去看清子文件名称，避免误删重要文档。",
                riskLevel = FolderRiskLevel.CAUTION_APP_DATA,
                isExactMatch = false,
            )
        }
    }

    override suspend fun deletePublicFiles(paths: List<String>): TaskState<DeleteFilesResult> {
        val knownSizes = mapOf(
            "/storage/emulated/0/DCIM/travel_4k.mp4" to 800_000_000L,
            "/storage/emulated/0/Download/wechat_8.0.50.apk" to 268_000_000L,
            "/storage/emulated/0/Download/game_assets_backup.zip" to 4_300_000_000L,
            "/storage/emulated/0/Download/2026财务报表.pdf" to 42_000_000L,
        )
        return sharedFileState.deletePublicFiles(
            paths = paths,
            knownSizes = knownSizes,
            isAllDenied = currentPreset == FakePreset.ALL_DENIED,
        )
    }

    override suspend fun createOpenFileAction(path: String): TaskState<PendingSystemAction> {
        return sharedFileState.createOpenFileAction(
            path = path,
            isAllDenied = currentPreset == FakePreset.ALL_DENIED,
        )
    }

    override suspend fun createShareFilesAction(paths: List<String>): TaskState<PendingSystemAction> {
        return sharedFileState.createShareFilesAction(
            paths = paths,
            isAllDenied = currentPreset == FakePreset.ALL_DENIED,
        )
    }

    private fun buildCalibratedSnapshot(
        total: Long,
        free: Long,
        appsTotal: Long,
        publicFiles: Long,
        trashed: Long,
        notePrefix: String,
    ): StorageOverviewSnapshot {
        val used = total - free
        val systemOther = maxOf(0L, used - appsTotal - publicFiles - trashed)
        return StorageOverviewSnapshot(
            scanStage = ScanStage.CALIBRATED,
            scannedFileCount = 24_860,
            reconciliation = ReconciliationSummary(
                totalBytes = total,
                usedBytes = used,
                freeBytes = free,
                appsTotalBytes = appsTotal,
                publicFilesTotalBytes = publicFiles,
                trashedTotalBytes = trashed,
                systemAndOtherBytes = systemOther,
                isPartitionOnlyEstimate = false,
                overallAccuracy = AccuracyLevel.EXACT,
                explanationText = "$notePrefix 总账已核对平：已安装应用占 94+ GB（含微信与大型手游私有数据），系统与其他为无法再拆分的系统本体及预留。",
            ),
            macroSegments = listOf(
                StorageSegment("apps", "已安装应用（含私有数据）", appsTotal, DataSourceKind.STATS_SYNTHESIZED, AccuracyLevel.EXACT, isPrivateLocked = true),
                StorageSegment("video", "视频", (publicFiles * 0.45).toLong(), DataSourceKind.TRAVERSED, AccuracyLevel.EXACT),
                StorageSegment("image", "照片与图片", (publicFiles * 0.35).toLong(), DataSourceKind.TRAVERSED, AccuracyLevel.EXACT),
                StorageSegment("other_pub", "下载、文档与安装包", (publicFiles * 0.20).toLong(), DataSourceKind.TRAVERSED, AccuracyLevel.EXACT),
                StorageSegment("trashed", "回收站（30天内仍占空间）", trashed, DataSourceKind.TRAVERSED, AccuracyLevel.EXACT),
                StorageSegment("system_other", "系统与其他", systemOther, DataSourceKind.INFERRED, AccuracyLevel.ESTIMATED),
                StorageSegment("free", "剩余可用空间", free, DataSourceKind.STATS_SYNTHESIZED, AccuracyLevel.EXACT),
            ),
            ownershipRoot = OwnershipNode(
                id = "root",
                label = "本机存储总空间",
                sizeBytes = total,
                dataSource = DataSourceKind.STATS_SYNTHESIZED,
                accuracy = AccuracyLevel.EXACT,
                isPrivateLocked = false,
                description = "256 GB 标称总账模型",
                children = listOf(
                    OwnershipNode("sys", "系统与其他", systemOther, DataSourceKind.INFERRED, AccuracyLevel.ESTIMATED, true, "系统本体及系统预留"),
                    OwnershipNode(
                        id = "apps",
                        label = "已安装应用（统计合成）",
                        sizeBytes = appsTotal,
                        dataSource = DataSourceKind.STATS_SYNTHESIZED,
                        accuracy = AccuracyLevel.EXACT,
                        isPrivateLocked = true,
                        description = "系统隔离私有数据，由 StorageStatsManager 统计",
                        children = listOf(
                            OwnershipNode(
                                id = "wx",
                                label = "微信",
                                sizeBytes = 48_600_000_000L,
                                dataSource = DataSourceKind.STATS_SYNTHESIZED,
                                accuracy = AccuracyLevel.EXACT,
                                isPrivateLocked = false,
                                description = "聊天记录和缓存是大头",
                                children = listOf(
                                    OwnershipNode(
                                        id = "wx_priv",
                                        label = "微信私有目录（系统锁定）",
                                        sizeBytes = 47_800_000_000L,
                                        dataSource = DataSourceKind.STATS_SYNTHESIZED,
                                        accuracy = AccuracyLevel.EXACT,
                                        isPrivateLocked = true,
                                        description = "这是私有目录，系统锁定无法直接修改",
                                    )
                                ),
                            ),
                            OwnershipNode(
                                id = "ys",
                                label = "原神",
                                sizeBytes = 29_400_000_000L,
                                dataSource = DataSourceKind.STATS_SYNTHESIZED,
                                accuracy = AccuracyLevel.EXACT,
                                isPrivateLocked = false,
                                description = "大型手游资源包",
                            ),
                        ),
                    ),
                    OwnershipNode("pub", "公共目录文件", publicFiles, DataSourceKind.TRAVERSED, AccuracyLevel.EXACT, false, "可直接浏览和管理"),
                    OwnershipNode("trash", "回收站（暂存待释放）", trashed, DataSourceKind.TRAVERSED, AccuracyLevel.EXACT, false, "30 天内仍占空间"),
                    OwnershipNode("free", "剩余可用空间", free, DataSourceKind.STATS_SYNTHESIZED, AccuracyLevel.EXACT, false, "剩余可用容量"),
                ),
            ),
            rootDirectoryPath = FAKE_ROOT,
            scanGeneration = 1001L,
            lastCalibratedAtMillis = 1_765_500_000_000L,
        )
    }

    private companion object {
        const val FAKE_ROOT = "/storage/emulated/0"
    }
}
