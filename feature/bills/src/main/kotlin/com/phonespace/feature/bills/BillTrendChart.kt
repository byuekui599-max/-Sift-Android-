package com.phonespace.feature.bills

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.BillTrendPoint
import com.phonespace.core.designsystem.LocalPhoneSpaceColors
import com.phonespace.core.designsystem.PhoneSpaceMotion
import com.phonespace.core.designsystem.PhoneSpaceSpacing
import com.phonespace.core.designsystem.PremiumCardSurface
import com.phonespace.core.designsystem.rememberPhoneSpaceHaptics
import kotlin.math.abs

/**
 * 自绘 Compose Canvas 账单周期趋势对比柱状图（设计系统统一版）：
 * - 零轴上方（primary）代表当期多占了空间，零轴下方（secondary）代表净腾出了空间；
 * - 选中柱子带柔和纵向高亮背板，底部采用精简圆点图例与可点击切换提示，完整适配明暗主题。
 */
@Composable
fun BillTrendChart(
    points: List<BillTrendPoint>,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) return

    var selectedIndex by remember(points) { mutableIntStateOf(points.lastIndex) }
    val safeIndex = selectedIndex.coerceIn(0, points.lastIndex)
    val selected = points[safeIndex]
    val maxAbsDelta = remember(points) {
        points.maxOfOrNull { abs(it.totalDeltaBytes) }?.coerceAtLeast(1L) ?: 1L
    }

    val extColors = LocalPhoneSpaceColors.current
    val haptics = rememberPhoneSpaceHaptics()
    // 选中列高亮背板：采用 55% primaryContainer，兼顾浅色温润石膏阶与深色暖炭可读性
    val highlightBackdrop = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    // 零轴虚线：基于主题 outline 轻降不透明度，确保刻度清晰且不喧宾夺主
    val axisColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.72f)
    // 正向涨占柱采用哑光黑曜石主色（primary），净腾出柱采用松绿色（secondary）
    val posSelectedColor = MaterialTheme.colorScheme.primary
    val posDimColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.34f)
    val negSelectedColor = MaterialTheme.colorScheme.secondary
    val negDimColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.36f)

    // 为每列维护高亮背板不透明度（EffectsFast 临界阻尼 0% 过冲），切换周期时柔和切亮/淡出
    val highlightAlphaStates = points.mapIndexed { idx, _ ->
        key(idx) {
            animateFloatAsState(
                targetValue = if (idx == safeIndex) 1f else 0f,
                animationSpec = PhoneSpaceMotion.EffectsFast,
                label = "billColumnHighlightAlpha_$idx",
            )
        }
    }
    // 为每根柱子维护平滑颜色过渡 State（effectsFast 0% 过冲），绘制时直接读取 .value
    val barColorStates = points.mapIndexed { idx, pt ->
        val isPositive = pt.totalDeltaBytes >= 0L
        val isSelected = idx == safeIndex
        val targetColor = when {
            isPositive && isSelected -> posSelectedColor
            isPositive -> posDimColor
            isSelected -> negSelectedColor
            else -> negDimColor
        }
        key(idx) {
            animateColorAsState(
                targetValue = targetColor,
                animationSpec = PhoneSpaceMotion.effectsFast(),
                label = "billBarColor_$idx",
            )
        }
    }
    // 右上角汇总变化字色也同步做 0% 过冲平滑渐变
    val headerDeltaColor by animateColorAsState(
        targetValue = if (selected.totalDeltaBytes < 0L) negSelectedColor else posSelectedColor,
        animationSpec = PhoneSpaceMotion.effectsFast(),
        label = "billHeaderDeltaColor",
    )

    // 趋势图外层升级为精瓷卡片（16dp 圆角、发丝描边、暗黑顶部高光）
    PremiumCardSurface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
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
                Column(modifier = Modifier.weight(1f)) {
                    Text("周期变化趋势", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${selected.label} · 期末已用 ${StorageSizeFormatter.format(selected.usedBytesAtEnd)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = StorageSizeFormatter.formatSignedDelta(selected.totalDeltaBytes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = headerDeltaColor,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .semantics {
                        contentDescription = "周期空间变化趋势柱状图，当前选中${selected.label}，变化${StorageSizeFormatter.formatSignedDelta(selected.totalDeltaBytes)}"
                    }
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            if (points.isNotEmpty() && size.width > 0) {
                                val slotW = size.width.toFloat() / points.size.toFloat()
                                val tapped = (offset.x / slotW).toInt().coerceIn(0, points.lastIndex)
                                // 点击柱子切换账单周期时触发轻快分段刻度反馈
                                haptics.segmentTick()
                                selectedIndex = tapped
                            }
                        }
                    },
            ) {
                val count = points.size
                val slotWidth = size.width / count.toFloat()
                val barWidth = (slotWidth * 0.44f).coerceIn(18f, 64f)
                val midY = size.height * 0.52f
                val maxHalfHeight = (size.height * 0.40f).coerceAtLeast(12f)

                val highlightCorner = 10.dp.toPx()
                // 按列绘制柔和淡入淡出的选中背板，避免多列同时叠加且保持零重组渲染
                highlightAlphaStates.forEachIndexed { idx, alphaState ->
                    val alphaFactor = alphaState.value
                    if (alphaFactor > 0.005f) {
                        drawRoundRect(
                            color = highlightBackdrop.copy(alpha = highlightBackdrop.alpha * alphaFactor),
                            topLeft = Offset(idx * slotWidth + 4f, 4f),
                            size = Size((slotWidth - 8f).coerceAtLeast(4f), (size.height - 8f).coerceAtLeast(4f)),
                            cornerRadius = CornerRadius(highlightCorner, highlightCorner),
                        )
                    }
                }

                drawLine(
                    color = axisColor,
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                )

                points.forEachIndexed { idx, pt ->
                    val centerX = idx * slotWidth + slotWidth / 2f
                    val ratio = (abs(pt.totalDeltaBytes).toDouble() / maxAbsDelta.toDouble())
                        .toFloat()
                        .coerceIn(0.08f, 1f)
                    val barH = ratio * maxHalfHeight
                    val isPositive = pt.totalDeltaBytes >= 0L
                    val barColor = barColorStates[idx].value

                    val topY = if (isPositive) midY - barH else midY
                    val barCorner = minOf(6.dp.toPx(), barWidth / 2f)
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(centerX - barWidth / 2f, topY),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(barCorner, barCorner),
                    )
                }
            }

            if (points.size <= 7) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    points.forEachIndexed { idx, pt ->
                        val isSelected = idx == safeIndex
                        val labelColor by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = PhoneSpaceMotion.effectsFast(),
                            label = "billXAxisLabelColor_$idx",
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = pt.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = labelColor,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = points.first().label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "当前：${selected.label}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = points.last().label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(posSelectedColor),
                    )
                    Text(
                        text = "上方：多占空间",
                        style = MaterialTheme.typography.labelSmall,
                        color = extColors.mutedInk,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(negSelectedColor),
                    )
                    Text(
                        text = "下方：净腾出空间（点柱子可切期）",
                        style = MaterialTheme.typography.labelSmall,
                        color = extColors.mutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
