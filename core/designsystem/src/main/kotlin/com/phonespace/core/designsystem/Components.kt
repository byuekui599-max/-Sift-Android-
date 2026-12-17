package com.phonespace.core.designsystem

import android.os.Build
import android.view.RoundedCorner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected as semanticsSelected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 统一的可向上隐去顶栏容器（供 6 大功能页面共享）：
 * 1. 下方内容向下滑动超过 28dp 时，上层 headerContent 平滑向上收缩隐去；
 * 2. 顶层居中出现带倒三角（▼）的拉回胶囊，点击即可把上层区域拉回（触控热区 44dp+ 易点击）；
 * 3. 当用户把列表滑回到最顶部（isContentAtTop 或到顶继续下拉 / 惯性回弹）时，上层区域自动弹出；
 * 4. 下方内容顶部可选叠加 22dp 背景垂直渐隐遮罩；支持 overlayPullBackPill 悬浮透底模式（供沉浸划卡全屏模糊使用）。
 */
@Composable
fun CollapsibleHeaderContainer(
    isCollapsed: Boolean,
    onCollapsedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isContentAtTop: Boolean? = null,
    showTopFade: Boolean = true,
    overlayPullBackPill: Boolean = false,
    headerContent: @Composable () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    val density = LocalDensity.current
    val collapseThresholdPx = with(density) { 28.dp.toPx() }
    val expandPullThresholdPx = with(density) { 12.dp.toPx() }
    var scrollUpAccumulator by remember { mutableFloatStateOf(0f) }
    var expandPullAccumulator by remember { mutableFloatStateOf(0f) }
    // 记录收起后是否真正离开过最顶部：防止短内容列表刚收起时因本来就在顶部而立刻死循环弹回
    var sawScrolledAwayWhileCollapsed by remember { mutableStateOf(false) }

    // 顶栏展开时复位所有累计状态；收起时重置离开顶部标记，等待真实回顶或回弹触发自动弹出
    LaunchedEffect(isCollapsed) {
        scrollUpAccumulator = 0f
        expandPullAccumulator = 0f
        sawScrolledAwayWhileCollapsed = false
    }

    // 方式 A：通过列表状态监听“离开过顶部 -> 滚回最顶部”后自动弹出顶栏
    LaunchedEffect(isCollapsed, isContentAtTop) {
        if (isCollapsed && isContentAtTop != null) {
            if (!isContentAtTop) {
                sawScrolledAwayWhileCollapsed = true
            } else if (sawScrolledAwayWhileCollapsed) {
                onCollapsedChange(false)
            }
        }
    }

    val nestedScrollConnection = remember(isCollapsed, collapseThresholdPx, expandPullThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (!isCollapsed) {
                    if (available.y < 0f) {
                        // available.y < 0 代表手指上推（用户正在往下看页面内容）
                        scrollUpAccumulator += -available.y
                        if (scrollUpAccumulator >= collapseThresholdPx) {
                            scrollUpAccumulator = 0f
                            onCollapsedChange(true)
                        }
                    } else if (available.y > 0f) {
                        scrollUpAccumulator = 0f
                    }
                } else if (available.y < 0f) {
                    // 收起态继续上推时清空回弹下拉累计值
                    expandPullAccumulator = 0f
                }
                return Offset.Zero
            }

            // 方式 B：子列表已经滑到最顶部后，若有惯性回弹或用户继续下拉余量，立刻自动弹出顶栏
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (isCollapsed && available.y > 0f) {
                    if (source == NestedScrollSource.SideEffect) {
                        // 惯性回滑撞到顶部时立刻优雅弹出顶栏
                        expandPullAccumulator = 0f
                        onCollapsedChange(false)
                    } else if (source == NestedScrollSource.UserInput) {
                        expandPullAccumulator += available.y
                        if (expandPullAccumulator >= expandPullThresholdPx) {
                            expandPullAccumulator = 0f
                            onCollapsedChange(false)
                        }
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (isCollapsed && available.y > 120f) {
                    // 快速上滑到顶后仍有向下的剩余速度，自动弹出顶栏
                    expandPullAccumulator = 0f
                    onCollapsedChange(false)
                }
                return Velocity.Zero
            }
        }
    }

    val bgColor = MaterialTheme.colorScheme.background
    val isDarkTheme = bgColor.luminance() < 0.5f
    val supportsGpuBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    // 使用 State<Float> 并在 drawWithContent 内部按需读取，避免每帧触发父组件重组
    val collapseProgressState = animateFloatAsState(
        targetValue = if (isCollapsed) 1f else 0f,
        animationSpec = PhoneSpaceMotion.EffectsDefault,
        label = "headerCollapseProgress",
    )

    // 用于实现“越往上越清晰透出模糊、越往下渐变消失”的分层 GPU 离屏高斯模糊图层
    val contentLayer = rememberGraphicsLayer()
    val midBlurLayer = rememberGraphicsLayer()
    val topBlurLayer = rememberGraphicsLayer()
    val maskPaint = remember { Paint() }

    Column(modifier = modifier.fillMaxSize()) {
        // 上层区域：向下滑时向上快速收缩淡出；滑回顶部时以标准空间弹簧弹出
        AnimatedVisibility(
            visible = !isCollapsed,
            enter = expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = PhoneSpaceMotion.spatialDefault(),
            ) + fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault()),
            exit = shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = PhoneSpaceMotion.spatialFast(),
            ) + fadeOut(animationSpec = PhoneSpaceMotion.effectsFast()),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                headerContent()
            }
        }

        // 下方内容区 + 顶部渐进高斯模糊与柔和渐隐层 + 悬浮磨玻璃拉回胶囊（单 Pass，无双渲染冲突）
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .nestedScroll(nestedScrollConnection),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val collapseProgress = collapseProgressState.value
                        if (collapseProgress <= 0.02f) {
                            drawContent()
                            if (showTopFade) {
                                val fadeH = minOf(size.height, 18.dp.toPx())
                                if (fadeH > 1f) {
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to bgColor,
                                                0.55f to bgColor.copy(alpha = 0.55f),
                                                1.0f to bgColor.copy(alpha = 0f),
                                            ),
                                            startY = 0f,
                                            endY = fadeH,
                                        ),
                                        size = Size(size.width, fadeH),
                                    )
                                }
                            }
                        } else if (supportsGpuBlur && size.width >= 2f && size.height >= 2f) {
                            val wPx = size.width.roundToInt().coerceAtLeast(1)
                            val hPx = size.height.roundToInt().coerceAtLeast(1)

                            // 先录制完整下方滚动内容，再绘制为清晰底图
                            contentLayer.record(size = IntSize(wPx, hPx)) {
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(contentLayer)

                            // 阶段 1：中段渐进柔焦模糊带（96dp），自上而下自然消散
                            val midBandPx = minOf(size.height, 96.dp.toPx())
                            val midH = midBandPx.roundToInt().coerceAtLeast(1)
                            val midRadiusPx = (8.dp.toPx() * collapseProgress).coerceAtLeast(1f)
                            midBlurLayer.renderEffect = BlurEffect(midRadiusPx, midRadiusPx, TileMode.Clamp)
                            midBlurLayer.record(size = IntSize(wPx, midH)) {
                                drawRect(color = bgColor, size = Size(wPx.toFloat(), midH.toFloat()))
                                drawLayer(contentLayer)
                            }
                            drawIntoCanvas { canvas ->
                                canvas.saveLayer(Rect(0f, 0f, size.width, midBandPx), maskPaint)
                                try {
                                    drawLayer(midBlurLayer)
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color.White,
                                                0.50f to Color.White.copy(alpha = 0.72f),
                                                0.82f to Color.White.copy(alpha = 0.24f),
                                                1.0f to Color.Transparent,
                                            ),
                                            startY = 0f,
                                            endY = midBandPx,
                                        ),
                                        size = Size(size.width, midBandPx),
                                        blendMode = BlendMode.DstIn,
                                    )
                                } finally {
                                    canvas.restore()
                                }
                            }

                            // 阶段 2：顶层强化高斯模糊带（58dp），承托悬浮磨玻璃倒三角胶囊，底色块隐约浮现
                            val topBandPx = minOf(size.height, 58.dp.toPx())
                            val topH = topBandPx.roundToInt().coerceAtLeast(1)
                            val topRadiusPx = (20.dp.toPx() * collapseProgress).coerceAtLeast(1f)
                            topBlurLayer.renderEffect = BlurEffect(topRadiusPx, topRadiusPx, TileMode.Clamp)
                            topBlurLayer.record(size = IntSize(wPx, topH)) {
                                drawRect(color = bgColor, size = Size(wPx.toFloat(), topH.toFloat()))
                                drawLayer(contentLayer)
                            }
                            drawIntoCanvas { canvas ->
                                canvas.saveLayer(Rect(0f, 0f, size.width, topBandPx), maskPaint)
                                try {
                                    drawLayer(topBlurLayer)
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color.White,
                                                0.48f to Color.White.copy(alpha = 0.78f),
                                                1.0f to Color.Transparent,
                                            ),
                                            startY = 0f,
                                            endY = topBandPx,
                                        ),
                                        size = Size(size.width, topBandPx),
                                        blendMode = BlendMode.DstIn,
                                    )
                                } finally {
                                    canvas.restore()
                                }
                            }

                            // 阶段 3：轻薄大气渐变薄纱，保证顶部空气感与倒三角胶囊辨识度
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to bgColor.copy(alpha = (if (isDarkTheme) 0.62f else 0.54f) * collapseProgress),
                                        0.45f to bgColor.copy(alpha = 0.26f * collapseProgress),
                                        0.78f to bgColor.copy(alpha = 0.06f * collapseProgress),
                                        1.0f to bgColor.copy(alpha = 0f),
                                    ),
                                    startY = 0f,
                                    endY = midBandPx,
                                ),
                                size = Size(size.width, midBandPx),
                            )
                        } else {
                            // Android 11 优雅降级：多段柔和渐隐遮罩
                            drawContent()
                            val fallbackBandPx = minOf(size.height, 84.dp.toPx())
                            if (fallbackBandPx > 1f) {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to bgColor.copy(alpha = 0.94f * collapseProgress),
                                            0.42f to bgColor.copy(alpha = 0.72f * collapseProgress),
                                            0.76f to bgColor.copy(alpha = 0.34f * collapseProgress),
                                            1.0f to bgColor.copy(alpha = 0f),
                                        ),
                                        startY = 0f,
                                        endY = fallbackBandPx,
                                    ),
                                    size = Size(size.width, fallbackBandPx),
                                )
                            }
                        }
                    },
            ) {
                content(Modifier.fillMaxSize())
            }

            // 悬浮磨玻璃拉回倒三角胶囊：始终浮于渐进模糊带上方，点击拉回完整顶栏
            androidx.compose.animation.AnimatedVisibility(
                visible = isCollapsed,
                enter = expandVertically(
                    expandFrom = Alignment.Top,
                    animationSpec = PhoneSpaceMotion.spatialDefault(),
                ) + fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault()),
                exit = shrinkVertically(
                    shrinkTowards = Alignment.Top,
                    animationSpec = PhoneSpaceMotion.spatialFast(),
                ) + fadeOut(animationSpec = PhoneSpaceMotion.effectsFast()),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                PullBackTriangleBar(
                    isDarkTheme = isDarkTheme,
                    forceLightTint = overlayPullBackPill,
                    onClick = { onCollapsedChange(false) },
                )
            }
        }
    }
}

