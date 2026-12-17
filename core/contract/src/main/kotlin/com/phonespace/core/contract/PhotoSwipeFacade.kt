package com.phonespace.core.contract

import kotlinx.coroutines.flow.StateFlow

/**
 * 左右滑卡清废片 & App 内回收站门面接口。
 */
interface PhotoSwipeFacade : SystemActionResultReceiver {
    /** 观察滑卡整理队列与暂存待删列表 */
    val sessionState: StateFlow<TaskState<SwipeSessionState>>

    /** 观察 App 内回收站实时列表 */
    val trashState: StateFlow<TaskState<List<TrashPhotoItem>>>

    /**
     * 加载近期照片并在本地增量分析连拍相似图、模糊废片与纯截图。
     *
     * @param filterTag 可选过滤只看某一类废片，传 null 显示全部近期照片
     * @param forceReanalyze 是否忽略缓存强制重算
     */
    suspend fun loadAndAnalyzeRecentPhotos(
        filterTag: PhotoIssueTag? = null,
        forceReanalyze: Boolean = false,
    )

    /** 左滑标记待删除（仅入暂存区，不立即弹系统框） */
    suspend fun stageLeftSwipeForTrash(mediaId: Long)

    /** 右滑保留该照片 */
    suspend fun keepRightSwipe(mediaId: Long)

    /** 撤销上一次左滑或右滑操作 */
    suspend fun undoLastSwipe()

    /** 从暂存待删区撤回某张照片 */
    suspend fun unstageFromTrash(mediaId: Long)

    /**
     * 将暂存区照片一次性批量移入系统回收站：
     * - Android 12+ 且已授 MANAGE_MEDIA 时静默直接入回收站；
     * - 否则返回 NeedsUserAction(TRASH_MEDIA_BATCH) 弹一次系统批量确认框。
     */
    suspend fun commitStagedToTrash(): TaskState<BatchMediaOperationResult>

    /** 刷新 App 内回收站（使用 MATCH_ONLY 仅查回收站项目） */
    suspend fun refreshTrash()

    /** 从回收站批量还原到原相册 */
    suspend fun restoreFromTrash(mediaIds: List<Long>): TaskState<BatchMediaOperationResult>

    /** 从回收站彻底删除（界面层调用前必须完成二次强确认） */
    suspend fun deletePermanentlyFromTrash(mediaIds: List<Long>): TaskState<BatchMediaOperationResult>
}
