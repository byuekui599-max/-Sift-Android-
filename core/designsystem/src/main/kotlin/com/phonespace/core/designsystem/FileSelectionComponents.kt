package com.phonespace.core.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected as semanticsSelected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phonespace.core.common.StorageSizeFormatter

/**
 * 底部多选操作胶囊所需的配置模型。
 *
 * 通过 [ownerId] 标识当前接管底栏的页面/子视图，避免多页过渡动画期间旧页面销毁误清新页面的多选栏。
 */
@Immutable
data class FileSelectionBarConfig(
    val ownerId: String,
    val selectedCount: Int,
    val canShare: Boolean,
    val canDelete: Boolean,
    val onCancel: () -> Unit,
    val onShare: () -> Unit,
    val onDelete: () -> Unit,
)

/**
 * 底部多选操作栏宿主状态：由 MainActivity 持有并下发给「目录透视」与「找文件」页。
 * 当 [activeConfig] 不为空时，主壳底部悬浮菜单胶囊会整体快速左滑，切出「取消（标红）/ 转发 / 删除」胶囊。
 */
@Stable
class FileSelectionBarHostState {
    var activeConfig by mutableStateOf<FileSelectionBarConfig?>(null)
        private set

    val isActive: Boolean
        get() = activeConfig != null

    /** 更新或激活当前界面的底部操作胶囊配置 */
    fun update(config: FileSelectionBarConfig) {
        activeConfig = config
    }

    /** 仅当当前持有者与 [ownerId] 匹配时才清理，防止页面切换过渡期竞态误清 */
    fun clearIfOwner(ownerId: String) {
        if (activeConfig?.ownerId == ownerId) {
            activeConfig = null
        }
    }

    /** 强制退出多选操作栏（例如切离主 Tab、进入设置或进入沉浸划卡时） */
    fun clear() {
        activeConfig = null
    }
}

/**
 * 朱红圆形勾选框：
 * - 未选中：呈现克制的中性细描边圆框；
 * - 选中：朱红实心圆以弹性阻尼由圆心绽放，随后白色对勾沿折线路径优雅一笔描出。
 */
