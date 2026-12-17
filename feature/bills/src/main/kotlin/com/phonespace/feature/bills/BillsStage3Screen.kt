package com.phonespace.feature.bills

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.StorageBillFacade
import com.phonespace.core.contract.StorageBillItem
import com.phonespace.core.contract.StorageBillKind
import com.phonespace.core.contract.StorageBillOverview
import com.phonespace.core.contract.TaskState
import com.phonespace.core.designsystem.CollapsibleHeaderContainer
import com.phonespace.core.designsystem.FeedbackStateCard
import com.phonespace.core.designsystem.GroupedListItemSurface
import com.phonespace.core.designsystem.LocalBottomBarInset
import com.phonespace.core.designsystem.LocalPhoneSpaceColors
import com.phonespace.core.designsystem.PageHeaderBar
import com.phonespace.core.designsystem.PhoneSpaceCornerRadius
import com.phonespace.core.designsystem.PhoneSpaceSpacing
import com.phonespace.core.designsystem.PremiumCardSurface
import com.phonespace.core.designsystem.SectionHeader
import com.phonespace.core.designsystem.SettingsEntryButton
import com.phonespace.core.designsystem.SkeletonLoadingCard
import com.phonespace.core.designsystem.StatusPillBadge
import com.phonespace.core.designsystem.rememberPhoneSpaceHaptics
import com.phonespace.core.designsystem.tactilePressScale
import kotlinx.coroutines.launch

/**
 * 阶段 3 精修版空间变化账单页面（设计系统统一版）：
 * - 顶栏精简仅留标题、副标题与设置入口，彻底避免窄屏下挤压标题；
 * - 「手动对比」升级为 Hero 卡片底部的清晰主操作按钮（48dp 高度，图标+文字清晰可点）；
 * - Tier 1 的 topAppDeltas 改用 FlowRow 自动换行展示，不隐藏在横滑条外。
 */
