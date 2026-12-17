package com.phonespace.core.impl.reconcile

import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.AccuracyLevel
import com.phonespace.core.contract.AppSpaceItem
import com.phonespace.core.contract.AppSpaceSummary
import com.phonespace.core.contract.DataSourceKind
import com.phonespace.core.contract.OwnershipNode
import com.phonespace.core.contract.ReconciliationSummary
import com.phonespace.core.contract.ScanStage
import com.phonespace.core.contract.StorageFileCategory
import com.phonespace.core.contract.StorageOverviewSnapshot
import com.phonespace.core.contract.StorageSegment

/**
 * 底层按 UID 汇总出来的单组统计（用于全局总账去重，绝不能按包名直接累加）。
 */
data class RawUidStat(
    val uid: Int,
    val appBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long,
)

/**
 * 底层读取到的单个安装包原始统计信息。
 */
data class RawPackageStat(
    val packageName: String,
    val appName: String,
    val uid: Int,
    val appBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long,
    val isSystemApp: Boolean,
)

/**
 * 单个文件分类的汇总字节数与个数。
 */
data class CategoryTotal(
    val category: StorageFileCategory,
    val sizeBytes: Long,
    val fileCount: Int,
)

/**
 * 完整对账与树形节点构建输出（包含原始差额以便写入本地排障日志）。
 */
data class ReconciliationOutput(
    val snapshot: StorageOverviewSnapshot,
    val appSummary: AppSpaceSummary,
    val appItems: List<AppSpaceItem>,
    val rawSystemDiscrepancyBytes: Long,
)

/**
 * 全盘对账核心计算器（纯 Kotlin，不依赖任何 Android 对象，可做完备的单元测试）。
 *
 * 解决的核心难题：
 * 1. 共享 UID 去重：多个系统或大厂包共用同一 UID 时，按 UID 累加总账，防止“系统与其他”变负数；
 * 2. 缓存防重算：Android 的 dataBytes 已经包含 cacheBytes，私有数据必须取 max(0, dataBytes - cacheBytes)；
 * 3. 口径透明：无使用情况权限时明确标出“仅可用存储分区”，绝不把两种容量口径静默混用。
 */
object ReconciliationCalculator {

    private const val TOP_APPS_IN_OWNERSHIP_GRAPH = 8