/**
 * 顶部居中悬浮磨玻璃倒三角（▼）拉回胶囊：
 * 仿参考图通透液态玻璃边缘质感，保持 ≥44dp 易点热区与清晰无障碍语义。
 */
@Composable
private fun PullBackTriangleBar(
    isDarkTheme: Boolean,
    forceLightTint: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extColors = LocalPhoneSpaceColors.current
    val capsuleShape = RoundedCornerShape(PhoneSpaceCornerRadius.full)
    val useDarkGlass = isDarkTheme || forceLightTint
    val glassBgBrush = if (useDarkGlass) {
        Brush.verticalGradient(listOf(extColors.pullBackDarkGlassStart, extColors.pullBackDarkGlassEnd))
    } else {
        Brush.verticalGradient(listOf(extColors.pullBackGlassStart, extColors.pullBackGlassEnd))
    }
    val glassBorderBrush = if (useDarkGlass) {
        Brush.verticalGradient(listOf(extColors.pullBackDarkGlassBorderStart, extColors.pullBackDarkGlassBorderEnd))
    } else {
        Brush.verticalGradient(listOf(extColors.pullBackGlassBorderStart, extColors.pullBackGlassBorderEnd))
    }
    val triangleColor = if (useDarkGlass) extColors.pullBackDarkIconInk else extColors.pullBackIconInk
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = rememberPhoneSpaceHaptics()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(top = 6.dp)
            .semantics { contentDescription = "展开顶部控制区" }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = {
                    haptics.tapTick()
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .tactilePressScale(interactionSource = interactionSource)
                .shadow(
                    elevation = 8.dp,
                    shape = capsuleShape,
                    ambientColor = Color.Black.copy(alpha = if (useDarkGlass) 0.20f else 0.06f),
                    spotColor = Color.Black.copy(alpha = if (useDarkGlass) 0.28f else 0.10f),
                )
                .clip(capsuleShape)
                .background(glassBgBrush)
                .border(width = 1.dp, brush = glassBorderBrush, shape = capsuleShape),
        ) {
            Canvas(
                modifier = Modifier
                    .padding(horizontal = 22.dp, vertical = 7.dp)
                    .size(width = 14.dp, height = 8.dp),
            ) {
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width / 2f, size.height)
                    close()
                }
                drawPath(path = path, color = triangleColor)
            }
        }
    }
}

/**
 * 底部胶囊导航切换动效类型：对应 5 个一级功能页，切换时呈现辨识度高的微动效。
 */
enum class NavIconAnimationKind {
    /** 概览首页：弹性轻跳 */
    HOME_HOP,

    /** 应用空间：轻微摆动回正 */
    LIST_TILT,

    /** 找文件：放大镜扫视 */
    SEARCH_SWEEP,

    /** 空间账单：日历轻点头 */
    BILL_NOD,

    /** 滑卡清理：星标旋转绽放 */
    STAR_SWIRL,
}

/**
 * 底部悬浮磨玻璃胶囊导航项数据模型。
 */
data class CapsuleNavTab(
    val title: String,
    val icon: ImageVector,
    val animationKind: NavIconAnimationKind,
)

/**
 * 带弹性切换动画的导航图标：
 * 当某一项成为选中态（或同页再次点击触发 [retriggerKey] 递增）时，
 * 通过协程并发执行可随时打断的微动效，未选中时快速平整归位。
 */
