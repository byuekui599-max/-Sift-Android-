package com.phonespace.core.designsystem

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 外观主题模式枚举：
 * 支持“跟随系统 / 强制浅色 / 强制深色”三种模式，并在设置页提供切换入口。
 */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/**
 * 统一浅色配色方案（温润宣纸白 Warm Porcelain + 哑光黑曜石 Matte Obsidian + 朱砂印章 Vermilion Seal）：
 * - 画布背景 (#F0EFE9) 承托高明度瓷白表面 (#FAF9F5)，用克制暖矿石 5 阶明度与极细发丝描边区分层级；
 * - 主色采用哑光黑曜石 (#24262A)，辅以松绿、琥珀赭与朱砂红，兼顾 WCAG 2.2 AA 对比度与东方器物编辑质感。
 */
private val PhoneSpaceLightColors = lightColorScheme(
    primary = Color(0xFF24262A),
    onPrimary = Color(0xFFFAF9F5),
    primaryContainer = Color(0xFFE8E7E1),
    onPrimaryContainer = Color(0xFF1D1D1B),
    secondary = Color(0xFF2D6A4F),
    onSecondary = Color(0xFFFAF9F5),
    secondaryContainer = Color(0xFFE6F0EB),
    onSecondaryContainer = Color(0xFF1E4D38),
    tertiary = Color(0xFF8A5A19),
    onTertiary = Color(0xFFFAF9F5),
    tertiaryContainer = Color(0xFFF4ECE0),
    onTertiaryContainer = Color(0xFF64400F),
    error = Color(0xFFC23525),
    onError = Color(0xFFFAF9F5),
    errorContainer = Color(0xFFF6E8E5),
    onErrorContainer = Color(0xFF962417),
    background = Color(0xFFF0EFE9),
    onBackground = Color(0xFF1D1D1B),
    surface = Color(0xFFFAF9F5),
    onSurface = Color(0xFF1D1D1B),
    surfaceVariant = Color(0xFFE6E4DC),
    onSurfaceVariant = Color(0xFF5D5B55),
    surfaceContainerLowest = Color(0xFFFAF9F5),
    surfaceContainerLow = Color(0xFFF4F3EE),
    surfaceContainer = Color(0xFFECEBE4),
    surfaceContainerHigh = Color(0xFFE4E2DA),
    surfaceContainerHighest = Color(0xFFDBD9D0),
    outline = Color(0x331D1D1B),
    outlineVariant = Color(0x121D1D1B),
    inverseSurface = Color(0xFF222428),
    inverseOnSurface = Color(0xFFF4F3EE),
    inversePrimary = Color(0xFFE5E3DD),
)

/**
 * 统一深色配色方案（暖调黑曜石 Warm Obsidian #111110 + 去饱和柔光补偿 + 抗晕光大字上限控制）：
 * - 禁用冷蓝纯黑与刺眼纯白，使用暖炭黑背景与象牙米白字色，保证暗色下久看不发虚、无色边震颤；
 * - 近层容器随层级逐级提亮（161614 -> 1A1A18 -> 1F1F1C -> 262622 -> 2E2E29），配合顶部 1px 折光高光区分卡片边界。
 */
private val PhoneSpaceDarkColors = darkColorScheme(
    primary = Color(0xFFE5E3DD),
    onPrimary = Color(0xFF171715),
    primaryContainer = Color(0xFF2C2D30),
    onPrimaryContainer = Color(0xFFE5E3DD),
    secondary = Color(0xFF82C8A6),
    onSecondary = Color(0xFF0E291C),
    secondaryContainer = Color(0xFF1B3127),
    onSecondaryContainer = Color(0xFFC9E8D8),
    tertiary = Color(0xFFDFB26D),
    onTertiary = Color(0xFF332106),
    tertiaryContainer = Color(0xFF362A19),
    onTertiaryContainer = Color(0xFFF2DFBE),
    error = Color(0xFFEE9488),
    onError = Color(0xFF3A0E0A),
    errorContainer = Color(0xFF3B1E1B),
    onErrorContainer = Color(0xFFF6D7D2),
    background = Color(0xFF111110),
    onBackground = Color(0xFFE5E3DD),
    surface = Color(0xFF1A1A18),
    onSurface = Color(0xFFE5E3DD),
    surfaceVariant = Color(0xFF262622),
    onSurfaceVariant = Color(0xFFB7B4AB),
    surfaceContainerLowest = Color(0xFF161614),
    surfaceContainerLow = Color(0xFF1A1A18),
    surfaceContainer = Color(0xFF1F1F1C),
    surfaceContainerHigh = Color(0xFF262622),
    surfaceContainerHighest = Color(0xFF2E2E29),
    outline = Color(0x38FAF9F5),
    outlineVariant = Color(0x17FAF9F5),
    inverseSurface = Color(0xFFEAE8E1),
    inverseOnSurface = Color(0xFF1A1A18),
    inversePrimary = Color(0xFF24262A),
)

