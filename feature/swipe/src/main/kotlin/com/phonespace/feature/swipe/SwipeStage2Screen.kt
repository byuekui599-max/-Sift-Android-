package com.phonespace.feature.swipe

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.PhotoIssueTag
import com.phonespace.core.contract.PhotoSwipeFacade
import com.phonespace.core.contract.SwipeSessionState
import com.phonespace.core.contract.SystemActionLauncher
import com.phonespace.core.contract.TaskState
import com.phonespace.core.contract.TrashPhotoItem
import kotlinx.coroutines.launch

/**
 * 阶段 2 左右滑卡清废片 & App 内回收站验证页面。
 */
@Composable
fun SwipeStage2Screen(
    photoSwipeFacade: PhotoSwipeFacade,
    actionLauncher: SystemActionLauncher,
    isFakeMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val sessionState by photoSwipeFacade.sessionState.collectAsStateWithLifecycle()
    val trashState by photoSwipeFacade.trashState.collectAsStateWithLifecycle()

    var subTab by remember { mutableIntStateOf(0) } // 0 = 滑卡清理, 1 = App内回收站
    var filterTag by remember { mutableStateOf<PhotoIssueTag?>(null) }
    var tipMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(photoSwipeFacade, isFakeMode, filterTag) {
        photoSwipeFacade.loadAndAnalyzeRecentPhotos(filterTag = filterTag, forceReanalyze = false)
        photoSwipeFacade.refreshTrash()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = if (isFakeMode) "滑卡清废片与回收站（假数据）" else "滑卡清废片与回收站（真机）",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )

        val trashCount = (trashState as? TaskState.Success)?.data?.size ?: 0
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = subTab == 0, onClick = { subTab = 0 }, label = { Text("滑卡挑废片") })
            FilterChip(selected = subTab == 1, onClick = { subTab = 1 }, label = { Text("App 内回收站($trashCount)") })
        }

        tipMessage?.let { tip ->
            Text(tip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }

        if (subTab == 0) {
            SwipeQueueSubView(
                sessionState = sessionState,
                filterTag = filterTag,
                onChangeFilter = { filterTag = it },
                onLeftTrash = { id -> scope.launch { photoSwipeFacade.stageLeftSwipeForTrash(id) } },
                onRightKeep = { id -> scope.launch { photoSwipeFacade.keepRightSwipe(id) } },
                onUndo = { scope.launch { photoSwipeFacade.undoLastSwipe() } },
                onUnstage = { id -> scope.launch { photoSwipeFacade.unstageFromTrash(id) } },
                onCommitStaged = {
                    scope.launch {
                        when (val res = photoSwipeFacade.commitStagedToTrash()) {
                            is TaskState.Success -> {
                                val modeText = if (res.data.usedSilentManageMedia) "免弹窗直达" else "确认后"
                                tipMessage = "已${modeText}把 ${res.data.affectedCount} 张照片移入回收站（共 ${StorageSizeFormatter.format(res.data.affectedBytes)}）"
                            }

                            is TaskState.NeedsUserAction -> {
                                val granted = actionLauncher.launch(res.action)
                                photoSwipeFacade.onSystemActionResult(res.action.id, granted)
                                tipMessage = if (granted) "已全部移入回收站" else "您取消了移入回收站，照片仍在暂存区"
                            }

                            is TaskState.Error -> tipMessage = res.userMessage
                            else -> Unit
                        }
                    }
                },
                // 用 weight(1f) 把剩余全部高度交给内部唯一 LazyColumn，确保小屏和长列表都能顺滑往下滚动
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        } else {
            TrashSubView(
                trashState = trashState,
                onRefresh = { scope.launch { photoSwipeFacade.refreshTrash() } },
                onRestore = { ids ->
                    scope.launch {
                        when (val res = photoSwipeFacade.restoreFromTrash(ids)) {
                            is TaskState.Success -> tipMessage = "已还原 ${res.data.affectedCount} 张照片回相册"
                            is TaskState.NeedsUserAction -> {
                                val granted = actionLauncher.launch(res.action)
                                photoSwipeFacade.onSystemActionResult(res.action.id, granted)
                                tipMessage = if (granted) "已还原到原相册" else "已取消还原"
                            }

                            is TaskState.Error -> tipMessage = res.userMessage
                            else -> Unit
                        }
                    }
                },
                onDeletePermanent = { ids ->
                    scope.launch {
                        when (val res = photoSwipeFacade.deletePermanentlyFromTrash(ids)) {
                            is TaskState.Success -> tipMessage = "已彻底删除 ${res.data.affectedCount} 张照片，立即腾出 ${StorageSizeFormatter.format(res.data.affectedBytes)}"
                            is TaskState.NeedsUserAction -> {
                                val granted = actionLauncher.launch(res.action)
                                photoSwipeFacade.onSystemActionResult(res.action.id, granted)
                                tipMessage = if (granted) "已彻底删除并释放空间" else "已取消彻底删除"
                            }

                            is TaskState.Error -> tipMessage = res.userMessage
                            else -> Unit
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SwipeQueueSubView(
    sessionState: TaskState<SwipeSessionState>,
    filterTag: PhotoIssueTag?,
    onChangeFilter: (PhotoIssueTag?) -> Unit,
    onLeftTrash: (Long) -> Unit,
    onRightKeep: (Long) -> Unit,
    onUndo: () -> Unit,
    onUnstage: (Long) -> Unit,
    onCommitStaged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 整个“滑卡挑废片”页统一放在一个 LazyColumn 里滚动，避免外层固定 Column 截断下方按钮和暂存列表
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "filter_chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    null to "全部",
                    PhotoIssueTag.BURST_SIMILAR to "连拍相似",
                    PhotoIssueTag.BLURRY to "模糊废片",
                    PhotoIssueTag.SCREENSHOT to "屏幕截图",
                ).forEach { (tag, label) ->
                    FilterChip(selected = filterTag == tag, onClick = { onChangeFilter(tag) }, label = { Text(label) })
                }
            }
        }

        when (sessionState) {
            is TaskState.Loading -> {
                item(key = "loading") {
                    Text(sessionState.message)
                }
            }

            is TaskState.Error -> {
                item(key = "error") {
                    Text(sessionState.userMessage, color = MaterialTheme.colorScheme.error)
                }
            }

            is TaskState.Success -> {
                val s = sessionState.data
                item(key = "summary") {
                    Text(
                        text = if (s.isAnalyzing) {
                            "本地分析中：${s.analyzedCount}/${s.totalCandidateCount} 张"
                        } else {
                            "待筛选 ${s.queue.size} 张 | 已保留 ${s.keptCount} 张 | 暂存待删 ${s.stagedForTrash.size} 张" +
                                if (s.canTrashWithoutPrompt) "（已开媒体管理：批量提交免确认框）" else "（提交时弹一次系统确认框）"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                item(key = "current_card") {
                    val currentCard = s.queue.firstOrNull()
                    if (currentCard != null) {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AsyncImage(
                                    model = currentCard.thumbnailKey,
                                    contentDescription = currentCard.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = currentCard.displayName,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = StorageSizeFormatter.format(currentCard.sizeBytes),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(start = 8.dp),
                                    )
                                }
                                val tagLabel = when (currentCard.issueTag) {
                                    PhotoIssueTag.BURST_SIMILAR -> if (currentCard.isRecommendedKeep) "连拍相似 · 推荐保留最清晰一张" else "连拍相似 · 疑似重复"
                                    PhotoIssueTag.BLURRY -> "疑似对焦模糊废片"
                                    PhotoIssueTag.SCREENSHOT -> "屏幕截图"
                                    PhotoIssueTag.NORMAL -> "普通近期照片"
                                }
                                Text(tagLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)

                                // 将操作按钮拆成两排舒适热区：主操作（暂存待删 / 保留）一排，撤销单独占下面一排，避免 3 个按钮挤在一起难按
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = { onLeftTrash(currentCard.mediaId) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp),
                                    ) {
                                        Text("← 暂存待删", maxLines = 1)
                                    }
                                    Button(
                                        onClick = { onRightKeep(currentCard.mediaId) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp),
                                    ) {
                                        Text("保留 →", maxLines = 1)
                                    }
                                }
                                OutlinedButton(
                                    onClick = onUndo,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 44.dp),
                                ) {
                                    Text("撤销上一步")
                                }
                            }
                        }
                    } else {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "本轮候选照片已全部挑选完毕！请核对下方暂存区并一次性移入回收站。",
                                modifier = Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                if (s.stagedForTrash.isNotEmpty()) {
                    item(key = "commit_staged") {
                        val stagedBytes = s.stagedForTrash.sumOf { it.sizeBytes }
                        Button(
                            onClick = onCommitStaged,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Text("一次性移入回收站（${s.stagedForTrash.size} 张 · ${StorageSizeFormatter.format(stagedBytes)}）")
                        }
                    }

                    items(s.stagedForTrash, key = { it.mediaId }) { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${item.displayName} (${StorageSizeFormatter.format(item.sizeBytes)})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            TextButton(onClick = { onUnstage(item.mediaId) }) { Text("撤回") }
                        }
                    }
                }
            }

            else -> Unit
        }
    }
}

@Composable
private fun TrashSubView(
    trashState: TaskState<List<TrashPhotoItem>>,
    onRefresh: () -> Unit,
    onRestore: (List<Long>) -> Unit,
    onDeletePermanent: (List<Long>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingPermanentDelete by remember { mutableStateOf<List<TrashPhotoItem>?>(null) }

    // 彻底删除必须强制二次确认
    pendingPermanentDelete?.let { targets ->
        val totalBytes = targets.sumOf { it.sizeBytes }
        AlertDialog(
            onDismissRequest = { pendingPermanentDelete = null },
            title = { Text("确认彻底删除（不可恢复）？") },
            text = {
                Text("将永久删除选中的 ${targets.size} 张回收站照片（共 ${StorageSizeFormatter.format(totalBytes)}），删除后立即释放手机空间，无法再还原！")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                    onClick = {
                        pendingPermanentDelete = null
                        onDeletePermanent(targets.map { it.mediaId })
                    },
                ) {
                    Text("确认彻底删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPermanentDelete = null }) { Text("先留着") }
            },
        )
    }

    // 回收站子页也统一由单一 LazyColumn 承载，保证小屏下提示栏、操作按钮与列表整体顺畅滚动
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "trash_tip") {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "提示：回收站里的照片在 30 天内仍占用手机空间，到期后由系统自动清除。如需立刻腾空间，可点击“彻底删除”。",
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFE65100),
                )
            }
        }

        when (trashState) {
            is TaskState.Loading -> {
                item(key = "trash_loading") { Text("正在读取回收站…") }
            }

            is TaskState.Error -> {
                item(key = "trash_error") { Text(trashState.userMessage, color = MaterialTheme.colorScheme.error) }
            }

            is TaskState.Success -> {
                val items = trashState.data
                item(key = "trash_actions") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "回收站共 ${items.size} 张（${StorageSizeFormatter.format(items.sumOf { it.sizeBytes })}）",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(onClick = onRefresh) { Text("刷新") }
                            if (items.isNotEmpty()) {
                                OutlinedButton(onClick = { onRestore(items.map { it.mediaId }) }) { Text("全部还原") }
                                OutlinedButton(onClick = { pendingPermanentDelete = items }) { Text("清空") }
                            }
                        }
                    }
                }

                items(items, key = { it.mediaId }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = item.thumbnailKey,
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(52.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${StorageSizeFormatter.format(item.sizeBytes)} · 还剩 ${item.remainingDays} 天自动清理",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            TextButton(onClick = { onRestore(listOf(item.mediaId)) }) { Text("还原") }
                            TextButton(onClick = { pendingPermanentDelete = listOf(item) }) {
                                Text("彻底删", color = Color(0xFFC62828))
                            }
                        }
                    }
                }
            }

            else -> Unit
        }
    }
}