    fun compute(
        totalBytes: Long,
        freeBytes: Long,
        hasUsageStatsPermission: Boolean,
        uidStats: List<RawUidStat>,
        packageStats: List<RawPackageStat>,
        categoryTotals: List<CategoryTotal>,
        scanStage: ScanStage,
        scannedFileCount: Int,
        rootDirectoryPath: String,
        scanGeneration: Long,
        lastCalibratedAtMillis: Long?,
    ): ReconciliationOutput {
        val safeTotal = maxOf(0L, totalBytes)
        val safeFree = freeBytes.coerceIn(0L, safeTotal)
        val usedBytes = maxOf(0L, safeTotal - safeFree)

        // 统计每个 UID 下面挂载了多少个安装包，方便在应用列表标注“共享账号”
        val packageCountByUid = packageStats.groupingBy { it.uid }.eachCount()

        val appItems = packageStats.map { pkg ->
            val safeApp = maxOf(0L, pkg.appBytes)
            val safeCache = maxOf(0L, pkg.cacheBytes)
            // 系统给出的 dataBytes 已经包含 cacheBytes，必须扣除并防负值
            val safePrivate = maxOf(0L, pkg.dataBytes - safeCache)
            AppSpaceItem(
                packageName = pkg.packageName,
                appName = pkg.appName,
                uid = pkg.uid,
                appBytes = safeApp,
                privateDataBytes = safePrivate,
                cacheBytes = safeCache,
                isSystemApp = pkg.isSystemApp,
                sharedUidPackageCount = packageCountByUid[pkg.uid] ?: 1,
                dataSource = DataSourceKind.STATS_SYNTHESIZED,
                accuracy = if (hasUsageStatsPermission) AccuracyLevel.EXACT else AccuracyLevel.ESTIMATED,
            )
        }

        // 算全盘总账时必须按 uid 去重汇总，严禁按包名累加
        val deduplicatedUids = uidStats.distinctBy { it.uid }
        var deduplicatedAppBytes = 0L
        var deduplicatedPrivateBytes = 0L
        var deduplicatedCacheBytes = 0L
        if (hasUsageStatsPermission) {
            for (uidStat in deduplicatedUids) {
                val safeApp = maxOf(0L, uidStat.appBytes)
                val safeCache = maxOf(0L, uidStat.cacheBytes)
                val safePrivate = maxOf(0L, uidStat.dataBytes - safeCache)
                deduplicatedAppBytes += safeApp
                deduplicatedPrivateBytes += safePrivate
                deduplicatedCacheBytes += safeCache
            }
        }
        val deduplicatedAppsTotal = deduplicatedAppBytes + deduplicatedPrivateBytes + deduplicatedCacheBytes

        val appSummary = AppSpaceSummary(
            totalAppCount = appItems.size,
            distinctUidCount = deduplicatedUids.size,
            deduplicatedTotalBytes = deduplicatedAppsTotal,
            deduplicatedAppBytes = deduplicatedAppBytes,
            deduplicatedPrivateDataBytes = deduplicatedPrivateBytes,
            deduplicatedCacheBytes = deduplicatedCacheBytes,
            hasUsageStatsPermission = hasUsageStatsPermission,
        )

        val categoryMap = categoryTotals.associateBy { it.category }
        val trashedTotal = maxOf(0L, categoryMap[StorageFileCategory.TRASHED]?.sizeBytes ?: 0L)
        val publicFilesTotal = categoryTotals
            .filter { it.category != StorageFileCategory.TRASHED }
            .sumOf { maxOf(0L, it.sizeBytes) }

        // 计算差额：已用空间 - 去重后 App 总计 - 公共文件总计 - 回收站总计 = 系统与其他
        val rawDiscrepancy = usedBytes - deduplicatedAppsTotal - publicFilesTotal - trashedTotal
        val systemAndOtherBytes = maxOf(0L, rawDiscrepancy)

        val publicAccuracy = if (scanStage == ScanStage.CALIBRATED) AccuracyLevel.EXACT else AccuracyLevel.ESTIMATED
        val publicSource = if (scanStage == ScanStage.CALIBRATED) DataSourceKind.TRAVERSED else DataSourceKind.INFERRED
        val overallAccuracy = if (hasUsageStatsPermission && scanStage == ScanStage.CALIBRATED) {
            AccuracyLevel.EXACT
        } else {
            AccuracyLevel.ESTIMATED
        }

        val explanation = buildExplanationText(
            hasUsageStatsPermission = hasUsageStatsPermission,
            scanStage = scanStage,
            appsTotalBytes = deduplicatedAppsTotal,
            publicFilesTotalBytes = publicFilesTotal,
            trashedTotalBytes = trashedTotal,
            systemAndOtherBytes = systemAndOtherBytes,
            freeBytes = safeFree,
        )

        val reconciliation = ReconciliationSummary(
            totalBytes = safeTotal,
            usedBytes = usedBytes,
            freeBytes = safeFree,
            appsTotalBytes = deduplicatedAppsTotal,
            publicFilesTotalBytes = publicFilesTotal,
            trashedTotalBytes = trashedTotal,
            systemAndOtherBytes = systemAndOtherBytes,
            isPartitionOnlyEstimate = !hasUsageStatsPermission,
            overallAccuracy = overallAccuracy,
            explanationText = explanation,
        )

        val macroSegments = buildMacroSegments(
            appsTotalBytes = deduplicatedAppsTotal,
            hasUsageStatsPermission = hasUsageStatsPermission,
            categoryMap = categoryMap,
            trashedTotal = trashedTotal,
            systemAndOtherBytes = systemAndOtherBytes,
            freeBytes = safeFree,
            publicAccuracy = publicAccuracy,
            publicSource = publicSource,
        )

        val ownershipRoot = buildOwnershipTree(
            totalBytes = safeTotal,
            usedBytes = usedBytes,
            freeBytes = safeFree,
            hasUsageStatsPermission = hasUsageStatsPermission,
            appsTotalBytes = deduplicatedAppsTotal,
            appItems = appItems,
            publicFilesTotal = publicFilesTotal,
            trashedTotal = trashedTotal,
            systemAndOtherBytes = systemAndOtherBytes,
            categoryMap = categoryMap,
            publicAccuracy = publicAccuracy,
            publicSource = publicSource,
        )

        val snapshot = StorageOverviewSnapshot(
            scanStage = scanStage,
            scannedFileCount = scannedFileCount,
            reconciliation = reconciliation,
            macroSegments = macroSegments,
            ownershipRoot = ownershipRoot,
            rootDirectoryPath = rootDirectoryPath,
            scanGeneration = scanGeneration,
            lastCalibratedAtMillis = lastCalibratedAtMillis,
        )

        return ReconciliationOutput(
            snapshot = snapshot,
            appSummary = appSummary,
            appItems = appItems,
            rawSystemDiscrepancyBytes = rawDiscrepancy,
        )
    }

