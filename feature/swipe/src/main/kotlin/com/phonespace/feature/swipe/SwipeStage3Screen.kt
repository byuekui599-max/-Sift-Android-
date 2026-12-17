package com.phonespace.feature.swipe

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.PhotoIssueTag
import com.phonespace.core.contract.PhotoSwipeFacade
import com.phonespace.core.contract.SwipePhotoItem
import com.phonespace.core.contract.SwipeSessionState
import com.phonespace.core.contract.SystemActionLauncher
import com.phonespace.core.contract.TaskState
import com.phonespace.core.contract.TrashPhotoItem
import com.phonespace.core.designsystem.CapsuleFilterChip
import com.phonespace.core.designsystem.CapsuleTabTransitionContainer
import com.phonespace.core.designsystem.CollapsibleHeaderContainer
import com.phonespace.core.designsystem.FeedbackStateCard
import com.phonespace.core.designsystem.FrostedCapsuleSegmentedControl
import com.phonespace.core.designsystem.GroupedListItemSurface
import com.phonespace.core.designsystem.LocalBottomBarInset
import com.phonespace.core.designsystem.LocalPhoneSpaceColors
import com.phonespace.core.designsystem.PageHeaderBar
import com.phonespace.core.designsystem.PhoneSpaceCornerRadius
import com.phonespace.core.designsystem.PhoneSpaceElevation
import com.phonespace.core.designsystem.PhoneSpaceMotion
import com.phonespace.core.designsystem.PhoneSpaceSpacing
import com.phonespace.core.designsystem.PremiumCardSurface
import com.phonespace.core.designsystem.SettingsEntryButton
import com.phonespace.core.designsystem.SkeletonLoadingCard
import com.phonespace.core.designsystem.StatusPillBadge
import com.phonespace.core.designsystem.rememberPhoneSpaceHaptics
import com.phonespace.core.designsystem.tactilePressScale
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tanh

/**
 * 界面层本地记录的单次滑卡方向，用于撤回时实现“从哪来到哪去”的定向弹回轨迹。
 */
data class SwipeDirectionRecord(
    val mediaId: Long,
    val wasRightKeep: Boolean,
)

/**
 * 滑卡页面与主壳层共享的沉浸模式跨图层状态桥：
 * - 让底层的“预览照片”坐标无缝平滑飞入顶层沉浸浮层；
 * - 让主壳层磨玻璃菜单胶囊的坐标精确作为“撤回上一步”第一次分裂的起点，并在开启沉浸模糊时同步把菜单胶囊模糊在沉浸层之后；
 * - 记录当前过滤条件与滑出方向栈，确保进出沉浸模式状态完全连贯。
 */
@Stable
class SwipeImmersiveHostState {
    /** 用户是否请求开启沉浸滑卡模式 */
    var isImmersiveRequested by mutableStateOf(false)

    /** 沉浸浮层是否处于激活/动画过渡中（退出动画全部收回后才置为 false） */
    var isOverlayActive by mutableStateOf(false)

    /** 底层基础页面与底部菜单胶囊的模糊进度 (0f..1f) */
    var baseBlurFraction by mutableFloatStateOf(0f)

    /** 第一次从底部菜单胶囊分裂出小块时，菜单胶囊自身的弹性微回弹脉冲 (0f..1f) */
    var menuCapsuleRecoil by mutableFloatStateOf(0f)

    /** 滑卡页当前子标签：0 = 滑卡挑废片，1 = App 内回收站 */
    var subTab by mutableIntStateOf(0)

    /** 筛选标签名称（与 SwipeStage3Screen 共享） */
    var filterTagName by mutableStateOf<String?>(null)

    /** 预览卡片在根窗口坐标系的矩形位置与尺寸（px） */
    var previewCardBoundsInRoot by mutableStateOf<Rect?>(null)

    /** 底部磨玻璃菜单胶囊在根窗口坐标系的矩形位置与尺寸（px） */
    var menuCapsuleBoundsInRoot by mutableStateOf<Rect?>(null)

    /** 界面侧滑卡方向历史栈（支持跨进出沉浸态连续撤回） */
    val swipeDirectionStack = mutableStateListOf<SwipeDirectionRecord>()

    /** 下一次卡片回到队列首部时应从哪一侧弹回的起点坐标 (mediaId to originOffsetX) */
    var pendingUndoOrigin by mutableStateOf<Pair<Long, Float>?>(null)

    /** 是否弹出暂存待删汇总核对框 */
    var showReviewStagedDialog by mutableStateOf(false)
}

/**
 * 阶段 3 精修版左右滑卡预览与 App 内回收站页面：
 * - 彻底取消滑卡页顶层倒三角设计，顶部固定清爽标题、子标签与筛选条；
 * - 照片卡片下方仅保留唯一高辨识入口按钮「点击进入沉浸滑卡模式」，其余操作统一在沉浸工作区完成；
 * - 回收站子页保持可向上隐去顶栏及滑回顶部自动弹出体验。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeStage3Screen(
    photoSwipeFacade: PhotoSwipeFacade,
    actionLauncher: SystemActionLauncher,
    isFakeMode: Boolean,
    modifier: Modifier = Modifier,
    immersiveHostState: SwipeImmersiveHostState = remember { SwipeImmersiveHostState() },
    onOpenSettings: (() -> Unit)? = null,
    hasPermissionAlert: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val sessionState by photoSwipeFacade.sessionState.collectAsStateWithLifecycle()
    val trashState by photoSwipeFacade.trashState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val bottomInset = LocalBottomBarInset.current
    // 滑卡预览页与回收站子页各自独立的滚动状态，均接入 CollapsibleHeaderContainer 实现上推收起与顶部渐进模糊
    val previewListState = rememberLazyListState()
    val trashListState = rememberLazyListState()
    val activeContentAtTop by remember {
        derivedStateOf {
            val st = if (immersiveHostState.subTab == 0) previewListState else trashListState
            st.firstVisibleItemIndex == 0 && st.firstVisibleItemScrollOffset == 0
        }
    }

    val filterTag = immersiveHostState.filterTagName?.let {
        runCatching { PhotoIssueTag.valueOf(it) }.getOrNull()
    }
    var isHeaderCollapsed by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(photoSwipeFacade, isFakeMode, filterTag) {
        photoSwipeFacade.loadAndAnalyzeRecentPhotos(filterTag = filterTag, forceReanalyze = false)
        photoSwipeFacade.refreshTrash()
    }

    // 切换假数据预设或筛选条件时清理前端方向栈，防止跨批撤回动画错位
    LaunchedEffect(isFakeMode, immersiveHostState.filterTagName) {
        immersiveHostState.swipeDirectionStack.clear()
        immersiveHostState.pendingUndoOrigin = null
    }

    val successData = (sessionState as? TaskState.Success)?.data
    // 本轮待删汇总核对弹窗（预览态与沉浸态共享同一弹窗状态）
    if (immersiveHostState.showReviewStagedDialog &&
        successData != null &&
        successData.stagedForTrash.isNotEmpty()
    ) {
        StagedTrashReviewDialog(
            stagedList = successData.stagedForTrash,
            canTrashWithoutPrompt = successData.canTrashWithoutPrompt,
            onDismiss = { immersiveHostState.showReviewStagedDialog = false },
            onUnstage = { mediaId ->
                immersiveHostState.swipeDirectionStack.removeAll { it.mediaId == mediaId }
                scope.launch { photoSwipeFacade.unstageFromTrash(mediaId) }
            },
            onCommitStaged = {
                immersiveHostState.swipeDirectionStack.clear()
                scope.launch {
                    val msg = when (val res = photoSwipeFacade.commitStagedToTrash()) {
                        is TaskState.Success -> {
                            val modeText = if (res.data.usedSilentManageMedia) "免弹窗直达" else "确认后"
                            "已${modeText}把 ${res.data.affectedCount} 张照片移入回收站（共 ${StorageSizeFormatter.format(res.data.affectedBytes)}）"
                        }

                        is TaskState.NeedsUserAction -> {
                            val granted = actionLauncher.launch(res.action)
                            photoSwipeFacade.onSystemActionResult(res.action.id, granted)
                            if (granted) "已全部移入回收站" else "您取消了移入回收站，照片仍在暂存区"
                        }

                        is TaskState.Error -> res.userMessage
                        else -> null
                    }
                    if (msg != null) {
                        snackbarHostState.showSnackbar(msg)
                    }
                }
            },
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 统一收拢为单个可折叠顶栏容器：
        // 1. 滑卡预览与回收站共用同一个持久存在的 SwipeHeaderSection，切换顶部胶囊时指示滑块与筛选区自然联动动画；
        // 2. 任意子页向下滚动（卡片下移）都会优雅收纳顶栏并叠加顶部渐进高斯模糊与居中拉回倒三角。
        CollapsibleHeaderContainer(
            isCollapsed = isHeaderCollapsed,
            onCollapsedChange = { isHeaderCollapsed = it },
            isContentAtTop = activeContentAtTop,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = PhoneSpaceSpacing.screenHorizontal),
            headerContent = {
                SwipeHeaderSection(
                    subTab = immersiveHostState.subTab,
                    onSelectSubTab = { nextTab ->
                        immersiveHostState.subTab = nextTab
                        if (nextTab != 0) {
                            immersiveHostState.isImmersiveRequested = false
                        }
                    },
                    trashCount = (trashState as? TaskState.Success)?.data?.size ?: 0,
                    onOpenSettings = onOpenSettings,
                    hasPermissionAlert = hasPermissionAlert,
                )
            },
            content = { contentModifier ->
                CapsuleTabTransitionContainer(
                    targetTab = immersiveHostState.subTab,
                    label = "swipeSubTabTransition",
                    modifier = contentModifier,
                ) { activeSubTab ->
                    if (activeSubTab == 0) {
                        SwipePreviewBody(
                            sessionState = sessionState,
                            immersiveHostState = immersiveHostState,
                            filterTag = filterTag,
                            onSelectFilterTag = { immersiveHostState.filterTagName = it?.name },
                            listState = previewListState,
                            bottomInset = bottomInset,
                            onUndo = {
                                immersiveHostState.swipeDirectionStack.removeLastOrNull()
                                scope.launch { photoSwipeFacade.undoLastSwipe() }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        TrashStage3SubView(
                            trashState = trashState,
                            listState = trashListState,
                            onRefresh = { scope.launch { photoSwipeFacade.refreshTrash() } },
                            onRestore = { ids ->
                                scope.launch {
                                    val msg = when (val res = photoSwipeFacade.restoreFromTrash(ids)) {
                                        is TaskState.Success -> "已还原 ${res.data.affectedCount} 张照片回相册"
                                        is TaskState.NeedsUserAction -> {
                                            val granted = actionLauncher.launch(res.action)
                                            photoSwipeFacade.onSystemActionResult(res.action.id, granted)
                                            if (granted) "已还原到原相册" else "已取消还原"
                                        }

                                        is TaskState.Error -> res.userMessage
                                        else -> null
                                    }
                                    if (msg != null) {
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                }
                            },
                            onDeletePermanent = { ids ->
                                scope.launch {
                                    val msg = when (val res = photoSwipeFacade.deletePermanentlyFromTrash(ids)) {
                                        is TaskState.Success -> "已彻底删除 ${res.data.affectedCount} 张照片，立即腾出 ${StorageSizeFormatter.format(res.data.affectedBytes)}"
                                        is TaskState.NeedsUserAction -> {
                                            val granted = actionLauncher.launch(res.action)
                                            photoSwipeFacade.onSystemActionResult(res.action.id, granted)
                                            if (granted) "已彻底删除并释放空间" else "已取消彻底删除"
                                        }

                                        is TaskState.Error -> res.userMessage
                                        else -> null
                                    }
                                    if (msg != null) {
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            },
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomInset + 8.dp),
        )
    }
}

/**
 * 滑卡与回收站共享顶部区（高度固定）：仅包含标题与分段胶囊，避免切换分栏时顶栏高度变化产生垂直+水平双方向位移。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeHeaderSection(
    subTab: Int,
    onSelectSubTab: (Int) -> Unit,
    trashCount: Int,
    onOpenSettings: (() -> Unit)?,
    hasPermissionAlert: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PageHeaderBar(
            title = "滑卡清废片与回收站",
            subtitle = "挑选近期相似、模糊或截图，30 天回收站安全兜底",
            actions = {
                if (onOpenSettings != null) {
                    SettingsEntryButton(
                        hasAlert = hasPermissionAlert,
                        onClick = onOpenSettings,
                    )
                }
            },
        )

        val tabs = listOf("滑卡挑废片", "App 内回收站 ($trashCount)")
        FrostedCapsuleSegmentedControl(
            options = tabs,
            selectedIndex = subTab,
            onSelect = onSelectSubTab,
        )
    }
}

/**
 * 滑卡首页预览工作区：
 * - 筛选标签与待审状态栏内聚于预览区顶部，确保分栏切换仅保留纯粹单一水平滑动+淡入淡出方向；
 * - 照片底下仅保留一个胶囊主按钮「点击进入沉浸滑卡模式」。
 */
