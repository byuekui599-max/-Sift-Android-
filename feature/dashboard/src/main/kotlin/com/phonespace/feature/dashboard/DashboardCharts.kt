package com.phonespace.feature.dashboard

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.DirectoryEntry
import com.phonespace.core.contract.OwnershipNode
import com.phonespace.core.contract.StorageSegment
import com.phonespace.core.designsystem.FeedbackStateCard
import com.phonespace.core.designsystem.LocalPhoneSpaceColors
import com.phonespace.core.designsystem.PhoneSpaceCornerRadius
import com.phonespace.core.designsystem.PhoneSpaceExtendedColors
import com.phonespace.core.designsystem.PhoneSpaceMotion
import com.phonespace.core.designsystem.PremiumCardSurface
import com.phonespace.core.designsystem.StatusPillBadge
import com.phonespace.core.designsystem.rememberPhoneSpaceHaptics
import com.phonespace.core.designsystem.tactilePressScale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 为宏观占比分项分配统一设计系统色板色，确保色块条与明细行在明暗主题下都清晰高对比。
 */
internal fun segmentColorFor(
    segment: StorageSegment,
    extColors: PhoneSpaceExtendedColors,
): Color {
    return when {
        segment.id == "apps" || segment.isPrivateLocked -> extColors.segmentApps
        segment.id == "video" -> extColors.segmentVideo
        segment.id == "image" || segment.id == "pub_est" -> extColors.segmentImage
        segment.id == "other_pub" -> extColors.segmentOtherPublic
        segment.id == "trashed" -> extColors.segmentTrashed
        segment.id == "system_other" || segment.id == "sys_est" -> extColors.segmentSystemOther
        segment.id == "free" -> extColors.segmentFree
        else -> extColors.segmentDefault
    }
}