    private fun buildExplanationText(
        hasUsageStatsPermission: Boolean,
        scanStage: ScanStage,
        appsTotalBytes: Long,
        publicFilesTotalBytes: Long,
        trashedTotalBytes: Long,
        systemAndOtherBytes: Long,
        freeBytes: Long,
    ): String {
        if (!hasUsageStatsPermission) {
            return "当前未授予“使用情况访问权限”，总容量暂按可用存储分区估算；已统计公共文件 " +
                "${StorageSizeFormatter.format(publicFilesTotalBytes)}，授权后可显示与系统设置一致的完整设备总账与软件占用。"
        }
        val stageNote = when (scanStage) {
            ScanStage.CALIBRATED -> "公共目录已完成全盘核对"
            ScanStage.FULL_CALIBRATING -> "正在后台精细校准公共目录（含隐藏缩略图）"
            else -> "公共目录暂为首屏快速估算"
        }
        return "$stageNote：已安装软件（按系统账号去重）占 ${StorageSizeFormatter.format(appsTotalBytes)}，" +
            "公共文件占 ${StorageSizeFormatter.format(publicFilesTotalBytes)}，" +
            "回收站占 ${StorageSizeFormatter.format(trashedTotalBytes)}，" +
            "剩余 ${StorageSizeFormatter.format(freeBytes)}；其余 ${StorageSizeFormatter.format(systemAndOtherBytes)} " +
            "属于 Android 系统本身与系统预留空间。"
    }

    private fun buildMacroSegments(
        appsTotalBytes: Long,
        hasUsageStatsPermission: Boolean,
        categoryMap: Map<StorageFileCategory, CategoryTotal>,
        trashedTotal: Long,
        systemAndOtherBytes: Long,
        freeBytes: Long,
        publicAccuracy: AccuracyLevel,
        publicSource: DataSourceKind,
    ): List<StorageSegment> {
        val list = mutableListOf<StorageSegment>()
        if (hasUsageStatsPermission) {
            list += StorageSegment(
                id = "apps",
                label = "已安装应用（含私有数据与缓存）",
                sizeBytes = appsTotalBytes,
                dataSource = DataSourceKind.STATS_SYNTHESIZED,
                accuracy = AccuracyLevel.EXACT,
                isPrivateLocked = true,
                note = "已按系统 UID 去重汇总，不重复计算共享组件",
            )
        }

        val orderedPublicCategories = listOf(
            StorageFileCategory.VIDEO to "视频",
            StorageFileCategory.IMAGE to "照片与图片",
            StorageFileCategory.AUDIO to "音频",
            StorageFileCategory.DOCUMENT to "文档",
            StorageFileCategory.APK to "安装包 (APK)",
            StorageFileCategory.ARCHIVE to "压缩包",
            StorageFileCategory.OTHER to "其他公共文件",
        )
        for ((cat, label) in orderedPublicCategories) {
            val bytes = maxOf(0L, categoryMap[cat]?.sizeBytes ?: 0L)
            if (bytes > 0L) {
                list += StorageSegment(
                    id = "cat_${cat.name.lowercase()}",
                    label = label,
                    sizeBytes = bytes,
                    dataSource = publicSource,
                    accuracy = publicAccuracy,
                )
            }
        }

        if (trashedTotal > 0L) {
            list += StorageSegment(
                id = "trashed",
                label = "回收站（30天内仍占空间）",
                sizeBytes = trashedTotal,
                dataSource = publicSource,
                accuracy = publicAccuracy,
            )
        }

        list += StorageSegment(
            id = "system_other",
            label = if (hasUsageStatsPermission) "系统与其他" else "系统、应用与未授权分区",
            sizeBytes = systemAndOtherBytes,
            dataSource = DataSourceKind.INFERRED,
            accuracy = AccuracyLevel.ESTIMATED,
            note = "总已用空间扣除已统计分项后的差额，系统未提供更细拆分接口",
        )

        list += StorageSegment(
            id = "free",
            label = "剩余可用空间",
            sizeBytes = freeBytes,
            dataSource = DataSourceKind.STATS_SYNTHESIZED,
            accuracy = if (hasUsageStatsPermission) AccuracyLevel.EXACT else AccuracyLevel.ESTIMATED,
        )
        return list
    }