@Composable
fun AnimatedNavIcon(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    animationKind: NavIconAnimationKind,
    tint: Color,
    modifier: Modifier = Modifier,
    retriggerKey: Int = 0,
) {
    val scale = remember { Animatable(if (selected) 1.06f else 1f) }
    val rotation = remember { Animatable(0f) }
    val translationY = remember { Animatable(0f) }

    LaunchedEffect(selected, animationKind, retriggerKey) {
        if (selected) {
            coroutineScope {
                when (animationKind) {
                    NavIconAnimationKind.HOME_HOP -> {
                        scale.snapTo(0.88f)
                        translationY.snapTo(0f)
                        rotation.snapTo(0f)
                        launch {
                            translationY.animateTo(-8f, animationSpec = PhoneSpaceMotion.SpatialFast)
                            translationY.animateTo(0f, animationSpec = PhoneSpaceMotion.ExpressiveFast)
                        }
                        launch {
                            scale.animateTo(1.16f, animationSpec = PhoneSpaceMotion.ExpressiveFast)
                            scale.animateTo(1.06f, animationSpec = PhoneSpaceMotion.SpatialFast)
                        }
                    }

                    NavIconAnimationKind.LIST_TILT -> {
                        scale.snapTo(0.90f)
                        rotation.snapTo(-12f)
                        translationY.snapTo(0f)
                        launch {
                            scale.animateTo(1.14f, animationSpec = PhoneSpaceMotion.ExpressiveFast)
                            scale.animateTo(1.06f, animationSpec = PhoneSpaceMotion.SpatialFast)
                        }
                        launch {
                            rotation.animateTo(6f, animationSpec = PhoneSpaceMotion.SpatialFast)
                            rotation.animateTo(0f, animationSpec = PhoneSpaceMotion.ExpressiveFast)
                        }
                    }

                    NavIconAnimationKind.SEARCH_SWEEP -> {
                        scale.snapTo(0.90f)
                        rotation.snapTo(-16f)
                        translationY.snapTo(0f)
                        launch {
                            scale.animateTo(1.16f, animationSpec = PhoneSpaceMotion.ExpressiveFast)
                            scale.animateTo(1.06f, animationSpec = PhoneSpaceMotion.SpatialFast)
                        }
                        launch {
                            rotation.animateTo(8f, animationSpec = PhoneSpaceMotion.SpatialFast)
                            rotation.animateTo(0f, animationSpec = PhoneSpaceMotion.ExpressiveFast)
                        }
                    }

                    NavIconAnimationKind.BILL_NOD -> {
                        scale.snapTo(0.90f)
                        rotation.snapTo(12f)
                        translationY.snapTo(0f)
                        launch {
                            scale.animateTo(1.14f, animationSpec = PhoneSpaceMotion.ExpressiveFast)
                            scale.animateTo(1.06f, animationSpec = PhoneSpaceMotion.SpatialFast)
                        }
                        launch {
                            rotation.animateTo(-6f, animationSpec = PhoneSpaceMotion.SpatialFast)
                            rotation.animateTo(0f, animationSpec = PhoneSpaceMotion.ExpressiveFast)
                        }
                    }

                    NavIconAnimationKind.STAR_SWIRL -> {
                        scale.snapTo(0.84f)
                        rotation.snapTo(0f)
                        translationY.snapTo(0f)
                        launch {
                            scale.animateTo(1.20f, animationSpec = PhoneSpaceMotion.ExpressiveFast)
                            scale.animateTo(1.08f, animationSpec = PhoneSpaceMotion.SpatialFast)
                        }
                        launch {
                            rotation.animateTo(72f, animationSpec = PhoneSpaceMotion.ExpressiveFast)
                        }
                    }
                }
            }
        } else {
            // 未选中时并发快速归位，避免阻塞后续重新选中
            coroutineScope {
                launch { translationY.animateTo(0f, animationSpec = PhoneSpaceMotion.SpatialFast) }
                launch { rotation.animateTo(0f, animationSpec = PhoneSpaceMotion.SpatialFast) }
                launch { scale.animateTo(1f, animationSpec = PhoneSpaceMotion.SpatialFast) }
            }
        }
    }

    Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            rotationZ = rotation.value
            this.translationY = translationY.value
        },
    )
}

/**
 * 共享的可拖拽/弹性响应式胶囊轨道（供 [FrostedCapsuleBottomBar] 与 [FrostedCapsuleSegmentedControl] 复用）：
 * - 在轨道内层统一接管 Pointer 事件（移除子槽位 clickable，避免截胡按下与横向拖拽）；
 * - 按住活跃指示胶囊可 1:1 粘手拖动，从其他槽位起手拖拽时平滑磁吸拉动；
 * - 越界采用双曲正切橡皮筋阻尼 + 贴边挤压，结合速度拉伸与松手惯性投影吸附，全程零父组件重组。
 */
