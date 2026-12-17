package com.phonespace.core.contract

/**
 * 公共存储文件的业务大类枚举。
 */
enum class StorageFileCategory {
    IMAGE,
    VIDEO,
    AUDIO,
    DOCUMENT,
    APK,
    ARCHIVE,
    OTHER,
    TRASHED,
}

/**
 * 两阶段全盘扫描所处的阶段状态。
 */
enum class ScanStage {
    /** 尚未开始扫描 */
    IDLE,

    /** 阶段 A：已通过 MediaStore 秒级出首屏估算结果 */
    QUICK_MEDIASTORE,

    /** 阶段 B：正在后台限流遍历公共目录并写入 Room 索引进行精确校准 */
    FULL_CALIBRATING,

    /** 阶段 B 完成：Room 索引已完成原子切换，所有数值进入精确校准口径 */
    CALIBRATED,
}

/**
 * 宏观占比图中的一个色块分项。
 *
 * @property id 唯一标识
 * @property label 面向用户的中文名称（如“已安装应用”、“照片与图片”）
 * @property sizeBytes 所占空间字节数（Long，1000 进制格式化展示）
 * @property dataSource 数据来源（遍历得到 / 统计合成 / 推算）
 * @property accuracy 统计精度（精确 / 估算）
 * @property isPrivateLocked 是否属于系统锁定的私有空间（界面上标红提示）
 * @property note 额外解释说明
 */
data class StorageSegment(
    val id: String,
    val label: String,
    val sizeBytes: Long,
    val dataSource: DataSourceKind,
    val accuracy: AccuracyLevel,
    val isPrivateLocked: Boolean = false,
    val note: String? = null,
)

/**
 * 全盘存储总账对账汇总：只追求“讲得清、不糊弄”，绝不编造细分或算出负数。
 *
 * @property totalBytes 手机总容量（已授使用情况权限时与系统设置标称值对齐）
 * @property usedBytes 已用空间 = max(0, totalBytes - freeBytes)
 * @property freeBytes 剩余可用空间
 * @property appsTotalBytes 全部已安装应用按 UID 去重后的合计空间（避免共享 UID 重复算账）
 * @property publicFilesTotalBytes 公共存储中除回收站外的真实文件总体积
 * @property trashedTotalBytes 公共存储回收站文件总体积（.trashed- 前缀或 IS_TRASHED=1，30 天内仍占空间）
 * @property systemAndOtherBytes 差额统一归入“系统与其他”（Android 系统本身、系统预留及不可细分差异）
 * @property isPartitionOnlyEstimate 当未授使用情况权限时退回 StatFs 分区估算，设为 true 以提示口径差异
 * @property overallAccuracy 整体账目精度
 * @property explanationText 用大白话向用户说明当前总账怎么算出来的、为何存在估算或口径差异
 */
data class ReconciliationSummary(
    val totalBytes: Long,
    val usedBytes: Long,
    val freeBytes: Long,
    val appsTotalBytes: Long,
    val publicFilesTotalBytes: Long,
    val trashedTotalBytes: Long,
    val systemAndOtherBytes: Long,
    val isPartitionOnlyEstimate: Boolean,
    val overallAccuracy: AccuracyLevel,
    val explanationText: String,
)

/**
 * 概念层“空间归属关系图”的节点。
 * 注意：该图只展精选概念层，用来讲清“空间归谁、哪里系统锁定不可直接修改”，不直接挂数万个零散文件。
 */
data class OwnershipNode(
    val id: String,
    val label: String,
    val sizeBytes: Long,
    val dataSource: DataSourceKind,
    val accuracy: AccuracyLevel,
    val isPrivateLocked: Boolean,
    val description: String,
    val children: List<OwnershipNode> = emptyList(),
)

/**
 * 目录浏览面包屑导航中的单级节点。
 */
data class BreadcrumbItem(
    val name: String,
    val path: String,
)

/**
 * 真实目录浏览中的单条子目录或文件记录（不含 Android File/Uri）。
 */
data class DirectoryEntry(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val logicalBytes: Long,
    val itemCount: Int,
    val modifiedAtMillis: Long,
    val dataSource: DataSourceKind,
    val accuracy: AccuracyLevel,
    val isTrashed: Boolean = false,
) {
    /**
     * 是否为目录透视中允许直接删除、转发或打开的真实公共文件。
     * 目录本身与回收站（.trashed-）条目不允许走公共文件直删/转发/打开入口。
     */
    val isOperableFile: Boolean
        get() = !isDirectory && !isTrashed
}

/**
 * 目录分页浏览结果（支持按 Top-N 折叠“其余 N 项”）。
 */
data class DirectoryListing(
    val currentPath: String,
    val breadcrumbs: List<BreadcrumbItem>,
    val entries: List<DirectoryEntry>,
    val collapsedOtherCount: Int,
    val collapsedOtherBytes: Long,
    val totalEntries: Int,
    val hasMore: Boolean,
    val scanGeneration: Long,
)

/**
 * 全盘空间可视化首屏与实时状态快照。
 */
data class StorageOverviewSnapshot(
    val scanStage: ScanStage,
    val scannedFileCount: Int,
    val reconciliation: ReconciliationSummary,
    val macroSegments: List<StorageSegment>,
    val ownershipRoot: OwnershipNode,
    val rootDirectoryPath: String,
    val scanGeneration: Long,
    val lastCalibratedAtMillis: Long?,
)

/**
 * 文件夹“说人话百科”的风险级别标注。
 */
enum class FolderRiskLevel {
    /** 公共内容目录，用户可放心查看和按需清理 */
    SAFE_TO_INSPECT,

    /** 应用相关或缓存数据目录，建议只删确认无用的旧文件 */
    CAUTION_APP_DATA,

    /** 系统或系统锁定区域，不要随意整体删除 */
    SYSTEM_PROTECTED,
}

/**
 * 顶层及常见目录“说人话”解释条目。
 *
 * @property folderKey 标准目录键名（如 DCIM、Download）
 * @property displayName 中文易懂名称（如“相机与相册 (DCIM)”）
 * @property whatIsInside 这个文件夹一般存什么
 * @property commonSource 常见来源（相机、系统截图、软件下载等）
 * @property deleteImpact 删了会有什么影响
 * @property riskLevel 风险等级
 * @property isExactMatch 是否精确命中词典（false 表示通用兜底说明）
 */
data class FolderExplanation(
    val folderKey: String,
    val displayName: String,
    val whatIsInside: String,
    val commonSource: String,
    val deleteImpact: String,
    val riskLevel: FolderRiskLevel,
    val isExactMatch: Boolean,
)
