package com.phonespace.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable

/**
 * 兼容保留入口：统一委托给设计系统模块 :core:designsystem 中的 PhoneSpaceTheme，
 * 让全局配色、排版、圆角与扩展语义色保持唯一单一数据源（Single Source of Truth）。
 */
@Composable
fun PhoneSpaceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    com.phonespace.core.designsystem.PhoneSpaceTheme(
        darkTheme = darkTheme,
        dynamicColor = dynamicColor,
        content = content,
    )
}
