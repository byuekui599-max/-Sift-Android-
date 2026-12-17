package com.phonespace.feature.bills

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 阶段 0 每周空间变化账单占位页。
 * 阶段 2 将接入安装基线快照、满 3 天迷你账单与“人话账单”翻译引擎。
 */
@Composable
fun BillsStage0Screen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = "空间变化账单（阶段 0 骨架）", style = MaterialTheme.typography.titleLarge)
        Text(
            text = "阶段 2 将上线轻量化快照采集与按实际日期区间计算的人话账单。",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
