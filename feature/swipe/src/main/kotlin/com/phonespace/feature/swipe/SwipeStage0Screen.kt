package com.phonespace.feature.swipe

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
 * 阶段 0 左右滑卡废片清理与 App 内回收站占位页。
 * 阶段 2 将接入本地相似/模糊图识别、暂存批量提交及回收站还原与彻底删除二次确认。
 */
@Composable
fun SwipeStage0Screen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = "滑卡清废片与回收站（阶段 0 骨架）", style = MaterialTheme.typography.titleLarge)
        Text(
            text = "阶段 2 将上线全本地增量废片识别与支持 30 天真实倒计时的 App 内回收站。",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
