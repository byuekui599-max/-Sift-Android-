package com.phonespace.feature.files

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
 * 阶段 0 按文件类型查找与下载残留清理占位页。
 * 阶段 2 将接入图片/视频/音频/文档/APK/压缩包聚合检索与三段式重复文件识别。
 */
@Composable
fun FilesStage0Screen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = "分类找文件与下载清理（阶段 0 骨架）", style = MaterialTheme.typography.titleLarge)
        Text(
            text = "阶段 2 将上线全盘分类检索、废弃 APK 核验与重复下载清理。",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