@Composable
private fun SwipePreviewBody(
    sessionState: TaskState<SwipeSessionState>,
    immersiveHostState: SwipeImmersiveHostState,
    filterTag: PhotoIssueTag?,
    onSelectFilterTag: (PhotoIssueTag?) -> Unit,
    listState: LazyListState,
    bottomInset: Dp,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val viewportWidth = maxWidth
        val sessionData = (sessionState as? TaskState.Success)?.data
        val haptics = rememberPhoneSpaceHaptics()

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 10.dp, bottom = bottomInset + 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 筛选芯片与待审状态栏随「滑卡挑废片」子页一体切换，避免切页时顶栏纵向收缩产生双方向抖动
            item(key = "filter_and_stats") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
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
                            CapsuleFilterChip(
                                selected = filterTag == tag,
                                onClick = { onSelectFilterTag(tag) },
                                label = label,
                            )
                        }
                    }

                    if (sessionData != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (sessionData.isAnalyzing) {
                                    "本地分析中：${sessionData.analyzedCount}/${sessionData.totalCandidateCount} 张"
                                } else {
                                    "待审 ${sessionData.queue.size} · 保留 ${sessionData.keptCount} · 待删 ${sessionData.stagedForTrash.size}"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            StatusPillBadge(
                                text = if (sessionData.canTrashWithoutPrompt) "免确认框直删" else "提交弹 1 次确认",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            when (sessionState) {
                is TaskState.Loading -> {
                    item(key = "loading") {
                        SkeletonLoadingCard(message = sessionState.message, rowCount = 3)
                    }
                }

                is TaskState.Error -> {
                    item(key = "error") {
                        FeedbackStateCard(
                            title = "读取近期照片失败",
                            message = sessionState.userMessage,
                            icon = Icons.Rounded.Warning,
                            isError = true,
                        )
                    }
                }

                is TaskState.Success -> {
                    val s = sessionState.data
                    val currentCard = s.queue.firstOrNull()
                    val nextCard = s.queue.getOrNull(1)

                    if (currentCard != null) {
                        item(key = "preview_deck") {
                            val photoAspect = if (currentCard.width > 0 && currentCard.height > 0) {
                                (currentCard.width.toFloat() / currentCard.height.toFloat()).coerceIn(0.50f, 1.85f)
                            } else {
                                0.78f
                            }
                            val cardHeight = (viewportWidth / photoAspect).coerceIn(240.dp, 340.dp)

                            Column(
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                // 当沉浸浮层正在飞行或显示时，隐藏预览卡片本体防止重影（仍保留占位维持底层布局不变）
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp, bottom = 4.dp)
                                        .alpha(if (immersiveHostState.isOverlayActive) 0f else 1f),
                                ) {
                                    if (nextCard != null) {
                                        SwipePhotoCardContent(
                                            item = nextCard,
                                            cardWidth = null,
                                            cardHeight = cardHeight,
                                            useCropScale = true,
                                            showStamps = false,
                                            dragOffsetX = 0f,
                                            swipeThresholdPx = 100f,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .graphicsLayer {
                                                    scaleX = 0.94f
                                                    scaleY = 0.94f
                                                    translationY = 20f
                                                    alpha = 0.65f
                                                },
                                        )
                                    }

                                    SwipePhotoCardContent(
                                        item = currentCard,
                                        cardWidth = null,
                                        cardHeight = cardHeight,
                                        useCropScale = true,
                                        showStamps = false,
                                        dragOffsetX = 0f,
                                        swipeThresholdPx = 100f,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onGloballyPositioned { coords ->
                                                immersiveHostState.previewCardBoundsInRoot = coords.boundsInRoot()
                                            }
                                            .clickable(enabled = !immersiveHostState.isOverlayActive) {
                                                haptics.tapTick()
                                                immersiveHostState.isImmersiveRequested = true
                                            },
                                    )
                                }

                                // 照片底下唯一的按钮：哑光黑曜石胶囊主按钮，带触觉微按压缩放与光学图标-文字平衡留白
                                val enterImmersiveInteraction = remember { MutableInteractionSource() }
                                Button(
                                    onClick = {
                                        haptics.tapTick()
                                        immersiveHostState.isImmersiveRequested = true
                                    },
                                    shape = RoundedCornerShape(PhoneSpaceCornerRadius.full),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                    interactionSource = enterImmersiveInteraction,
                                    // 左侧略收窄 4dp 补偿星标图标的视觉留白，让图标与文字整体在视觉上绝对居中
                                    contentPadding = PaddingValues(start = 20.dp, end = 24.dp, top = 14.dp, bottom = 14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 54.dp)
                                        .tactilePressScale(interactionSource = enterImmersiveInteraction),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "点击进入沉浸滑卡模式",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "queue_done") {
                            FeedbackStateCard(
                                title = "本轮候选照片已全部挑选完毕",
                                message = if (s.stagedForTrash.isNotEmpty()) {
                                    "请核对下方暂存待删区并点击“核对并提交”。"
                                } else {
                                    "本轮暂无待删照片，可切换上方筛选条件或点下方撤销微调。"
                                },
                                actionLabel = if (s.keptCount > 0 || s.stagedForTrash.isNotEmpty()) "撤销上一步" else null,
                                onAction = if (s.keptCount > 0 || s.stagedForTrash.isNotEmpty()) {
                                    {
                                        haptics.tapTick()
                                        onUndo()
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }

                    // 紧凑待删汇总条：存在待删照片时提示核对提交（空间展开与 0% 过冲效果解耦，退场升档更快收起）
                    item(key = "staged_summary") {
                        AnimatedVisibility(
                            visible = s.stagedForTrash.isNotEmpty(),
                            enter = expandVertically(animationSpec = PhoneSpaceMotion.spatialDefault()) +
                                fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault()),
                            exit = shrinkVertically(animationSpec = PhoneSpaceMotion.spatialFast()) +
                                fadeOut(animationSpec = PhoneSpaceMotion.effectsFast()),
                        ) {
                            StagedSummaryBar(
                                stagedItems = s.stagedForTrash,
                                onReviewClick = {
                                    haptics.tapTick()
                                    immersiveHostState.showReviewStagedDialog = true
                                },
                            )
                        }
                    }
                }

                else -> Unit
            }
        }
    }
}

/**
 * 全屏沉浸式滑卡浮层（由 MainActivity 挂载在“基础页面 + 磨玻璃菜单胶囊”之上）：
 * 1. 照片从原本预览卡片的屏幕坐标平滑飞入并按各自宽高比最大化适配屏占比（无任何黑边），同时下方页面与菜单胶囊同步高斯模糊；
 * 2. 快速两段式胶囊分裂动效：照片刚飞入工作区，底部菜单胶囊就已经同步快速完成「撤回上一步」与「退出」二次分裂；
 * 3. 当前照片后方默认堆叠 2 张空白占位卡：划走当前卡后，后方空白卡优雅上浮并渐显出下一张照片与信息，同时根据其比例重新调整姿态和大小以尽量多占屏幕；
 * 4. 仅通过系统返回键或底部「退出」胶囊退出；上下拖动卡片呈现拴绳弹簧拉扯效果，松手后带真实物理阻尼摇晃回弹；
 * 5. 背景仅保留轻微的照片色相氛围渗透，确保左右滑卡的“右中上→左下绿 / 左中上→右下红”与对侧「保留 / 待删」反馈始终清晰醒目。
 */
@Composable
fun SwipeImmersiveOverlay(
    photoSwipeFacade: PhotoSwipeFacade,
    immersiveHostState: SwipeImmersiveHostState,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = rememberPhoneSpaceHaptics()
    val sessionState by photoSwipeFacade.sessionState.collectAsStateWithLifecycle()
    val sessionData = (sessionState as? TaskState.Success)?.data
    val currentCard = sessionData?.queue?.firstOrNull()
    val remainingBehindCount = ((sessionData?.queue?.size ?: 0) - 1).coerceAtLeast(0)

    // 浮层在根窗口的左上角偏移，用来校准 boundsInRoot 的绝对坐标
    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    // 5 条独立动画通道：照片飞行&模糊进度、第一次分裂、撤回文字、第二次分裂、退出文字
    val photoHeroProgress = remember { Animatable(0f) }
    val capsuleDetachProgress = remember { Animatable(0f) }
    val undoLabelProgress = remember { Animatable(0f) }
    val exitSplitProgress = remember { Animatable(0f) }
    val exitLabelProgress = remember { Animatable(0f) }
    var undoSpinTrigger by remember { mutableIntStateOf(0) }

    // 把照片飞行进度同步到底层基础页与菜单胶囊的模糊权重上
    immersiveHostState.baseBlurFraction = photoHeroProgress.value

    // 编排进入与退出两段快速分裂动画序列：让用户刚进沉浸态时胶囊就已分裂就位
    LaunchedEffect(immersiveHostState.isImmersiveRequested) {
        if (immersiveHostState.isImmersiveRequested) {
            immersiveHostState.isOverlayActive = true
            coroutineScope {
                // 通道 A：照片飞向沉浸重心 + 菜单胶囊被推进模糊层
                launch {
                    photoHeroProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                    )
                }
                // 通道 B：菜单胶囊产生一次轻量弹性挤压回弹脉冲
                launch {
                    val recoil = Animatable(0f)
                    recoil.animateTo(1f, animationSpec = PhoneSpaceMotion.SpatialFast) {
                        immersiveHostState.menuCapsuleRecoil = value
                    }
                    recoil.animateTo(0f, animationSpec = PhoneSpaceMotion.ExpressiveFast) {
                        immersiveHostState.menuCapsuleRecoil = value
                    }
                }
                // 通道 C：第一段分裂（极快响应）——从菜单胶囊中心分裂出「撤回上一步」
                launch {
                    capsuleDetachProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 560f),
                    )
                }
                // 通道 D：「撤回上一步」文字快速淡入（使用 0% 过冲 EffectsDefault）
                launch {
                    delay(50L)
                    undoLabelProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = PhoneSpaceMotion.EffectsDefault,
                    )
                }
                // 通道 E：不等一段弹簧完全停稳即快速接力第二段分裂，左侧分出「退出」胶囊
                launch {
                    delay(115L)
                    exitSplitProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
                    )
                }
                // 通道 F：「退出」文字快速展开显现（使用 0% 过冲 EffectsDefault）
                launch {
                    delay(165L)
                    exitLabelProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = PhoneSpaceMotion.EffectsDefault,
                    )
                }
            }
        } else {
            // 退出编排（逆向顺序，退场整体升档加速 20%~30%）：
            // 用 try...finally 兜底状态复位，即使系统 MotionDurationScale == 0f 或协程中途被取消，也绝不卡住浮层与模糊
            try {
                coroutineScope {
                    launch {
                        exitLabelProgress.animateTo(0f, animationSpec = PhoneSpaceMotion.EffectsFast)
                    }
                    launch {
                        exitSplitProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = PhoneSpaceMotion.SpatialFast,
                        )
                    }
                }
                // 再同步回收「撤回上一步」回底栏菜单胶囊 + 照片优雅归位 + 解除底层模糊
                coroutineScope {
                    launch {
                        undoLabelProgress.animateTo(0f, animationSpec = PhoneSpaceMotion.EffectsFast)
                    }
                    launch {
                        capsuleDetachProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = PhoneSpaceMotion.SpatialFast,
                        )
                    }
                    launch {
                        photoHeroProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = PhoneSpaceMotion.SpatialDefault,
                        )
                    }
                }
            } finally {
                immersiveHostState.baseBlurFraction = 0f
                immersiveHostState.menuCapsuleRecoil = 0f
                immersiveHostState.isOverlayActive = false
            }
        }
    }

    val swipeThresholdPx = with(density) { 105.dp.toPx() }
    val statusBarTopPx = with(density) { WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx() }
    val maxVerticalPullPx = with(density) { 126.dp.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                overlayOriginInRoot = coords.boundsInRoot().topLeft
            },
    ) {
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val flyOutDistancePx = with(density) { (maxWidth + 140.dp).toPx() }

        // 与 SplitImmersionBottomControls 对齐底部工作台顶边坐标，以便为照片最大化腾出屏占比
        val menuBounds = immersiveHostState.menuCapsuleBoundsInRoot
        val controlsTargetCenterYPx = if (menuBounds != null) {
            (menuBounds.top - overlayOriginInRoot.y - with(density) { 52.dp.toPx() })
                .coerceAtMost(containerHeightPx - with(density) { 126.dp.toPx() })
        } else {
            containerHeightPx - with(density) { 78.dp.toPx() }
        }
        val controlsTopPx = controlsTargetCenterYPx - with(density) { 25.dp.toPx() }
        val topSafePx = statusBarTopPx + with(density) { 42.dp.toPx() }
        val bottomSafePx = maxOf(
            with(density) { 140.dp.toPx() },
            (containerHeightPx - controlsTopPx) + with(density) { 16.dp.toPx() },
        )
        val maxTargetW = (containerWidthPx - with(density) { 32.dp.toPx() })
            .coerceAtLeast(with(density) { 240.dp.toPx() })
        val maxTargetH = (containerHeightPx - topSafePx - bottomSafePx)
            .coerceAtLeast(with(density) { 260.dp.toPx() })

        // 根据每张照片自身的比例计算出尽可能大且居中的沉浸框坐标
        fun computeTargetRectFor(item: SwipePhotoItem): Rect {
            val photoAspect = if (item.width > 0 && item.height > 0) {
                (item.width.toFloat() / item.height.toFloat()).coerceIn(0.42f, 2.15f)
            } else {
                0.75f
            }
            val fitByWidthH = maxTargetW / photoAspect
            val (targetW, targetH) = if (fitByWidthH <= maxTargetH) {
                maxTargetW to fitByWidthH
            } else {
                (maxTargetH * photoAspect).coerceAtMost(maxTargetW) to maxTargetH
            }
            val left = (containerWidthPx - targetW) / 2f
            val top = topSafePx + (maxTargetH - targetH) / 2f
            return Rect(left, top, left + targetW, top + targetH)
        }

        // 记住上一张卡片的 mediaId 与目标矩形，用单个统一 GPU 形变动画替代多条重排通道
        var previousCardMediaId by remember { mutableStateOf<Long?>(null) }
        var previousCardRect by remember { mutableStateOf<Rect?>(null) }

        // 浮层完整退场后复位历史卡片标记，确保下次再进沉浸模式仍从预览位丝滑飞入
        LaunchedEffect(immersiveHostState.isOverlayActive) {
            if (!immersiveHostState.isOverlayActive) {
                previousCardMediaId = null
                previousCardRect = null
            }
        }

        // 首帧即检查是否有“从哪来回哪去”的待撤回起点，直接作为 Animatable 初值避免首帧闪烁
        val pendingUndoForCard = remember(currentCard?.mediaId) {
            val undoInfo = immersiveHostState.pendingUndoOrigin
            if (currentCard != null && undoInfo != null && undoInfo.first == currentCard.mediaId) {
                undoInfo.second
            } else {
                null
            }
        }
        // 判断当前这张卡是否属于“划走上一张后，由后方空白占位卡升上来并渐显内容”的正常衔接态
        val promoteFromRect = remember(currentCard?.mediaId) { previousCardRect }
        val isPromotingFromBlankCard = remember(currentCard?.mediaId) {
            currentCard != null && pendingUndoForCard == null && previousCardMediaId != null && promoteFromRect != null
        }

        val cardOffsetX = remember(currentCard?.mediaId) { Animatable(pendingUndoForCard ?: 0f) }
        val cardOffsetY = remember(currentCard?.mediaId) { Animatable(0f) }
        val cardWobbleRotation = remember(currentCard?.mediaId) { Animatable(0f) }
        val promoteProgress = remember(currentCard?.mediaId) {
            Animatable(if (isPromotingFromBlankCard) 0f else 1f)
        }
        var isAnimatingOut by remember(currentCard?.mediaId) { mutableStateOf(false) }
        var isReturningFromUndo by remember(currentCard?.mediaId) { mutableStateOf(pendingUndoForCard != null) }

        val currentTargetRect = currentCard?.let { computeTargetRectFor(it) }

        // 注意：只用 currentCard?.mediaId 作为 key！不能把 pendingUndoOrigin 或 previousCardMediaId 放进 key，
        // 否则修改它们时会取消正在飞回或升位的协程。
        LaunchedEffect(currentCard?.mediaId) {
            val item = currentCard ?: return@LaunchedEffect
            val targetRect = computeTargetRectFor(item)
            val undoStartX = pendingUndoForCard
            val shouldPromoteFromBlank = undoStartX == null && previousCardMediaId != null && promoteFromRect != null
            previousCardMediaId = item.mediaId
            previousCardRect = targetRect

            if (undoStartX != null) {
                // 情况 B：撤回上一张 —— 立即锁定本卡自适应比例并沿来路定向弹回
                if (immersiveHostState.pendingUndoOrigin?.first == item.mediaId) {
                    immersiveHostState.pendingUndoOrigin = null
                }
                promoteProgress.snapTo(1f)
                isAnimatingOut = false
                isReturningFromUndo = true
                cardOffsetY.snapTo(0f)
                cardWobbleRotation.snapTo(0f)
                cardOffsetX.snapTo(undoStartX)
                try {
                    cardOffsetX.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 260f),
                    )
                } finally {
                    isReturningFromUndo = false
                }
            } else if (shouldPromoteFromBlank) {
                // 情况 C：正常滑走后由后方空白卡上浮变大为高清照片（统一 GPU 形变 + 光学动态模糊平滑对焦）
                promoteProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 225f),
                )
            } else {
                // 情况 A：初次进入沉浸模式 —— 框体坐标锁定第一张图的自适应最大化框，由 heroP 完成飞入
                promoteProgress.snapTo(1f)
            }
        }

        fun performSwipeDecision(
            targetItem: SwipePhotoItem,
            isTrash: Boolean,
            initialVelocityX: Float = 0f,
        ) {
            if (isAnimatingOut) return
            isAnimatingOut = true
            haptics.confirm()
            immersiveHostState.swipeDirectionStack.add(
                SwipeDirectionRecord(
                    mediaId = targetItem.mediaId,
                    wasRightKeep = !isTrash,
                )
            )
            scope.launch {
                promoteProgress.snapTo(1f)
                val targetX = if (isTrash) -flyOutDistancePx else flyOutDistancePx
                // 仅把同向手指甩动初速度交接给离场弹簧，防止反向微颤拖慢飞出
                val directedVelocityX = if (isTrash) {
                    minOf(initialVelocityX, 0f)
                } else {
                    maxOf(initialVelocityX, 0f)
                }
                // 使用 SpatialFast 弹簧并适当放大阈值，让卡片飞出屏幕后不拖尾直接提交业务状态
                cardOffsetX.animateTo(
                    targetValue = targetX,
                    animationSpec = PhoneSpaceMotion.spatialFast(visibilityThreshold = 4f),
                    initialVelocity = directedVelocityX,
                )
                if (isTrash) {
                    photoSwipeFacade.stageLeftSwipeForTrash(targetItem.mediaId)
                } else {
                    photoSwipeFacade.keepRightSwipe(targetItem.mediaId)
                }
            }
        }

        fun triggerDirectedUndo() {
            haptics.confirm()
            val lastRecord = immersiveHostState.swipeDirectionStack.removeLastOrNull()
            if (lastRecord != null) {
                val originX = if (lastRecord.wasRightKeep) flyOutDistancePx else -flyOutDistancePx
                immersiveHostState.pendingUndoOrigin = lastRecord.mediaId to originX
            }
            undoSpinTrigger += 1
            scope.launch { photoSwipeFacade.undoLastSwipe() }
        }

        val extColors = LocalPhoneSpaceColors.current
        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val heroP = photoHeroProgress.value.coerceIn(0f, 1f)
        val keepProgress = (cardOffsetX.value / swipeThresholdPx).coerceIn(0f, 1f)
        val trashProgress = (-cardOffsetX.value / swipeThresholdPx).coerceIn(0f, 1f)
        val swipeProgress = maxOf(keepProgress, trashProgress)
        // 等照片色彩晕影随着滑动顺滑收纳回去之后，红/绿决策渐变紧跟着自然接管背景
        val effectiveKeepGlow = ((keepProgress - 0.14f) / 0.86f).coerceIn(0f, 1f)
        val effectiveTrashGlow = ((trashProgress - 0.14f) / 0.86f).coerceIn(0f, 1f)

        val promoteP = promoteProgress.value.coerceIn(0f, 1f)
        val photoRevealAlpha = if (isPromotingFromBlankCard) {
            ((promoteP - 0.04f) / 0.56f).coerceIn(0f, 1f)
        } else {
            1f
        }
        val metaRevealAlpha = if (isPromotingFromBlankCard) {
            ((promoteP - 0.42f) / 0.54f).coerceIn(0f, 1f)
        } else {
            1f
        }
        val motionBlurDp = if (
            isPromotingFromBlankCard &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            promoteP < 0.985f
        ) {
            val arc = sin(promoteP * PI).toFloat().coerceAtLeast(0f)
            ((arc * 11f) + (1f - promoteP) * 9f).coerceAtMost(18f).dp
        } else {
            0.dp
        }

        // 先计算纯 GPU 形变后的实时视觉框：零逐帧重排、确保放大和动态模糊帧帧丝滑
        val visualRect = if (currentCard != null && currentTargetRect != null) {
            val settledRect = if (isPromotingFromBlankCard && promoteFromRect != null && promoteP < 0.999f) {
                val blankW = promoteFromRect.width * 0.94f
                val blankH = promoteFromRect.height * 0.94f
                val blankCenterX = promoteFromRect.center.x
                val blankCenterY = promoteFromRect.center.y + with(density) { 12.dp.toPx() }
                val w = lerp(blankW, currentTargetRect.width, promoteP)
                val h = lerp(blankH, currentTargetRect.height, promoteP)
                val cx = lerp(blankCenterX, currentTargetRect.center.x, promoteP)
                val cy = lerp(blankCenterY, currentTargetRect.center.y, promoteP)
                Rect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
            } else {
                currentTargetRect
            }

            if (heroP < 0.999f) {
                val startRect = immersiveHostState.previewCardBoundsInRoot
                val startLeftPx = if (startRect != null) startRect.left - overlayOriginInRoot.x else settledRect.left
                val startTopPx = if (startRect != null) startRect.top - overlayOriginInRoot.y else settledRect.top + with(density) { 48.dp.toPx() }
                val startWPx = startRect?.width ?: (settledRect.width * 0.86f)
                val startHPx = startRect?.height ?: (settledRect.height * 0.72f)
                val l = lerp(startLeftPx, settledRect.left, heroP)
                val t = lerp(startTopPx, settledRect.top, heroP)
                val w = lerp(startWPx, settledRect.width, heroP)
                val h = lerp(startHPx, settledRect.height, heroP)
                Rect(l, t, l + w, t + h)
            } else {
                settledRect
            }
        } else {
            null
        }

        // 1. 沉浸底层磨砂幕布 + 更明显且随左右滑手势按比例丝滑收纳进卡内的照片周边色彩融入光晕
        if (heroP > 0.01f) {
            if (currentCard != null && currentTargetRect != null && visualRect != null) {
                val auraScaleX = (visualRect.width / currentTargetRect.width.coerceAtLeast(1f)).coerceIn(0.3f, 2f)
                val auraScaleY = (visualRect.height / currentTargetRect.height.coerceAtLeast(1f)).coerceIn(0.3f, 2f)
                val auraOffsetX = (visualRect.center.x - currentTargetRect.center.x) + cardOffsetX.value * 0.30f
                val auraOffsetY = (visualRect.center.y - currentTargetRect.center.y) + cardOffsetY.value * 0.22f
                ImmersiveBlurredPhotoAura(
                    thumbnailKey = currentCard.thumbnailKey,
                    baseLeftPx = currentTargetRect.left,
                    baseTopPx = currentTargetRect.top,
                    baseWidthDp = with(density) { currentTargetRect.width.toDp() },
                    baseHeightDp = with(density) { currentTargetRect.height.toDp() },
                    translateXPx = auraOffsetX,
                    translateYPx = auraOffsetY,
                    cardScaleX = auraScaleX,
                    cardScaleY = auraScaleY,
                    auraIntensity = heroP,
                    revealAlpha = photoRevealAlpha,
                    swipeProgress = swipeProgress,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            extColors.immersiveVeil.copy(
                                alpha = (if (isDark) 0.42f else 0.36f) * heroP,
                            ),
                        ),
                )
            }
        }

        // 2. 右滑保存：右中上 -> 左下渐变绿；左滑待删：左中上 -> 右下渐变红（色彩融入收纳后接管视觉）
        if (heroP > 0.35f) {
            val glowWeight = if (isReturningFromUndo) 0.25f else 1f
            ImmersiveSwipeDirectionGlow(
                keepProgress = effectiveKeepGlow * heroP * glowWeight,
                trashProgress = effectiveTrashGlow * heroP * glowWeight,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 3. 顶部待删暂存轻提醒（仅在照片已飞入稳定态且有待删项时淡入，绝不抢中心视觉）
        if (sessionData != null && sessionData.stagedForTrash.isNotEmpty() && heroP > 0.72f) {
            val stagedPillShape = RoundedCornerShape(PhoneSpaceCornerRadius.full)
            Surface(
                color = extColors.swipeTrashGlowMid.copy(alpha = 0.90f),
                shape = stagedPillShape,
                border = BorderStroke(1.dp, extColors.heroOnSurface.copy(alpha = 0.45f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 6.dp, end = 16.dp)
                    .alpha(((heroP - 0.72f) / 0.28f).coerceIn(0f, 1f))
                    .clip(stagedPillShape)
                    .clickable {
                        haptics.tapTick()
                        immersiveHostState.showReviewStagedDialog = true
                    },
            ) {
                Text(
                    text = "待删 ${sessionData.stagedForTrash.size} 张 · 核对",
                    color = extColors.heroOnSurface,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }

        // 4. 飞行&居中自适应照片卡片层 + 后方 2 张纯空白质感堆叠卡
        if (currentCard != null && currentTargetRect != null && visualRect != null) {
            val smoothStackShift by animateFloatAsState(
                targetValue = swipeProgress,
                animationSpec = PhoneSpaceMotion.SpatialSlow,
                label = "stackShift",
            )
            val targetCardWDp = with(density) { currentTargetRect.width.toDp() }
            val targetCardHDp = with(density) { currentTargetRect.height.toDp() }
            val targetCenterXPx = currentTargetRect.center.x
            val targetCenterYPx = currentTargetRect.center.y

            // 4A. 后方堆叠的 2 张空白占位卡片（前卡升位期间，back2 丝滑接棒上浮至 back1，新 back2 渐显补位）
            if (heroP > 0.35f && remainingBehindCount > 0) {
                val stackReveal = ((heroP - 0.35f) / 0.65f).coerceIn(0f, 1f)
                val promoP = if (isPromotingFromBlankCard) promoteP else 1f
                if (remainingBehindCount >= 2) {
                    val back2ScaleBase = lerp(0.86f, 0.90f, smoothStackShift)
                    val back2OffsetYPx = with(density) { lerp(34f, 22f, smoothStackShift).dp.toPx() }
                    val back2Alpha = lerp(0.42f, 0.54f, smoothStackShift) * stackReveal * promoP
                    ImmersiveBlankStackCard(
                        cardWidth = targetCardWDp,
                        cardHeight = targetCardHDp,
                        modifier = Modifier
                            .offset { IntOffset(currentTargetRect.left.roundToInt(), currentTargetRect.top.roundToInt()) }
                            .graphicsLayer {
                                scaleX = (visualRect.width / currentTargetRect.width.coerceAtLeast(1f)) * back2ScaleBase
                                scaleY = (visualRect.height / currentTargetRect.height.coerceAtLeast(1f)) * back2ScaleBase
                                translationX = visualRect.center.x - targetCenterXPx
                                translationY = (visualRect.center.y - targetCenterYPx) + back2OffsetYPx
                                alpha = back2Alpha
                            },
                    )
                }

                val back1ScaleGoal = lerp(0.93f, 0.96f, smoothStackShift)
                val back1Scale = lerp(0.86f, back1ScaleGoal, promoP)
                val back1OffsetGoal = with(density) { lerp(17f, 9f, smoothStackShift).dp.toPx() }
                val back1OffsetYPx = lerp(with(density) { 34.dp.toPx() }, back1OffsetGoal, promoP)
                val back1AlphaGoal = lerp(0.72f, 0.86f, smoothStackShift)
                val back1Alpha = lerp(0.42f, back1AlphaGoal, promoP) * stackReveal
                ImmersiveBlankStackCard(
                    cardWidth = targetCardWDp,
                    cardHeight = targetCardHDp,
                    modifier = Modifier
                        .offset { IntOffset(currentTargetRect.left.roundToInt(), currentTargetRect.top.roundToInt()) }
                        .graphicsLayer {
                            scaleX = (visualRect.width / currentTargetRect.width.coerceAtLeast(1f)) * back1Scale
                            scaleY = (visualRect.height / currentTargetRect.height.coerceAtLeast(1f)) * back1Scale
                            translationX = visualRect.center.x - targetCenterXPx
                            translationY = (visualRect.center.y - targetCenterYPx) + back1OffsetYPx
                            alpha = back1Alpha
                        },
                )
            }

            // 4B. 前排当前待审照片卡：支持左右划决策，以及上下拴绳弹簧拉扯与松手物理摇晃回弹
            var dragAxisLock by remember(currentCard.mediaId) { mutableIntStateOf(0) } // 0=未定 1=水平划卡 2=垂直弹簧拉扯
            var accumulatedDragX by remember(currentCard.mediaId) { mutableFloatStateOf(0f) }
            var accumulatedDragY by remember(currentCard.mediaId) { mutableFloatStateOf(0f) }
            var rawVerticalPull by remember(currentCard.mediaId) { mutableFloatStateOf(0f) }
            var verticalTouchBias by remember(currentCard.mediaId) { mutableFloatStateOf(0.5f) }
            var liveHorizontalOffsetX by remember(currentCard.mediaId) { mutableFloatStateOf(0f) }
            var hasCrossedSwipeThreshold by remember(currentCard.mediaId) { mutableStateOf(false) }
            val velocityTracker = remember(currentCard.mediaId) { VelocityTracker() }
            val flickVelocityThresholdPx = with(density) { 950.dp.toPx() }
            val minFlickDragPx = with(density) { 24.dp.toPx() }

            val baseScaleX = (visualRect.width / currentTargetRect.width.coerceAtLeast(1f)).coerceIn(0.3f, 2f)
            val baseScaleY = (visualRect.height / currentTargetRect.height.coerceAtLeast(1f)).coerceIn(0.3f, 2f)
            val morphShiftX = visualRect.center.x - targetCenterXPx
            val morphShiftY = visualRect.center.y - targetCenterYPx

            SwipePhotoCardContent(
                item = currentCard,
                cardWidth = targetCardWDp,
                cardHeight = targetCardHDp,
                useCropScale = true,
                showStamps = false,
                dragOffsetX = cardOffsetX.value,
                swipeThresholdPx = swipeThresholdPx,
                contentAlpha = photoRevealAlpha,
                metaAlpha = metaRevealAlpha,
                photoBlurDp = motionBlurDp,
                modifier = Modifier
                    // 先锚定静止基础坐标，再挂 pointerInput，最后做 graphicsLayer 实时位移，
                    // 防止卡片平移带动触摸坐标系一起动，从而确保 VelocityTracker 采样到的手指速度绝对准确
                    .offset { IntOffset(currentTargetRect.left.roundToInt(), currentTargetRect.top.roundToInt()) }
                    .pointerInput(currentCard.mediaId, immersiveHostState.isImmersiveRequested) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                dragAxisLock = 0
                                accumulatedDragX = 0f
                                accumulatedDragY = 0f
                                rawVerticalPull = 0f
                                liveHorizontalOffsetX = cardOffsetX.value
                                hasCrossedSwipeThreshold = abs(liveHorizontalOffsetX) >= swipeThresholdPx
                                velocityTracker.resetTracking()
                                // 记录手指落点偏左还是偏右，松手回弹时制造真实不对称重心摇晃
                                val cardWidthF = size.width.toFloat().coerceAtLeast(1f)
                                verticalTouchBias = (((startOffset.x / cardWidthF) - 0.5f) * 2f).coerceIn(-1f, 1f)
                            },
                            onDragCancel = {
                                val lock = dragAxisLock
                                dragAxisLock = 0
                                hasCrossedSwipeThreshold = false
                                if (!isAnimatingOut) {
                                    scope.launch {
                                        cardOffsetX.animateTo(0f, PhoneSpaceMotion.ExpressiveDefault)
                                    }
                                    if (lock == 2 || abs(cardOffsetY.value) > 1f) {
                                        val releasedY = cardOffsetY.value
                                        val pullStrength = (abs(releasedY) / maxVerticalPullPx).coerceIn(0.20f, 1f)
                                        val wobbleSign = if (abs(verticalTouchBias) < 0.18f) {
                                            if (releasedY >= 0f) 1f else -1f
                                        } else {
                                            sign(verticalTouchBias)
                                        }
                                        scope.launch {
                                            cardOffsetY.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(dampingRatio = 0.42f, stiffness = 360f),
                                            )
                                        }
                                        scope.launch {
                                            cardWobbleRotation.animateTo(
                                                targetValue = wobbleSign * 6.5f * pullStrength,
                                                animationSpec = tween(durationMillis = 65, easing = FastOutSlowInEasing),
                                            )
                                            cardWobbleRotation.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(dampingRatio = 0.28f, stiffness = 420f),
                                            )
                                        }
                                    }
                                }
                            },
                            onDragEnd = {
                                val lock = dragAxisLock
                                dragAxisLock = 0
                                hasCrossedSwipeThreshold = false
                                val velocity = velocityTracker.calculateVelocity(Velocity(8000f, 8000f))
                                val vx = velocity.x
                                val vy = velocity.y.coerceIn(-4500f, 4500f)
                                if (!isAnimatingOut && heroP > 0.7f) {
                                    if (lock == 2) {
                                        // 上下拉扯绝不退出沉浸模式：把垂直松手速度 vy 交接给拴绳弹簧，带来真实阻尼摇晃回弹
                                        val releasedY = cardOffsetY.value
                                        val pullStrength = (abs(releasedY) / maxVerticalPullPx).coerceIn(0.22f, 1f)
                                        val wobbleSign = if (abs(verticalTouchBias) < 0.18f) {
                                            if (releasedY >= 0f) 1f else -1f
                                        } else {
                                            sign(verticalTouchBias)
                                        }
                                        scope.launch {
                                            cardOffsetY.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(dampingRatio = 0.42f, stiffness = 360f),
                                                initialVelocity = vy,
                                            )
                                        }
                                        scope.launch {
                                            cardWobbleRotation.animateTo(
                                                targetValue = wobbleSign * 6.8f * pullStrength,
                                                animationSpec = tween(durationMillis = 65, easing = FastOutSlowInEasing),
                                            )
                                            cardWobbleRotation.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(dampingRatio = 0.28f, stiffness = 420f),
                                            )
                                        }
                                    } else {
                                        // 满足以下任一条件即判定滑卡提交：位移跨过阈值，或同向高速甩动且有足够起步位移
                                        val finalOffsetX = if (lock == 1) liveHorizontalOffsetX else cardOffsetX.value
                                        val isThresholdReached = abs(finalOffsetX) >= swipeThresholdPx
                                        val isFastFlick = abs(vx) >= flickVelocityThresholdPx &&
                                            sign(vx) == sign(finalOffsetX) &&
                                            abs(finalOffsetX) >= minFlickDragPx
                                        if (isThresholdReached || isFastFlick) {
                                            performSwipeDecision(
                                                targetItem = currentCard,
                                                isTrash = finalOffsetX < 0f,
                                                initialVelocityX = vx,
                                            )
                                        } else {
                                            scope.launch {
                                                cardOffsetX.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = PhoneSpaceMotion.ExpressiveDefault,
                                                    initialVelocity = vx,
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    scope.launch { cardOffsetX.animateTo(0f, PhoneSpaceMotion.SpatialFast) }
                                    scope.launch { cardOffsetY.animateTo(0f, PhoneSpaceMotion.SpatialFast) }
                                    scope.launch { cardWobbleRotation.animateTo(0f, PhoneSpaceMotion.SpatialFast) }
                                }
                            },
                            onDrag = { change, dragAmount ->
                                // 正在滑出时锁死手势；若在撤回或升位放大途中上手拖卡片，立刻结束过渡并跟手响应
                                if (!isAnimatingOut && heroP > 0.7f) {
                                    isReturningFromUndo = false
                                    if (promoteProgress.value < 0.99f) {
                                        scope.launch { promoteProgress.snapTo(1f) }
                                    }
                                    change.consume()
                                    // 记录当前手指位置与时间戳，用于松手瞬间计算滑出初速度
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    if (dragAxisLock == 0) {
                                        accumulatedDragX += dragAmount.x
                                        accumulatedDragY += dragAmount.y
                                        if (abs(accumulatedDragX) + abs(accumulatedDragY) > 8f) {
                                            dragAxisLock = if (abs(accumulatedDragX) >= abs(accumulatedDragY)) 1 else 2
                                        }
                                    }
                                    when (dragAxisLock) {
                                        1 -> {
                                            liveHorizontalOffsetX += dragAmount.x
                                            val nextX = liveHorizontalOffsetX
                                            // 跨过 ±swipeThresholdPx 时触发一次阈值触觉反馈；退回阈值内则复位，支持再次跨越触发
                                            val isOutsideThreshold = abs(nextX) >= swipeThresholdPx
                                            if (isOutsideThreshold && !hasCrossedSwipeThreshold) {
                                                hasCrossedSwipeThreshold = true
                                                haptics.thresholdActivate()
                                            } else if (!isOutsideThreshold && hasCrossedSwipeThreshold) {
                                                hasCrossedSwipeThreshold = false
                                            }
                                            scope.launch { cardOffsetX.snapTo(nextX) }
                                        }

                                        2 -> {
                                            // 双向橡皮筋弹簧阻尼曲线（越拉越紧，始终拴住不脱手）
                                            rawVerticalPull += dragAmount.y
                                            val dampedY = (maxVerticalPullPx * tanh((rawVerticalPull / (maxVerticalPullPx * 1.45f)).toDouble())).toFloat()
                                            val tilt = verticalTouchBias * (dampedY / maxVerticalPullPx) * 3.2f
                                            scope.launch {
                                                cardOffsetY.snapTo(dampedY)
                                                cardWobbleRotation.snapTo(tilt)
                                            }
                                        }
                                    }
                                }
                            },
                        )
                    }
                    .graphicsLayer {
                        translationX = morphShiftX + cardOffsetX.value
                        translationY = morphShiftY + cardOffsetY.value
                        rotationZ = (cardOffsetX.value / 28f).coerceIn(-14f, 14f) + cardWobbleRotation.value
                        val verticalStretch = (abs(cardOffsetY.value) / maxVerticalPullPx).coerceIn(0f, 1f)
                        scaleX = baseScaleX * (1f - verticalStretch * 0.022f)
                        scaleY = baseScaleY * (1f + verticalStretch * 0.028f)
                    },
            )
        } else if (sessionData != null && heroP > 0.5f) {
            // 沉浸模式下把全部照片都滑完时的温柔完成面板
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
                    shape = MaterialTheme.shapes.extraLarge,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 12.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "本轮候选照片已全部滑完",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (sessionData.stagedForTrash.isNotEmpty()) {
                                "共有 ${sessionData.stagedForTrash.size} 张照片在暂存区等待移入回收站，可点右上角“核对”，或点下方撤回 / 退出。"
                            } else {
                                "可点击下方“撤回上一步”微调，或点“退出”回到列表视图。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // 5. 右滑保存从左端弹出“保留”，左滑待删从右端弹出“待删”（撤回自动飞回途中不误弹）
        if (heroP > 0.5f) {
            EdgeDecisionPopBadge(
                visible = !isReturningFromUndo && keepProgress > 0.16f,
                fromStartEdge = true,
                progress = keepProgress,
                label = "保留",
                accentColor = extColors.swipeKeepGlowMid,
                contentColor = extColors.heroOnSurface,
                icon = Icons.Rounded.Check,
                modifier = Modifier.align(Alignment.CenterStart),
            )

            EdgeDecisionPopBadge(
                visible = !isReturningFromUndo && trashProgress > 0.16f,
                fromStartEdge = false,
                progress = trashProgress,
                label = "待删",
                accentColor = extColors.swipeTrashGlowMid,
                contentColor = extColors.heroOnSurface,
                icon = Icons.Rounded.Close,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }

        // 6. 两段分裂胶囊底部操作台（独立图层，位于底层模糊菜单胶囊之上）
        SplitImmersionBottomControls(
            detachProgress = capsuleDetachProgress.value,
            undoLabelProgress = undoLabelProgress.value,
            exitSplitProgress = exitSplitProgress.value,
            exitLabelProgress = exitLabelProgress.value,
            spinTrigger = undoSpinTrigger,
            menuBoundsInRoot = immersiveHostState.menuCapsuleBoundsInRoot,
            overlayOriginInRoot = overlayOriginInRoot,
            containerWidthPx = containerWidthPx,
            containerHeightPx = containerHeightPx,
            targetCenterYPx = controlsTargetCenterYPx,
            onUndo = ::triggerDirectedUndo,
            onExit = {
                haptics.confirm()
                immersiveHostState.isImmersiveRequested = false
            },
        )
    }
}

/**
 * 沉浸滑卡后方堆叠的空白质感占位卡：
 * 不提前渲染下一张照片内容，只呈现细腻玻璃卡壳层次；前卡划走后由此卡上浮并渐显真图内容。
 */
@Composable
private fun ImmersiveBlankStackCard(
    cardWidth: Dp,
    cardHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val extColors = LocalPhoneSpaceColors.current
    val sheenBrush = Brush.verticalGradient(
        colors = listOf(extColors.swipeBlankStart, extColors.swipeBlankEnd),
    )
    val borderColor = extColors.swipeBlankBorder

    Surface(
        modifier = modifier
            .width(cardWidth)
            .height(cardHeight),
        shape = MaterialTheme.shapes.extraLarge,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = PhoneSpaceElevation.floating,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(sheenBrush),
        )
    }
}

/**
 * 沉浸模式两段分裂胶囊操作台（坐标由根窗口菜单胶囊位置实时计算）：
 * - 第一阶段（detachProgress 0 -> 1）：从底部被模糊的菜单胶囊中心快速分裂出一颗小药丸，弹升至工作位，
 *   大小由 68dp×44dp 平滑膨胀为 150dp×50dp，同时「撤回上一步」图标与文字迅速显现；
 * - 第二阶段（exitSplitProgress 0 -> 1）：紧接着从左侧二次分裂出一块向左展开（0 -> 96dp×50dp），
 *   与右侧「撤回上一步」保持 12dp 间距且整体严格居中，「退出」图标与文字随展开平滑显现。
 */
@Composable
private fun SplitImmersionBottomControls(
    detachProgress: Float,
    undoLabelProgress: Float,
    exitSplitProgress: Float,
    exitLabelProgress: Float,
    spinTrigger: Int,
    menuBoundsInRoot: Rect?,
    overlayOriginInRoot: Offset,
    containerWidthPx: Float,
    containerHeightPx: Float,
    targetCenterYPx: Float,
    onUndo: () -> Unit,
    onExit: () -> Unit,
) {
    val dpP = detachProgress.coerceIn(0f, 1f)
    if (dpP <= 0.005f) return

    val density = LocalDensity.current
    val extColors = LocalPhoneSpaceColors.current
    val glassBg = extColors.immersiveGlassBg
    val exitGlassBg = extColors.immersiveExitGlassBg
    val glassBorder = extColors.immersiveGlassBorder
    val contentColor = extColors.immersiveGlassInk

    val spinRotation by animateFloatAsState(
        targetValue = spinTrigger * -360f,
        animationSpec = PhoneSpaceMotion.SpatialDefault,
        label = "splitUndoSpin",
    )

    val exP = exitSplitProgress.coerceIn(0f, 1f)
    val uLabelP = undoLabelProgress.coerceIn(0f, 1f)
    val exLabelP = exitLabelProgress.coerceIn(0f, 1f)

    // 胶囊起点：底部菜单胶囊正中心（若处于大屏无底栏态，默认从屏幕底部中央冒出）
    val startCenterXPx = if (menuBoundsInRoot != null) {
        menuBoundsInRoot.center.x - overlayOriginInRoot.x
    } else {
        containerWidthPx / 2f
    }
    val startCenterYPx = if (menuBoundsInRoot != null) {
        menuBoundsInRoot.center.y - overlayOriginInRoot.y
    } else {
        containerHeightPx - with(density) { 44.dp.toPx() }
    }

    // 第一段「撤回上一步」胶囊尺寸形变：68dp×44dp -> 150dp×50dp
    val undoW = with(density) { lerp(68.dp.toPx(), 150.dp.toPx(), dpP) }
    val undoH = with(density) { lerp(44.dp.toPx(), 50.dp.toPx(), dpP) }

    // 第二段「退出」胶囊尺寸形变：由撤回胶囊左半区分裂出 44dp×44dp -> 96dp×50dp，间距 0dp -> 12dp
    val exitW = with(density) { lerp(44.dp.toPx(), 96.dp.toPx(), exP) }
    val exitH = with(density) { lerp(44.dp.toPx(), 50.dp.toPx(), exP) }
    val splitGap = with(density) { 12.dp.toPx() } * exP

    // 未分裂时中心 X 贴合屏幕/菜单中央；二次分裂后整组（退出 + 间距 + 撤回）整体保持严格水平居中
    val baseCenterXPx = lerp(startCenterXPx, containerWidthPx / 2f, dpP)
    val baseCenterYPx = lerp(startCenterYPx, targetCenterYPx, dpP)

    val undoFinalCenterOffset = (exitW + splitGap) / 2f
    val undoCenterXPx = baseCenterXPx + undoFinalCenterOffset
    val exitCenterXPx = baseCenterXPx - (undoW + splitGap) / 2f

    // 2A. 第二次分裂出来的左侧「退出」胶囊（在“撤回”胶囊后面滑出并在展开中显现文字）
    val pillShape = RoundedCornerShape(PhoneSpaceCornerRadius.full)
    if (exP > 0.01f) {
        val exitLeftPx = exitCenterXPx - exitW / 2f
        val exitTopPx = baseCenterYPx - exitH / 2f
        Surface(
            color = exitGlassBg,
            shape = pillShape,
            border = BorderStroke(1.dp, glassBorder),
            modifier = Modifier
                .offset { IntOffset(exitLeftPx.roundToInt(), exitTopPx.roundToInt()) }
                .size(
                    width = with(density) { exitW.toDp() },
                    height = with(density) { exitH.toDp() },
                )
                .graphicsLayer { alpha = (exP * 1.4f).coerceIn(0f, 1f) }
                .shadow(12.dp * exP, pillShape)
                .clip(pillShape)
                .clickable(enabled = exP > 0.65f, onClick = onExit),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.graphicsLayer {
                        alpha = exLabelP
                        val s = 0.80f + 0.20f * exLabelP
                        scaleX = s
                        scaleY = s
                        translationX = (1f - exLabelP) * 18f
                    },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "退出沉浸滑卡",
                        tint = contentColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "退出",
                        color = contentColor,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }

    // 2B. 第一次分裂并弹升到位的「撤回上一步」胶囊
    val undoLeftPx = undoCenterXPx - undoW / 2f
    val undoTopPx = baseCenterYPx - undoH / 2f
    Surface(
        color = glassBg,
        shape = pillShape,
        border = BorderStroke(1.dp, glassBorder),
        modifier = Modifier
            .offset { IntOffset(undoLeftPx.roundToInt(), undoTopPx.roundToInt()) }
            .size(
                width = with(density) { undoW.toDp() },
                height = with(density) { undoH.toDp() },
            )
            .graphicsLayer { alpha = (dpP * 2.2f).coerceIn(0f, 1f) }
            .shadow(14.dp * dpP, pillShape)
            .clip(pillShape)
            .clickable(enabled = dpP > 0.65f, onClick = onUndo),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.graphicsLayer {
                    alpha = uLabelP
                    val s = 0.82f + 0.18f * uLabelP
                    scaleX = s
                    scaleY = s
                    translationY = (1f - uLabelP) * 12f
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "撤回上一步",
                    tint = contentColor,
                    modifier = Modifier
                        .size(19.dp)
                        .graphicsLayer { rotationZ = spinRotation },
                )
                Text(
                    text = "撤回上一步",
                    color = contentColor,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * 沉浸式划卡照片周边的图1同款连续高斯羽化融色光晕背景：
 * - 采用单张“无界扩展透明围裙画布 + 居中轻微外扩原图”方案：
 *   照片每边外扩 22dp（在卡边形成饱满同源色彩），四周再向外预留 74dp（> 3.36σ）纯透明画布边距，
 *   配合 22dp 高斯模糊让色彩连续衰减至 0% 透明后再接触画布边界——彻底消除离屏层裁切出的矩形方框硬边；
 * - 用户左右拖动卡片时，光晕按比例平滑向卡内收缩并淡出，刚好在红/绿决策背景显现前归零；
 * - Android 11 优雅降级为径向软化遮罩。
 */
@Composable
private fun ImmersiveBlurredPhotoAura(
    thumbnailKey: Any,
    baseLeftPx: Float,
    baseTopPx: Float,
    baseWidthDp: Dp,
    baseHeightDp: Dp,
    translateXPx: Float,
    translateYPx: Float,
    cardScaleX: Float,
    cardScaleY: Float,
    auraIntensity: Float,
    revealAlpha: Float,
    swipeProgress: Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val extColors = LocalPhoneSpaceColors.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val supportsGpuBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val intensity = auraIntensity.coerceIn(0f, 1f)

    // 滑动比例达到 ~0.44 之前把外溢色彩完全收敛进卡内，随后红/绿方向渐变无缝接管
    val retractP = (swipeProgress.coerceIn(0f, 1f) / 0.44f).coerceIn(0f, 1f)
    val easedRetract = FastOutSlowInEasing.transform(retractP)
    val auraKeep = (1f - easedRetract) * (1f - easedRetract)
    val bleedWeight = intensity * auraKeep * revealAlpha.coerceIn(0f, 1f)

    val expandDp = 22.dp
    val blurRadiusDp = 22.dp
    val padDp = 96.dp

    val baseWPx = with(density) { baseWidthDp.toPx() }
    val baseHPx = with(density) { baseHeightDp.toPx() }
    val expandPx = with(density) { expandDp.toPx() }
    val padPx = with(density) { padDp.toPx() }
    val canvasWPx = (baseWPx + padPx * 2f).roundToInt().coerceAtLeast(1)
    val canvasHPx = (baseHPx + padPx * 2f).roundToInt().coerceAtLeast(1)
    val innerWPx = (baseWPx + expandPx * 2f).roundToInt().coerceAtLeast(1)
    val innerHPx = (baseHPx + expandPx * 2f).roundToInt().coerceAtLeast(1)

    Box(modifier = modifier.fillMaxSize()) {
        // 1. 底层中性定调磨砂薄纱：维持高级矿石板岩中性底，承托照片四边丝滑渐变消散
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    extColors.immersiveVeil.copy(
                        alpha = (if (isDark) 0.44f else 0.40f) * intensity,
                    ),
                ),
        )

        // 2. 单层无裁切透明围裙高斯羽化光晕：纯 GPU graphicsLayer 收纳缩放，严丝合缝贴合图1平滑渐隐效果
        if (bleedWeight > 0.004f) {
            Crossfade(
                targetState = thumbnailKey,
                // 氛围光晕切换属于纯透明度效果，使用 0% 过冲 EffectsSlow 柔和过渡
                animationSpec = PhoneSpaceMotion.effectsSlow(),
                label = "immersiveAuraCrossfade",
                modifier = Modifier.fillMaxSize(),
            ) { model ->
                Box(modifier = Modifier.fillMaxSize()) {
                    if (supportsGpuBlur) {
                        val retractScale = lerp(1.0f, 0.72f, easedRetract)
                        val haloAlpha = (if (isDark) 0.94f else 0.92f) * bleedWeight
                        Box(
                            modifier = Modifier
                                .layout { measurable, _ ->
                                    // 突破父级屏幕宽度约束，在四边保留充足纯透明边缘，杜绝硬件离屏层切出硬边框
                                    val placeable = measurable.measure(Constraints.fixed(canvasWPx, canvasHPx))
                                    layout(0, 0) {
                                        placeable.place(
                                            x = (baseLeftPx - padPx).roundToInt(),
                                            y = (baseTopPx - padPx).roundToInt(),
                                        )
                                    }
                                }
                                .graphicsLayer {
                                    translationX = translateXPx
                                    translationY = translateYPx
                                    scaleX = cardScaleX * retractScale
                                    scaleY = cardScaleY * retractScale
                                    alpha = haloAlpha
                                }
                                .blur(blurRadiusDp, BlurredEdgeTreatment.Unbounded),
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = model,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .layout { measurable, _ ->
                                        val placeable = measurable.measure(Constraints.fixed(innerWPx, innerHPx))
                                        layout(innerWPx, innerHPx) {
                                            placeable.place(0, 0)
                                        }
                                    }
                                    .clip(RoundedCornerShape(20.dp)),
                            )
                        }
                    } else {
                        // Android 11 优雅降级：柔和径向色纱遮罩，同步按滑动比例向内收缩消隐
                        val fallbackScale = lerp(1.08f, 0.96f, easedRetract)
                        AsyncImage(
                            model = model,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = fallbackScale
                                    scaleY = fallbackScale
                                    alpha = 0.28f * bleedWeight
                                    compositingStrategy = CompositingStrategy.Offscreen
                                }
                                .drawWithContent {
                                    drawContent()
                                    val radius = maxOf(size.width, size.height) * 0.56f
                                    drawRect(
                                        brush = Brush.radialGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color.White.copy(alpha = 0.44f),
                                                0.55f to Color.White.copy(alpha = 0.14f),
                                                1.0f to Color.Transparent,
                                            ),
                                            center = Offset(size.width * 0.5f, size.height * 0.46f),
                                            radius = radius,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 沉浸式划卡全屏方向渐变光效（全部读取扩展语义色板，暗黑模式已做 H-K 去饱和防眩光）：
 * - 右滑保存：屏幕从右中上往左下泛起通透翡翠绿渐变；
 * - 左滑待删：屏幕从左中上往右下泛起通透绯红渐变（镜像对称）。
 */
@Composable
private fun ImmersiveSwipeDirectionGlow(
    keepProgress: Float,
    trashProgress: Float,
    modifier: Modifier = Modifier,
) {
    val extColors = LocalPhoneSpaceColors.current
    Box(
        modifier = modifier.drawBehind {
            if (keepProgress > 0.01f) {
                val p = keepProgress.coerceIn(0f, 1f)
                drawRect(
                    brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0.0f to extColors.swipeKeepGlowStart.copy(alpha = 0.68f * p),
                            0.46f to extColors.swipeKeepGlowMid.copy(alpha = 0.34f * p),
                            1.0f to extColors.swipeKeepGlowEnd.copy(alpha = 0.06f * p),
                        ),
                        start = Offset(size.width * 1.04f, size.height * 0.22f),
                        end = Offset(0f, size.height),
                    ),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            extColors.swipeKeepGlowOrb.copy(alpha = 0.38f * p),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.92f, size.height * 0.26f),
                        radius = size.width * 0.85f,
                    ),
                )
            }
            if (trashProgress > 0.01f) {
                val p = trashProgress.coerceIn(0f, 1f)
                drawRect(
                    brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0.0f to extColors.swipeTrashGlowStart.copy(alpha = 0.68f * p),
                            0.46f to extColors.swipeTrashGlowMid.copy(alpha = 0.34f * p),
                            1.0f to extColors.swipeTrashGlowEnd.copy(alpha = 0.06f * p),
                        ),
                        start = Offset(-size.width * 0.04f, size.height * 0.22f),
                        end = Offset(size.width, size.height),
                    ),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            extColors.swipeTrashGlowOrb.copy(alpha = 0.38f * p),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.08f, size.height * 0.26f),
                        radius = size.width * 0.85f,
                    ),
                )
            }
        },
    )
}

/**
 * 沉浸模式对侧边缘优雅弹出的决策提示胶囊：
 * 右滑时从屏幕左端弹出“保留”；左滑时从屏幕右端弹出“待删”。
 */
@Composable
private fun EdgeDecisionPopBadge(
    visible: Boolean,
    fromStartEdge: Boolean,
    progress: Float,
    label: String,
    accentColor: Color,
    contentColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        // 对侧边缘决策提示：空间滑入/缩放用灵动弹簧 ExpressiveDefault，淡入用 0% 过冲 EffectsDefault；退场升档更快收起
        enter = slideInHorizontally(
            initialOffsetX = { width -> if (fromStartEdge) -width else width },
            animationSpec = PhoneSpaceMotion.expressiveDefault(),
        ) + fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault()) + scaleIn(
            initialScale = 0.76f,
            animationSpec = PhoneSpaceMotion.expressiveDefault(),
        ),
        exit = slideOutHorizontally(
            targetOffsetX = { width -> if (fromStartEdge) -width else width },
            animationSpec = PhoneSpaceMotion.spatialFast(),
        ) + fadeOut(animationSpec = PhoneSpaceMotion.effectsFast()) + scaleOut(
            targetScale = 0.80f,
            animationSpec = PhoneSpaceMotion.spatialFast(),
        ),
        modifier = modifier.padding(horizontal = 14.dp),
    ) {
        val dynamicScale = 0.94f + progress.coerceIn(0f, 1f) * 0.14f
        val pillShape = RoundedCornerShape(PhoneSpaceCornerRadius.full)
        Surface(
            color = accentColor.copy(alpha = 0.92f),
            shape = pillShape,
            border = BorderStroke(1.2.dp, contentColor.copy(alpha = 0.70f)),
            shadowElevation = 10.dp,
            modifier = Modifier.graphicsLayer {
                scaleX = dynamicScale
                scaleY = dynamicScale
            },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = label,
                    color = contentColor,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}

@Composable
private fun StagedSummaryBar(
    stagedItems: List<SwipePhotoItem>,
    onReviewClick: () -> Unit,
) {
    val stagedBytes = stagedItems.sumOf { it.sizeBytes }
    val previews = stagedItems.take(4)
    val overlapWidth = (36 + (previews.size - 1) * 18).dp
    val reviewInteraction = remember { MutableInteractionSource() }

    // 采用素瓷光学卡片承托待删摘要，避免整张卡片被大面积警示底色淹没
    PremiumCardSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PhoneSpaceCornerRadius.xl),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(overlapWidth)
                    .height(36.dp),
            ) {
                previews.forEachIndexed { idx, stagedItem ->
                    AsyncImage(
                        model = stagedItem.thumbnailKey,
                        contentDescription = stagedItem.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .offset(x = (idx * 18).dp)
                            .size(36.dp)
                            .clip(MaterialTheme.shapes.small)
                            .border(
                                1.5.dp,
                                MaterialTheme.colorScheme.surface,
                                MaterialTheme.shapes.small,
                            ),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "暂存待删 ${stagedItems.size} 张",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                // 使用克制淡染朱砂红胶囊展示待释放体积，兼顾警示辨识与瓷白留白感
                StatusPillBadge(
                    text = "待释放 ${StorageSizeFormatter.format(stagedBytes)}",
                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.10f),
                    contentColor = MaterialTheme.colorScheme.error,
                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.20f),
                )
            }

            Button(
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shape = MaterialTheme.shapes.medium,
                interactionSource = reviewInteraction,
                onClick = onReviewClick,
                modifier = Modifier
                    .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                    .tactilePressScale(interactionSource = reviewInteraction),
            ) {
                Text("核对并提交")
            }
        }
    }
}