@Composable
fun VermilionCheckCircle(
    checked: Boolean,
    modifier: Modifier = Modifier,
) {
    val extColors = LocalPhoneSpaceColors.current
    // 勾选圆填充使用灵动/快速空间弹簧，路径描边使用临界阻尼效果弹簧（0% 过冲）且仅在 Canvas 绘制期读取 .value
    val fillScaleState = animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (checked) PhoneSpaceMotion.ExpressiveFast else PhoneSpaceMotion.SpatialFast,
        label = "vermilionFillScale",
    )
    val checkProgressState = animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (checked) PhoneSpaceMotion.EffectsDefault else PhoneSpaceMotion.EffectsFast,
        label = "vermilionCheckProgress",
    )

    val fullCheckPath = remember { Path() }
    val drawnCheckPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }

    Canvas(
        modifier = modifier
            .size(24.dp)
            .semantics { semanticsSelected = checked },
    ) {
        val fillScale = fillScaleState.value
        val checkProgress = checkProgressState.value
        val radius = size.minDimension / 2f
        val ringStroke = 1.8.dp.toPx()

        // 外层空心圆框：仅在未完全填充前可见，避免抗锯齿边缘透出底边
        if (fillScale < 0.99f) {
            drawCircle(
                color = extColors.selectionCircleBorder,
                radius = radius - ringStroke / 2f,
                style = Stroke(width = ringStroke),
            )
        }

        // 朱红色实心底圆：弹性绽放
        if (fillScale > 0.01f) {
            drawCircle(
                color = extColors.selectionVermilion,
                radius = radius * fillScale,
            )
        }

        // 白色对勾路径：按长度比例丝滑描出
        if (checkProgress > 0.01f) {
            val w = size.width
            val h = size.height
            fullCheckPath.reset()
            fullCheckPath.moveTo(w * 0.27f, h * 0.52f)
            fullCheckPath.lineTo(w * 0.44f, h * 0.69f)
            fullCheckPath.lineTo(w * 0.74f, h * 0.34f)

            pathMeasure.setPath(fullCheckPath, forceClosed = false)
            drawnCheckPath.reset()
            pathMeasure.getSegment(
                startDistance = 0f,
                stopDistance = pathMeasure.length * checkProgress.coerceIn(0f, 1f),
                destination = drawnCheckPath,
                startWithMoveTo = true,
            )

            drawPath(
                path = drawnCheckPath,
                color = extColors.onSelectionVermilion,
                style = Stroke(
                    width = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

/**
 * 多选模式下的文件行形变动画样式：
 * - [SLIDE_LEFT_COMPACT]：左侧导引与副标题向左滑出折叠，呈「文件名 + 体积 + 朱红圆框」紧凑一行（用于目录透视）；
 * - [SLIDE_SIZE_RIGHT_POP_CIRCLE]：保留照片/视频封面与副标题，“1.0 MB”体积向右滑出淡出并在原位弹性弹出朱红圆框（用于找文件与第三方选文件）。
 */
enum class FileSelectionRowStyle {
    SLIDE_LEFT_COMPACT,
    SLIDE_SIZE_RIGHT_POP_CIRCLE,
}

/**
 * 支持“点击打开 / 长按多选”的统一文件行组件：
 * 根据 [selectionStyle] 支持两种优雅交互动效：
 * 1. [FileSelectionRowStyle.SLIDE_LEFT_COMPACT]：进入多选后隐藏左侧徽标与下方辅助信息并整体左移紧凑展示；
 * 2. [FileSelectionRowStyle.SLIDE_SIZE_RIGHT_POP_CIRCLE]：保留封面与路径信息，“1.0 MB”体积向右滑出，同时朱红圆框在右侧弹性弹出。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SelectableFileCardRow(
    fileName: String,
    sizeText: String,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectionStyle: FileSelectionRowStyle = FileSelectionRowStyle.SLIDE_LEFT_COMPACT,
    sizeColor: Color = MaterialTheme.colorScheme.primary,
    normalLeading: (@Composable () -> Unit)? = null,
    normalSubtitle: (@Composable () -> Unit)? = null,
) {
    val extColors = LocalPhoneSpaceColors.current
    val haptics = rememberPhoneSpaceHaptics()
    val rowHighlightColor by animateColorAsState(
        targetValue = if (selectionMode && selected) extColors.selectionRowHighlight else Color.Transparent,
        animationSpec = PhoneSpaceMotion.effectsFast(),
        label = "selectableRowHighlight",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clipToBounds()
            .background(rowHighlightColor)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptics.thresholdActivate()
                    onLongClick()
                },
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (normalLeading != null) {
            if (selectionStyle == FileSelectionRowStyle.SLIDE_SIZE_RIGHT_POP_CIRCLE) {
                // 找文件页保留视频封面、照片缩略图与分类图标，方便多选时直观辨认文件
                normalLeading()
                Spacer(modifier = Modifier.width(10.dp))
            } else {
                // 目录透视将左侧标签与间距一同放进 AnimatedVisibility，左滑收起时完全归零不留多余空白
                AnimatedVisibility(
                    visible = !selectionMode,
                    enter = expandHorizontally(
                        expandFrom = Alignment.End,
                        animationSpec = PhoneSpaceMotion.spatialDefault(),
                    ) + slideInHorizontally(
                        animationSpec = PhoneSpaceMotion.spatialDefault(),
                    ) { -it / 2 } + fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault()),
                    exit = shrinkHorizontally(
                        shrinkTowards = Alignment.Start,
                        animationSpec = PhoneSpaceMotion.spatialFast(),
                    ) + slideOutHorizontally(
                        animationSpec = PhoneSpaceMotion.spatialFast(),
                    ) { -it } + fadeOut(animationSpec = PhoneSpaceMotion.effectsFast()),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        normalLeading()
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = fileName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (normalSubtitle != null) {
                if (selectionStyle == FileSelectionRowStyle.SLIDE_SIZE_RIGHT_POP_CIRCLE) {
                    normalSubtitle()
                } else {
                    AnimatedVisibility(
                        visible = !selectionMode,
                        enter = expandVertically(
                            expandFrom = Alignment.Top,
                            animationSpec = PhoneSpaceMotion.spatialDefault(),
                        ) + fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault()),
                        exit = shrinkVertically(
                            shrinkTowards = Alignment.Top,
                            animationSpec = PhoneSpaceMotion.spatialFast(),
                        ) + fadeOut(animationSpec = PhoneSpaceMotion.effectsFast()),
                    ) {
                        normalSubtitle()
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        if (selectionStyle == FileSelectionRowStyle.SLIDE_SIZE_RIGHT_POP_CIRCLE) {
            // 找文件页多选动效：体积标签向右滑出，同时朱红圆框在原位弹性弹出
            AnimatedContent(
                targetState = selectionMode,
                contentAlignment = Alignment.CenterEnd,
                label = "sizeToCheckSwap",
                transitionSpec = {
                    val transition = if (targetState) {
                        val enter = scaleIn(
                            initialScale = 0.35f,
                            animationSpec = PhoneSpaceMotion.ExpressiveFast,
                        ) + fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault())
                        val exit = slideOutHorizontally(
                            animationSpec = PhoneSpaceMotion.spatialFast(),
                        ) { w -> w + w / 2 } + fadeOut(animationSpec = PhoneSpaceMotion.effectsFast())
                        enter togetherWith exit
                    } else {
                        val enter = slideInHorizontally(
                            animationSpec = PhoneSpaceMotion.spatialDefault(),
                        ) { w -> w + w / 2 } + fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault())
                        val exit = scaleOut(
                            targetScale = 0.35f,
                            animationSpec = PhoneSpaceMotion.EffectsFast,
                        ) + fadeOut(animationSpec = PhoneSpaceMotion.effectsFast())
                        enter togetherWith exit
                    }
                    transition.using(SizeTransform(clip = false))
                },
            ) { inSelection ->
                if (inSelection) {
                    Box(
                        modifier = Modifier.padding(start = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        VermilionCheckCircle(checked = selected)
                    }
                } else {
                    Text(
                        text = sizeText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = sizeColor,
                        maxLines = 1,
                    )
                }
            }
        } else {
            Text(
                text = sizeText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = sizeColor,
                maxLines = 1,
            )

            // 右侧朱红圆框随多选态从右侧顺滑切入，退出时优雅向右收起
            AnimatedVisibility(
                visible = selectionMode,
                enter = expandHorizontally(
                    expandFrom = Alignment.Start,
                    animationSpec = PhoneSpaceMotion.spatialDefault(),
                ) + slideInHorizontally(
                    animationSpec = PhoneSpaceMotion.spatialDefault(),
                ) { it / 2 } + fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault()),
                exit = shrinkHorizontally(
                    shrinkTowards = Alignment.End,
                    animationSpec = PhoneSpaceMotion.spatialFast(),
                ) + slideOutHorizontally(
                    animationSpec = PhoneSpaceMotion.spatialFast(),
                ) { it / 2 } + fadeOut(animationSpec = PhoneSpaceMotion.effectsFast()),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(12.dp))
                    VermilionCheckCircle(checked = selected)
                }
            }
        }
    }
}

/**
 * 底部磨玻璃多选操作胶囊（与 [FrostedCapsuleBottomBar] 保持完全统一的尺寸、材质与高光折光条）：
 * 左侧「取消（标红）」 · 中间「转发」 · 右侧「删除」。
 */
@Composable
fun FrostedFileSelectionActionBar(
    config: FileSelectionBarConfig,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val extColors = LocalPhoneSpaceColors.current
    val glassBgBrush = Brush.verticalGradient(
        colors = listOf(extColors.glassBgStart, extColors.glassBgEnd),
    )
    val glassBorderBrush = Brush.verticalGradient(
        colors = listOf(extColors.glassBorderStart, extColors.glassBorderEnd),
    )
    val outerRadius = 32.dp
    val capsuleShape = RoundedCornerShape(outerRadius)
    val innerSlotShape = RoundedCornerShape(PhoneSpaceCornerRadius.concentric(outerRadius, 4.dp))

    Box(
        modifier = modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .height(64.dp)
            .shadow(
                elevation = 14.dp,
                shape = capsuleShape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0f else 0.06f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0f else 0.10f),
            )
            .clip(capsuleShape)
            .background(glassBgBrush)
            .border(width = 1.dp, brush = glassBorderBrush, shape = capsuleShape),
    ) {
        // 顶部 1dp 磨玻璃折射高光条：两端水平羽化，过渡更自然
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .height(1.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, extColors.glassSpecular, Color.Transparent),
                    ),
                ),
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectionActionSlot(
                icon = Icons.Rounded.Close,
                label = "取消",
                tint = extColors.selectionVermilion,
                enabled = true,
                shape = innerSlotShape,
                onClick = config.onCancel,
                modifier = Modifier.weight(1f),
            )
            SelectionActionSlot(
                icon = Icons.Rounded.Share,
                label = "转发",
                tint = extColors.capsuleSelectedInk,
                enabled = config.canShare,
                shape = innerSlotShape,
                onClick = config.onShare,
                modifier = Modifier.weight(1f),
            )
            SelectionActionSlot(
                icon = Icons.Rounded.Delete,
                label = "删除",
                tint = extColors.capsuleSelectedInk,
                enabled = config.canDelete,
                shape = innerSlotShape,
                onClick = config.onDelete,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SelectionActionSlot(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = rememberPhoneSpaceHaptics()
    val contentAlphaState = animateFloatAsState(
        targetValue = if (enabled) 1f else 0.36f,
        animationSpec = PhoneSpaceMotion.EffectsFast,
        label = "selectionSlotAlpha",
    )

    Column(
        modifier = modifier
            .fillMaxHeight()
            .tactilePressScale(interactionSource = interactionSource, enabled = enabled)
            .clip(shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptics.tapTick()
                    onClick()
                },
            )
            .graphicsLayer { alpha = contentAlphaState.value },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = tint,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}

/**
 * 第三方选文件多选态底部确认胶囊（仅在多选模式下优雅浮现）：
 * 呈悬浮磨玻璃胶囊外观，核心文案为醒目的「OK」，右侧附带朱红色已选数量徽章。
 */
@Composable
fun FrostedPickerOkCapsule(
    selectedCount: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val extColors = LocalPhoneSpaceColors.current
    val glassBgBrush = Brush.verticalGradient(
        colors = listOf(extColors.glassBgStart, extColors.glassBgEnd),
    )
    val glassBorderBrush = Brush.verticalGradient(
        colors = listOf(extColors.glassBorderStart, extColors.glassBorderEnd),
    )
    val capsuleShape = RoundedCornerShape(PhoneSpaceCornerRadius.full)
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = rememberPhoneSpaceHaptics()
    val actionEnabled = enabled && selectedCount > 0
    val contentAlphaState = animateFloatAsState(
        targetValue = if (actionEnabled) 1f else 0.48f,
        animationSpec = PhoneSpaceMotion.EffectsFast,
        label = "pickerOkAlpha",
    )

    Box(
        modifier = modifier
            .widthIn(min = 168.dp, max = 232.dp)
            .height(56.dp)
            .tactilePressScale(interactionSource = interactionSource, enabled = actionEnabled)
            .shadow(
                elevation = 14.dp,
                shape = capsuleShape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0f else 0.06f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0f else 0.10f),
            )
            .clip(capsuleShape)
            .background(glassBgBrush)
            .border(width = 1.dp, brush = glassBorderBrush, shape = capsuleShape)
            .clickable(
                enabled = actionEnabled,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = {
                    haptics.confirm()
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        // 顶部 1dp 磨玻璃折射高光条：两端水平羽化，模拟真实玻璃边缘漫反射
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .height(1.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, extColors.glassSpecular, Color.Transparent),
                    ),
                ),
        )

        Row(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .graphicsLayer { alpha = contentAlphaState.value },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "OK",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = extColors.capsuleSelectedInk,
            )
            if (selectedCount > 0) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 24.dp)
                        .widthIn(min = 24.dp)
                        .clip(CircleShape)
                        .background(extColors.selectionVermilion)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = selectedCount,
                        transitionSpec = {
                            (fadeIn(PhoneSpaceMotion.effectsDefault()) +
                                scaleIn(initialScale = 0.8f, animationSpec = PhoneSpaceMotion.ExpressiveFast)) togetherWith
                                (fadeOut(PhoneSpaceMotion.effectsFast()) +
                                    scaleOut(targetScale = 0.8f, animationSpec = PhoneSpaceMotion.EffectsFast))
                        },
                        label = "pickerOkCountBadge",
                    ) { count ->
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = extColors.onSelectionVermilion,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 公共文件永久删除二次强确认弹窗：
 * 明确告知待删文件个数、预计释放的手机空间，以及“不进回收站且不可恢复”红线提示。
 */
@Composable
fun PermanentDeleteFilesConfirmDialog(
    fileCount: Int,
    totalBytes: Long,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("确认永久删除选中文件？") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "即将删除选中的 $fileCount 个文件，预计释放 ${StorageSizeFormatter.format(totalBytes)} 手机空间。",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "注意：文件将从公共存储直接永久删除（不进入回收站，删除后无法还原）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium,
                )
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shape = MaterialTheme.shapes.medium,
                onClick = onConfirm,
            ) {
                Text("确认删除")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