/**
 * 扩展语义色板：承载 M3 标准色系之外的 OKLCH 等视觉权重图表色、三段式英雄卡渐变色、
 * 中性磨玻璃胶囊令牌以及滑卡沉浸层专用色，彻底消灭各页面硬编码 Color(...) 的问题。
 */
@Immutable
data class PhoneSpaceExtendedColors(
    val heroNormalStart: Color,
    val heroNormalMid: Color,
    val heroNormalEnd: Color,
    val heroCriticalStart: Color,
    val heroCriticalMid: Color,
    val heroCriticalEnd: Color,
    val heroOnSurface: Color,
    val heroFreeAccent: Color,
    val heroCriticalAccent: Color,
    val heroWarningIcon: Color,
    val segmentApps: Color,
    val segmentVideo: Color,
    val segmentImage: Color,
    val segmentOtherPublic: Color,
    val segmentTrashed: Color,
    val segmentSystemOther: Color,
    val segmentFree: Color,
    val segmentDefault: Color,
    val treemapPalette: List<Color>,
    val treemapOthers: Color,
    val treemapTrashed: Color,
    val treemapFile: Color,
    val treemapOnTile: Color,
    val fileCatImage: Color,
    val fileCatVideo: Color,
    val fileCatAudio: Color,
    val fileCatDocument: Color,
    val fileCatApk: Color,
    val fileCatArchive: Color,
    val glassBgStart: Color,
    val glassBgEnd: Color,
    val glassBorderStart: Color,
    val glassBorderEnd: Color,
    val glassSpecular: Color,
    val capsuleSelectedBg: Color,
    val capsuleSelectedBorder: Color,
    val capsuleSelectedInk: Color,
    val capsuleUnselectedInk: Color,
    val pullBackGlassStart: Color,
    val pullBackGlassEnd: Color,
    val pullBackGlassBorderStart: Color,
    val pullBackGlassBorderEnd: Color,
    val pullBackIconInk: Color,
    val pullBackDarkGlassStart: Color,
    val pullBackDarkGlassEnd: Color,
    val pullBackDarkGlassBorderStart: Color,
    val pullBackDarkGlassBorderEnd: Color,
    val pullBackDarkIconInk: Color,
    val swipeCardBackdrop: Color,
    val swipeCardScrimEnd: Color,
    val swipeBlankStart: Color,
    val swipeBlankEnd: Color,
    val swipeBlankBorder: Color,
    val swipeMetaAccent: Color,
    val recommendBadgeBg: Color,
    val recommendBadgeInk: Color,
    val trashStampColor: Color,
    val keepStampColor: Color,
    val stampBackdrop: Color,
    val immersiveVeil: Color,
    val immersiveGlassBg: Color,
    val immersiveExitGlassBg: Color,
    val immersiveGlassBorder: Color,
    val immersiveGlassInk: Color,
    val swipeKeepGlowStart: Color,
    val swipeKeepGlowMid: Color,
    val swipeKeepGlowEnd: Color,
    val swipeKeepGlowOrb: Color,
    val swipeTrashGlowStart: Color,
    val swipeTrashGlowMid: Color,
    val swipeTrashGlowEnd: Color,
    val swipeTrashGlowOrb: Color,
    val success: Color,
    val warning: Color,
    val selectionVermilion: Color,
    val onSelectionVermilion: Color,
    val selectionCircleBorder: Color,
    val selectionRowHighlight: Color,
    val appAvatarPalette: List<Color>,
    // 光学卡片发丝描边、高光、分割线与弱对比字色令牌（用于 PremiumCardSurface 等精细容器）
    val mutedInk: Color,
    val cardBorderHairline: Color,
    val cardTopSpecular: Color,
    val dividerHairline: Color,
    val cardContactShadow: Color,
    val cardAmbientShadow: Color,
    val heroTopSpecular: Color,
)

