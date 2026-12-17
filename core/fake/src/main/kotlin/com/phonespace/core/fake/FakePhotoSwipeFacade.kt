package com.phonespace.core.fake

import com.phonespace.core.contract.BatchMediaOperationResult
import com.phonespace.core.contract.MediaKind
import com.phonespace.core.contract.MediaThumbnailKey
import com.phonespace.core.contract.PhotoIssueTag
import com.phonespace.core.contract.PhotoSwipeFacade
import com.phonespace.core.contract.SwipePhotoItem
import com.phonespace.core.contract.SwipeSessionState
import com.phonespace.core.contract.TaskState
import com.phonespace.core.contract.TrashPhotoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 纯 Kotlin 假数据左右滑卡废片清理 & App 内回收站门面。
 */
class FakePhotoSwipeFacade(
    initialPreset: FakePreset = FakePreset.NORMAL,
) : PhotoSwipeFacade {

    private var currentPreset: FakePreset = initialPreset
    private val historyStack = ArrayDeque<Pair<Boolean, SwipePhotoItem>>() // true=stagedTrash, false=kept

    private val _sessionState = MutableStateFlow<TaskState<SwipeSessionState>>(
        TaskState.Success(buildInitialSession(initialPreset))
    )
    override val sessionState: StateFlow<TaskState<SwipeSessionState>> = _sessionState.asStateFlow()

    private val _trashState = MutableStateFlow<TaskState<List<TrashPhotoItem>>>(
        TaskState.Success(buildInitialTrash(initialPreset))
    )
    override val trashState: StateFlow<TaskState<List<TrashPhotoItem>>> = _trashState.asStateFlow()

    fun switchPreset(preset: FakePreset) {
        currentPreset = preset
        historyStack.clear()
        _sessionState.value = TaskState.Success(buildInitialSession(preset))
        _trashState.value = TaskState.Success(buildInitialTrash(preset))
    }

    override suspend fun loadAndAnalyzeRecentPhotos(filterTag: PhotoIssueTag?, forceReanalyze: Boolean) {
        historyStack.clear()
        val base = buildInitialSession(currentPreset)
        val filtered = if (filterTag == null) base.queue else base.queue.filter { it.issueTag == filterTag }
        _sessionState.value = TaskState.Success(base.copy(queue = filtered))
    }

    override suspend fun stageLeftSwipeForTrash(mediaId: Long) {
        val current = (_sessionState.value as? TaskState.Success)?.data ?: return
        val target = current.queue.firstOrNull { it.mediaId == mediaId } ?: return
        historyStack.addLast(true to target)
        _sessionState.value = TaskState.Success(
            current.copy(
                queue = current.queue.filterNot { it.mediaId == mediaId },
                stagedForTrash = current.stagedForTrash + target,
            )
        )
    }

    override suspend fun keepRightSwipe(mediaId: Long) {
        val current = (_sessionState.value as? TaskState.Success)?.data ?: return
        val target = current.queue.firstOrNull { it.mediaId == mediaId } ?: return
        historyStack.addLast(false to target)
        _sessionState.value = TaskState.Success(
            current.copy(
                queue = current.queue.filterNot { it.mediaId == mediaId },
                keptCount = current.keptCount + 1,
            )
        )
    }

    override suspend fun undoLastSwipe() {
        val current = (_sessionState.value as? TaskState.Success)?.data ?: return
        val (wasTrash, item) = historyStack.removeLastOrNull() ?: return
        _sessionState.value = TaskState.Success(
            if (wasTrash) {
                current.copy(
                    queue = listOf(item) + current.queue,
                    stagedForTrash = current.stagedForTrash.filterNot { it.mediaId == item.mediaId },
                )
            } else {
                current.copy(
                    queue = listOf(item) + current.queue,
                    keptCount = maxOf(0, current.keptCount - 1),
                )
            }
        )
    }

    override suspend fun unstageFromTrash(mediaId: Long) {
        val current = (_sessionState.value as? TaskState.Success)?.data ?: return
        val target = current.stagedForTrash.firstOrNull { it.mediaId == mediaId } ?: return
        _sessionState.value = TaskState.Success(
            current.copy(
                queue = listOf(target) + current.queue,
                stagedForTrash = current.stagedForTrash.filterNot { it.mediaId == mediaId },
            )
        )
    }

    override suspend fun commitStagedToTrash(): TaskState<BatchMediaOperationResult> {
        val current = (_sessionState.value as? TaskState.Success)?.data
            ?: return TaskState.Success(BatchMediaOperationResult(0, 0L, true))
        val staged = current.stagedForTrash
        if (staged.isEmpty()) {
            return TaskState.Success(BatchMediaOperationResult(0, 0L, current.canTrashWithoutPrompt))
        }

        val now = 1_765_550_000_000L
        val addedTrash = staged.map {
            TrashPhotoItem(
                mediaId = it.mediaId,
                filePath = it.filePath,
                displayName = it.displayName,
                sizeBytes = it.sizeBytes,
                expiresAtMillis = now + 30L * 86_400_000L,
                remainingDays = 30,
                thumbnailKey = it.thumbnailKey.copy(isTrashed = true),
            )
        }
        val prevTrash = (_trashState.value as? TaskState.Success)?.data.orEmpty()
        _trashState.value = TaskState.Success(addedTrash + prevTrash)
        _sessionState.value = TaskState.Success(current.copy(stagedForTrash = emptyList()))

        return TaskState.Success(
            BatchMediaOperationResult(
                affectedCount = staged.size,
                affectedBytes = staged.sumOf { it.sizeBytes },
                usedSilentManageMedia = current.canTrashWithoutPrompt,
            )
        )
    }

    override suspend fun refreshTrash() {
        // 假数据模式保留当前内存回收站状态
    }

    override suspend fun restoreFromTrash(mediaIds: List<Long>): TaskState<BatchMediaOperationResult> {
        val currentTrash = (_trashState.value as? TaskState.Success)?.data.orEmpty()
        val matched = currentTrash.filter { it.mediaId in mediaIds }
        _trashState.value = TaskState.Success(currentTrash.filterNot { it.mediaId in mediaIds })
        return TaskState.Success(
            BatchMediaOperationResult(
                affectedCount = matched.size,
                affectedBytes = matched.sumOf { it.sizeBytes },
                usedSilentManageMedia = currentPreset != FakePreset.ALL_DENIED,
            )
        )
    }

    override suspend fun deletePermanentlyFromTrash(mediaIds: List<Long>): TaskState<BatchMediaOperationResult> {
        val currentTrash = (_trashState.value as? TaskState.Success)?.data.orEmpty()
        val matched = currentTrash.filter { it.mediaId in mediaIds }
        _trashState.value = TaskState.Success(currentTrash.filterNot { it.mediaId in mediaIds })
        return TaskState.Success(
            BatchMediaOperationResult(
                affectedCount = matched.size,
                affectedBytes = matched.sumOf { it.sizeBytes },
                usedSilentManageMedia = currentPreset != FakePreset.ALL_DENIED,
            )
        )
    }

    override suspend fun onSystemActionResult(actionId: String, granted: Boolean) = Unit

    private fun buildInitialSession(preset: FakePreset): SwipeSessionState {
        val now = 1_765_550_000_000L
        val sampleQueue = listOf(
            SwipePhotoItem(
                mediaId = 9001L,
                filePath = "/fake/photos/burst_01_sharp.jpg",
                displayName = "IMG_连拍_最清晰.jpg",
                sizeBytes = 6_800_000L,
                takenAtMillis = now - 600_000L,
                width = 4000,
                height = 3000,
                issueTag = PhotoIssueTag.BURST_SIMILAR,
                clusterId = "cluster_1",
                isRecommendedKeep = true,
                blurScore = 240f,
                thumbnailKey = MediaThumbnailKey(9001L, "/fake/photos/burst_01_sharp.jpg", MediaKind.IMAGE),
            ),
            SwipePhotoItem(
                mediaId = 9002L,
                filePath = "/fake/photos/burst_02_dup.jpg",
                displayName = "IMG_连拍_手抖重复.jpg",
                sizeBytes = 6_400_000L,
                takenAtMillis = now - 595_000L,
                width = 4000,
                height = 3000,
                issueTag = PhotoIssueTag.BURST_SIMILAR,
                clusterId = "cluster_1",
                isRecommendedKeep = false,
                blurScore = 95f,
                thumbnailKey = MediaThumbnailKey(9002L, "/fake/photos/burst_02_dup.jpg", MediaKind.IMAGE),
            ),
            SwipePhotoItem(
                mediaId = 9003L,
                filePath = "/fake/photos/blurry_night.jpg",
                displayName = "IMG_夜景糊片.jpg",
                sizeBytes = 5_200_000L,
                takenAtMillis = now - 300_000L,
                width = 4000,
                height = 3000,
                issueTag = PhotoIssueTag.BLURRY,
                clusterId = null,
                isRecommendedKeep = false,
                blurScore = 32f,
                thumbnailKey = MediaThumbnailKey(9003L, "/fake/photos/blurry_night.jpg", MediaKind.IMAGE),
            ),
            SwipePhotoItem(
                mediaId = 9004L,
                filePath = "/fake/photos/Screenshot_pay.png",
                displayName = "Screenshot_支付截图.png",
                sizeBytes = 2_100_000L,
                takenAtMillis = now - 120_000L,
                width = 1080,
                height = 2400,
                issueTag = PhotoIssueTag.SCREENSHOT,
                clusterId = null,
                isRecommendedKeep = false,
                blurScore = 200f,
                thumbnailKey = MediaThumbnailKey(9004L, "/fake/photos/Screenshot_pay.png", MediaKind.IMAGE),
            ),
        )
        return SwipeSessionState(
            isAnalyzing = false,
            analyzedCount = sampleQueue.size,
            totalCandidateCount = sampleQueue.size,
            queue = sampleQueue,
            stagedForTrash = emptyList(),
            keptCount = 0,
            canTrashWithoutPrompt = preset != FakePreset.ALL_DENIED,
        )
    }

    private fun buildInitialTrash(preset: FakePreset): List<TrashPhotoItem> {
        val now = 1_765_550_000_000L
        val day = 86_400_000L
        return if (preset == FakePreset.TRASH_EXPIRING) {
            listOf(
                TrashPhotoItem(
                    mediaId = 9101L,
                    filePath = "/fake/trash/expiring_1d.jpg",
                    displayName = "临期旧截图_明天自动清空.png",
                    sizeBytes = 4_200_000L,
                    expiresAtMillis = now + 1 * day,
                    remainingDays = 1,
                    thumbnailKey = MediaThumbnailKey(9101L, "/fake/trash/expiring_1d.jpg", MediaKind.IMAGE, true),
                ),
                TrashPhotoItem(
                    mediaId = 9102L,
                    filePath = "/fake/trash/expiring_3d.jpg",
                    displayName = "模糊聚会照_3天后自动清空.jpg",
                    sizeBytes = 7_900_000L,
                    expiresAtMillis = now + 3 * day,
                    remainingDays = 3,
                    thumbnailKey = MediaThumbnailKey(9102L, "/fake/trash/expiring_3d.jpg", MediaKind.IMAGE, true),
                ),
            )
        } else {
            listOf(
                TrashPhotoItem(
                    mediaId = 9100L,
                    filePath = "/fake/trash/sample_trashed.jpg",
                    displayName = "昨天误删的照片.jpg",
                    sizeBytes = 5_800_000L,
                    expiresAtMillis = now + 29 * day,
                    remainingDays = 29,
                    thumbnailKey = MediaThumbnailKey(9100L, "/fake/trash/sample_trashed.jpg", MediaKind.IMAGE, true),
                )
            )
        }
    }
}