@Composable
private fun StagedTrashReviewDialog(
    stagedList: List<SwipePhotoItem>,
    canTrashWithoutPrompt: Boolean,
    onDismiss: () -> Unit,
    onUnstage: (Long) -> Unit,
    onCommitStaged: () -> Unit,
) {
    val totalBytes = stagedList.sumOf { it.sizeBytes }
    val haptics = rememberPhoneSpaceHaptics()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("本轮待删汇总（${stagedList.size} 张）") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (canTrashWithoutPrompt) {
                        "共 ${StorageSizeFormatter.format(totalBytes)}。您已开启媒体管理权限，确认后将免弹窗直接移入回收站（回收站里的照片 30 天内仍占手机空间）。"
                    } else {
                        "共 ${StorageSizeFormatter.format(totalBytes)}。确认后将由系统弹出 1 次批量确认框移入回收站（回收站里的照片 30 天内仍占手机空间，可随时还原）。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(stagedList, key = { it.mediaId }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = PhoneSpaceSpacing.minTouchTarget),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = item.thumbnailKey,
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(MaterialTheme.shapes.small),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = StorageSizeFormatter.format(item.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = {
                                    haptics.tapTick()
                                    onUnstage(item.mediaId)
                                    if (stagedList.size <= 1) {
                                        onDismiss()
                                    }
                                },
                                modifier = Modifier.heightIn(min = PhoneSpaceSpacing.minTouchTarget),
                            ) {
                                Text("撤回")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                onClick = {
                    haptics.confirm()
                    onDismiss()
                    onCommitStaged()
                },
            ) {
                Text("移入回收站")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    haptics.tapTick()
                    onDismiss()
                },
            ) { Text("继续挑图") }
        },
    )
}