/**
 * 1. 自绘 Canvas 宏观占比色块条：
 * - 按各分项字节数比例横向切分，支持点击高亮对应分项；
 * - 为极小但非 0 的分项保底最小宽度（6dp），防止小分项在条形图里彻底“隐身”。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MacroStorageBarCanvas(
    segments: List<StorageSegment>,
    totalBytes: Long,
    selectedSegmentId: String?,
    onSelectSegment: (StorageSegment) -> Unit,
    modifier: Modifier = Modifier,
    showLegend: Boolean = false,
    onDarkSurface: Boolean = false,
) {
    val extColors = LocalPhoneSpaceColors.current
    // 获取统一触觉反馈控制器，在点选分段色块或图例胶囊时触发细腻刻度反馈
    val haptics = rememberPhoneSpaceHaptics()
    val visibleSegments = remember(segments) { segments.filter { it.sizeBytes > 0L } }
    val safeTotal = remember(visibleSegments, totalBytes) {
        val sum = visibleSegments.sumOf { it.sizeBytes }
        maxOf(1L, if (totalBytes > 0L) maxOf(totalBytes, sum) else sum)
    }
    // 为每个分段创建独立的透明度动画 State（EffectsFast 临界阻尼 0% 过冲），并在 Canvas 绘制阶段按需读取，避免每帧触发父组件重组
    val sliceAlphaStates = visibleSegments.associate { seg ->
        val isDimmed = selectedSegmentId != null && seg.id != selectedSegmentId
        key(seg.id) {
            seg.id to animateFloatAsState(
                targetValue = if (isDimmed) 0.50f else 1.0f,
                animationSpec = PhoneSpaceMotion.EffectsFast,
                label = "macroSliceAlpha_${seg.id}",
            )
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val density = LocalDensity.current
        val minSlicePx = with(density) { 6.dp.toPx() }
        val gapPx = with(density) { 1.5.dp.toPx() }
        val trackBg = if (onDarkSurface) extColors.heroOnSurface.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .clip(RoundedCornerShape(PhoneSpaceCornerRadius.full))
                .background(trackBg),
        ) {
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }

            // 计算每个色块在画布上的起止 X 坐标（先做保底宽度，再等比缩放适应总宽度）
            val slices = remember(visibleSegments, safeTotal, widthPx) {
                if (visibleSegments.isEmpty() || widthPx <= 0f) {
                    emptyList()
                } else {
                    val totalGap = gapPx * maxOf(0, visibleSegments.size - 1)
                    val availableWidth = maxOf(1f, widthPx - totalGap)
                    val rawWidths = visibleSegments.map { seg ->
                        val ratioWidth = (seg.sizeBytes.toDouble() / safeTotal.toDouble()).toFloat() * availableWidth
                        maxOf(minSlicePx, ratioWidth)
                    }
                    val sumRaw = rawWidths.sum().coerceAtLeast(1f)
                    val scale = availableWidth / sumRaw

                    var cursorX = 0f
                    visibleSegments.mapIndexed { idx, seg ->
                        val w = rawWidths[idx] * scale
                        val left = cursorX
                        cursorX += w + gapPx
                        Triple(seg, left, w)
                    }
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(slices) {
                        detectTapGestures { tapOffset ->
                            val hit = slices.firstOrNull { (_, left, width) ->
                                tapOffset.x in left..(left + width)
                            }
                            if (hit != null) {
                                haptics.segmentTick()
                                onSelectSegment(hit.first)
                            }
                        }
                    },
            ) {
                if (slices.isEmpty()) return@Canvas
                val sliceCornerPx = 3.dp.toPx()
                slices.forEach { (seg, left, width) ->
                    val baseColor = if (onDarkSurface && seg.id == "free") {
                        extColors.heroOnSurface.copy(alpha = 0.24f)
                    } else {
                        segmentColorFor(seg, extColors)
                    }
                    // 直接在绘制阶段读取透明系数 State，平滑柔淡未选中分段而不触发多余重组
                    val sliceAlphaFactor = sliceAlphaStates[seg.id]?.value ?: 1f
                    val finalColor = baseColor.copy(alpha = baseColor.alpha * sliceAlphaFactor)
                    val safeRadius = minOf(sliceCornerPx, width / 2f)
                    // 铺满完整轨道高度且不绘制黑白外框，选中态通过其余分段轻度柔淡区分
                    drawRoundRect(
                        color = finalColor,
                        topLeft = Offset(left, 0f),
                        size = Size(width, heightPx),
                        cornerRadius = CornerRadius(safeRadius, safeRadius),
                    )
                }
            }
        }

        if (showLegend && visibleSegments.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                visibleSegments.forEach { seg ->
                    val color = segmentColorFor(seg, extColors)
                    val pct = (seg.sizeBytes * 100.0 / safeTotal).coerceIn(0.0, 100.0)
                    val isSelected = seg.id == selectedSegmentId
                    val chipShape = RoundedCornerShape(PhoneSpaceCornerRadius.full)
                    val chipInteractionSource = remember { MutableInteractionSource() }
                    // 使用 EffectsFast（0% 过冲）平滑过渡图例胶囊的背景、描边与文字颜色
                    val chipBg by animateColorAsState(
                        targetValue = if (isSelected) extColors.capsuleSelectedBg else Color.Transparent,
                        animationSpec = PhoneSpaceMotion.effectsFast(),
                        label = "macroLegendBg_${seg.id}",
                    )
                    val chipBorderColor by animateColorAsState(
                        targetValue = if (isSelected) extColors.capsuleSelectedBorder else Color.Transparent,
                        animationSpec = PhoneSpaceMotion.effectsFast(),
                        label = "macroLegendBorder_${seg.id}",
                    )
                    val chipTextColor by animateColorAsState(
                        targetValue = if (isSelected) extColors.capsuleSelectedInk else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = PhoneSpaceMotion.effectsFast(),
                        label = "macroLegendText_${seg.id}",
                    )
                    // 图例选中态采用中性暖调胶囊填充与极细描边，配合触觉按压缩放
                    Row(
                        modifier = Modifier
                            .tactilePressScale(interactionSource = chipInteractionSource)
                            .clip(chipShape)
                            .background(chipBg)
                            .border(0.8.dp, chipBorderColor, chipShape)
                            .clickable(
                                interactionSource = chipInteractionSource,
                                indication = LocalIndication.current,
                            ) {
                                haptics.segmentTick()
                                onSelectSegment(seg)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(color),
                        )
                        Text(
                            text = "${seg.label} ${String.format("%.1f%%", pct)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = chipTextColor,
                        )
                    }
                }
            }
        }
    }
}

private data class FlattenedOwnershipRow(
    val node: OwnershipNode,
    val depth: Int,
)

private fun flattenOwnershipTree(
    node: OwnershipNode,
    depth: Int,
    out: MutableList<FlattenedOwnershipRow>,
) {
    out += FlattenedOwnershipRow(node = node, depth = depth)
    node.children.forEach { child ->
        flattenOwnershipTree(node = child, depth = depth + 1, out = out)
    }
}

/**
 * 2. 自绘 Canvas 连线 + 概念层“空间归属关系图”：
 * - 直接铺在页面画布上，避免外层套卡片导致的嵌套层级过重；
 * - 使用整框语义描边 + 浅底色 + Lock 图标与“受保护”徽章标明系统保护区，完整适配明暗主题。
 */
