package com.phonespace.app

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.phonespace.core.contract.SpaceAppContainer
import com.phonespace.core.contract.SystemActionLauncher
import com.phonespace.core.designsystem.AnimatedNavIcon
import com.phonespace.core.designsystem.CapsuleFilterChip
import com.phonespace.core.designsystem.CapsuleNavTab
import com.phonespace.core.designsystem.FileSelectionBarConfig
import com.phonespace.core.designsystem.FileSelectionBarHostState
import com.phonespace.core.designsystem.FrostedCapsuleBottomBar
import com.phonespace.core.designsystem.FrostedFileSelectionActionBar
import com.phonespace.core.designsystem.LocalBottomBarInset
import com.phonespace.core.designsystem.LocalPhoneSpaceColors
import com.phonespace.core.designsystem.NavIconAnimationKind
import com.phonespace.core.designsystem.PhoneSpaceMotion
import com.phonespace.core.designsystem.PhoneSpaceSpacing
import com.phonespace.core.designsystem.PhoneSpaceTheme
import com.phonespace.core.designsystem.ThemeMode
import com.phonespace.core.fake.FakePreset
import com.phonespace.feature.apps.AppsStage3Screen
import com.phonespace.feature.bills.BillsStage3Screen
import com.phonespace.feature.dashboard.DashboardStage3Screen
import com.phonespace.feature.files.FilesStage3Screen
import com.phonespace.feature.settings.SettingsStage3Screen
import com.phonespace.feature.swipe.SwipeImmersiveHostState
import com.phonespace.feature.swipe.SwipeImmersiveOverlay
import com.phonespace.feature.swipe.SwipeStage3Screen
import kotlinx.coroutines.launch
import java.io.File

private const val PREFS_UI = "phonespace_ui_prefs"
private const val KEY_THEME_MODE = "theme_mode"
private const val KEY_DYNAMIC_COLOR = "dynamic_color"

/**
 * 阶段 3 精修主入口：
 * - 支持 Edge-to-Edge 全屏沉浸与状态栏/导航栏图标自适应明暗反色；
 * - 响应式支持手机竖屏底部 NavigationBar 与大屏/横屏侧边 NavigationRail；
 * - 持久化用户选择的主题模式（跟随系统/浅色/深色）与 Android 12+ 动态取色偏好。
 */
class MainActivity : ComponentActivity() {

    private lateinit var actionLauncher: ActivitySystemActionLauncher

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val spaceApp = application as SpaceApplication
        actionLauncher = ActivitySystemActionLauncher(
            activity = this,
            registry = spaceApp.realActionRegistry(),
            isFakeModeProvider = { spaceApp.activeContainer.isFakeMode },
        )

