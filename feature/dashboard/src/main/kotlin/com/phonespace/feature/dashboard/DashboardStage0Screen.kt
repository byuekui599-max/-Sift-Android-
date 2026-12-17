package com.phonespace.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.phonespace.core.common.StorageSizeFormatter

/**
 * 阶段 0 全盘空间可视化占位页：验证模块编译隔离及 1000 进制格式化基础件。
 * 阶段 1 将在此接入真实两阶段扫描结果与对账数据。
 */
@Composable
fun DashboardStage0Screen(
    isFakeMode: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "全盘空间概览（阶段 0 骨架）",
            style = MaterialTheme.typography.titleLarge,
        )
        Card {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = if (isFakeMode) "当前数据源：假数据模式" else "当前数据源：真实设备模式",
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = "统一 1000 进制校验：256000000000 B = ${StorageSizeFormatter.format(256_000_000_000L)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "阶段 1 将在此上线：MediaStore 秒级首屏 + 后台校准 + 私有空间对账。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