@Composable
fun BillsStage3Screen(
    billFacade: StorageBillFacade,
    isFakeMode: Boolean,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
    hasPermissionAlert: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val state by billFacade.billOverviewState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    // 获取统一触觉反馈控制器，用于手动拍照确认、删除请求与删除成功反馈
    val haptics = rememberPhoneSpaceHaptics()

    var pendingDeleteBill by remember { mutableStateOf<StorageBillItem?>(null) }

    LaunchedEffect(billFacade, isFakeMode) {
        billFacade.checkAndCaptureSnapshotIfNeeded()
    }

    pendingDeleteBill?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteBill = null },
            title = { Text("删除这条空间账单？") },
            text = {
                Text("将移除「${target.periodLabel}」的账单记录。删除账单不会影响手机里的实际文件，也不会打乱后续 7 天自动周期统计。")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    onClick = {
                        pendingDeleteBill = null
                        scope.launch {
                            when (val res = billFacade.deleteBill(target.billId)) {
                                is TaskState.Success -> {
                                    // 删除账单成功后给予肯定触觉反馈
                                    haptics.confirm()
                                    snackbarHostState.showSnackbar("已删除账单：${target.periodLabel}")
                                }

                                is TaskState.Error -> {
                                    // 删除失败给予否定提示震动
                                    haptics.reject()
                                    snackbarHostState.showSnackbar(res.userMessage)
                                }

                                else -> Unit
                            }
                        }
                    },
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        haptics.tapTick()
                        pendingDeleteBill = null
                    },
                ) { Text("取消") }
            },
        )
    }

    fun triggerManualCapture() {
        scope.launch {
            val msg = when (val res = billFacade.captureSnapshotNow()) {
                is TaskState.Success -> {
                    // 手动拍一次即时对比完成时给予肯定触觉反馈
                    haptics.confirm()
                    res.data.feedbackMessage
                }

                is TaskState.Error -> {
                    haptics.reject()
                    res.userMessage
                }

                else -> null
            }
            if (msg != null) {
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    // 控制上层标题栏是否随下滑向上隐去，滑回最顶部或点击顶部倒三角自动拉回
    var isHeaderCollapsed by rememberSaveable { mutableStateOf(false) }
    val bottomInset = LocalBottomBarInset.current
    val listState = rememberLazyListState()
    val isAtTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        CollapsibleHeaderContainer(
            isCollapsed = isHeaderCollapsed,
            onCollapsedChange = { isHeaderCollapsed = it },
            isContentAtTop = isAtTop,
            modifier = Modifier.padding(horizontal = PhoneSpaceSpacing.screenHorizontal),
            headerContent = {
                PageHeaderBar(
                    title = "空间变化账单",
                    subtitle = "7 天周期 + 3 天迷你，看清空间涨在哪",
                    modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                    actions = {
                        if (onOpenSettings != null) {
                            SettingsEntryButton(
                                hasAlert = hasPermissionAlert,
                                onClick = {
                                    haptics.tapTick()
                                    onOpenSettings()
                                },
                            )
                        }
                    },
                )
            },
            content = { contentModifier ->
                when (val s = state) {
                    is TaskState.Idle, is TaskState.Loading -> {
                        Box(modifier = contentModifier.padding(top = 12.dp)) {
                            SkeletonLoadingCard(message = "正在读取空间账单记录…", rowCount = 3)
                        }
                    }

                    is TaskState.Error -> {
                        Box(modifier = contentModifier.padding(top = 12.dp)) {
                            FeedbackStateCard(
                                title = "读取账单记录失败",
                                message = s.userMessage,
                                icon = Icons.Rounded.Warning,
                                isError = true,
                            )
                        }
                    }

                    is TaskState.Success -> {
                        val overview = s.data
                        LazyColumn(
                            state = listState,
                            modifier = contentModifier,
                            contentPadding = PaddingValues(top = 10.dp, bottom = bottomInset + 28.dp),
                        ) {
                            // Tier 1：Material 3 Tonal 故事化头图卡或冷启动里程碑卡（内置高辨识「手动对比」按钮）
                            item(key = "hero_story") {
                                val latest = overview.latestBill
                                if (latest != null) {
                                    BillStoryHeroCard(
                                        bill = latest,
                                        onManualCapture = ::triggerManualCapture,
                                    )
                                } else {
                                    ColdStartCountdownCard(
                                        overview = overview,
                                        onManualCapture = ::triggerManualCapture,
                                    )
                                }
                            }

                            // Tier 2：自绘 Canvas 历史周期趋势对比图
                            if (overview.trendPoints.isNotEmpty()) {
                                item(key = "trend_chart") {
                                    Spacer(modifier = Modifier.height(14.dp))
                                    BillTrendChart(points = overview.trendPoints)
                                }
                            }

                            // Tier 3：历史账单明细（统一 SectionHeader + 连续分组列表）
                            if (overview.historyBills.isNotEmpty()) {
                                item(key = "history_title") {
                                    SectionHeader(
                                        title = "全部账单记录",
                                        trailingText = "共 ${overview.historyBills.size} 期",
                                    )
                                }
                                itemsIndexed(overview.historyBills, key = { _, it -> it.billId }) { idx, bill ->
                                    GroupedListItemSurface(
                                        isFirst = idx == 0,
                                        isLast = idx == overview.historyBills.lastIndex,
                                    ) {
                                        BillHistoryStage3Row(
                                            bill = bill,
                                            onRequestDelete = {
                                                // 点击删除账单入口时触发轻量点击反馈并弹出确认框
                                                haptics.tapTick()
                                                pendingDeleteBill = bill
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> Unit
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BillStoryHeroCard(
    bill: StorageBillItem,
    onManualCapture: () -> Unit,
) {
    val extColors = LocalPhoneSpaceColors.current
    val isFreed = bill.totalDeltaBytes < 0L
    // 净腾出空间使用松绿语义强调，增长或持平则用高对比墨黑/象牙字色，不再整卡铺满重色块
    val deltaNumberColor = if (isFreed) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val signed = StorageSizeFormatter.formatStructured(bill.totalDeltaBytes)
    val ctaInteractionSource = remember { MutableInteractionSource() }

    // 账单头图卡升级为 24dp 圆角温润精瓷容器（暗黑自动带顶部折光高光）
    PremiumCardSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(
            modifier = Modifier.padding(PhoneSpaceSpacing.heroPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "最新一期 · ${bill.periodLabel}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                BillKindBadge(kind = bill.kind)
            }

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = if (bill.totalDeltaBytes > 0L) "+${signed.valueText}" else signed.valueText,
                    style = MaterialTheme.typography.displayMedium,
                    color = deltaNumberColor,
                )
                Text(
                    text = " ${signed.unitText}",
                    style = MaterialTheme.typography.titleMedium,
                    color = extColors.mutedInk,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }

            Text(
                text = bill.headlineConclusion,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (bill.topAppDeltas.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    bill.topAppDeltas.take(3).forEach { appDelta ->
                        // 应用变化小项：改为 surfaceContainerLow 微阶胶囊 + 发丝描边
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(PhoneSpaceCornerRadius.full),
                            border = BorderStroke(0.8.dp, extColors.cardBorderHairline),
                        ) {
                            Text(
                                text = "${appDelta.appName} ${StorageSizeFormatter.formatSignedDelta(appDelta.deltaBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.8.dp,
                color = extColors.dividerHairline,
            )

            // 全卡唯一主焦点：哑光黑曜石实心按钮，采用 12dp 同心圆角、图标光学留白补偿与微按压弹性
            Button(
                onClick = onManualCapture,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(start = 18.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
                interactionSource = ctaInteractionSource,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                    .tactilePressScale(interactionSource = ctaInteractionSource),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("立即手动对比当前变化", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ColdStartCountdownCard(
    overview: StorageBillOverview,
    onManualCapture: () -> Unit,
) {
    val extColors = LocalPhoneSpaceColors.current
    val progressToMini = if (overview.daysUntilMiniBill <= 0) {
        1f
    } else {
        ((3 - overview.daysUntilMiniBill).coerceIn(0, 3) / 3f)
    }
    val ctaInteractionSource = remember { MutableInteractionSource() }

    // 冷启动里程碑卡同样采用 24dp 精瓷卡片 + 克制微染色天数胶囊 + 哑光黑曜石 CTA
    PremiumCardSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(
            modifier = Modifier.padding(PhoneSpaceSpacing.heroPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "已记录初始空间基线",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                StatusPillBadge(
                    text = "第 ${overview.daysSinceBaseline} 天",
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    contentColor = MaterialTheme.colorScheme.primary,
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    pillShape = true,
                )
            }

            LinearProgressIndicator(
                progress = { progressToMini },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(PhoneSpaceCornerRadius.full)),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("0天 基线", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                Text("3天 中期迷你", style = MaterialTheme.typography.labelSmall, color = extColors.mutedInk)
                Text("7天 完整周报", style = MaterialTheme.typography.labelSmall, color = extColors.mutedInk)
            }

            val cycleHint = when {
                overview.daysUntilMiniBill > 0 ->
                    "再等 ${overview.daysUntilMiniBill} 天（满 3 天）就会先自动生成「中期迷你账单」，不用干等一周！"

                overview.daysUntilNextWeeklyBill > 0 ->
                    "距离本轮完整「7 天周期账单」还剩 ${overview.daysUntilNextWeeklyBill} 天。"

                else ->
                    "每 7 天自动生成 1 份完整周期账单，周期满 3 天自动先出 1 份中期迷你账单。"
            }
            Text(
                text = "$cycleHint 也可随时点击下方按钮做即时对比（无显著变化会防空拦截）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(
                thickness = 0.8.dp,
                color = extColors.dividerHairline,
            )

            Button(
                onClick = onManualCapture,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(start = 18.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
                interactionSource = ctaInteractionSource,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                    .tactilePressScale(interactionSource = ctaInteractionSource),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("手动拍一次即时对比", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BillKindBadge(kind: StorageBillKind) {
    // 账单类型标签：改用 10%~12% 低饱和微染色底 + 同色系发丝描边，不再高饱和抢戏
    val (label, accentColor) = when (kind) {
        StorageBillKind.WEEKLY_CYCLE -> "7 天周期" to MaterialTheme.colorScheme.primary
        StorageBillKind.MID_CYCLE_MINI -> "中期迷你" to MaterialTheme.colorScheme.tertiary
        StorageBillKind.MANUAL -> "手动对比" to MaterialTheme.colorScheme.secondary
    }
    StatusPillBadge(
        text = label,
        containerColor = accentColor.copy(alpha = 0.10f),
        contentColor = accentColor,
        borderColor = accentColor.copy(alpha = 0.20f),
    )
}

@Composable
private fun BillHistoryStage3Row(
    bill: StorageBillItem,
    onRequestDelete: () -> Unit,
) {
    val extColors = LocalPhoneSpaceColors.current
    val deltaColor = when {
        bill.totalDeltaBytes < 0L -> MaterialTheme.colorScheme.secondary
        bill.kind == StorageBillKind.MID_CYCLE_MINI -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    val sourceHint = when (bill.kind) {
        StorageBillKind.WEEKLY_CYCLE -> "每 7 天自动汇总"
        StorageBillKind.MID_CYCLE_MINI -> "满 3 天自动阶段汇报"
        StorageBillKind.MANUAL -> "手动即时对比（不影响 7 天周期）"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                BillKindBadge(kind = bill.kind)
                Text(
                    text = bill.periodLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = StorageSizeFormatter.formatSignedDelta(bill.totalDeltaBytes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = deltaColor,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        Text(
            text = bill.headlineConclusion,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )

        if (bill.detailBullets.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                bill.detailBullets.forEach { bullet ->
                    Text(
                        text = "• $bullet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = sourceHint,
                style = MaterialTheme.typography.labelSmall,
                color = extColors.mutedInk,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(
                onClick = onRequestDelete,
                modifier = Modifier.heightIn(min = PhoneSpaceSpacing.minTouchTarget),
                contentPadding = PaddingValues(horizontal = 10.dp),
            ) {
                Text(
                    text = "删除账单",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
