package com.phonespace.feature.bills

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.StorageBillFacade
import com.phonespace.core.contract.StorageBillItem
import com.phonespace.core.contract.StorageBillKind
import com.phonespace.core.contract.TaskState
import kotlinx.coroutines.launch

/**
 * 阶段 2 空间变化账单页面：
 * - 展示 7 天完整周期账单 + 周期中期满 3 天迷你账单 + 用户手动对比账单（三者视觉明显区分）；
 * - 手动对比自动防空拦截并同日覆盖更新；
 * - 支持删除单条账单（二次确认，不破坏 7 天周期锚点）。
 */
@Composable
fun BillsStage2Screen(
    billFacade: StorageBillFacade,
    isFakeMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val state by billFacade.billOverviewState.collectAsStateWithLifecycle()

    // 顶部提示文案（展示防空拦截提示、更新成功提示或删除结果）
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    // 待确认删除的账单对象，非空时弹出二次确认弹窗
    var pendingDeleteBill by remember { mutableStateOf<StorageBillItem?>(null) }

    LaunchedEffect(billFacade, isFakeMode) {
        billFacade.checkAndCaptureSnapshotIfNeeded()
    }

    // 删除单条账单前的二次确认弹窗
    pendingDeleteBill?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteBill = null },
            title = { Text("删除这条空间账单？") },
            text = {
                Text("将移除「${target.periodLabel}」的账单记录。删除账单不会影响手机里的实际文件，也不会打乱后续 7 天自动周期统计。")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                    onClick = {
                        pendingDeleteBill = null
                        scope.launch {
                            when (val res = billFacade.deleteBill(target.billId)) {
                                is TaskState.Success -> {
                                    feedbackMessage = "已删除账单：${target.periodLabel}"
                                }

                                is TaskState.Error -> {
                                    feedbackMessage = res.userMessage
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
                TextButton(onClick = { pendingDeleteBill = null }) {
                    Text("取消")
                }
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isFakeMode) "空间变化账单（假数据）" else "空间变化账单（真机）",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = {
                    scope.launch {
                        when (val res = billFacade.captureSnapshotNow()) {
                            is TaskState.Success -> {
                                feedbackMessage = res.data.feedbackMessage
                            }

                            is TaskState.Error -> {
                                feedbackMessage = res.userMessage
                            }

                            else -> Unit
                        }
                    }
                },
            ) {
                Text("手动对比账单")
            }
        }

        // 操作反馈横幅（例如“空间几乎无变化，已自动拦截空账单”）
        feedbackMessage?.let { msg ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { feedbackMessage = null }) {
                        Text("关闭")
                    }
                }
            }
        }

        when (val s = state) {
            is TaskState.Idle, is TaskState.Loading -> Text("正在读取空间账单记录…")
            is TaskState.Error -> Text(s.userMessage, color = MaterialTheme.colorScheme.error)
            is TaskState.Success -> {
                val overview = s.data
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // 周期规则与倒计时说明卡片（当前没有账单时更醒目提示）
                    if (overview.historyBills.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "已为您拍下空间基线快照",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    val cycleHint = when {
                                        overview.daysUntilMiniBill > 0 ->
                                            "再过 ${overview.daysUntilMiniBill} 天将自动出本周期首份「中期迷你账单」，满 7 天再出完整「7 天周期账单」。"

                                        overview.daysUntilNextWeeklyBill > 0 ->
                                            "距离本轮完整「7 天周期账单」还剩 ${overview.daysUntilNextWeeklyBill} 天。"

                                        else ->
                                            "每 7 天自动生成 1 份完整周期账单，周期满 3 天自动先出 1 份中期迷你账单。"
                                    }
                                    Text(
                                        text = "$cycleHint 随时也可点击右上角「手动对比账单」（空间无明显变化会自动拦截，不产生空账单）。",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }

                    items(overview.historyBills, key = { it.billId }) { bill ->
                        BillHistoryCard(
                            bill = bill,
                            onRequestDelete = { pendingDeleteBill = bill },
                        )
                    }
                }
            }

            else -> Unit
        }
    }
}

/**
 * 单张账单卡片：按 7 天周期、中期迷你、手动对比三种类型使用完全不同的底色、边框与胶囊标签做强区分。
 */
@Composable
private fun BillHistoryCard(
    bill: StorageBillItem,
    onRequestDelete: () -> Unit,
) {
    // 根据账单类型配置独立的视觉样式，让人一眼区分“系统自动周期”和“用户手动生成”
    val badgeText: String
    val badgeBgColor: Color
    val badgeTextColor: Color
    val cardBgColor: Color
    val borderColor: Color
    val sourceHint: String

    when (bill.kind) {
        StorageBillKind.WEEKLY_CYCLE -> {
            badgeText = "7 天周期"
            badgeBgColor = Color(0xFFE3F2FD)
            badgeTextColor = Color(0xFF1565C0)
            cardBgColor = Color(0xFFF4F8FF)
            borderColor = Color(0xFFBBDEFB)
            sourceHint = "系统每 7 天自动汇总"
        }

        StorageBillKind.MID_CYCLE_MINI -> {
            badgeText = "中期迷你"
            badgeBgColor = Color(0xFFFFF3E0)
            badgeTextColor = Color(0xFFE65100)
            cardBgColor = Color(0xFFFFFAF2)
            borderColor = Color(0xFFFFE0B2)
            sourceHint = "周期满 3 天自动阶段汇报"
        }

        StorageBillKind.MANUAL -> {
            badgeText = "手动对比"
            badgeBgColor = Color(0xFFE0F2F1)
            badgeTextColor = Color(0xFF00695C)
            cardBgColor = Color(0xFFF4FBFB)
            borderColor = Color(0xFF80CBC4)
            sourceHint = "用户手动即时对比（不影响 7 天自动周期）"
        }
    }

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = cardBgColor),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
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
                    // 类型胶囊标签
                    Surface(
                        color = badgeBgColor,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = badgeText,
                            color = badgeTextColor,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Text(
                        text = bill.periodLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = StorageSizeFormatter.formatSignedDelta(bill.totalDeltaBytes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (bill.totalDeltaBytes < 0L) Color(0xFF2E7D32) else badgeTextColor,
                )
            }

            Text(
                text = sourceHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text(bill.headlineConclusion, style = MaterialTheme.typography.bodyMedium)

            bill.detailBullets.forEach { bullet ->
                Text("• $bullet", style = MaterialTheme.typography.bodySmall)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onRequestDelete) {
                    Text("删除账单", color = Color(0xFFC62828))
                }
            }
        }
    }
}
