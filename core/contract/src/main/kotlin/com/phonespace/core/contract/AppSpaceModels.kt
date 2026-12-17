package com.phonespace.core.contract

/**
 * App 空间列表的排序方式。
 */
enum class AppSortBy {
    TOTAL_DESC,
    PRIVATE_DATA_DESC,
    CACHE_DESC,
    APP_SIZE_DESC,
    NAME_ASC,
}

/**
 * 单个已安装 App 的三笔账明细。
 *
 * 注意：Android 系统的 dataBytes 已包含 cacheBytes，因此这里存放的 privateDataBytes
 * 必须已经减去 cacheBytes（并做了非负保护），保证三笔账相加不会把缓存算两遍。
 */
data class AppSpaceItem(
    val packageName: String,
    val appName: String,
    val uid: Int,
    val appBytes: Long,
    val privateDataBytes: Long,
    val cacheBytes: Long,
    val isSystemApp: Boolean,
    val sharedUidPackageCount: Int,
    val dataSource: DataSourceKind = DataSourceKind.STATS_SYNTHESIZED,
    val accuracy: AccuracyLevel = AccuracyLevel.EXACT,
) {
    /** 该应用名义上的三笔账总和 */
    val totalBytes: Long
        get() = appBytes + privateDataBytes + cacheBytes
}

/**
 * 全部已安装 App 的汇总账单（总账按 UID 去重，防止共享 UID 多包重复计费）。
 */
data class AppSpaceSummary(
    val totalAppCount: Int,
    val distinctUidCount: Int,
    val deduplicatedTotalBytes: Long,
    val deduplicatedAppBytes: Long,
    val deduplicatedPrivateDataBytes: Long,
    val deduplicatedCacheBytes: Long,
    val hasUsageStatsPermission: Boolean,
)

/**
 * 头部常用软件的“一句话软件内清理攻略”卡片。
 *
 * @property packageName 应用包名
 * @property appName 应用中文名
 * @property category 软件分类（社交聊天 / 短视频 / 大型手游 等）
 * @property oneLinePath 手把手大白话清理路径
 * @property safetyNote 哪些能删、哪些千万别乱删的避坑提示
 */
data class AppCleanGuide(
    val packageName: String,
    val appName: String,
    val category: String,
    val oneLinePath: String,
    val safetyNote: String,
)