@Composable
fun OwnershipGraphView(
    root: OwnershipNode,
    totalBytes: Long,
    onNodeClick: (OwnershipNode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(root) {
        buildList { flattenOwnershipTree(root, depth = 0, out = this) }
    }
    if (rows.isEmpty()) return
    val extColors = LocalPhoneSpaceColors.current
    val haptics = rememberPhoneSpaceHaptics()
    val safeTotal = maxOf(1L, totalBytes)
    val ancestorLineColor = MaterialTheme.colorScheme.outline
    val normalLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    val lockedLineColor = MaterialTheme.colorScheme.error

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rows.forEach { row ->
            val node = row.node
            val ratio = (node.sizeBytes * 100.0 / safeTotal).coerceIn(0.0, 100.0)
            val lineColor = if (node.isPrivateLocked) lockedLineColor else normalLineColor

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (row.depth > 0) {
                    val indentWidth = (row.depth * 18).dp
                    Canvas(
                        modifier = Modifier
                            .width(indentWidth)
                            .fillMaxHeight(),
                    ) {
                        val stepPx = size.width / row.depth
                        for (lvl in 0 until row.depth - 1) {
                            val x = lvl * stepPx + stepPx * 0.5f
                            drawLine(
                                color = ancestorLineColor,
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = 2.2f,
                            )
                        }
                        val curX = (row.depth - 1) * stepPx + stepPx * 0.5f
                        val midY = size.height * 0.5f
                        drawLine(
                            color = lineColor,
                            start = Offset(curX, 0f),
                            end = Offset(curX, midY),
                            strokeWidth = 2.5f,
                        )
                        drawLine(
                            color = lineColor,
                            start = Offset(curX, midY),
                            end = Offset(size.width - 5f, midY),
                            strokeWidth = 2.5f,
                        )
                        drawCircle(
                            color = lineColor,
                            radius = 4.5f,
                            center = Offset(size.width - 5f, midY),
                        )
                    }
                }

                val isRoot = row.depth == 0
                val borderColor = when {
                    node.isPrivateLocked -> MaterialTheme.colorScheme.error.copy(alpha = 0.28f)
                    isRoot -> extColors.capsuleSelectedBorder
                    else -> extColors.cardBorderHairline
                }

                // 节点卡片收口为纯净宣纸瓷白底色 + 克制发丝描边，仅以锁定图标、徽章与微 tinted 描边表达受保护状态
                PremiumCardSurface(
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.large,
                    containerColor = MaterialTheme.colorScheme.surface,
                    borderColor = borderColor,
                    onClick = {
                        // 点击归属关系图节点触发清脆点击反馈
                        haptics.tapTick()
                        onNodeClick(node)
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (node.isPrivateLocked) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "系统锁定",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                                Text(
                                    text = node.label,
                                    style = if (isRoot) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (node.isPrivateLocked) {
                                    StatusPillBadge(
                                        text = "受保护",
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.24f),
                                    )
                                }
                            }
                            Text(
                                text = node.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = StorageSizeFormatter.format(node.sizeBytes),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (node.isPrivateLocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = String.format("%.1f%%", ratio),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 矩形树图单个输入块（既支持真实文件/目录条目，也支持折叠的“其余 N 项”汇总块）。
 */
data class TreemapTileInput(
    val id: String,
    val title: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
    val isCollapsedOthers: Boolean = false,
    val entry: DirectoryEntry? = null,
)

private data class TreemapRect(
    val tile: TreemapTileInput,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val color: Color,
)

/**
 * 递归二分面积切分算法：把条目按体积降序排列并不断在较长边切分，得到比例直观且不重叠的矩形区域。
 */
private fun computeTreemapRects(
    items: List<TreemapTileInput>,
    totalWidth: Float,
    totalHeight: Float,
    extColors: PhoneSpaceExtendedColors,
): List<TreemapRect> {
    if (items.isEmpty() || totalWidth <= 0f || totalHeight <= 0f) return emptyList()

    val sorted = items.sortedByDescending { maxOf(1L, it.sizeBytes) }
    val results = mutableListOf<TreemapRect>()
    val palette = extColors.treemapPalette

    fun split(
        slice: List<TreemapTileInput>,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        colorOffset: Int,
    ) {
        val w = right - left
        val h = bottom - top
        if (slice.isEmpty() || w <= 0f || h <= 0f) return

        if (slice.size == 1) {
            val tile = slice.first()
            val color = when {
                tile.isCollapsedOthers -> extColors.treemapOthers
                tile.entry?.isTrashed == true -> extColors.treemapTrashed
                !tile.isDirectory -> extColors.treemapFile
                else -> palette[colorOffset % palette.size]
            }
            results += TreemapRect(tile, left, top, w, h, color)
            return
        }

        val weights = slice.map { maxOf(1.0, it.sizeBytes.toDouble()) }
        val totalWeight = weights.sum().coerceAtLeast(1.0)
        val targetHalf = totalWeight / 2.0

        var acc = 0.0
        var splitIndex = 1
        var bestDiff = Double.MAX_VALUE
        for (i in 0 until slice.lastIndex) {
            acc += weights[i]
            val diff = abs(acc - targetHalf)
            if (diff <= bestDiff) {
                bestDiff = diff
                splitIndex = i + 1
            } else {
                break
            }
        }

        val firstGroup = slice.subList(0, splitIndex)
        val secondGroup = slice.subList(splitIndex, slice.size)
        val firstRatio = (firstGroup.sumOf { maxOf(1.0, it.sizeBytes.toDouble()) } / totalWeight)
            .toFloat()
            .coerceIn(0.08f, 0.92f)

        if (w >= h) {
            val midX = left + w * firstRatio
            split(firstGroup, left, top, midX, bottom, colorOffset)
            split(secondGroup, midX, top, right, bottom, colorOffset + splitIndex)
        } else {
            val midY = top + h * firstRatio
            split(firstGroup, left, top, right, midY, colorOffset)
            split(secondGroup, left, midY, right, bottom, colorOffset + splitIndex)
        }
    }

    split(sorted, 0f, 0f, totalWidth, totalHeight, 0)
    return results
}

/**
 * 3. 自绘 Compose Canvas 矩形树图（Treemap）：
 * - 按文件/目录体积面积铺满画布，一眼看出“哪个目录占大头”；
 * - 仅当矩形块足够大（>= 68dp × 40dp）时展示名称与大小，小块点击同样可触发下钻或展开。
 */
@Composable
fun DirectoryTreemapView(
    entries: List<DirectoryEntry>,
    collapsedOtherCount: Int,
    collapsedOtherBytes: Long,
    onEntryClick: (DirectoryEntry) -> Unit,
    onExpandCollapsed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extColors = LocalPhoneSpaceColors.current
    val haptics = rememberPhoneSpaceHaptics()
    val tiles = remember(entries, collapsedOtherCount, collapsedOtherBytes) {
        buildList {
            entries.take(24).forEach { entry ->
                add(
                    TreemapTileInput(
                        id = entry.path,
                        title = entry.name,
                        sizeBytes = entry.sizeBytes,
                        isDirectory = entry.isDirectory,
                        entry = entry,
                    )
                )
            }
            if (collapsedOtherCount > 0 && collapsedOtherBytes > 0L) {
                add(
                    TreemapTileInput(
                        id = "__collapsed_others__",
                        title = "其余 $collapsedOtherCount 项",
                        sizeBytes = collapsedOtherBytes,
                        isDirectory = false,
                        isCollapsedOthers = true,
                    )
                )
            }
        }
    }

    if (tiles.isEmpty()) {
        FeedbackStateCard(
            title = "暂无可展示的树图",
            message = "当前目录下没有文件或子目录。",
            modifier = modifier,
        )
        return
    }

    val density = LocalDensity.current
    val outerRadius = PhoneSpaceCornerRadius.xxl
    val outerPadding = 10.dp
    val tileGap = 4.dp
    val gapPx = with(density) { tileGap.toPx() }
    // 严格遵守同心圆角公式：外框 24dp - (内边距 10dp + 半间隙 2dp) = 内色块 12dp，四角完整且完全平行
    val tileRadiusDp = PhoneSpaceCornerRadius.concentric(outerRadius, outerPadding + tileGap / 2)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 树图外框升级为光学精瓷容器（24dp 外圆角），内部色块维持 12dp 严格同心圆角（24 - 10 - 2 = 12dp）
        PremiumCardSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(outerRadius),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .padding(outerPadding),
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val widthPx = with(density) { maxWidth.toPx() }
                    val heightPx = with(density) { maxHeight.toPx() }
                    val rects = remember(tiles, widthPx, heightPx, extColors) {
                        computeTreemapRects(tiles, widthPx, heightPx, extColors)
                    }

                    val tileCornerPx = with(density) { tileRadiusDp.toPx() }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        rects.forEach { rect ->
                            val drawW = (rect.width - gapPx).coerceAtLeast(2f)
                            val drawH = (rect.height - gapPx).coerceAtLeast(2f)
                            val safeRadius = minOf(tileCornerPx, minOf(drawW, drawH) / 2f)
                            drawRoundRect(
                                color = rect.color,
                                topLeft = Offset(rect.left + gapPx / 2f, rect.top + gapPx / 2f),
                                size = Size(drawW, drawH),
                                cornerRadius = CornerRadius(safeRadius, safeRadius),
                            )
                        }
                    }

                    rects.forEach { rect ->
                        val drawLeftPx = rect.left + gapPx / 2f
                        val drawTopPx = rect.top + gapPx / 2f
                        val drawWPx = (rect.width - gapPx).coerceAtLeast(2f)
                        val drawHPx = (rect.height - gapPx).coerceAtLeast(2f)
                        val blockW = with(density) { drawWPx.toDp() }
                        val blockH = with(density) { drawHPx.toDp() }
                        val safeRadiusDp = minOf(tileRadiusDp, minOf(blockW, blockH) / 2f)
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(drawLeftPx.roundToInt(), drawTopPx.roundToInt()) }
                                .size(blockW, blockH)
                                .clip(RoundedCornerShape(safeRadiusDp))
                                .clickable {
                                    // 点击矩形树图色块触发清脆点击触觉反馈
                                    haptics.tapTick()
                                    if (rect.tile.isCollapsedOthers) {
                                        onExpandCollapsed()
                                    } else {
                                        rect.tile.entry?.let(onEntryClick)
                                    }
                                }
                                .padding(8.dp),
                        ) {
                            if (blockW >= 68.dp && blockH >= 40.dp) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = rect.tile.title,
                                        color = extColors.treemapOnTile,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = if (blockH >= 64.dp) 2 else 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = StorageSizeFormatter.format(rect.tile.sizeBytes),
                                        color = extColors.treemapOnTile.copy(alpha = 0.90f),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "面积越大占空间越多 · 点击方块进入目录或查详情",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(8.dp))
            StatusPillBadge(
                text = "面积树图",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}