private val LightExtendedColors = PhoneSpaceExtendedColors(
    // 英雄卡采用哑光黑曜石 Matte Obsidian 三段微渐变；空间告警时切入温润绛红
    heroNormalStart = Color(0xFF1E2024),
    heroNormalMid = Color(0xFF25272C),
    heroNormalEnd = Color(0xFF2C2F35),
    heroCriticalStart = Color(0xFF5B1F19),
    heroCriticalMid = Color(0xFF6D261F),
    heroCriticalEnd = Color(0xFF7F2E26),
    heroOnSurface = Color(0xFFF4F3EE),
    heroFreeAccent = Color(0xFF82CAA7),
    heroCriticalAccent = Color(0xFFF7CECA),
    heroWarningIcon = Color(0xFFE5B96F),
    // 空间占用分项：暖矿石编辑色板（等视觉权重，无高饱和溢彩）
    segmentApps = Color(0xFFBD6B5C),
    segmentVideo = Color(0xFF5F7E99),
    segmentImage = Color(0xFF4B8E76),
    segmentOtherPublic = Color(0xFF8A7596),
    segmentTrashed = Color(0xFFB07B46),
    segmentSystemOther = Color(0xFF8F8C84),
    segmentFree = Color(0xFFD8D5CC),
    segmentDefault = Color(0xFF4A7B8C),
    // 目录面积树图：低溢彩矿石色块，配合暖白文字保持高阅读对比度
    treemapPalette = listOf(
        Color(0xFF4B5B6B),
        Color(0xFF3B6350),
        Color(0xFF84503B),
        Color(0xFF785B37),
        Color(0xFF6A5168),
        Color(0xFF3A626B),
        Color(0xFF5D5B55),
        Color(0xFF6C5A4B),
    ),
    treemapOthers = Color(0xFF5D5B55),
    treemapTrashed = Color(0xFF785B37),
    treemapFile = Color(0xFF4B5B6B),
    treemapOnTile = Color(0xFFF4F3EE),
    // 文件分类标签与头像：暖矿石高对比编辑油墨色（L~0.47，与树图/分项色调同源）
    fileCatImage = Color(0xFF3B6350),
    fileCatVideo = Color(0xFF4B5B6B),
    fileCatAudio = Color(0xFF6A5168),
    fileCatDocument = Color(0xFF45644C),
    fileCatApk = Color(0xFF84503B),
    fileCatArchive = Color(0xFF785B37),
    // 暖瓷磨玻璃与微灰胶囊选中态令牌
    glassBgStart = Color(0xD6FCFBF7),
    glassBgEnd = Color(0xC2F2F0E9),
    glassBorderStart = Color(0xEBFFFFFF),
    glassBorderEnd = Color(0x241D1D1B),
    glassSpecular = Color(0xB8FFFFFF),
    capsuleSelectedBg = Color(0x171D1D1B),
    capsuleSelectedBorder = Color(0x221D1D1B),
    capsuleSelectedInk = Color(0xFF171715),
    capsuleUnselectedInk = Color(0xFF66635C),
    pullBackGlassStart = Color(0xD6FCFBF7),
    pullBackGlassEnd = Color(0xB8F0EFE9),
    pullBackGlassBorderStart = Color(0xEBFFFFFF),
    pullBackGlassBorderEnd = Color(0x281D1D1B),
    pullBackIconInk = Color(0xFF1D1D1B),
    pullBackDarkGlassStart = Color(0xC8222428),
    pullBackDarkGlassEnd = Color(0xAD171715),
    pullBackDarkGlassBorderStart = Color(0x4DFBF9F5),
    pullBackDarkGlassBorderEnd = Color(0x1AFAF9F5),
    pullBackDarkIconInk = Color(0xFFF4F3EE),
    // 滑卡工作台与沉浸层语义令牌（保留高对比松绿保留 + 朱砂丢弃语义）
    swipeCardBackdrop = Color(0xFF171715),
    swipeCardScrimEnd = Color(0xE6111110),
    swipeBlankStart = Color(0xFFFAF9F5),
    swipeBlankEnd = Color(0xFFECEBE4),
    swipeBlankBorder = Color(0x331D1D1B),
    swipeMetaAccent = Color(0xFFD9D6CD),
    recommendBadgeBg = Color(0xFF8A5A19),
    recommendBadgeInk = Color(0xFFFAF9F5),
    trashStampColor = Color(0xFFC23525),
    keepStampColor = Color(0xFF2D6A4F),
    stampBackdrop = Color(0xEBFAF9F5),
    immersiveVeil = Color(0xFFF0EFE9),
    immersiveGlassBg = Color(0xEBFAF9F5),
    immersiveExitGlassBg = Color(0xE8ECEBE4),
    immersiveGlassBorder = Color(0x331D1D1B),
    immersiveGlassInk = Color(0xFF1D1D1B),
    swipeKeepGlowStart = Color(0xFF337859),
    swipeKeepGlowMid = Color(0xFF2D6A4F),
    swipeKeepGlowEnd = Color(0xFF21523C),
    swipeKeepGlowOrb = Color(0xFF56A17E),
    swipeTrashGlowStart = Color(0xFFD14332),
    swipeTrashGlowMid = Color(0xFFC23525),
    swipeTrashGlowEnd = Color(0xFF962417),
    swipeTrashGlowOrb = Color(0xFFE57062),
    success = Color(0xFF2D6A4F),
    warning = Color(0xFF8A5A19),
    selectionVermilion = Color(0xFFC23525),
    onSelectionVermilion = Color(0xFFFAF9F5),
    selectionCircleBorder = Color(0xFFABA89F),
    selectionRowHighlight = Color(0x12C23525),
    appAvatarPalette = listOf(
        Color(0xFF4B5B6B),
        Color(0xFF3B6350),
        Color(0xFF84503B),
        Color(0xFF6A5168),
        Color(0xFF785B37),
        Color(0xFF3A626B),
    ),
    mutedInk = Color(0xFF716F68),
    cardBorderHairline = Color(0x121D1D1B),
    cardTopSpecular = Color(0xB8FFFFFF),
    dividerHairline = Color(0x141D1D1B),
    cardContactShadow = Color(0x0A1D1D1B),
    cardAmbientShadow = Color(0x101D1D1B),
    heroTopSpecular = Color(0x24FAF9F5),
)