@Composable
private fun ReactiveCapsuleTrack(
    itemCount: Int,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    innerIndicatorShape: Shape,
    indicatorColor: Color,
    indicatorBorderColor: Color,
    specularColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.(visualActiveIndex: Int, retriggerKey: Int) -> Unit,
) {
    val safeSelected = selectedIndex.coerceIn(0, (itemCount - 1).coerceAtLeast(0))
    val haptics = rememberPhoneSpaceHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(4.dp),
    ) {
        val slotWidth = maxWidth / itemCount
        val slotWidthPx = with(density) { slotWidth.toPx() }
        val trackWidthPx = with(density) { maxWidth.toPx() }
        val trackHeightPx = with(density) { maxHeight.toPx() }
        val maxOffsetPx = (slotWidthPx * (itemCount - 1)).coerceAtLeast(0f)
        val maxOverscrollPx = with(density) { 12.dp.toPx() }

        // 指示胶囊位置与形变动画状态，仅在 layout/draw/graphicsLayer 阶段读取 .value
        val indicatorXPx = remember { Animatable(safeSelected * slotWidthPx) }
        val pillPressScale = remember { Animatable(1f) }
        val tapPulse = remember { Animatable(1f) }
        val dragStretch = remember { Animatable(0f) }
        val edgeSquash = remember { Animatable(0f) }

        var isPressed by remember { mutableStateOf(false) }
        var isDragging by remember { mutableStateOf(false) }
        var hoveredSlot by remember { mutableIntStateOf(safeSelected) }
        var retriggerKey by remember { mutableIntStateOf(0) }
        var settleJob by remember { mutableStateOf<Job?>(null) }
        var pendingTargetSlot by remember { mutableStateOf<Int?>(null) }

        val currentSelected by rememberUpdatedState(safeSelected)
        val currentOnSelect by rememberUpdatedState(onSelect)

        // 外部选中索引变化或屏幕尺寸变动时同步位置（保留正在进行的带初速度甩动吸附）
        LaunchedEffect(safeSelected, slotWidthPx) {
            if (!isDragging) {
                if (pendingTargetSlot == safeSelected && settleJob?.isActive == true) {
                    // 等待松手初速度吸附动画自然完成
                } else {
                    pendingTargetSlot = null
                    val target = safeSelected * slotWidthPx
                    if (abs(indicatorXPx.value - target) > 0.5f) {
                        settleJob?.cancel()
                        indicatorXPx.animateTo(
                            targetValue = target,
                            animationSpec = PhoneSpaceMotion.ExpressiveDefault,
                        )
                    } else {
                        indicatorXPx.snapTo(target)
                    }
                }
            }
        }

        // 按住或拖拽时轻微提亮内胶囊边缘与高光（0% 过冲 EffectsFast）
        val activeRimAlphaState = animateFloatAsState(
            targetValue = if (isPressed || isDragging) 1f else 0f,
            animationSpec = PhoneSpaceMotion.EffectsFast,
            label = "capsuleActiveRimAlpha",
        )

        val gestureModifier = Modifier.pointerInput(itemCount, slotWidthPx, maxOffsetPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val lastIndex = (itemCount - 1).coerceAtLeast(0)
                val downPos = down.position
                val downSlot = if (slotWidthPx > 0f) {
                    (downPos.x / slotWidthPx).toInt().coerceIn(0, lastIndex)
                } else {
                    0
                }
                val currentX = indicatorXPx.value
                // 判断手指是否按在当前高亮内部胶囊上（含 4px 边缘容差）
                val touchedActivePill = (downSlot == currentSelected) ||
                    (downPos.x in (currentX - 4f)..(currentX + slotWidthPx + 4f))
                val grabOffsetInPill = if (touchedActivePill) {
                    (downPos.x - currentX).coerceIn(0f, slotWidthPx)
                } else {
                    slotWidthPx / 2f
                }

                settleJob?.cancel()
                pendingTargetSlot = null
                isPressed = true
                hoveredSlot = currentSelected
                var lastHapticSlot = currentSelected

                // 按下瞬间给予微触感与果冻缩放反应
                haptics.tapTick()
                scope.launch {
                    pillPressScale.animateTo(
                        targetValue = if (touchedActivePill) 1.045f else 0.97f,
                        animationSpec = PhoneSpaceMotion.ExpressiveFast,
                    )
                }

                val velocityTracker = VelocityTracker().apply {
                    addPosition(down.uptimeMillis, down.position)
                }
                var localDragging = false
                var cancelled = false
                var lastPosition = down.position
                var moveJob: Job? = null

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.firstOrNull()
                        ?: break

                    if (!change.pressed) {
                        lastPosition = change.position
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        if (change.isConsumed && !localDragging) {
                            cancelled = true
                        }
                        break
                    }

                    if (change.isConsumed && !localDragging) {
                        cancelled = true
                        break
                    }

                    if (change.positionChange() != Offset.Zero) {
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        lastPosition = change.position
                        val dx = change.position.x - downPos.x
                        val dy = change.position.y - downPos.y

                        if (!localDragging) {
                            if (abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx) * 1.25f) {
                                // 纵向滑动优先让给页面滚动容器
                                cancelled = true
                                break
                            }
                            if (abs(dx) > viewConfiguration.touchSlop) {
                                localDragging = true
                                isDragging = true
                                change.consume()
                                scope.launch {
                                    pillPressScale.animateTo(
                                        targetValue = 1.055f,
                                        animationSpec = PhoneSpaceMotion.ExpressiveFast,
                                    )
                                }
                            }
                        }

                        if (localDragging) {
                            change.consume()
                            val targetRawX = if (touchedActivePill) {
                                change.position.x - grabOffsetInPill
                            } else {
                                change.position.x - slotWidthPx / 2f
                            }

                            val clampedOrRubberX = when {
                                targetRawX < 0f -> PhoneSpaceMotion.rubberBandOffset(targetRawX, maxOverscrollPx)
                                targetRawX > maxOffsetPx -> maxOffsetPx + PhoneSpaceMotion.rubberBandOffset(
                                    targetRawX - maxOffsetPx,
                                    maxOverscrollPx,
                                )
                                else -> targetRawX
                            }

                            // 非活跃槽位起手拖拽时，平滑磁吸拉近手指中心
                            val nextIndicatorX = if (touchedActivePill) {
                                clampedOrRubberX
                            } else {
                                val diff = clampedOrRubberX - indicatorXPx.value
                                if (abs(diff) < 3f) clampedOrRubberX else indicatorXPx.value + diff * 0.45f
                            }

                            val overscrollAmount = when {
                                targetRawX < 0f -> abs(clampedOrRubberX)
                                targetRawX > maxOffsetPx -> abs(clampedOrRubberX - maxOffsetPx)
                                else -> 0f
                            }
                            val targetSquash = (overscrollAmount / maxOverscrollPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val vxInstant = velocityTracker.calculateVelocity(Velocity(4000f, 4000f)).x
                            val targetStretch = (abs(vxInstant) / 2400f).coerceIn(0f, 1f)

                            moveJob?.cancel()
                            moveJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                indicatorXPx.snapTo(nextIndicatorX)
                                edgeSquash.snapTo(targetSquash)
                                val smoothedStretch = dragStretch.value + (targetStretch - dragStretch.value) * 0.35f
                                dragStretch.snapTo(smoothedStretch)
                            }

                            val newHoveredSlot = if (slotWidthPx > 0f) {
                                ((targetRawX + slotWidthPx / 2f) / slotWidthPx).toInt().coerceIn(0, lastIndex)
                            } else {
                                0
                            }
                            hoveredSlot = newHoveredSlot
                            if (newHoveredSlot != lastHapticSlot) {
                                haptics.segmentTick()
                                lastHapticSlot = newHoveredSlot
                            }
                        }
                    }
                }

                moveJob?.cancel()
                isPressed = false
                isDragging = false

                scope.launch {
                    pillPressScale.animateTo(1f, animationSpec = PhoneSpaceMotion.ExpressiveFast)
                }
                scope.launch {
                    dragStretch.animateTo(0f, animationSpec = PhoneSpaceMotion.ExpressiveDefault)
                }
                scope.launch {
                    edgeSquash.animateTo(0f, animationSpec = PhoneSpaceMotion.ExpressiveDefault)
                }

                if (cancelled) {
                    settleJob = scope.launch {
                        indicatorXPx.animateTo(
                            targetValue = currentSelected * slotWidthPx,
                            animationSpec = PhoneSpaceMotion.ExpressiveDefault,
                        )
                    }
                } else if (localDragging) {
                    val vx = velocityTracker.calculateVelocity(Velocity(6000f, 6000f)).x
                    val projectedX = (indicatorXPx.value + vx * 0.055f).coerceIn(0f, maxOffsetPx)
                    val targetSlot = if (slotWidthPx > 0f) {
                        (projectedX / slotWidthPx).roundToInt().coerceIn(0, lastIndex)
                    } else {
                        0
                    }
                    hoveredSlot = targetSlot
                    pendingTargetSlot = targetSlot
                    settleJob = scope.launch {
                        indicatorXPx.animateTo(
                            targetValue = targetSlot * slotWidthPx,
                            animationSpec = PhoneSpaceMotion.ExpressiveDefault,
                            initialVelocity = vx,
                        )
                    }
                    if (targetSlot != currentSelected) {
                        haptics.confirm()
                    }
                    currentOnSelect(targetSlot)
                } else {
                    val insideTrack = lastPosition.x in 0f..trackWidthPx && lastPosition.y in 0f..trackHeightPx
                    if (insideTrack) {
                        pendingTargetSlot = downSlot
                        settleJob = scope.launch {
                            indicatorXPx.animateTo(
                                targetValue = downSlot * slotWidthPx,
                                animationSpec = PhoneSpaceMotion.ExpressiveDefault,
                            )
                        }
                        // 点击内部胶囊时触发清晰液态脉冲；若点击当前已选页则同步重播图标微动效
                        scope.launch {
                            tapPulse.animateTo(1.06f, animationSpec = PhoneSpaceMotion.ExpressiveFast)
                            tapPulse.animateTo(1f, animationSpec = PhoneSpaceMotion.ExpressiveFast)
                        }
                        if (downSlot == currentSelected) {
                            retriggerKey++
                        }
                        currentOnSelect(downSlot)
                    } else {
                        settleJob = scope.launch {
                            indicatorXPx.animateTo(
                                targetValue = currentSelected * slotWidthPx,
                                animationSpec = PhoneSpaceMotion.ExpressiveDefault,
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(gestureModifier),
        ) {
            // 丝滑滑动且带物理弹性形变的胶囊选中指示块
            Box(
                modifier = Modifier
                    .offset { IntOffset(indicatorXPx.value.roundToInt(), 0) }
                    .graphicsLayer {
                        val stretch = dragStretch.value
                        val squash = edgeSquash.value
                        val baseScale = pillPressScale.value * tapPulse.value
                        scaleX = baseScale * (1f + stretch * 0.10f - squash * 0.06f)
                        scaleY = baseScale * (1f - stretch * 0.04f + squash * 0.03f)
                        val currentX = indicatorXPx.value
                        transformOrigin = when {
                            currentX < 0f -> TransformOrigin(0f, 0.5f)
                            currentX > maxOffsetPx -> TransformOrigin(1f, 0.5f)
                            else -> TransformOrigin.Center
                        }
                    }
                    .width(slotWidth)
                    .fillMaxHeight()
                    .clip(innerIndicatorShape)
                    .background(indicatorColor)
                    .border(width = 0.8.dp, color = indicatorBorderColor, shape = innerIndicatorShape)
                    .drawWithContent {
                        drawContent()
                        val glowAlpha = activeRimAlphaState.value
                        if (glowAlpha > 0.01f) {
                            // 按压或拖拽时提亮内胶囊顶部玻璃折光，强化抓握物理质感
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        specularColor.copy(alpha = 0.36f * glowAlpha),
                                        Color.Transparent,
                                    ),
                                ),
                            )
                        }
                    },
            )

            val visualActiveIndex = if (isDragging) hoveredSlot else safeSelected
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                content(visualActiveIndex, retriggerKey)
            }
        }
    }
}

