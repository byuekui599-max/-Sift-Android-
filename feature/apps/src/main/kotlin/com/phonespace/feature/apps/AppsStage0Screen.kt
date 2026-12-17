package com.phonespace.feature.apps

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
 * 阶段 0 App 私有空间透视占位页。
 * 阶段 1 将接入各 App 三笔账（软件本体、私有数据扣缓存、临时缓存）与跳转应用信息页。
 */
@Composable
fun AppsStage0Screen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = "App 空间透视（阶段 0 骨架）", style = MaterialTheme.typography.titleLarge)
        Text(
            text = "阶段 1 将接入按 UID 去重后的 App 三笔账统计与头部软件清理攻略入口。",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