        val prefs = getSharedPreferences(PREFS_UI, Context.MODE_PRIVATE)
        val initialThemeMode = runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
        val initialDynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, false)

        setContent {
            var themeMode by rememberSaveable { mutableStateOf(initialThemeMode) }
            var dynamicColorEnabled by rememberSaveable { mutableStateOf(initialDynamicColor) }
            val systemDark = isSystemInDarkTheme()
            val resolvedDarkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            // 根据当前生效的浅色/深色主题动态切换状态栏与底部导航栏系统图标明暗，防止白底白字
            DisposableEffect(resolvedDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (resolvedDarkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (resolvedDarkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                )
                onDispose {}
            }

            PhoneSpaceTheme(
                darkTheme = resolvedDarkTheme,
                dynamicColor = dynamicColorEnabled,
            ) {
                var useFakeMode by rememberSaveable { mutableStateOf(spaceApp.activeContainer.isFakeMode) }
                var selectedPresetName by rememberSaveable { mutableStateOf(spaceApp.fakeContainer.currentPreset.name) }
                val selectedPreset = runCatching { FakePreset.valueOf(selectedPresetName) }
                    .getOrDefault(FakePreset.NORMAL)

                val currentContainer = remember(useFakeMode, selectedPreset) {
                    spaceApp.fakeContainer.switchPreset(selectedPreset)
                    spaceApp.switchContainerMode(useFakeMode)
                    spaceApp.activeContainer
                }

                Stage3ShellScreen(
                    container = currentContainer,
                    actionLauncher = actionLauncher,
                    useFakeMode = useFakeMode,
                    selectedPreset = selectedPreset,
                    themeMode = themeMode,
                    dynamicColorEnabled = dynamicColorEnabled,
                    onThemeModeChange = { nextMode ->
                        themeMode = nextMode
                        prefs.edit().putString(KEY_THEME_MODE, nextMode.name).apply()
                    },
                    onDynamicColorChange = { nextDynamic ->
                        dynamicColorEnabled = nextDynamic
                        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, nextDynamic).apply()
                    },
                    onToggleFakeMode = { nextFake -> useFakeMode = nextFake },
                    onSelectPreset = { nextPreset -> selectedPresetName = nextPreset.name },
                    onShareLogFile = ::shareLogFile,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val spaceApp = application as SpaceApplication
        // 每次打开或切回 App 时顺手检查是否到了补拍轻量空间快照的时间（兜底国产系统杀后台）
        lifecycleScope.launch {
            spaceApp.activeContainer.storageBillFacade.checkAndCaptureSnapshotIfNeeded()
        }
    }

    private fun shareLogFile(filePath: String) {
        val file = File(filePath)
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(this, "$packageName.logprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "导出「去芜」排障日志"))
    }
}

/**
 * 响应式主导航壳：
 * - 紧凑屏宽 (< 600dp)：使用底部悬浮磨玻璃胶囊导航栏（带切页图标微动效），页面内容自然流过底栏下方并通过 LocalBottomBarInset 预留安全滚动区；
 * - 宽屏 / 横屏 / 折叠屏 (>= 600dp)：左侧展示带同类切页动效的 NavigationRail，右侧内容区居中限制最大阅读宽度。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Stage3ShellScreen(
    container: SpaceAppContainer,
    actionLauncher: SystemActionLauncher,
    useFakeMode: Boolean,
    selectedPreset: FakePreset,
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onToggleFakeMode: (Boolean) -> Unit,
    onSelectPreset: (FakePreset) -> Unit,
    onShareLogFile: (String) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    // 默认收起调试栏，避免首屏视觉被开发控制条抢占
    var debugPanelExpanded by rememberSaveable { mutableStateOf(false) }
    val swipeImmersiveState = remember(useFakeMode, selectedPreset) { SwipeImmersiveHostState() }
    val fileSelectionBarState = remember(useFakeMode, selectedPreset) { FileSelectionBarHostState() }

    val permissions by container.systemStatusFacade.permissionsState.collectAsState()
    val hasPermissionAlert = !permissions.hasCoreScanPermissions

    // 切换真假数据容器或假数据预设时主动刷新权限快照，保持顶栏齿轮红点状态准确
    LaunchedEffect(container, useFakeMode, selectedPreset) {
        container.systemStatusFacade.refreshPermissions()
    }

    // 切换离开发送划卡页、打开设置或切主 Tab 时自动收起沉浸滑卡与文件多选操作栏
    LaunchedEffect(selectedTab, showSettings) {
        if (selectedTab != 2 || showSettings) {
            swipeImmersiveState.isImmersiveRequested = false
        }
        fileSelectionBarState.clear()
    }

    LaunchedEffect(swipeImmersiveState.isImmersiveRequested) {
        if (swipeImmersiveState.isImmersiveRequested) {
            fileSelectionBarState.clear()
        }
    }

    // 沉浸划卡模式下按下系统返回键：先丝滑退出沉浸模式回到预览态
    BackHandler(enabled = swipeImmersiveState.isImmersiveRequested) {
        swipeImmersiveState.isImmersiveRequested = false
    }

    // 在设置子页按下系统返回键时返回主 Tab 视图
    BackHandler(enabled = showSettings) {
        showSettings = false
    }

    // 文件多选模式下按下系统返回键：先取消勾选并让底栏右滑回主菜单
    BackHandler(enabled = fileSelectionBarState.isActive) {
        fileSelectionBarState.activeConfig?.onCancel?.invoke()
    }

    // 菜单胶囊中「滑卡」与「找文件」互换位置，「滑卡」正居中作为核心入口
    val tabs = remember {
        listOf(
            CapsuleNavTab("概览", Icons.Rounded.Home, NavIconAnimationKind.HOME_HOP),
            CapsuleNavTab("应用", Icons.AutoMirrored.Rounded.List, NavIconAnimationKind.LIST_TILT),
            CapsuleNavTab("滑卡", Icons.Rounded.Star, NavIconAnimationKind.STAR_SWIRL),
            CapsuleNavTab("账单", Icons.Rounded.DateRange, NavIconAnimationKind.BILL_NOD),
            CapsuleNavTab("找文件", Icons.Rounded.Search, NavIconAnimationKind.SEARCH_SWEEP),
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val useNavigationRail = maxWidth >= 600.dp
        val baseBlurFraction = swipeImmersiveState.baseBlurFraction.coerceIn(0f, 1f)
        val supportsGpuBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val baseBlurModifier = if (supportsGpuBlur && baseBlurFraction > 0.01f) {
            Modifier.blur((20f * baseBlurFraction).dp, BlurredEdgeTreatment.Rectangle)
        } else {
            Modifier
        }

        if (useNavigationRail) {
            CompositionLocalProvider(LocalBottomBarInset provides 0.dp) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .then(baseBlurModifier),
                    ) {
                        if (!showSettings) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                modifier = Modifier.fillMaxHeight(),
                            ) {
                                val extColors = LocalPhoneSpaceColors.current
                                val railSelectedColor = extColors.capsuleSelectedInk
                                val railUnselectedColor = extColors.capsuleUnselectedInk
                                val railIndicatorColor = extColors.capsuleSelectedBg
                                Spacer(modifier = Modifier.weight(1f))
                                tabs.forEachIndexed { index, tab ->
                                    val isSelected = selectedTab == index
                                    NavigationRailItem(
                                        selected = isSelected,
                                        onClick = { selectedTab = index },
                                        icon = {
                                            AnimatedNavIcon(
                                                icon = tab.icon,
                                                contentDescription = tab.title,
                                                selected = isSelected,
                                                animationKind = tab.animationKind,
                                                tint = if (isSelected) railSelectedColor else railUnselectedColor,
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.title,
                                                maxLines = 1,
                                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                            )
                                        },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = railSelectedColor,
                                            selectedTextColor = railSelectedColor,
                                            indicatorColor = railIndicatorColor,
                                            unselectedIconColor = railUnselectedColor,
                                            unselectedTextColor = railUnselectedColor,
                                        ),
                                    )
                                }
                                Spacer(modifier = Modifier.weight(1f))
                            }
                            // 使用极细发丝分割线衔接侧边导览栏与主内容区，保持素瓷界面克制质感
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .widthIn(min = 1.dp, max = 1.dp)
                                    .background(LocalPhoneSpaceColors.current.dividerHairline),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            ShellBodyContent(
                                container = container,
                                actionLauncher = actionLauncher,
                                useFakeMode = useFakeMode,
                                selectedPreset = selectedPreset,
                                selectedTab = selectedTab,
                                showSettings = showSettings,
                                debugPanelExpanded = debugPanelExpanded,
                                hasPermissionAlert = hasPermissionAlert,
                                themeMode = themeMode,
                                dynamicColorEnabled = dynamicColorEnabled,
                                swipeImmersiveState = swipeImmersiveState,
                                fileSelectionBarState = fileSelectionBarState,
                                onThemeModeChange = onThemeModeChange,
                                onDynamicColorChange = onDynamicColorChange,
                                onToggleDebugExpanded = { debugPanelExpanded = !debugPanelExpanded },
                                onToggleFakeMode = onToggleFakeMode,
                                onSelectPreset = onSelectPreset,
                                onOpenSettings = { showSettings = true },
                                onCloseSettings = { showSettings = false },
                                onShareLogFile = onShareLogFile,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .widthIn(max = PhoneSpaceSpacing.maxContentWidth)
                                    .fillMaxWidth(),
                            )

                            var lastRailBarConfig by remember { mutableStateOf<FileSelectionBarConfig?>(null) }
                            fileSelectionBarState.activeConfig?.let { lastRailBarConfig = it }
                            androidx.compose.animation.AnimatedVisibility(
                                visible = !showSettings && fileSelectionBarState.isActive,
                                // 宽屏多选操作栏非对称弹簧进出场：位移用空间弹簧，透明度用 0% 过冲效果弹簧，退场更利落
                                enter = slideInVertically(
                                    initialOffsetY = { it },
                                    animationSpec = PhoneSpaceMotion.spatialDefault(),
                                ) + fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault()),
                                exit = slideOutVertically(
                                    targetOffsetY = { it },
                                    animationSpec = PhoneSpaceMotion.spatialFast(),
                                ) + fadeOut(animationSpec = PhoneSpaceMotion.effectsFast()),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                val cfg = fileSelectionBarState.activeConfig ?: lastRailBarConfig
                                if (cfg != null) {
                                    FrostedFileSelectionActionBar(config = cfg)
                                }
                            }
                        }
                    }

                    if (baseBlurFraction > 0.01f) {
                        // 底层被模糊时拦截所有残余点击，避免误触导览或列表项
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    if (supportsGpuBlur) {
                                        Color.Transparent
                                    } else {
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.72f * baseBlurFraction)
                                    }
                                )
                                .pointerInput(Unit) { detectTapGestures { } },
                        )
                    }

                    if (selectedTab == 2 && !showSettings &&
                        (swipeImmersiveState.isImmersiveRequested || swipeImmersiveState.isOverlayActive)
                    ) {
                        SwipeImmersiveOverlay(
                            photoSwipeFacade = container.photoSwipeFacade,
                            immersiveHostState = swipeImmersiveState,
                        )
                    }
                }
            }
        } else {
            val density = LocalDensity.current
            val isImeVisible = WindowInsets.ime.getBottom(density) > 0
            val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            // 仅在底栏可见且软键盘未弹出时注入底部悬浮胶囊安全边距
            val bottomInset = if (!showSettings && !isImeVisible) navBarBottom + 92.dp else 0.dp

            CompositionLocalProvider(LocalBottomBarInset provides bottomInset) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    // ==================== 底层主界面 + 悬浮菜单胶囊层 ====================
                    // 当进入沉浸划卡模式时，这一整层（包括菜单胶囊本身）会被一同高斯模糊并推入背景图层
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(baseBlurModifier),
                    ) {
                        ShellBodyContent(
                            container = container,
                            actionLauncher = actionLauncher,
                            useFakeMode = useFakeMode,
                            selectedPreset = selectedPreset,
                            selectedTab = selectedTab,
                            showSettings = showSettings,
                            debugPanelExpanded = debugPanelExpanded,
                            hasPermissionAlert = hasPermissionAlert,
                            themeMode = themeMode,
                            dynamicColorEnabled = dynamicColorEnabled,
                            swipeImmersiveState = swipeImmersiveState,
                            fileSelectionBarState = fileSelectionBarState,
                            onThemeModeChange = onThemeModeChange,
                            onDynamicColorChange = onDynamicColorChange,
                            onToggleDebugExpanded = { debugPanelExpanded = !debugPanelExpanded },
                            onToggleFakeMode = onToggleFakeMode,
                            onSelectPreset = onSelectPreset,
                            onOpenSettings = { showSettings = true },
                            onCloseSettings = { showSettings = false },
                            onShareLogFile = onShareLogFile,
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .let { baseModifier ->
                                    if (showSettings) {
                                        baseModifier.windowInsetsPadding(WindowInsets.navigationBars)
                                    } else {
                                        baseModifier
                                    }
                                },
                        )

                        // 悬浮磨玻璃胶囊底部菜单：支持普通导航与长按多选「取消/转发/删除」左右快速滑切
                        var lastBarConfig by remember { mutableStateOf<FileSelectionBarConfig?>(null) }
                        fileSelectionBarState.activeConfig?.let { lastBarConfig = it }

                        AnimatedVisibility(
                            visible = (!showSettings && !isImeVisible) || fileSelectionBarState.isActive,
                            // 底部悬浮胶囊显隐采用非对称弹簧：进场舒展、退场升一档刚度更快收起
                            enter = slideInVertically(
                                initialOffsetY = { it },
                                animationSpec = PhoneSpaceMotion.spatialDefault(),
                            ) + fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault()),
                            exit = slideOutVertically(
                                targetOffsetY = { it },
                                animationSpec = PhoneSpaceMotion.spatialFast(),
                            ) + fadeOut(animationSpec = PhoneSpaceMotion.effectsFast()),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            val recoil = swipeImmersiveState.menuCapsuleRecoil
                            AnimatedContent(
                                targetState = fileSelectionBarState.isActive,
                                label = "bottomCapsuleSelectionSwap",
                                transitionSpec = {
                                    // 空间位移与透明度严格解耦：滑入用灵动弹簧 ExpressiveDefault，滑出用快速空间弹簧 SpatialFast，淡入淡出用 0% 过冲 Effects
                                    val transition = if (targetState) {
                                        // 进入多选态：原导航菜单整体快速向左滑出，多选操作胶囊从右侧弹性切入
                                        val enter = slideInHorizontally(
                                            animationSpec = PhoneSpaceMotion.expressiveDefault(),
                                        ) { width -> width + width / 6 } + fadeIn(
                                            animationSpec = PhoneSpaceMotion.effectsDefault(),
                                        )
                                        val exit = slideOutHorizontally(
                                            animationSpec = PhoneSpaceMotion.spatialFast(),
                                        ) { width -> -width - width / 5 } + fadeOut(
                                            animationSpec = PhoneSpaceMotion.effectsFast(),
                                        )
                                        enter togetherWith exit
                                    } else {
                                        // 取消或操作完成：操作胶囊向右滑出，原导航菜单从左侧优雅右滑回归
                                        val enter = slideInHorizontally(
                                            animationSpec = PhoneSpaceMotion.expressiveDefault(),
                                        ) { width -> -width - width / 6 } + fadeIn(
                                            animationSpec = PhoneSpaceMotion.effectsDefault(),
                                        )
                                        val exit = slideOutHorizontally(
                                            animationSpec = PhoneSpaceMotion.spatialFast(),
                                        ) { width -> width + width / 5 } + fadeOut(
                                            animationSpec = PhoneSpaceMotion.effectsFast(),
                                        )
                                        enter togetherWith exit
                                    }
                                    transition.using(SizeTransform(clip = false))
                                },
                            ) { selectionActive ->
                                if (selectionActive) {
                                    val cfg = fileSelectionBarState.activeConfig ?: lastBarConfig
                                    if (cfg != null) {
                                        FrostedFileSelectionActionBar(config = cfg)
                                    }
                                } else {
                                    FrostedCapsuleBottomBar(
                                        tabs = tabs,
                                        selectedIndex = selectedTab,
                                        onSelectTab = { selectedTab = it },
                                        modifier = Modifier
                                            .onGloballyPositioned { coords ->
                                                swipeImmersiveState.menuCapsuleBoundsInRoot = coords.boundsInRoot()
                                            }
                                            .graphicsLayer {
                                                scaleY = 1f - 0.045f * recoil
                                                scaleX = 1f + 0.012f * recoil
                                            },
                                    )
                                }
                            }
                        }
                    }

                    // 沉浸开启期间屏蔽底层点击事件，同时为 Android 11 提供平滑降级模糊遮罩
                    if (baseBlurFraction > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    if (supportsGpuBlur) {
                                        Color.Transparent
                                    } else {
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.72f * baseBlurFraction)
                                    }
                                )
                                .pointerInput(Unit) { detectTapGestures { } },
                        )
                    }

                    // ==================== 顶层：沉浸式滑卡与两段分裂操作台 ====================
                    if (selectedTab == 2 && !showSettings &&
                        (swipeImmersiveState.isImmersiveRequested || swipeImmersiveState.isOverlayActive)
                    ) {
                        SwipeImmersiveOverlay(
                            photoSwipeFacade = container.photoSwipeFacade,
                            immersiveHostState = swipeImmersiveState,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShellBodyContent(
    container: SpaceAppContainer,
    actionLauncher: SystemActionLauncher,
    useFakeMode: Boolean,
    selectedPreset: FakePreset,
    selectedTab: Int,
    showSettings: Boolean,
    debugPanelExpanded: Boolean,
    hasPermissionAlert: Boolean,
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    swipeImmersiveState: SwipeImmersiveHostState,
    fileSelectionBarState: FileSelectionBarHostState,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onToggleDebugExpanded: () -> Unit,
    onToggleFakeMode: (Boolean) -> Unit,
    onSelectPreset: (FakePreset) -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onShareLogFile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        if (BuildConfig.DEBUG) {
            DebugPresetBar(
                useFakeMode = useFakeMode,
                selectedPreset = selectedPreset,
                expanded = debugPanelExpanded,
                onToggleExpanded = onToggleDebugExpanded,
                onToggleFakeMode = onToggleFakeMode,
                onSelectPreset = onSelectPreset,
            )
        }

        // 用 (useFakeMode, selectedPreset) 作为 key，确保切换 7 种假数据预设时所有子页立即重建并重拉数据
        key(useFakeMode, selectedPreset) {
            // 设置子页与主 Tab 之间采用 Material 3 Fade Through（淡出旧页 + 微缩放大淡入新页，不做横向滑动）
            AnimatedContent(
                targetState = showSettings,
                label = "settingsSubScreenFadeThrough",
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val enter = fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault()) +
                        scaleIn(
                            initialScale = 0.96f,
                            animationSpec = PhoneSpaceMotion.spatialDefault(),
                        )
                    val exit = fadeOut(animationSpec = PhoneSpaceMotion.effectsFast())
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
            ) { isSettings ->
                if (isSettings) {
                    SettingsStage3Screen(
                        systemStatusFacade = container.systemStatusFacade,
                        actionLauncher = actionLauncher,
                        onShareExportedLog = onShareLogFile,
                        onBack = onCloseSettings,
                        isFakeMode = container.isFakeMode,
                        themeMode = themeMode,
                        onThemeModeChange = onThemeModeChange,
                        dynamicColorEnabled = dynamicColorEnabled,
                        onDynamicColorChange = onDynamicColorChange,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    // 一级底部导航切换语法：严格采用 Fade Through（淡入+0.96微缩放 / 快速淡出），禁止无关联主 Tab 之间左右横滑
                    AnimatedContent(
                        targetState = selectedTab,
                        label = "mainTabFadeThrough",
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            val enter = fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault()) +
                                scaleIn(
                                    initialScale = 0.96f,
                                    animationSpec = PhoneSpaceMotion.spatialDefault(),
                                )
                            val exit = fadeOut(animationSpec = PhoneSpaceMotion.effectsFast())
                            (enter togetherWith exit).using(SizeTransform(clip = false))
                        },
                    ) { activeTab ->
                        when (activeTab) {
                            0 -> DashboardStage3Screen(
                                overviewFacade = container.storageOverviewFacade,
                                systemStatusFacade = container.systemStatusFacade,
                                actionLauncher = actionLauncher,
                                isFakeMode = container.isFakeMode,
                                onOpenSettings = onOpenSettings,
                                hasPermissionAlert = hasPermissionAlert,
                                selectionBarHostState = fileSelectionBarState,
                            )

                            1 -> AppsStage3Screen(
                                appSpaceFacade = container.appSpaceFacade,
                                systemStatusFacade = container.systemStatusFacade,
                                actionLauncher = actionLauncher,
                                isFakeMode = container.isFakeMode,
                                onOpenSettings = onOpenSettings,
                                hasPermissionAlert = hasPermissionAlert,
                            )

                            2 -> SwipeStage3Screen(
                                photoSwipeFacade = container.photoSwipeFacade,
                                actionLauncher = actionLauncher,
                                isFakeMode = container.isFakeMode,
                                immersiveHostState = swipeImmersiveState,
                                onOpenSettings = onOpenSettings,
                                hasPermissionAlert = hasPermissionAlert,
                            )

                            3 -> BillsStage3Screen(
                                billFacade = container.storageBillFacade,
                                isFakeMode = container.isFakeMode,
                                onOpenSettings = onOpenSettings,
                                hasPermissionAlert = hasPermissionAlert,
                            )

                            else -> FilesStage3Screen(
                                fileCategoryFacade = container.fileCategoryFacade,
                                actionLauncher = actionLauncher,
                                isFakeMode = container.isFakeMode,
                                onOpenSettings = onOpenSettings,
                                hasPermissionAlert = hasPermissionAlert,
                                selectionBarHostState = fileSelectionBarState,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Debug 调试预设切换条：
 * 默认收起为紧凑状态条（保底 44dp 触控热区），展开后支持切换真机存储或 7 种假数据预设。
 */
@Composable
private fun DebugPresetBar(
    useFakeMode: Boolean,
    selectedPreset: FakePreset,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleFakeMode: (Boolean) -> Unit,
    onSelectPreset: (FakePreset) -> Unit,
) {
    val presetLabels = remember {
        listOf(
            FakePreset.NORMAL to "常规",
            FakePreset.STORAGE_CRITICAL to "98%告急",
            FakePreset.ALL_DENIED to "全拒权",
            FakePreset.HUGE_DIRECTORY to "5千项目录",
            FakePreset.MINI_BILL_3DAYS to "3天迷你账单",
            FakePreset.MULTI_WEEK_BILLS to "多周账单",
            FakePreset.TRASH_EXPIRING to "回收站临期",
        )
    }
    val currentLabel = presetLabels.firstOrNull { it.first == selectedPreset }?.second ?: selectedPreset.name

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (useFakeMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                            ),
                    )
                    Text(
                        text = if (useFakeMode) "DEBUG · 假数据 ($currentLabel)" else "DEBUG · 真实手机存储",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (expanded) "收起" else "切换",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (expanded) "收起调试栏" else "展开调试栏",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                // Debug 面板展开/收起同步遵循非对称 Spatial + Effects 解耦规范
                enter = expandVertically(animationSpec = PhoneSpaceMotion.spatialDefault()) +
                    fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault()),
                exit = shrinkVertically(animationSpec = PhoneSpaceMotion.spatialFast()) +
                    fadeOut(animationSpec = PhoneSpaceMotion.effectsFast()),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (useFakeMode) "当前数据源：假数据预设" else "当前数据源：真机存储空间",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Switch(
                            checked = useFakeMode,
                            onCheckedChange = onToggleFakeMode,
                        )
                    }
                    if (useFakeMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            presetLabels.forEach { (preset, label) ->
                                CapsuleFilterChip(
                                    selected = selectedPreset == preset,
                                    onClick = { onSelectPreset(preset) },
                                    label = label,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