/**
 * 悬浮磨玻璃胶囊底部菜单：
 * - 使用多层半透明玻璃渐变、顶部高光折射条与柔光环境阴影营造磨玻璃通透质感（零联网/零外部依赖）；
 * - 选中背景指示器支持按住拖拽、惯性投影吸附、橡皮筋越界回弹与分段触觉反馈，点击当前胶囊也会响应脉冲；
 * - 全胶囊宽度限制在 440dp 内，兼顾单手可达与平板横屏居中协调感。
 */
@Composable
fun FrostedCapsuleBottomBar(
    tabs: List<CapsuleNavTab>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tabs.isEmpty()) return
    val safeSelected = selectedIndex.coerceIn(0, tabs.lastIndex)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val extColors = LocalPhoneSpaceColors.current

    // 统一从扩展语义色板读取中性矿石板岩磨玻璃与微灰选中态令牌
    val glassBgBrush = Brush.verticalGradient(
        colors = listOf(extColors.glassBgStart, extColors.glassBgEnd),
    )
    val glassBorderBrush = Brush.verticalGradient(
        colors = listOf(extColors.glassBorderStart, extColors.glassBorderEnd),
    )
    val topSpecularColor = extColors.glassSpecular
    val indicatorColor = extColors.capsuleSelectedBg
    val indicatorBorderColor = extColors.capsuleSelectedBorder
    val selectedContentColor = extColors.capsuleSelectedInk
    val unselectedContentColor = extColors.capsuleUnselectedInk

    val outerRadius = 32.dp
    val capsuleShape = RoundedCornerShape(outerRadius)
    // 内层滑块采用同心圆角公式：32dp - 4dp = 28dp，正好贴合内部 56dp 高度半圆
    val innerIndicatorShape = RoundedCornerShape(PhoneSpaceCornerRadius.concentric(outerRadius, 4.dp))

    Box(
        modifier = modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .height(64.dp)
            .shadow(
                elevation = 14.dp,
                shape = capsuleShape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.16f else 0.06f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.28f else 0.10f),
            )
            .clip(capsuleShape)
            .background(glassBgBrush)
            .border(width = 1.dp, brush = glassBorderBrush, shape = capsuleShape),
    ) {
        // 顶部磨玻璃高光折射细边：两端水平羽化渐变，模拟真实玻璃边缘漫反射折光
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .height(1.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, topSpecularColor, Color.Transparent),
                    ),
                ),
        )

        ReactiveCapsuleTrack(
            itemCount = tabs.size,
            selectedIndex = safeSelected,
            onSelect = onSelectTab,
            innerIndicatorShape = innerIndicatorShape,
            indicatorColor = indicatorColor,
            indicatorBorderColor = indicatorBorderColor,
            specularColor = topSpecularColor,
        ) { visualActiveIndex, retriggerKey ->
            tabs.forEachIndexed { index, tab ->
                val isVisualSelected = index == visualActiveIndex
                val isAccessibilitySelected = index == safeSelected
                val tint by animateColorAsState(
                    targetValue = if (isVisualSelected) selectedContentColor else unselectedContentColor,
                    animationSpec = PhoneSpaceMotion.effectsFast(),
                    label = "capsuleTabTint",
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(innerIndicatorShape)
                        // 保留 TalkBack 无障碍 Tab 语义与双击激活，同时不干扰轨道层连续拖拽
                        .semantics(mergeDescendants = true) {
                            role = Role.Tab
                            semanticsSelected = isAccessibilitySelected
                            contentDescription = tab.title
                            onClick(label = tab.title) {
                                onSelectTab(index)
                                true
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    AnimatedNavIcon(
                        icon = tab.icon,
                        contentDescription = tab.title,
                        selected = isVisualSelected,
                        animationKind = tab.animationKind,
                        tint = tint,
                        modifier = Modifier.size(22.dp),
                        retriggerKey = if (isAccessibilitySelected) retriggerKey else 0,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tab.title,
                        color = tint,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isVisualSelected) FontWeight.ExtraBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * 顶部统一磨玻璃胶囊分段切换控件（与底部悬浮菜单胶囊采用同一套透光材质、拖拽与脉冲交互引擎）：
 * - 32dp 胶囊圆角外形 + 中性磨玻璃渐变 + 顶部 1dp 折光高光条；
 * - 选中态采用克制微灰指示滑块 + 加黑加粗字体，不泛微蓝；
 * - 供概览页、应用页、滑卡页、找文件页与设置页等顶部/次级分页统一复用。
 */
@Composable
fun FrostedCapsuleSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 46.dp,
) {
    if (options.isEmpty()) return
    val safeSelected = selectedIndex.coerceIn(0, options.lastIndex)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val extColors = LocalPhoneSpaceColors.current

    // 与 FrostedCapsuleBottomBar 共用同一组扩展语义色板令牌
    val glassBgBrush = Brush.verticalGradient(
        colors = listOf(extColors.glassBgStart, extColors.glassBgEnd),
    )
    val glassBorderBrush = Brush.verticalGradient(
        colors = listOf(extColors.glassBorderStart, extColors.glassBorderEnd),
    )
    val topSpecularColor = extColors.glassSpecular
    val indicatorColor = extColors.capsuleSelectedBg
    val indicatorBorderColor = extColors.capsuleSelectedBorder
    val selectedTextColor = extColors.capsuleSelectedInk
    val unselectedTextColor = extColors.capsuleUnselectedInk

    val outerRadius = height / 2
    val capsuleShape = RoundedCornerShape(outerRadius)
    // 内滑块按同心圆角公式收缩 4dp，与外层磨玻璃边沿保持严格等距平行
    val innerIndicatorShape = RoundedCornerShape(PhoneSpaceCornerRadius.concentric(outerRadius, 4.dp))

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .shadow(
                elevation = 6.dp,
                shape = capsuleShape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.14f else 0.05f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.24f else 0.09f),
            )
            .clip(capsuleShape)
            .background(glassBgBrush)
            .border(width = 1.dp, brush = glassBorderBrush, shape = capsuleShape),
    ) {
        // 顶部 1dp 高光折射条：两端水平羽化，呈现克制玻璃边缘反光质感
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .height(1.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, topSpecularColor, Color.Transparent),
                    ),
                ),
        )

        ReactiveCapsuleTrack(
            itemCount = options.size,
            selectedIndex = safeSelected,
            onSelect = onSelect,
            innerIndicatorShape = innerIndicatorShape,
            indicatorColor = indicatorColor,
            indicatorBorderColor = indicatorBorderColor,
            specularColor = topSpecularColor,
        ) { visualActiveIndex, _ ->
            options.forEachIndexed { index, label ->
                val isVisualSelected = index == visualActiveIndex
                val isAccessibilitySelected = index == safeSelected
                val textColor by animateColorAsState(
                    targetValue = if (isVisualSelected) selectedTextColor else unselectedTextColor,
                    animationSpec = PhoneSpaceMotion.effectsFast(),
                    label = "capsuleSegmentTextColor",
                )
                val labelScaleState = animateFloatAsState(
                    targetValue = if (isVisualSelected) 1.03f else 1f,
                    animationSpec = PhoneSpaceMotion.ExpressiveFast,
                    label = "capsuleSegmentTextScale",
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(innerIndicatorShape)
                        // 保留 TalkBack 无障碍 Tab 语义与双击激活，同时不干扰轨道层连续拖拽
                        .semantics(mergeDescendants = true) {
                            role = Role.Tab
                            semanticsSelected = isAccessibilitySelected
                            contentDescription = label
                            onClick(label = label) {
                                onSelect(index)
                                true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = textColor,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isVisualSelected) FontWeight.ExtraBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .graphicsLayer {
                                val s = labelScaleState.value
                                scaleX = s
                                scaleY = s
                            },
                    )
                }
            }
        }
    }
}