@Composable
private fun SwipePhotoCardContent(
    item: SwipePhotoItem,
    cardWidth: Dp?,
    cardHeight: Dp,
    useCropScale: Boolean,
    showStamps: Boolean,
    dragOffsetX: Float,
    swipeThresholdPx: Float,
    modifier: Modifier = Modifier,
    contentAlpha: Float = 1f,
    metaAlpha: Float = 1f,
    photoBlurDp: Dp = 0.dp,
) {
    val extColors = LocalPhoneSpaceColors.current
    val blankSurfaceBrush = Brush.verticalGradient(
        colors = listOf(extColors.swipeBlankStart, extColors.swipeBlankEnd),
    )
    val trashStampAlpha = ((-dragOffsetX) / swipeThresholdPx).coerceIn(0f, 1f)
    val keepStampAlpha = (dragOffsetX / swipeThresholdPx).coerceIn(0f, 1f)

    val tagLabel = when (item.issueTag) {
        PhotoIssueTag.BURST_SIMILAR -> if (item.isRecommendedKeep) "连拍相似 · 组内最清晰" else "连拍相似 · 疑似重复"
        PhotoIssueTag.BLURRY -> "疑似对焦模糊废片"
        PhotoIssueTag.SCREENSHOT -> "屏幕截图"
        PhotoIssueTag.NORMAL -> "普通近期照片"
    }

    val sizeModifier = if (cardWidth != null) {
        Modifier
            .width(cardWidth)
            .height(cardHeight)
    } else {
        Modifier
            .fillMaxWidth()
            .height(cardHeight)
    }

    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        elevation = CardDefaults.cardElevation(defaultElevation = PhoneSpaceElevation.floating),
    ) {
        Box(
            modifier = sizeModifier.background(blankSurfaceBrush),
        ) {
            val revealAlpha = contentAlpha.coerceIn(0f, 1f)
            val textRevealAlpha = metaAlpha.coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(revealAlpha)
                    .background(extColors.swipeCardBackdrop),
            ) {
                // 升位变大过渡期叠加 GPU 动态模糊，随对焦完成平滑收清
                val imageBlurModifier = if (photoBlurDp > 0.5.dp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Modifier.blur(photoBlurDp, BlurredEdgeTreatment.Rectangle)
                } else {
                    Modifier
                }
                AsyncImage(
                    model = item.thumbnailKey,
                    contentDescription = item.displayName,
                    contentScale = if (useCropScale) ContentScale.Crop else ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(imageBlurModifier),
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .alpha(textRevealAlpha)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, extColors.swipeCardScrimEnd),
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = item.displayName,
                                color = extColors.heroOnSurface,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                color = extColors.heroOnSurface.copy(alpha = 0.2f),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.padding(start = 8.dp),
                            ) {
                                Text(
                                    text = StorageSizeFormatter.format(item.sizeBytes),
                                    color = extColors.heroOnSurface,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }
                        }
                        Text(
                            text = tagLabel,
                            color = extColors.swipeMetaAccent,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                if (item.isRecommendedKeep) {
                    Surface(
                        color = extColors.recommendBadgeBg,
                        shape = RoundedCornerShape(PhoneSpaceCornerRadius.full),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(14.dp)
                            .alpha(textRevealAlpha),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = extColors.recommendBadgeInk,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "推荐保留",
                                color = extColors.recommendBadgeInk,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            if (showStamps && trashStampAlpha > 0.05f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(18.dp)
                        .alpha(trashStampAlpha)
                        .graphicsLayer { rotationZ = -12f }
                        .border(3.dp, extColors.trashStampColor, MaterialTheme.shapes.small)
                        .background(extColors.stampBackdrop, MaterialTheme.shapes.small)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "待删",
                        color = extColors.trashStampColor,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }

            if (showStamps && keepStampAlpha > 0.05f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = if (item.isRecommendedKeep) 50.dp else 18.dp, end = 18.dp)
                        .alpha(keepStampAlpha)
                        .graphicsLayer { rotationZ = 12f }
                        .border(3.dp, extColors.keepStampColor, MaterialTheme.shapes.small)
                        .background(extColors.stampBackdrop, MaterialTheme.shapes.small)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "保留",
                        color = extColors.keepStampColor,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun TrashStage3SubView(
    trashState: TaskState<List<TrashPhotoItem>>,
    listState: LazyListState,
    onRefresh: () -> Unit,
    onRestore: (List<Long>) -> Unit,
    onDeletePermanent: (List<Long>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bottomInset = LocalBottomBarInset.current
    val extColors = LocalPhoneSpaceColors.current
    val haptics = rememberPhoneSpaceHaptics()
    var pendingPermanentDelete by remember { mutableStateOf<List<TrashPhotoItem>?>(null) }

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
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    onClick = {
                        haptics.confirm()
                        pendingPermanentDelete = null
                        onDeletePermanent(targets.map { it.mediaId })
                    },
                ) {
                    Text("确认彻底删除")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        haptics.tapTick()
                        pendingPermanentDelete = null
                    },
                ) { Text("先留着") }
            },
        )
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(top = 10.dp, bottom = bottomInset + 28.dp),
    ) {
        when (trashState) {
            is TaskState.Loading -> {
                item(key = "trash_loading") {
                    SkeletonLoadingCard(message = "正在读取回收站…", rowCount = 3)
                }
            }

            is TaskState.Error -> {
                item(key = "trash_error") {
                    FeedbackStateCard(
                        title = "读取回收站失败",
                        message = trashState.userMessage,
                        icon = Icons.Rounded.Warning,
                        isError = true,
                        actionLabel = "重试",
                        onAction = onRefresh,
                    )
                }
            }

            is TaskState.Success -> {
                val items = trashState.data
                val totalBytes = items.sumOf { it.sizeBytes }
                val hasExpiringSoon = items.any { it.remainingDays <= 3 }

                item(key = "trash_hero") {
                    // 回收站头部横幅改用素瓷光学卡片 + 细发丝分割线，仅在胶囊徽章上保留克制语义淡染
                    PremiumCardSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                    ) {
                        Column(
                            modifier = Modifier.padding(PhoneSpaceSpacing.cardPadding),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "回收站共 ${items.size} 张",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        StatusPillBadge(
                                            text = if (hasExpiringSoon) "含临期照片" else "30 天安全兜底",
                                            containerColor = if (hasExpiringSoon) {
                                                MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
                                            } else {
                                                extColors.warning.copy(alpha = 0.12f)
                                            },
                                            contentColor = if (hasExpiringSoon) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                extColors.warning
                                            },
                                            borderColor = if (hasExpiringSoon) {
                                                MaterialTheme.colorScheme.error.copy(alpha = 0.22f)
                                            } else {
                                                extColors.warning.copy(alpha = 0.22f)
                                            },
                                        )
                                    }
                                    Text(
                                        text = "当前占用 ${StorageSizeFormatter.format(totalBytes)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        haptics.tapTick()
                                        onRefresh()
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "刷新回收站",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Text(
                                text = "提醒：回收站里的照片 30 天内仍占手机空间，到期后由系统自动清除；如需立刻腾出空间，请点击“彻底删”或清空。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            if (items.isNotEmpty()) {
                                HorizontalDivider(color = extColors.dividerHairline)
                                val restoreAllInteraction = remember { MutableInteractionSource() }
                                val clearAllInteraction = remember { MutableInteractionSource() }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            haptics.tapTick()
                                            onRestore(items.map { it.mediaId })
                                        },
                                        shape = MaterialTheme.shapes.medium,
                                        border = BorderStroke(1.dp, extColors.cardBorderHairline),
                                        interactionSource = restoreAllInteraction,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                                            .tactilePressScale(interactionSource = restoreAllInteraction),
                                    ) {
                                        Text("全部还原")
                                    }
                                    Button(
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError,
                                        ),
                                        shape = MaterialTheme.shapes.medium,
                                        interactionSource = clearAllInteraction,
                                        onClick = {
                                            haptics.tapTick()
                                            pendingPermanentDelete = items
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                                            .tactilePressScale(interactionSource = clearAllInteraction),
                                    ) {
                                        Text("清空回收站")
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                if (items.isEmpty()) {
                    item(key = "trash_empty") {
                        FeedbackStateCard(
                            title = "回收站空空如也",
                            message = "左滑暂存并移入回收站的照片会留在这里，30 天内可随时一键还原。",
                        )
                    }
                } else {
                    itemsIndexed(items, key = { _, it -> it.mediaId }) { idx, item ->
                        val isExpiringSoon = item.remainingDays <= 3
                        GroupedListItemSurface(
                            isFirst = idx == 0,
                            isLast = idx == items.lastIndex,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AsyncImage(
                                        model = item.thumbnailKey,
                                        contentDescription = item.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(MaterialTheme.shapes.small),
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = item.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = StorageSizeFormatter.format(item.sizeBytes),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            // 临期使用淡染朱砂红 + 警示图标，常规剩余天数使用极淡中性瓷色胶囊
                                            StatusPillBadge(
                                                text = if (isExpiringSoon) "临期 · 仅剩 ${item.remainingDays} 天" else "还剩 ${item.remainingDays} 天",
                                                containerColor = if (isExpiringSoon) {
                                                    MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerLow
                                                },
                                                contentColor = if (isExpiringSoon) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                borderColor = if (isExpiringSoon) {
                                                    MaterialTheme.colorScheme.error.copy(alpha = 0.22f)
                                                } else {
                                                    extColors.dividerHairline
                                                },
                                                leadingIcon = if (isExpiringSoon) Icons.Rounded.Warning else null,
                                            )
                                        }
                                    }
                                }

                                val restoreInteraction = remember { MutableInteractionSource() }
                                val deleteInteraction = remember { MutableInteractionSource() }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            haptics.tapTick()
                                            onRestore(listOf(item.mediaId))
                                        },
                                        shape = MaterialTheme.shapes.medium,
                                        border = BorderStroke(1.dp, extColors.cardBorderHairline),
                                        interactionSource = restoreInteraction,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                                            .tactilePressScale(interactionSource = restoreInteraction),
                                    ) {
                                        Text("还原到相册")
                                    }
                                    TextButton(
                                        onClick = {
                                            haptics.tapTick()
                                            pendingPermanentDelete = listOf(item)
                                        },
                                        shape = MaterialTheme.shapes.medium,
                                        interactionSource = deleteInteraction,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                                            .tactilePressScale(interactionSource = deleteInteraction),
                                    ) {
                                        Text(
                                            text = "彻底删除",
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> Unit
        }
    }
}