private val DarkExtendedColors = PhoneSpaceExtendedColors(
    // 暗黑模式英雄卡：深暖黑曜石三段微渐变；空间告警时切入暗绛红
    heroNormalStart = Color(0xFF1A1B1E),
    heroNormalMid = Color(0xFF202226),
    heroNormalEnd = Color(0xFF27292E),
    heroCriticalStart = Color(0xFF4B1A15),
    heroCriticalMid = Color(0xFF5A201A),
    heroCriticalEnd = Color(0xFF6B2720),
    heroOnSurface = Color(0xFFE8E6E0),
    heroFreeAccent = Color(0xFF7CC2A0),
    heroCriticalAccent = Color(0xFFF2C2BC),
    heroWarningIcon = Color(0xFFDFB26D),
    // 空间占用分项：暗黑降饱和暖矿石色板，避免荧光刺眼
    segmentApps = Color(0xFFC07A6D),
    segmentVideo = Color(0xFF738FA8),
    segmentImage = Color(0xFF61A18A),
    segmentOtherPublic = Color(0xFF9885A3),
    segmentTrashed = Color(0xFFBC8D5C),
    segmentSystemOther = Color(0xFF848179),
    segmentFree = Color(0xFF3A3935),
    segmentDefault = Color(0xFF61909F),
    // 目录面积树图：暗黑收敛色块，保证象牙白文字读数清晰
    treemapPalette = listOf(
        Color(0xFF3E4D5B),
        Color(0xFF315444),
        Color(0xFF704332),
        Color(0xFF654D2F),
        Color(0xFF594458),
        Color(0xFF31535B),
        Color(0xFF4F4D48),
        Color(0xFF5B4C3F),
    ),
    treemapOthers = Color(0xFF4F4D48),
    treemapTrashed = Color(0xFF654D2F),
    treemapFile = Color(0xFF3E4D5B),
    treemapOnTile = Color(0xFFE8E6E0),
    // 暗黑文件分类与头像：柔和暖矿石粉彩（L~0.72）
    fileCatImage = Color(0xFF7FB39B),
    fileCatVideo = Color(0xFF93A8BD),
    fileCatAudio = Color(0xFFB79EB4),
    fileCatDocument = Color(0xFF8DB595),
    fileCatApk = Color(0xFFC99581),
    fileCatArchive = Color(0xFFC4A77E),
    // 暗黑暖炭磨玻璃与胶囊选中态令牌
    glassBgStart = Color(0xD1242421),
    glassBgEnd = Color(0xBD191917),
    glassBorderStart = Color(0x26FAF9F5),
    glassBorderEnd = Color(0x12FAF9F5),
    glassSpecular = Color(0x2EFAF9F5),
    capsuleSelectedBg = Color(0x24FAF9F5),
    capsuleSelectedBorder = Color(0x33FAF9F5),
    capsuleSelectedInk = Color(0xFFEAE8E1),
    capsuleUnselectedInk = Color(0xFFA7A39A),
    pullBackGlassStart = Color(0xCC242421),
    pullBackGlassEnd = Color(0xB2191917),
    pullBackGlassBorderStart = Color(0x33FAF9F5),
    pullBackGlassBorderEnd = Color(0x14FAF9F5),
    pullBackIconInk = Color(0xFFEAE8E1),
    pullBackDarkGlassStart = Color(0xCC242421),
    pullBackDarkGlassEnd = Color(0xB2191917),
    pullBackDarkGlassBorderStart = Color(0x33FAF9F5),
    pullBackDarkGlassBorderEnd = Color(0x14FAF9F5),
    pullBackDarkIconInk = Color(0xFFEAE8E1),
    // 暗黑滑卡工作台与沉浸层语义令牌
    swipeCardBackdrop = Color(0xFF111110),
    swipeCardScrimEnd = Color(0xE60E0E0D),
    swipeBlankStart = Color(0xFF22221F),
    swipeBlankEnd = Color(0xFF181816),
    swipeBlankBorder = Color(0x24FAF9F5),
    swipeMetaAccent = Color(0xFFD2CFC6),
    recommendBadgeBg = Color(0xFF7A4E14),
    recommendBadgeInk = Color(0xFFFAF9F5),
    trashStampColor = Color(0xFFEE9488),
    keepStampColor = Color(0xFF82C8A6),
    stampBackdrop = Color(0xEB1A1A18),
    immersiveVeil = Color(0xFF111110),
    immersiveGlassBg = Color(0xDB22221F),
    immersiveExitGlassBg = Color(0xDB282824),
    immersiveGlassBorder = Color(0x33FAF9F5),
    immersiveGlassInk = Color(0xFFEAE8E1),
    swipeKeepGlowStart = Color(0xFF398362),
    swipeKeepGlowMid = Color(0xFF2D6A4F),
    swipeKeepGlowEnd = Color(0xFF1F4B37),
    swipeKeepGlowOrb = Color(0xFF66B38F),
    swipeTrashGlowStart = Color(0xFFD14A3B),
    swipeTrashGlowMid = Color(0xFFBE3D2F),
    swipeTrashGlowEnd = Color(0xFF8F271C),
    swipeTrashGlowOrb = Color(0xFFE67D71),
    success = Color(0xFF82C8A6),
    warning = Color(0xFFDFB26D),
    selectionVermilion = Color(0xFFBE3D2F),
    onSelectionVermilion = Color(0xFFFAF9F5),
    selectionCircleBorder = Color(0xFF6B6860),
    selectionRowHighlight = Color(0x1ABE3D2F),
    appAvatarPalette = listOf(
        Color(0xFF93A8BD),
        Color(0xFF7FB39B),
        Color(0xFFC99581),
        Color(0xFFB79EB4),
        Color(0xFFC4A77E),
        Color(0xFF80AEB8),
    ),
    mutedInk = Color(0xFF908D85),
    cardBorderHairline = Color(0x17FAF9F5),
    cardTopSpecular = Color(0x1CFAF9F5),
    dividerHairline = Color(0x14FAF9F5),
    cardContactShadow = Color(0x00000000),
    cardAmbientShadow = Color(0x00000000),
    heroTopSpecular = Color(0x1CFAF9F5),
)