/**
 * 顶部磨玻璃胶囊分页切换专用过渡容器（全应用 4 个带顶部分页的页面统一复用）：
 * - 采用清晰可感知的“先淡出微移 -> 后交错淡入轻弹”动效，滑动方向严格与顶部胶囊滑块移动方向一致；
 * - 解决原先 180ms Crossfade 同色调卡片叠加过快导致肉眼几乎看不出淡入淡出的问题。
 */
@Composable
fun CapsuleTabTransitionContainer(
    targetTab: Int,
    modifier: Modifier = Modifier,
    label: String = "capsuleTabTransition",
    content: @Composable (Int) -> Unit,
) {
    AnimatedContent(
        targetState = targetTab,
        modifier = modifier,
        label = label,
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            val enter = fadeIn(
                animationSpec = PhoneSpaceMotion.effectsDefault(),
            ) + slideInHorizontally(
                animationSpec = PhoneSpaceMotion.spatialDefault(),
            ) { fullWidth ->
                direction * (fullWidth / 14)
            }
            val exit = fadeOut(
                animationSpec = PhoneSpaceMotion.effectsFast(),
            ) + slideOutHorizontally(
                animationSpec = PhoneSpaceMotion.spatialFast(),
            ) { fullWidth ->
                -direction * (fullWidth / 18)
            }
            (enter togetherWith exit).using(SizeTransform(clip = true))
        },
    ) { activeTab ->
        content(activeTab)
    }
}

/**
 * 统一胶囊筛选芯片（替代默认发蓝的 Material FilterChip）：
 * - 32dp 统一胶囊圆角；
 * - 选中态采用中性微灰底色 + 细边 + 加黑加粗字体，与底部/顶部分页胶囊规范完全一致。
 */
@Composable
fun CapsuleFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val extColors = LocalPhoneSpaceColors.current
    val capsuleShape = RoundedCornerShape(PhoneSpaceCornerRadius.full)
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = rememberPhoneSpaceHaptics()
    val bgColor by animateColorAsState(
        targetValue = if (selected) extColors.capsuleSelectedBg else MaterialTheme.colorScheme.surface,
        animationSpec = PhoneSpaceMotion.effectsFast(),
        label = "capsuleChipBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) extColors.capsuleSelectedBorder else extColors.cardBorderHairline,
        animationSpec = PhoneSpaceMotion.effectsFast(),
        label = "capsuleChipBorder",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) extColors.capsuleSelectedInk else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = PhoneSpaceMotion.effectsFast(),
        label = "capsuleChipText",
    )

    Surface(
        modifier = modifier
            .heightIn(min = 36.dp)
            .tactilePressScale(interactionSource = interactionSource)
            .clip(capsuleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = {
                    haptics.tapTick()
                    onClick()
                },
            ),
        shape = capsuleShape,
        color = bgColor,
        border = BorderStroke(0.8.dp, borderColor),
    ) {
        Box(
            // 水平 16dp / 垂直 7dp（宽高留白比 2.29x），让胶囊标签更舒展
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = textColor,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 全应用统一的右上角「设置与隐私」齿轮入口按钮，缺少核心扫描权限时显示醒目红点。
 */
@Composable
fun SettingsEntryButton(
    hasAlert: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.TopEnd,
    ) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = "设置与隐私",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (hasAlert) {
            Box(
                modifier = Modifier
                    .padding(top = 9.dp, end = 9.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error),
            )
        }
    }
}

/**
 * 统一页面顶部标题栏：保证最小 52dp 高度、左标题副标题（可单行省略）、右侧动作槽位。
 */
