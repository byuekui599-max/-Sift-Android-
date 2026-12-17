package com.phonespace.core.contract

/**
 * 按类型找文件时的排序方式。
 */
enum class FileSortBy {
    SIZE_DESC,
    MODIFIED_DESC,
    NAME_ASC,
}

/**
 * Download 中 APK 安装包的对比状态（借助 QUERY_ALL_PACKAGES 查询已安装应用判定）。
 */
enum class ApkInstallStatus {
    /** 手机里已装相同版本（安装包可放心删） */
    INSTALLED_SAME_VERSION,

    /** 手机里已装更高版本（这是旧安装包，可放心删） */
    INSTALLED_NEWER_VERSION,

    /** 手机里装的版本更低（这是新版升级包） */
    INSTALLED_OLDER_VERSION,

    /** 当前未安装此应用 */
    NOT_INSTALLED,

    /** 安装包文件损坏或无法解析 */
    INVALID_APK,
}

/**
 * 公共下载与长尾残留的识别类型。
 */
enum class CleanupItemKind {
    APK_INSTALLER,
    LARGE_ARCHIVE,
    DUPLICATE_FILE,
    TEMP_FILE,
}

/**
 * 单个文件分类聚合汇总。
 */
data class CategorySummaryItem(
    val category: StorageFileCategory,
    val displayName: String,
    val fileCount: Int,
    val totalBytes: Long,
)

/**
 * 分类找文件结果中的单条公共文件记录（纯 Kotlin，不含 Android File/Uri）。
 */
data class IndexedFileItem(
    val path: String,
    val name: String,
    val parentPath: String,
    val extension: String,
    val category: StorageFileCategory,
    val sizeBytes: Long,
    val modifiedAtMillis: Long,
    val thumbnailKey: MediaThumbnailKey?,
)

/**
 * 公共下载/长尾残留清理候选条目。
 */
data class DownloadResidualItem(
    val path: String,
    val name: String,
    val parentPath: String,
    val sizeBytes: Long,
    val modifiedAtMillis: Long,
    val kind: CleanupItemKind,
    val sourceHint: String,
    val safetyNote: String,
    val apkStatus: ApkInstallStatus? = null,
    val apkPackageName: String? = null,
    val apkVersionName: String? = null,
    val duplicateGroupId: String? = null,
)

/**
 * 一组内容 100% 相同的重复文件（按三段式哈希验证）。
 */
data class DuplicateFileGroup(
    val groupId: String,
    val sha256Prefix: String,
    val singleFileSizeBytes: Long,
    val files: List<DownloadResidualItem>,
) {
    /** 保留一份后，其余副本可释放的字节数 */
    val reclaimableBytes: Long
        get() = singleFileSizeBytes * maxOf(0, files.size - 1)
}

/**
 * Download 公共目录长尾残留汇总快照。
 */
data class DownloadCleanupSnapshot(
    val totalReclaimableBytes: Long,
    val apkItems: List<DownloadResidualItem>,
    val largeArchives: List<DownloadResidualItem>,
    val tempFiles: List<DownloadResidualItem>,
    val duplicateGroups: List<DuplicateFileGroup>,
    val scannedAtMillis: Long,
)

/**
 * 安全删除公共文件的执行回报。
 */
data class DeleteFilesResult(
    val deletedPaths: List<String>,
    val failedPaths: List<String>,
    val freedBytes: Long,
)