val LocalPhoneSpaceColors = staticCompositionLocalOf { LightExtendedColors }

/**
 * 悬浮磨玻璃胶囊底栏所需的底部安全留白高度：
 * - 紧凑竖屏下提供底栏高度 + 导航条安全区，使各页面列表和底条平滑避让；
 * - 宽屏使用侧边 NavigationRail 或软键盘弹出时为 0.dp。
 */
val LocalBottomBarInset = compositionLocalOf { 0.dp }

/**
 * 完整 15 级 Material 3 排版阶梯：
 * - 数字展示层（display* / headline*）启用 tnum 等宽数字，避免列表、仪表盘数字对齐抖动
 * - 所有字号采用 sp 单位，完整响应系统字体放大
 */
val PhoneSpaceTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 52.sp,
        lineHeight = 58.sp,
        fontWeight = FontWeight.ExtraBold,
        fontFeatureSettings = "tnum",
    ),
    displayMedium = TextStyle(
        fontSize = 42.sp,
        lineHeight = 46.sp,
        fontWeight = FontWeight.ExtraBold,
        fontFeatureSettings = "tnum",
    ),
    displaySmall = TextStyle(
        fontSize = 34.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.ExtraBold,
        fontFeatureSettings = "tnum",
    ),
    headlineLarge = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
    ),
    headlineSmall = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
    ),
)