@Composable
fun PageHeaderBar(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    subtitleLeadingDotColor: Color? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (navigationIcon != null) {
            navigationIcon()
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (subtitleLeadingDotColor != null) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(subtitleLeadingDotColor),
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

/**
 * 统一节标题栏：保证上方间距（20dp）大于下方间距（8dp），建立清晰浏览节奏。
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    subtitle: String? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = PhoneSpaceSpacing.sectionTop, bottom = PhoneSpaceSpacing.sectionBottom),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (trailingContent != null) {
                trailingContent()
            } else if (trailingText != null) {
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 触觉微按压缩放修饰符（Tactile Micro-Press）：
 * 按下时整体弹性微缩至 [pressedScale]（默认 0.97f），松手后顺滑回弹，赋予卡片与胶囊按钮真实物理手感。
 */
@Composable
fun Modifier.tactilePressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f,
    enabled: Boolean = true,
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    // 仅在 graphicsLayer 闭包内读取 .value，避免按压缩放过程触发宿主重组
    val scaleState = animateFloatAsState(
        targetValue = if (enabled && isPressed) pressedScale else 1f,
        animationSpec = PhoneSpaceMotion.ExpressiveFast,
        label = "tactilePressScale",
    )
    return this.graphicsLayer {
        val scale = scaleState.value
        scaleX = scale
        scaleY = scale
    }
}

/**
 * 光学精瓷卡片容器：
 * - 浅色模式：在 [elevated] 为 true 时叠加极轻柔暖影与 0.8dp 发丝描边；
 * - 深色模式：零阴影，改用 1dp 发丝描边 + 顶部 1px 羽化折光高光条区分卡片边界；
 * - 传入 [onClick] 时自动绑定 [tactilePressScale] 微按压回弹手感。
 */
@Composable
fun PremiumCardSurface(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalPhoneSpaceColors.current.cardBorderHairline,
    elevated: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val extColors = LocalPhoneSpaceColors.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val interactionSource = remember { MutableInteractionSource() }

    val shadowModifier = if (!isDark && elevated) {
        Modifier.shadow(
            elevation = 6.dp,
            shape = shape,
            ambientColor = extColors.cardAmbientShadow,
            spotColor = extColors.cardContactShadow,
        )
    } else {
        Modifier
    }

    val topSpecularModifier = if (isDark) {
        Modifier.drawWithContent {
            drawContent()
            val strokePx = 1.dp.toPx()
            val insetPx = if (shape is CornerBasedShape) {
                maxOf(shape.topStart.toPx(size, this), shape.topEnd.toPx(size, this))
            } else {
                16.dp.toPx()
            }.coerceAtMost(size.width * 0.4f)
            val spanWidth = (size.width - insetPx * 2f).coerceAtLeast(0f)
            if (spanWidth > 1f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, extColors.cardTopSpecular, Color.Transparent),
                        startX = insetPx,
                        endX = insetPx + spanWidth,
                    ),
                    topLeft = Offset(insetPx, 0f),
                    size = Size(spanWidth, strokePx),
                )
            }
        }
    } else {
        Modifier
    }

    val borderStroke = BorderStroke(if (isDark) 1.dp else 0.8.dp, borderColor)

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier
                .tactilePressScale(interactionSource = interactionSource)
                .then(shadowModifier)
                .then(topSpecularModifier),
            shape = shape,
            color = containerColor,
            border = borderStroke,
            interactionSource = interactionSource,
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    } else {
        Surface(
            modifier = modifier
                .then(shadowModifier)
                .then(topSpecularModifier),
            shape = shape,
            color = containerColor,
            border = borderStroke,
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

/**
 * 统一小状态胶囊徽章，用于展示类别、权限状态、风险等级等短文本。
 * 支持可选极细发丝描边 [borderColor] 与前置小图标 [leadingIcon]（带图标时自动做左侧视觉补偿）。
 */
@Composable
fun StatusPillBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") pillShape: Boolean = false,
    borderColor: Color = contentColor.copy(alpha = 0.16f),
    leadingIcon: ImageVector? = null,
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(PhoneSpaceCornerRadius.full),
        border = if (borderColor == Color.Transparent) null else BorderStroke(0.8.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(
                start = if (leadingIcon != null) 8.dp else 10.dp,
                end = 10.dp,
                top = 4.dp,
                bottom = 4.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = text,
                color = contentColor,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 虚拟化连续分组列表项容器：
 * 在 LazyColumn 中自动为首项赋予顶部圆角、尾项赋予底部圆角，并通过单一 drawWithContent Pass 绘制
 * 连续外发丝描边、暗黑模式顶部高光与 16dp 缩进细分割线，既保留 LazyColumn 高性能回收，又呈现整块精瓷分组卡片质感。
 */
@Composable
fun GroupedListItemSurface(
    isFirst: Boolean,
    isLast: Boolean,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    val extColors = LocalPhoneSpaceColors.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val corner = PhoneSpaceCornerRadius.lg
    val shape = RoundedCornerShape(
        topStart = if (isFirst) corner else 0.dp,
        topEnd = if (isFirst) corner else 0.dp,
        bottomStart = if (isLast) corner else 0.dp,
        bottomEnd = if (isLast) corner else 0.dp,
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()

                val strokePx = (if (isDark) 1.dp else 0.8.dp).toPx()
                val halfStroke = strokePx / 2f
                val radiusPx = corner.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
                val borderColor = extColors.cardBorderHairline

                // 根据单项/首项/中间项/尾项绘制连续外框发丝描边，保证 LazyColumn 滚入滚出时无缝衔接
                when {
                    isFirst && isLast -> {
                        val innerRadius = (radiusPx - halfStroke).coerceAtLeast(0f)
                        drawRoundRect(
                            color = borderColor,
                            topLeft = Offset(halfStroke, halfStroke),
                            size = Size(
                                width = (size.width - strokePx).coerceAtLeast(0f),
                                height = (size.height - strokePx).coerceAtLeast(0f),
                            ),
                            cornerRadius = CornerRadius(innerRadius, innerRadius),
                            style = Stroke(width = strokePx),
                        )
                    }

                    isFirst -> {
                        val topOutline = Path().apply {
                            moveTo(halfStroke, size.height)
                            lineTo(halfStroke, radiusPx)
                            arcTo(
                                rect = Rect(
                                    left = halfStroke,
                                    top = halfStroke,
                                    right = radiusPx * 2f - halfStroke,
                                    bottom = radiusPx * 2f - halfStroke,
                                ),
                                startAngleDegrees = 180f,
                                sweepAngleDegrees = 90f,
                                forceMoveTo = false,
                            )
                            lineTo(size.width - radiusPx, halfStroke)
                            arcTo(
                                rect = Rect(
                                    left = size.width - radiusPx * 2f + halfStroke,
                                    top = halfStroke,
                                    right = size.width - halfStroke,
                                    bottom = radiusPx * 2f - halfStroke,
                                ),
                                startAngleDegrees = 270f,
                                sweepAngleDegrees = 90f,
                                forceMoveTo = false,
                            )
                            lineTo(size.width - halfStroke, size.height)
                        }
                        drawPath(
                            path = topOutline,
                            color = borderColor,
                            style = Stroke(width = strokePx),
                        )
                    }

                    isLast -> {
                        val bottomOutline = Path().apply {
                            moveTo(size.width - halfStroke, 0f)
                            lineTo(size.width - halfStroke, size.height - radiusPx)
                            arcTo(
                                rect = Rect(
                                    left = size.width - radiusPx * 2f + halfStroke,
                                    top = size.height - radiusPx * 2f + halfStroke,
                                    right = size.width - halfStroke,
                                    bottom = size.height - halfStroke,
                                ),
                                startAngleDegrees = 0f,
                                sweepAngleDegrees = 90f,
                                forceMoveTo = false,
                            )
                            lineTo(radiusPx, size.height - halfStroke)
                            arcTo(
                                rect = Rect(
                                    left = halfStroke,
                                    top = size.height - radiusPx * 2f + halfStroke,
                                    right = radiusPx * 2f - halfStroke,
                                    bottom = size.height - halfStroke,
                                ),
                                startAngleDegrees = 90f,
                                sweepAngleDegrees = 90f,
                                forceMoveTo = false,
                            )
                            lineTo(halfStroke, 0f)
                        }
                        drawPath(
                            path = bottomOutline,
                            color = borderColor,
                            style = Stroke(width = strokePx),
                        )
                    }

                    else -> {
                        drawLine(
                            color = borderColor,
                            start = Offset(halfStroke, 0f),
                            end = Offset(halfStroke, size.height),
                            strokeWidth = strokePx,
                        )
                        drawLine(
                            color = borderColor,
                            start = Offset(size.width - halfStroke, 0f),
                            end = Offset(size.width - halfStroke, size.height),
                            strokeWidth = strokePx,
                        )
                    }
                }

                // 非首项顶部绘制 16dp 缩进发丝分割线，避免额外 HorizontalDivider 节点与双线重叠
                if (!isFirst) {
                    val dividerInset = 16.dp.toPx()
                    if (size.width > dividerInset * 2f) {
                        drawLine(
                            color = extColors.dividerHairline,
                            start = Offset(dividerInset, halfStroke),
                            end = Offset(size.width - dividerInset, halfStroke),
                            strokeWidth = 0.8.dp.toPx(),
                        )
                    }
                }

                // 深色模式下为分组首项顶部补画 1px 水平羽化高光边
                if (isFirst && isDark) {
                    val specularSpan = (size.width - radiusPx * 2f).coerceAtLeast(0f)
                    if (specularSpan > 1f) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, extColors.cardTopSpecular, Color.Transparent),
                                startX = radiusPx,
                                endX = radiusPx + specularSpan,
                            ),
                            topLeft = Offset(radiusPx, 0f),
                            size = Size(specularSpan, 1.dp.toPx()),
                        )
                    }
                }
            },
        shape = shape,
        color = containerColor,
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

/**
 * 统一搜索框组件：
 * - 带搜索图标与一键清空按钮（48dp 触控热区）；
 * - 支持软键盘“搜索”动作直接收起焦点与键盘；
 * - 统一全圆胶囊外框与温润瓷白填充色。
 */
@Composable
fun SearchInputField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val extColors = LocalPhoneSpaceColors.current
    val pillShape = RoundedCornerShape(PhoneSpaceCornerRadius.full)
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = "清空搜索",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        shape = pillShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedBorderColor = extColors.cardBorderHairline,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * 现代呼吸动画骨架加载卡（Skeleton Screen），替代生硬的空白与纯文字等待提示。
 */
@Composable
fun SkeletonLoadingCard(
    message: String,
    modifier: Modifier = Modifier,
    rowCount: Int = 3,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "skeleton")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeletonAlpha",
    )
    val barColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)

    PremiumCardSurface(
        modifier = modifier.fillMaxWidth(),
        elevated = false,
    ) {
        Column(
            modifier = Modifier.padding(PhoneSpaceSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            repeat(rowCount) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(barColor),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .height(14.dp)
                                .fillMaxWidth(0.68f)
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(barColor),
                        )
                        Box(
                            modifier = Modifier
                                .height(10.dp)
                                .fillMaxWidth(0.42f)
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(barColor),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 统一空状态 / 错误 / 提醒反馈卡片：
 * 带语义图标、主标题、辅助说明及可选行动按钮，告别零散的纯文本 Error 行。
 */
@Composable
fun FeedbackStateCard(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isError: Boolean = false,
    isWarning: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val extColors = LocalPhoneSpaceColors.current
    val containerColor = when {
        isError -> MaterialTheme.colorScheme.errorContainer
        isWarning -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when {
        isError -> MaterialTheme.colorScheme.onErrorContainer
        isWarning -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        isError -> MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
        isWarning -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
        else -> extColors.cardBorderHairline
    }

    PremiumCardSurface(
        modifier = modifier.fillMaxWidth(),
        containerColor = containerColor,
        borderColor = borderColor,
        elevated = false,
    ) {
        Column(
            modifier = Modifier.padding(PhoneSpaceSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = contentColor,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.88f),
            )
            if (actionLabel != null && onAction != null) {
                val actionInteractionSource = remember { MutableInteractionSource() }
                // 嵌套在 16dp 圆角卡片内部：按钮采用 12dp 矩形圆角，避免大胶囊按钮硬顶卡片边角
                OutlinedButton(
                    onClick = onAction,
                    shape = MaterialTheme.shapes.medium,
                    interactionSource = actionInteractionSource,
                    modifier = Modifier
                        .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                        .tactilePressScale(interactionSource = actionInteractionSource),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

/**
 * 动态读取设备底部物理屏幕圆角并计算底部悬浮卡片/浮条的同心圆角（Android 12+ API 31+）：
 * - R_float = max(R_screen - horizontalMargin, fallback)；
 * - 若系统版本 < 31 或直角屏幕（R_screen < 12dp），安全降级为 fallback (24dp)。
 */
@Composable
fun rememberFloatingBottomCornerRadius(
    horizontalMargin: Dp = 16.dp,
    fallback: Dp = PhoneSpaceCornerRadius.xxl,
): Dp {
    val view = LocalView.current
    val density = LocalDensity.current
    return remember(view, density, horizontalMargin, fallback) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val insets = view.rootWindowInsets
            val px = insets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius
                ?: insets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius
                ?: 0
            if (px > 0) {
                val screenCornerDp = with(density) { px.toDp() }
                if (screenCornerDp < 12.dp) fallback else maxOf(screenCornerDp - horizontalMargin, fallback)
            } else {
                fallback
            }
        } else {
            fallback
        }
    }
}

/**
 * 统一反色底部浮动操作汇总条（如“已选 N 项 · 可释放 X MB + 安全清理”）：
 * 使用 inverseSurface / inverseOnSurface / inversePrimary 确保明暗主题下都清晰醒目且自带进出场动效，
 * 浮条外圆角自动匹配设备物理屏幕圆角，内部按钮通过同心圆角公式严密对齐。
 */
@Composable
fun FloatingActionSummaryBar(
    visible: Boolean,
    primaryText: String,
    secondaryText: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
    actionIcon: ImageVector? = null,
    isDestructiveAction: Boolean = true,
) {
    val barRadius = rememberFloatingBottomCornerRadius(
        horizontalMargin = 16.dp,
        fallback = PhoneSpaceCornerRadius.xxl,
    )
    val barShape = RoundedCornerShape(barRadius)
    val innerBtnShape = RoundedCornerShape(PhoneSpaceCornerRadius.concentric(barRadius, 10.dp))

    val extColors = LocalPhoneSpaceColors.current
    val actionInteractionSource = remember { MutableInteractionSource() }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(
            expandFrom = Alignment.Bottom,
            animationSpec = PhoneSpaceMotion.spatialDefault(),
        ) + fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault()),
        exit = shrinkVertically(
            shrinkTowards = Alignment.Bottom,
            animationSpec = PhoneSpaceMotion.spatialFast(),
        ) + fadeOut(animationSpec = PhoneSpaceMotion.effectsFast()),
        modifier = modifier,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.inverseSurface,
            shape = barShape,
            shadowElevation = PhoneSpaceElevation.floating,
            border = BorderStroke(0.8.dp, extColors.cardBorderHairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = primaryText,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = secondaryText,
                        color = MaterialTheme.colorScheme.inversePrimary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    colors = if (isDestructiveAction) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    shape = innerBtnShape,
                    interactionSource = actionInteractionSource,
                    onClick = onActionClick,
                    modifier = Modifier
                        .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                        .tactilePressScale(interactionSource = actionInteractionSource),
                ) {
                    if (actionIcon != null) {
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(actionLabel)
                }
            }
        }
    }
}
