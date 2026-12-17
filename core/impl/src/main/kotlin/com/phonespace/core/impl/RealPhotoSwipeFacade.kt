package com.phonespace.core.impl

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import com.phonespace.core.contract.BatchMediaOperationResult
import com.phonespace.core.contract.ContractErrorCode
import com.phonespace.core.contract.MediaKind
import com.phonespace.core.contract.MediaThumbnailKey
import com.phonespace.core.contract.PendingSystemAction
import com.phonespace.core.contract.PhotoIssueTag
import com.phonespace.core.contract.PhotoSwipeFacade
import com.phonespace.core.contract.SwipePhotoItem
import com.phonespace.core.contract.SwipeSessionState
import com.phonespace.core.contract.SystemActionKind
import com.phonespace.core.contract.TaskState
import com.phonespace.core.contract.TrashPhotoItem
import com.phonespace.core.impl.db.PhotoAnalysisDao
import com.phonespace.core.impl.db.PhotoAnalysisEntity
import com.phonespace.core.impl.swipe.PhotoClusteringInput
import com.phonespace.core.impl.swipe.PhotoFeatureMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

/**
 * 真实左右滑卡废片清理 & App 内回收站门面实现。
 *
 * 关键工程要点：
 * 1. 全本地增量分析（limitedParallelism(2) 控温），命中 photo_analysis_cache 直接复用；
 * 2. 暂存区机制：左滑只放暂存队列，本轮结束后一次性批量提交；
 * 3. MANAGE_MEDIA 双路径分叉：Android 12+ 授权后直接 ContentResolver.update(IS_TRASHED=1) 实现真免弹窗，
 *    未授权时退回 MediaStore.createTrashRequest 走一次系统确认框；
 * 4. 回收站使用 QUERY_ARG_MATCH_TRASHED = MATCH_ONLY 查询，按 DATE_EXPIRES 计算真实剩余天数。
 */