/**
 * 全应用统一 4dp 网格同心圆角规范（遵循《移动应用同心圆角设计规范》）：
 * - 彻底摒弃“内外等圆角”反模式，严格满足 R_inner = max(R_outer - P - B_inner, xs)；
 * - 标准阶梯覆盖微标签(4dp) / 缩略图(8dp) / 按钮输入框(12dp) / 常规卡片(16dp) / 精选容器(20dp) / 英雄大卡(24dp) / 胶囊(full)；
 * - 保留 capsule 与 nested 兼容别名，方便现有胶囊控件平滑复用。
 */
object PhoneSpaceCornerRadius {
    val none = 0.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 28.dp
    val full = 9999.dp

    /** 全圆胶囊兼容别名（真实胶囊由 9999.dp 精确贴合半高渲染） */
    val capsule = full

    /** 卡片内嵌常规子块同心圆角兼容别名 */
    val nested = md

    /**
     * 同心圆角计算公式：R_inner = max(R_outer - P - B_inner, minRadius)
     * 让子元素拐角弧线与父容器拐角在 45° 对角线上保持完全等距。
     */
    fun concentric(
        outerRadius: Dp,
        padding: Dp,
        innerStroke: Dp = 0.dp,
        minRadius: Dp = xs,
    ): Dp = maxOf(outerRadius - padding - innerStroke, minRadius)
}

/**
 * 统一 Material 3 4dp 网格同心圆角阶梯（Shapes）：
 * 卡片、输入框、内嵌缩略图与英雄大卡按容器尺寸逐级收缩，视觉缝隙始终均匀利落。
 */
val PhoneSpaceShapes = Shapes(
    extraSmall = RoundedCornerShape(PhoneSpaceCornerRadius.xs),
    small = RoundedCornerShape(PhoneSpaceCornerRadius.sm),
    medium = RoundedCornerShape(PhoneSpaceCornerRadius.md),
    large = RoundedCornerShape(PhoneSpaceCornerRadius.lg),
    extraLarge = RoundedCornerShape(PhoneSpaceCornerRadius.xxl),
)

/**
 * 统一间距与尺寸规范 Tokens：避免页面内出现 6dp/7dp/9dp/11dp 等零散魔法值。
 */
object PhoneSpaceSpacing {
    val xxs = 4.dp
    val xs = 6.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp

    val screenHorizontal = 16.dp
    val sectionTop = 20.dp
    val sectionBottom = 8.dp
    val cardPadding = 16.dp
    val heroPadding = 18.dp
    val minTouchTarget = 48.dp
    val maxContentWidth = 840.dp
}

/**
 * 统一阴影高度规范：绝大多数卡片以 M3 Tonal 底色 + 1dp outlineVariant 描边区分层级，仅核心卡片和浮条带轻阴影。
 */
object PhoneSpaceElevation {
    val none = 0.dp
    val card = 0.dp
    val hero = 2.dp
    val floating = 4.dp
}

/**
 * 全应用统一主题包裹组件：
 * - 自动或手动控制浅色/深色外观；
 * - Android 12+ 支持可选 Material You 动态取色（默认关闭以保持品牌精密蓝调，可在设置中一键开启）；
 * - 通过 LocalPhoneSpaceColors 提供全套扩展业务色板。
 */
@Composable
fun PhoneSpaceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> PhoneSpaceDarkColors
        else -> PhoneSpaceLightColors
    }
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalPhoneSpaceColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PhoneSpaceTypography,
            shapes = PhoneSpaceShapes,
            content = content,
        )
    }
}