    private fun buildOwnershipTree(
        totalBytes: Long,
        usedBytes: Long,
        freeBytes: Long,
        hasUsageStatsPermission: Boolean,
        appsTotalBytes: Long,
        appItems: List<AppSpaceItem>,
        publicFilesTotal: Long,
        trashedTotal: Long,
        systemAndOtherBytes: Long,
        categoryMap: Map<StorageFileCategory, CategoryTotal>,
        publicAccuracy: AccuracyLevel,
        publicSource: DataSourceKind,
    ): OwnershipNode {
        val topApps = appItems
            .sortedByDescending { it.totalBytes }
            .take(TOP_APPS_IN_OWNERSHIP_GRAPH)
            .map { app ->
                val privateTotal = app.privateDataBytes + app.cacheBytes
                OwnershipNode(
                    id = "app_${app.packageName}",
                    label = app.appName,
                    sizeBytes = app.totalBytes,
                    dataSource = DataSourceKind.STATS_SYNTHESIZED,
                    accuracy = if (hasUsageStatsPermission) AccuracyLevel.EXACT else AccuracyLevel.ESTIMATED,
                    isPrivateLocked = false,
                    description = "软件本体 ${StorageSizeFormatter.format(app.appBytes)} + 私有区 ${StorageSizeFormatter.format(privateTotal)}",
                    children = listOf(
                        OwnershipNode(
                            id = "app_private_${app.packageName}",
                            label = "${app.appName} 私有目录（系统锁定）",
                            sizeBytes = privateTotal,
                            dataSource = DataSourceKind.STATS_SYNTHESIZED,
                            accuracy = AccuracyLevel.EXACT,
                            isPrivateLocked = true,
                            description = "这是私有目录，系统锁定无法直接修改；请点开应用信息页自行清理缓存",
                        )
                    ),
                )
            }

        val appsNode = OwnershipNode(
            id = "node_apps",
            label = if (hasUsageStatsPermission) "已安装应用（含私有目录）" else "已安装应用（待授权统计）",
            sizeBytes = appsTotalBytes,
            dataSource = DataSourceKind.STATS_SYNTHESIZED,
            accuracy = if (hasUsageStatsPermission) AccuracyLevel.EXACT else AccuracyLevel.ESTIMATED,
            isPrivateLocked = true,
            description = "Android 11+ 系统隔离了各 App 私有目录，本列表由系统接口统计合成",
            children = topApps,
        )

        val publicChildren = listOf(
            StorageFileCategory.IMAGE to "照片与图片",
            StorageFileCategory.VIDEO to "视频",
            StorageFileCategory.DOCUMENT to "文档",
            StorageFileCategory.APK to "安装包",
            StorageFileCategory.ARCHIVE to "压缩包",
            StorageFileCategory.AUDIO to "音频",
            StorageFileCategory.OTHER to "其他公共文件",
        ).mapNotNull { (cat, name) ->
            val info = categoryMap[cat] ?: return@mapNotNull null
            if (info.sizeBytes <= 0L) return@mapNotNull null
            OwnershipNode(
                id = "node_pub_${cat.name.lowercase()}",
                label = name,
                sizeBytes = info.sizeBytes,
                dataSource = publicSource,
                accuracy = publicAccuracy,
                isPrivateLocked = false,
                description = "共 ${info.fileCount} 个公共文件，可直接浏览与管理",
            )
        }

        val publicNode = OwnershipNode(
            id = "node_public",
            label = "公共目录文件（可直接管理）",
            sizeBytes = publicFilesTotal,
            dataSource = publicSource,
            accuracy = publicAccuracy,
            isPrivateLocked = false,
            description = "位于手机公共存储区的图片、视频、下载与文档等文件",
            children = publicChildren,
        )

        val children = mutableListOf(
            OwnershipNode(
                id = "node_system",
                label = "系统与其他",
                sizeBytes = systemAndOtherBytes,
                dataSource = DataSourceKind.INFERRED,
                accuracy = AccuracyLevel.ESTIMATED,
                isPrivateLocked = true,
                description = "Android 系统本身、系统预留及无法再往下拆分的空间差额",
            ),
            appsNode,
            publicNode,
        )

        if (trashedTotal > 0L) {
            children += OwnershipNode(
                id = "node_trashed",
                label = "回收站（暂存待释放）",
                sizeBytes = trashedTotal,
                dataSource = publicSource,
                accuracy = publicAccuracy,
                isPrivateLocked = false,
                description = "30 天内仍占手机空间，可在 App 内回收站还原或彻底删除",
            )
        }

        children += OwnershipNode(
            id = "node_free",
            label = "剩余可用空间",
            sizeBytes = freeBytes,
            dataSource = DataSourceKind.STATS_SYNTHESIZED,
            accuracy = if (hasUsageStatsPermission) AccuracyLevel.EXACT else AccuracyLevel.ESTIMATED,
            isPrivateLocked = false,
            description = "当前还能装新照片和新软件的空闲容量",
        )

        return OwnershipNode(
            id = "node_root",
            label = "本机存储总空间",
            sizeBytes = totalBytes,
            dataSource = DataSourceKind.STATS_SYNTHESIZED,
            accuracy = if (hasUsageStatsPermission) AccuracyLevel.EXACT else AccuracyLevel.ESTIMATED,
            isPrivateLocked = false,
            description = "已用 ${StorageSizeFormatter.format(usedBytes)} / 剩余 ${StorageSizeFormatter.format(freeBytes)}",
            children = children,
        )
    }
}
