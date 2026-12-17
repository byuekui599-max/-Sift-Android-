package com.phonespace.core.contract

/**
 * 本地废片识别标签。
 */
enum class PhotoIssueTag {
    /** 连拍或高度相似照片 */
    BURST_SIMILAR,

    /** 画面模糊/对焦虚焦废片 */
    BLURRY,

    /** 屏幕截图 */
    SCREENSHOT,

    /** 普通正常照片 */
    NORMAL,
}

/**
 * 滑卡整理队列中的单张照片条目。
 */
data class SwipePhotoItem(
    val mediaId: Long,
    val filePath: String,
    val displayName: String,
    val sizeBytes: Long,
    val takenAtMillis: Long,
    val width: Int,
    val height: Int,
    val issueTag: PhotoIssueTag,
    val clusterId: String?,
    val isRecommendedKeep: Boolean,
    val blurScore: Float?,
    val thumbnailKey: MediaThumbnailKey,
)

/**
 * App 内回收站中的已回收照片条目（真实读取系统 DATE_EXPIRES 剩余天数）。
 */
data class TrashPhotoItem(
    val mediaId: Long,
    val filePath: String,
    val displayName: String,
    val sizeBytes: Long,
    val expiresAtMillis: Long,
    val remainingDays: Int,
    val thumbnailKey: MediaThumbnailKey,
)

/**
 * 滑卡整理当前会话状态（含暂存区待删列表与免弹窗能力标识）。
 */
data class SwipeSessionState(
    val isAnalyzing: Boolean,
    val analyzedCount: Int,
    val totalCandidateCount: Int,
    val queue: List<SwipePhotoItem>,
    val stagedForTrash: List<SwipePhotoItem>,
    val keptCount: Int,
    val canTrashWithoutPrompt: Boolean,
)

/**
 * 批量移入回收站、还原或彻底删除的结果回报。
 */
data class BatchMediaOperationResult(
    val affectedCount: Int,
    val affectedBytes: Long,
    val usedSilentManageMedia: Boolean,
)