class RealPhotoSwipeFacade(
    private val context: Context,
    private val photoAnalysisDao: PhotoAnalysisDao,
    private val actionRegistry: AndroidSystemActionRegistry,
    private val logStore: LocalLogStore,
) : PhotoSwipeFacade {

    private data class CandidateRecord(
        val mediaId: Long,
        val filePath: String,
        val displayName: String,
        val sizeBytes: Long,
        val modifiedAtMillis: Long,
        val takenAtMillis: Long,
        val width: Int,
        val height: Int,
        val isScreenshot: Boolean,
    )

    private sealed interface SwipeDecision {
        data class StagedTrash(val item: SwipePhotoItem) : SwipeDecision
        data class Kept(val item: SwipePhotoItem) : SwipeDecision
    }

    private sealed interface PendingMediaOp {
        data class TrashBatch(val items: List<SwipePhotoItem>) : PendingMediaOp
        data class RestoreBatch(val ids: List<Long>) : PendingMediaOp
        data class DeleteBatch(val ids: List<Long>) : PendingMediaOp
    }

    private val _sessionState = MutableStateFlow<TaskState<SwipeSessionState>>(TaskState.Idle)
    override val sessionState: StateFlow<TaskState<SwipeSessionState>> = _sessionState.asStateFlow()

    private val _trashState = MutableStateFlow<TaskState<List<TrashPhotoItem>>>(TaskState.Idle)
    override val trashState: StateFlow<TaskState<List<TrashPhotoItem>>> = _trashState.asStateFlow()

    private val historyStack = ArrayDeque<SwipeDecision>()
    private val pendingMediaOps = ConcurrentHashMap<String, PendingMediaOp>()

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun loadAndAnalyzeRecentPhotos(
        filterTag: PhotoIssueTag?,
        forceReanalyze: Boolean,
    ) {
        val canSilent = canManageMediaSilently()
        _sessionState.value = TaskState.Loading(message = "正在读取近期相册照片…")

        val candidates = withContext(Dispatchers.IO) { queryRecentCandidatePhotos() }
        if (candidates.isEmpty()) {
            historyStack.clear()
            _sessionState.value = TaskState.Success(
                SwipeSessionState(
                    isAnalyzing = false,
                    analyzedCount = 0,
                    totalCandidateCount = 0,
                    queue = emptyList(),
                    stagedForTrash = emptyList(),
                    keptCount = 0,
                    canTrashWithoutPrompt = canSilent,
                )
            )
            return
        }

        val cachedMap = if (forceReanalyze) {
            emptyMap()
        } else {
            withContext(Dispatchers.IO) {
                photoAnalysisDao.getByMediaIds(candidates.map { it.mediaId }).associateBy { it.mediaId }
            }
        }

        val featuresById = HashMap<Long, PhotoAnalysisEntity>(candidates.size)
        val toAnalyze = mutableListOf<CandidateRecord>()
        for (c in candidates) {
            val cached = cachedMap[c.mediaId]
            if (cached != null && cached.modifiedAtMillis == c.modifiedAtMillis && cached.sizeBytes == c.sizeBytes) {
                featuresById[c.mediaId] = cached
            } else {
                toAnalyze += c
            }
        }

        // 先展示正在分析中的进度状态
        _sessionState.value = TaskState.Success(
            SwipeSessionState(
                isAnalyzing = toAnalyze.isNotEmpty(),
                analyzedCount = featuresById.size,
                totalCandidateCount = candidates.size,
                queue = emptyList(),
                stagedForTrash = emptyList(),
                keptCount = 0,
                canTrashWithoutPrompt = canSilent,
            )
        )

        if (toAnalyze.isNotEmpty()) {
            withContext(Dispatchers.IO.limitedParallelism(2)) {
                val newlyComputed = mutableListOf<PhotoAnalysisEntity>()
                for (record in toAnalyze) {
                    val computed = analyzeSinglePhoto(record)
                    featuresById[record.mediaId] = computed
                    newlyComputed += computed

                    if (newlyComputed.size >= 16) {
                        photoAnalysisDao.upsertAll(newlyComputed.toList())
                        newlyComputed.clear()
                        updateAnalysisProgress(featuresById.size, candidates.size, canSilent)
                    }
                }
                if (newlyComputed.isNotEmpty()) {
                    photoAnalysisDao.upsertAll(newlyComputed)
                }
            }
        }

        // 聚合并打标签（连拍相似 / 模糊 / 截图 / 普通）
        val clusterInputs = candidates.map { c ->
            val feat = featuresById[c.mediaId]
            PhotoClusteringInput(
                mediaId = c.mediaId,
                takenAtMillis = c.takenAtMillis,
                dHash = feat?.dHash ?: 0L,
                blurScore = feat?.blurScore ?: 120f,
                lumaStdDev = feat?.lumaStdDev ?: 30f,
                isScreenshot = c.isScreenshot,
            )
        }
        val classified = PhotoFeatureMath.clusterAndClassify(clusterInputs)

        val allSwipeItems = candidates.mapNotNull { c ->
            val feat = featuresById[c.mediaId]
            val tagInfo = classified[c.mediaId] ?: return@mapNotNull null
            if (filterTag != null && tagInfo.issueTag != filterTag) return@mapNotNull null
            SwipePhotoItem(
                mediaId = c.mediaId,
                filePath = c.filePath,
                displayName = c.displayName,
                sizeBytes = c.sizeBytes,
                takenAtMillis = c.takenAtMillis,
                width = c.width,
                height = c.height,
                issueTag = tagInfo.issueTag,
                clusterId = tagInfo.clusterId,
                isRecommendedKeep = tagInfo.isRecommendedKeep,
                blurScore = feat?.blurScore,
                thumbnailKey = MediaThumbnailKey(
                    mediaId = c.mediaId,
                    filePath = c.filePath,
                    mediaKind = MediaKind.IMAGE,
                    isTrashed = false,
                ),
            )
        }

        historyStack.clear()
        _sessionState.value = TaskState.Success(
            SwipeSessionState(
                isAnalyzing = false,
                analyzedCount = candidates.size,
                totalCandidateCount = candidates.size,
                queue = allSwipeItems,
                stagedForTrash = emptyList(),
                keptCount = 0,
                canTrashWithoutPrompt = canSilent,
            )
        )
        logStore.log(
            tag = "Swipe",
            message = "加载近期照片完成: 候选=${candidates.size}, 增量分析=${toAnalyze.size}, 过滤后=${allSwipeItems.size}",
        )
    }

    override suspend fun stageLeftSwipeForTrash(mediaId: Long) {
        val current = currentSuccessSession() ?: return
        val target = current.queue.firstOrNull { it.mediaId == mediaId } ?: return
        historyStack.addLast(SwipeDecision.StagedTrash(target))
        _sessionState.value = TaskState.Success(
            current.copy(
                queue = current.queue.filterNot { it.mediaId == mediaId },
                stagedForTrash = current.stagedForTrash + target,
                canTrashWithoutPrompt = canManageMediaSilently(),
            )
        )
    }

    override suspend fun keepRightSwipe(mediaId: Long) {
        val current = currentSuccessSession() ?: return
        val target = current.queue.firstOrNull { it.mediaId == mediaId } ?: return
        historyStack.addLast(SwipeDecision.Kept(target))
        _sessionState.value = TaskState.Success(
            current.copy(
                queue = current.queue.filterNot { it.mediaId == mediaId },
                keptCount = current.keptCount + 1,
                canTrashWithoutPrompt = canManageMediaSilently(),
            )
        )
    }

    override suspend fun undoLastSwipe() {
        val current = currentSuccessSession() ?: return
        val last = historyStack.removeLastOrNull() ?: return
        val updated = when (last) {
            is SwipeDecision.StagedTrash -> current.copy(
                queue = listOf(last.item) + current.queue,
                stagedForTrash = current.stagedForTrash.filterNot { it.mediaId == last.item.mediaId },
            )

            is SwipeDecision.Kept -> current.copy(
                queue = listOf(last.item) + current.queue,
                keptCount = maxOf(0, current.keptCount - 1),
            )
        }
        _sessionState.value = TaskState.Success(updated)
    }

    override suspend fun unstageFromTrash(mediaId: Long) {
        val current = currentSuccessSession() ?: return
        val target = current.stagedForTrash.firstOrNull { it.mediaId == mediaId } ?: return
        _sessionState.value = TaskState.Success(
            current.copy(
                queue = listOf(target) + current.queue,
                stagedForTrash = current.stagedForTrash.filterNot { it.mediaId == mediaId },
            )
        )
    }

    override suspend fun commitStagedToTrash(): TaskState<BatchMediaOperationResult> {
        val current = currentSuccessSession()
            ?: return TaskState.Error(ContractErrorCode.UNKNOWN, "当前没有可提交的滑卡会话")
        val staged = current.stagedForTrash
        if (staged.isEmpty()) {
            return TaskState.Success(BatchMediaOperationResult(0, 0L, canManageMediaSilently()))
        }

        val uris = staged.map {
            ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it.mediaId)
        }

        // 双路径分叉：Android 12+ 且已授 MANAGE_MEDIA 时直接静默写 IS_TRASHED=1（真正免弹窗）
        if (canManageMediaSilently()) {
            val moved = withContext(Dispatchers.IO) {
                var count = 0
                var bytes = 0L
                val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, 1) }
                for (item in staged) {
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, item.mediaId)
                    val updated = runCatching { context.contentResolver.update(uri, values, null, null) }.getOrDefault(0)
                    if (updated > 0) {
                        count++
                        bytes += item.sizeBytes
                    }
                }
                count to bytes
            }
            if (moved.first > 0) {
                _sessionState.value = TaskState.Success(current.copy(stagedForTrash = emptyList()))
                refreshTrash()
                logStore.log("Swipe", "MANAGE_MEDIA 免弹窗批量移入回收站: ${moved.first} 张")
                return TaskState.Success(
                    BatchMediaOperationResult(
                        affectedCount = moved.first,
                        affectedBytes = moved.second,
                        usedSilentManageMedia = true,
                    )
                )
            }
        }

        // 未开启 MANAGE_MEDIA（或 Android 11）：调用系统批量确认弹窗（一次确认全部移入回收站）
        val totalBytes = staged.sumOf { it.sizeBytes }
        val pendingIntent = MediaStore.createTrashRequest(context.contentResolver, uris, true)
        val actionId = actionRegistry.registerIntentSender(pendingIntent.intentSender)
        pendingMediaOps[actionId] = PendingMediaOp.TrashBatch(staged)

        return TaskState.NeedsUserAction(
            action = PendingSystemAction(
                id = actionId,
                kind = SystemActionKind.TRASH_MEDIA_BATCH,
                userHint = "系统将把选中的 ${staged.size} 张照片移入回收站（30 天内可还原，到期前仍占空间）",
                payloadSummary = "${staged.size} 张",
            ),
            partialData = BatchMediaOperationResult(staged.size, totalBytes, usedSilentManageMedia = false),
        )
    }

    override suspend fun refreshTrash() {
        val items = withContext(Dispatchers.IO) { queryTrashedPhotos() }
        _trashState.value = TaskState.Success(items)
    }

    override suspend fun restoreFromTrash(mediaIds: List<Long>): TaskState<BatchMediaOperationResult> {
        if (mediaIds.isEmpty()) {
            return TaskState.Success(BatchMediaOperationResult(0, 0L, canManageMediaSilently()))
        }
        val trashItems = (_trashState.value as? TaskState.Success)?.data.orEmpty()
        val matchedBytes = trashItems.filter { it.mediaId in mediaIds }.sumOf { it.sizeBytes }

        if (canManageMediaSilently()) {
            val restoredCount = withContext(Dispatchers.IO) {
                val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, 0) }
                var count = 0
                for (id in mediaIds) {
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    val rows = runCatching { context.contentResolver.update(uri, values, null, null) }.getOrDefault(0)
                    if (rows > 0) count++
                }
                count
            }
            if (restoredCount > 0) {
                refreshTrash()
                return TaskState.Success(BatchMediaOperationResult(restoredCount, matchedBytes, true))
            }
        }

        val uris = mediaIds.map { ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it) }
        val pendingIntent = MediaStore.createTrashRequest(context.contentResolver, uris, false)
        val actionId = actionRegistry.registerIntentSender(pendingIntent.intentSender)
        pendingMediaOps[actionId] = PendingMediaOp.RestoreBatch(mediaIds)
        return TaskState.NeedsUserAction(
            action = PendingSystemAction(
                id = actionId,
                kind = SystemActionKind.RESTORE_MEDIA_BATCH,
                userHint = "确认将这 ${mediaIds.size} 张照片还原回相册",
            )
        )
    }

    override suspend fun deletePermanentlyFromTrash(mediaIds: List<Long>): TaskState<BatchMediaOperationResult> {
        if (mediaIds.isEmpty()) {
            return TaskState.Success(BatchMediaOperationResult(0, 0L, canManageMediaSilently()))
        }
        val trashItems = (_trashState.value as? TaskState.Success)?.data.orEmpty()
        val matchedBytes = trashItems.filter { it.mediaId in mediaIds }.sumOf { it.sizeBytes }

        if (canManageMediaSilently()) {
            val deletedCount = withContext(Dispatchers.IO) {
                var count = 0
                for (id in mediaIds) {
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    val rows = runCatching { context.contentResolver.delete(uri, null, null) }.getOrDefault(0)
                    if (rows > 0) count++
                }
                count
            }
            if (deletedCount > 0) {
                refreshTrash()
                logStore.log("Trash", "彻底删除回收站照片 $deletedCount 张，释放 ${matchedBytes}B")
                return TaskState.Success(BatchMediaOperationResult(deletedCount, matchedBytes, true))
            }
        }

        val uris = mediaIds.map { ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it) }
        val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, uris)
        val actionId = actionRegistry.registerIntentSender(pendingIntent.intentSender)
        pendingMediaOps[actionId] = PendingMediaOp.DeleteBatch(mediaIds)
        return TaskState.NeedsUserAction(
            action = PendingSystemAction(
                id = actionId,
                kind = SystemActionKind.DELETE_MEDIA_PERMANENTLY,
                userHint = "即将永久删除这 ${mediaIds.size} 张照片并立即释放空间（删除后不可恢复）",
            )
        )
    }

    override suspend fun onSystemActionResult(actionId: String, granted: Boolean) {
        val op = pendingMediaOps.remove(actionId) ?: return
        if (!granted) return

        when (op) {
            is PendingMediaOp.TrashBatch -> {
                val current = currentSuccessSession()
                if (current != null) {
                    val trashedIds = op.items.map { it.mediaId }.toSet()
                    _sessionState.value = TaskState.Success(
                        current.copy(stagedForTrash = current.stagedForTrash.filterNot { it.mediaId in trashedIds })
                    )
                }
                refreshTrash()
                logStore.log("Swipe", "系统确认批量移入回收站完成: ${op.items.size} 张")
            }

            is PendingMediaOp.RestoreBatch -> {
                refreshTrash()
                logStore.log("Trash", "已还原照片 ${op.ids.size} 张")
            }

            is PendingMediaOp.DeleteBatch -> {
                refreshTrash()
                logStore.log("Trash", "已彻底删除照片 ${op.ids.size} 张")
            }
        }
    }

    private fun canManageMediaSilently(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && MediaStore.canManageMedia(context)
    }

    private fun currentSuccessSession(): SwipeSessionState? {
        return (_sessionState.value as? TaskState.Success)?.data
    }

    private fun updateAnalysisProgress(analyzed: Int, total: Int, canSilent: Boolean) {
        val prev = currentSuccessSession() ?: return
        _sessionState.value = TaskState.Success(
            prev.copy(
                isAnalyzing = true,
                analyzedCount = analyzed,
                totalCandidateCount = total,
                canTrashWithoutPrompt = canSilent,
            )
        )
    }

    private fun queryRecentCandidatePhotos(): List<CandidateRecord> {
        val results = mutableListOf<CandidateRecord>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
        )
        val args = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(MediaStore.Images.Media.DATE_MODIFIED))
            putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
            putInt(ContentResolver.QUERY_ARG_LIMIT, MAX_CANDIDATE_PHOTOS)
        }

        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                args,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val takenCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                val widthCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)

                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val path = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else path.substringAfterLast('/')
                    if (path.isEmpty() || name.startsWith(".trashed-", ignoreCase = true)) continue

                    val size = if (sizeCol >= 0) maxOf(0L, cursor.getLong(sizeCol)) else 0L
                    val modifiedSec = if (modCol >= 0) cursor.getLong(modCol) else 0L
                    val modifiedMs = modifiedSec * 1000L
                    val takenMs = if (takenCol >= 0) cursor.getLong(takenCol).takeIf { it > 0L } ?: modifiedMs else modifiedMs
                    val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0

                    val lowerPath = path.lowercase(Locale.US)
                    val isScreenshot = lowerPath.contains("/screenshots/") ||
                        lowerPath.contains("截屏") ||
                        name.startsWith("Screenshot", ignoreCase = true)

                    results += CandidateRecord(
                        mediaId = id,
                        filePath = path,
                        displayName = name,
                        sizeBytes = size,
                        modifiedAtMillis = modifiedMs,
                        takenAtMillis = takenMs,
                        width = width,
                        height = height,
                        isScreenshot = isScreenshot,
                    )
                }
            }
        }.onFailure { err ->
            logStore.log("Swipe", "查询近期照片失败: ${err.message}")
        }
        return results
    }

    private fun queryTrashedPhotos(): List<TrashPhotoItem> {
        val nowMillis = System.currentTimeMillis()
        val list = mutableListOf<TrashPhotoItem>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.MediaColumns.DATE_EXPIRES,
        )
        // 关键：普通 query 查不到回收站照片，必须传 MATCH_ONLY
        val args = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.IS_TRASHED} = 1")
            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(MediaStore.MediaColumns.DATE_EXPIRES))
            putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_ASCENDING)
        }

        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                args,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val expCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_EXPIRES)

                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val path = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val rawName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else path.substringAfterLast('/')
                    val displayName = rawName.replace(Regex("""^\.trashed-\d+-"""), "")
                    val size = if (sizeCol >= 0) maxOf(0L, cursor.getLong(sizeCol)) else 0L
                    val expiresSec = if (expCol >= 0) cursor.getLong(expCol) else 0L
                    val expiresMs = if (expiresSec > 0L) expiresSec * 1000L else nowMillis + 30L * 86_400_000L
                    val remainingDays = maxOf(0, ceil((expiresMs - nowMillis) / 86_400_000.0).toInt())

                    list += TrashPhotoItem(
                        mediaId = id,
                        filePath = path,
                        displayName = displayName,
                        sizeBytes = size,
                        expiresAtMillis = expiresMs,
                        remainingDays = remainingDays,
                        thumbnailKey = MediaThumbnailKey(
                            mediaId = id,
                            filePath = path,
                            mediaKind = MediaKind.IMAGE,
                            isTrashed = true,
                        ),
                    )
                }
            }
        }.onFailure { err ->
            logStore.log("Trash", "查询回收站媒体失败: ${err.message}")
        }
        return list
    }

    private fun analyzeSinglePhoto(record: CandidateRecord): PhotoAnalysisEntity {
        val now = System.currentTimeMillis()
        // 截图无需做耗时的像素模糊与 dHash 计算
        if (record.isScreenshot) {
            return PhotoAnalysisEntity(
                mediaId = record.mediaId,
                modifiedAtMillis = record.modifiedAtMillis,
                sizeBytes = record.sizeBytes,
                dHash = 0L,
                blurScore = 200f,
                lumaStdDev = 40f,
                isScreenshot = true,
                analyzedAtMillis = now,
            )
        }

        val bitmap = decodeDownsampledBitmap(record.filePath, targetMaxSide = 256)
            ?: return PhotoAnalysisEntity(
                mediaId = record.mediaId,
                modifiedAtMillis = record.modifiedAtMillis,
                sizeBytes = record.sizeBytes,
                dHash = 0L,
                blurScore = 120f,
                lumaStdDev = 30f,
                isScreenshot = false,
                analyzedAtMillis = now,
            )

        return try {
            val w = bitmap.width
            val h = bitmap.height
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            val gray = IntArray(pixels.size) { idx ->
                val p = pixels[idx]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                (r * 299 + g * 587 + b * 114) / 1000
            }

            val blurScore = PhotoFeatureMath.computeLaplacianVariance(gray, w, h)
            val lumaStdDev = PhotoFeatureMath.computeLumaStdDev(gray)

            val small = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
            val smallPixels = IntArray(72)
            small.getPixels(smallPixels, 0, 9, 0, 0, 9, 8)
            if (small !== bitmap) small.recycle()
            val gray9x8 = IntArray(72) { idx ->
                val p = smallPixels[idx]
                (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
            }
            val dHash = PhotoFeatureMath.computeDHash64(gray9x8)

            PhotoAnalysisEntity(
                mediaId = record.mediaId,
                modifiedAtMillis = record.modifiedAtMillis,
                sizeBytes = record.sizeBytes,
                dHash = dHash,
                blurScore = blurScore,
                lumaStdDev = lumaStdDev,
                isScreenshot = false,
                analyzedAtMillis = now,
            )
        } finally {
            bitmap.recycle()
        }
    }

    private fun decodeDownsampledBitmap(path: String, targetMaxSide: Int): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val maxOrig = maxOf(bounds.outWidth, bounds.outHeight)
        if (maxOrig <= 0) return null

        var sample = 1
        while (maxOrig / (sample * 2) >= targetMaxSide) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching { BitmapFactory.decodeFile(path, opts) }.getOrNull()
    }

    private companion object {
        // 单次滑卡最多加载近期 300 张照片，既覆盖碎片时间整理又保持极速打开
        const val MAX_CANDIDATE_PHOTOS = 300
    }
}
