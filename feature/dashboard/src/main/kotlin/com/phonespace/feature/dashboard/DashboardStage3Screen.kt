package com.phonespace.feature.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phonespace.core.common.PageRequest
import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.AccuracyLevel
import com.phonespace.core.contract.DataSourceKind
import com.phonespace.core.contract.DirectoryEntry
import com.phonespace.core.contract.DirectoryListing
import com.phonespace.core.contract.FolderExplanation
import com.phonespace.core.contract.FolderRiskLevel
import com.phonespace.core.contract.OwnershipNode
import com.phonespace.core.contract.PermissionState
import com.phonespace.core.contract.PublicFileActionLimits
import com.phonespace.core.contract.ScanStage
import com.phonespace.core.contract.StorageOverviewFacade
import com.phonespace.core.contract.StorageOverviewSnapshot
import com.phonespace.core.contract.SystemActionKind
import com.phonespace.core.contract.SystemActionLauncher
import com.phonespace.core.contract.SystemStatusFacade
import com.phonespace.core.contract.TaskState
import com.phonespace.core.designsystem.CapsuleTabTransitionContainer
import com.phonespace.core.designsystem.CollapsibleHeaderContainer
import com.phonespace.core.designsystem.FeedbackStateCard
import com.phonespace.core.designsystem.FileSelectionBarConfig
import com.phonespace.core.designsystem.FileSelectionBarHostState
import com.phonespace.core.designsystem.FrostedCapsuleSegmentedControl
import com.phonespace.core.designsystem.GroupedListItemSurface
import com.phonespace.core.designsystem.LocalBottomBarInset
import com.phonespace.core.designsystem.LocalPhoneSpaceColors
import com.phonespace.core.designsystem.PageHeaderBar
import com.phonespace.core.designsystem.PermanentDeleteFilesConfirmDialog
import com.phonespace.core.designsystem.PhoneSpaceCornerRadius
import com.phonespace.core.designsystem.PhoneSpaceElevation
import com.phonespace.core.designsystem.PhoneSpaceMotion
import com.phonespace.core.designsystem.PhoneSpaceSpacing
import com.phonespace.core.designsystem.PremiumCardSurface
import com.phonespace.core.designsystem.SectionHeader
import com.phonespace.core.designsystem.SelectableFileCardRow
import com.phonespace.core.designsystem.SettingsEntryButton
import com.phonespace.core.designsystem.SkeletonLoadingCard
import com.phonespace.core.designsystem.StatusPillBadge
import com.phonespace.core.designsystem.rememberPhoneSpaceHaptics
import com.phonespace.core.designsystem.tactilePressScale
import kotlinx.coroutines.launch

/**
 * 阶段 3 精修版全盘可视化首页（设计系统统一版）：
 * - 统一使用 PageHeaderBar / SettingsEntryButton / SectionHeader / SkeletonLoadingCard / FeedbackStateCard；
 * - 英雄仪表卡从 LocalPhoneSpaceColors 读取渐变与高亮色，并在宽屏 (>=560dp) 自动切换 4 列横排；
 * - 目录透视修复了 5000 项大目录卡顿：改用 LazyColumn 真正的虚拟化 itemsIndexed + GroupedListItemSurface。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardStage3Screen(
    overviewFacade: StorageOverviewFacade,
    systemStatusFacade: SystemStatusFacade,
    actionLauncher: SystemActionLauncher,
    isFakeMode: Boolean,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
    hasPermissionAlert: Boolean = false,
    selectionBarHostState: FileSelectionBarHostState? = null,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val bottomInset = LocalBottomBarInset.current
    // 获取统一触觉反馈控制器，用于点击、重新校准等轻量刻度反馈
    val haptics = rememberPhoneSpaceHaptics()
    val overviewState by overviewFacade.overviewState.collectAsStateWithLifecycle()
    val permissions by systemStatusFacade.permissionsState.collectAsStateWithLifecycle()

    var subTab by rememberSaveable { mutableIntStateOf(0) } // 0 = 空间全景, 1 = 目录透视
    // 控制上层标题与切换栏是否向上隐去；滑回列表最顶部或点击顶部倒三角自动拉回
    var isHeaderCollapsed by rememberSaveable { mutableStateOf(false) }
    val overviewListState = rememberLazyListState()
    val directoryListState = rememberLazyListState()
    val activeContentAtTop by remember {
        derivedStateOf {
            val st = if (subTab == 0) overviewListState else directoryListState
            st.firstVisibleItemIndex == 0 && st.firstVisibleItemScrollOffset == 0
        }
    }

    LaunchedEffect(overviewFacade, isFakeMode) {
        systemStatusFacade.refreshPermissions()
        overviewFacade.startOrRefreshScan(forceFullRecalibration = false)
    }

    // 切离「目录透视」分页时确保退出多选并右滑恢复底部导航胶囊
    LaunchedEffect(subTab) {
        if (subTab != 1) {
            selectionBarHostState?.clearIfOwner(DIRECTORY_SELECTION_OWNER)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        CollapsibleHeaderContainer(
            isCollapsed = isHeaderCollapsed,
            onCollapsedChange = { isHeaderCollapsed = it },
            isContentAtTop = activeContentAtTop,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = PhoneSpaceSpacing.screenHorizontal),
            headerContent = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val snapshot = (overviewState as? TaskState.Success)?.data
                val (stageLabel, dotColor) = when (snapshot?.scanStage) {
                    ScanStage.QUICK_MEDIASTORE -> "快速估算完成" to MaterialTheme.colorScheme.tertiary
                    ScanStage.FULL_CALIBRATING -> "后台校准中 ${snapshot.scannedFileCount} 项" to MaterialTheme.colorScheme.primary
                    ScanStage.CALIBRATED -> "已精确校准 · ${snapshot.scannedFileCount} 项" to MaterialTheme.colorScheme.secondary
                    else -> if (overviewState is TaskState.Loading) {
                        "正在扫描…" to MaterialTheme.colorScheme.primary
                    } else {
                        "准备就绪" to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                }

                PageHeaderBar(
                    title = "手机空间",
                    subtitle = stageLabel,
                    subtitleLeadingDotColor = dotColor,
                    actions = {
                        IconButton(
                            onClick = {
                                // 重新校准扫描触发清脆点击反馈
                                haptics.tapTick()
                                scope.launch { overviewFacade.startOrRefreshScan(forceFullRecalibration = true) }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "重新校准",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (onOpenSettings != null) {
                            SettingsEntryButton(
                                hasAlert = hasPermissionAlert,
                                onClick = {
                                    // 打开设置入口触发轻量点击触觉反馈
                                    haptics.tapTick()
                                    onOpenSettings()
                                },
                            )
                        }
                    },
                )

                if ((overviewState as? TaskState.Success)?.data?.scanStage == ScanStage.FULL_CALIBRATING) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(PhoneSpaceCornerRadius.full)),
                    )
                }

                val subTabs = listOf("空间全景", "目录透视")
                FrostedCapsuleSegmentedControl(
                    options = subTabs,
                    selectedIndex = subTab,
                    onSelect = { subTab = it },
                )
            }
        },
        content = { contentModifier ->
            when (val state = overviewState) {
                is TaskState.Idle, is TaskState.Loading -> {
                    val msg = (state as? TaskState.Loading)?.message ?: "正在读取手机存储信息…"
                    Box(modifier = contentModifier.padding(top = 12.dp)) {
                        SkeletonLoadingCard(message = msg, rowCount = 4)
                    }
                }

                is TaskState.Error -> {
                    Box(modifier = contentModifier.padding(top = 12.dp)) {
                        FeedbackStateCard(
                            title = "读取空间数据受阻",
                            message = state.userMessage,
                            icon = Icons.Rounded.Warning,
                            isError = true,
                            actionLabel = "重试扫描",
                            onAction = {
                                haptics.tapTick()
                                scope.launch { overviewFacade.startOrRefreshScan(forceFullRecalibration = true) }
                            },
                        )
                    }
                }

                is TaskState.NeedsUserAction -> {
                    Box(modifier = contentModifier.padding(top = 12.dp)) {
                        FeedbackStateCard(
                            title = "需要完成授权操作",
                            message = state.action.userHint,
                            icon = Icons.Rounded.Info,
                            isWarning = true,
                        )
                    }
                }

                is TaskState.Success -> {
                    val successSnapshot = state.data
                    CapsuleTabTransitionContainer(
                        targetTab = subTab,
                        label = "dashboardSubTabTransition",
                        modifier = contentModifier,
                    ) { activeSubTab ->
                        if (activeSubTab == 0) {
                            OverviewAndOwnershipStage3SubView(
                                snapshot = successSnapshot,
                                hasCoreScanPermissions = permissions.hasCoreScanPermissions,
                                usageStatsGranted = permissions.usageStatsAccess == PermissionState.GRANTED,
                                allFilesGranted = permissions.allFilesAccess == PermissionState.GRANTED,
                                isHeaderCollapsed = isHeaderCollapsed,
                                overviewFacade = overviewFacade,
                                systemStatusFacade = systemStatusFacade,
                                actionLauncher = actionLauncher,
                                listState = overviewListState,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            DirectoryAndTreemapStage3SubView(
                                overviewFacade = overviewFacade,
                                actionLauncher = actionLauncher,
                                isFakeMode = isFakeMode,
                                snapshot = successSnapshot,
                                listState = directoryListState,
                                selectionBarHostState = selectionBarHostState,
                                onShowTip = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 10.dp),
                            )
                        }
                    }
                }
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
private fun OverviewAndOwnershipStage3SubView(
    snapshot: StorageOverviewSnapshot,
    hasCoreScanPermissions: Boolean,
    usageStatsGranted: Boolean,
    allFilesGranted: Boolean,
    isHeaderCollapsed: Boolean,
    overviewFacade: StorageOverviewFacade,
    systemStatusFacade: SystemStatusFacade,
    actionLauncher: SystemActionLauncher,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val extColors = LocalPhoneSpaceColors.current
    val bottomInset = LocalBottomBarInset.current
    // 统一触觉反馈控制器，用于胶囊说明、明细行点选等交互
    val haptics = rememberPhoneSpaceHaptics()
    val rec = snapshot.reconciliation
    val usedStructured = remember(rec.usedBytes) { StorageSizeFormatter.formatStructured(rec.usedBytes) }
    val usedRatio = remember(rec.usedBytes, rec.totalBytes) {
        if (rec.totalBytes > 0L) (rec.usedBytes.toDouble() / rec.totalBytes.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
    }
    val usedPercent = (usedRatio * 100f).toInt().coerceIn(0, 100)
    val isCriticalStorage = usedRatio >= 0.90f

    // 初始保持全段高亮清晰无额外边框选中；用户点选某一分段时可切换高亮（再次点击恢复全部）
    var selectedSegmentId by remember(snapshot.macroSegments) {
        mutableStateOf<String?>(null)
    }
    var showSystemOtherDialog by remember { mutableStateOf(false) }
    var activeOwnershipNode by remember { mutableStateOf<OwnershipNode?>(null) }
    var activeExplanation by remember { mutableStateOf<FolderExplanation?>(null) }

    if (showSystemOtherDialog) {
        AlertDialog(
            onDismissRequest = { showSystemOtherDialog = false },
            title = { Text("为什么叫“系统与其他”？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Android 手机里有很大一块空间由系统内核、出厂预装分区、文件索引表以及系统锁定区共同构成，第三方工具无法把它们全部拆细。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "我们坚持“讲得清、不糊弄”原则：用【总已用空间 − 已安装应用(按UID去重) − 公共目录文件 − 回收站暂存】算出真实差额，统称为“系统与其他”（当前约 ${StorageSizeFormatter.format(rec.systemAndOtherBytes)}），绝不编造虚假细分目录。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSystemOtherDialog = false }) { Text("明白了") }
            },
        )
    }

    activeOwnershipNode?.let { node ->
        val ratio = if (rec.totalBytes > 0L) (node.sizeBytes * 100.0 / rec.totalBytes) else 0.0
        AlertDialog(
            onDismissRequest = { activeOwnershipNode = null },
            title = { Text(node.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "占用体积：${StorageSizeFormatter.format(node.sizeBytes)}（占全盘 ${String.format("%.1f%%", ratio)}）",
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "数据来源：${sourceLabel(node.dataSource)} · 统计精度：${accuracyLabel(node.accuracy)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (node.isPrivateLocked) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text(
                                text = "这是系统锁定保护的私有空间，本应用绝不越权读取或修改其中文件。",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                    Text(node.description, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val targetLabel = node.label
                        activeOwnershipNode = null
                        scope.launch {
                            activeExplanation = overviewFacade.explainFolder(targetLabel)
                        }
                    },
                ) {
                    Text("查人话百科")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeOwnershipNode = null }) { Text("关闭") }
            },
        )
    }

    activeExplanation?.let { exp ->
        FolderExplanationDialog(
            explanation = exp,
            onDismiss = { activeExplanation = null },
        )
    }

    // 测量静止初始可视高度与上方双胶囊总高度，让「空间构成明细」初始自然落在底部菜单胶囊左上方；
    // 仅在顶栏展开且位于顶部时刷新基准视口高度，避免上滑收纳顶栏时发生布局高度跳变
    var restingViewportHeightPx by remember { mutableIntStateOf(0) }
    var topCardsHeightPx by remember { mutableIntStateOf(0) }
    var titleRowWidthPx by remember { mutableIntStateOf(0) }
    var titleTextWidthPx by remember { mutableIntStateOf(0) }

    val topPaddingDp = 10.dp
    val titleBandHeightDp = 54.dp
    val topPaddingPx = with(density) { topPaddingDp.toPx() }
    val titleBandHeightPx = with(density) { titleBandHeightDp.toPx() }
    val bottomInsetPx = with(density) { bottomInset.toPx() }

    val breathingSpacerPx = if (restingViewportHeightPx > 0 && topCardsHeightPx > 0) {
        (restingViewportHeightPx - topPaddingPx - bottomInsetPx - titleBandHeightPx - topCardsHeightPx)
            .coerceAtLeast(with(density) { 24.dp.toPx() })
    } else {
        with(density) { 120.dp.toPx() }
    }
    val revealRangePx = maxOf(
        with(density) { 165.dp.toPx() },
        minOf(
            with(density) { 250.dp.toPx() },
            breathingSpacerPx + with(density) { 56.dp.toPx() },
        ),
    )

    val rawScrollPx by remember(revealRangePx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) {
                listState.firstVisibleItemScrollOffset.toFloat()
            } else {
                revealRangePx
            }
        }
    }
    val revealProgress by remember(revealRangePx) {
        derivedStateOf { (rawScrollPx / revealRangePx).coerceIn(0f, 1f) }
    }
    val cardUnfurl = ((revealProgress - 0.06f) / 0.84f).coerceIn(0f, 1f)
    val cardEase = FastOutSlowInEasing.transform(cardUnfurl)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                val atRestTop = !isHeaderCollapsed &&
                    listState.firstVisibleItemIndex == 0 &&
                    listState.firstVisibleItemScrollOffset == 0
                if (restingViewportHeightPx == 0 || atRestTop) {
                    restingViewportHeightPx = size.height
                }
            },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = topPaddingDp, bottom = bottomInset + 28.dp),
        ) {
            // Item 0：上方双胶囊舞台（随下滑主动后退缩小并被推起的空间构成明细顺势压下）
            item(key = "hero_stage") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(0f)
                            .onSizeChanged { topCardsHeightPx = it.height }
                            .graphicsLayer {
                                val easeP = FastOutSlowInEasing.transform(revealProgress)
                                val scale = lerp(1f, 0.86f, easeP)
                                scaleX = scale
                                scaleY = scale
                                alpha = lerp(1f, 0.24f, easeP)
                                // 滞后位移，形成明细向上抬升把上面两张胶囊往后压的纵深视差感
                                translationY = rawScrollPx.coerceAtMost(revealRangePx) * 0.52f
                                rotationX = lerp(0f, 5.5f, easeP)
                                cameraDistance = 16f * density.density
                                transformOrigin = TransformOrigin(0.5f, 0.28f)
                            },
                    ) {
                        val heroBrush = if (isCriticalStorage) {
                            Brush.linearGradient(
                                listOf(extColors.heroCriticalStart, extColors.heroCriticalMid, extColors.heroCriticalEnd),
                            )
                        } else {
                            Brush.linearGradient(
                                listOf(extColors.heroNormalStart, extColors.heroNormalMid, extColors.heroNormalEnd),
                            )
                        }
                        val isExact = rec.overallAccuracy == AccuracyLevel.EXACT
                        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                        // 深色哑光黑曜石英雄卡外沿保留极细亮边，浅色模式带轻阴影、深色模式零阴影靠边线与顶光区分层级
                        val heroRimColor = if (isDark) {
                            extColors.cardBorderHairline
                        } else {
                            extColors.heroOnSurface.copy(alpha = 0.14f)
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.extraLarge,
                            color = if (isCriticalStorage) extColors.heroCriticalStart else extColors.heroNormalStart,
                            border = BorderStroke(if (isDark) 1.dp else 0.8.dp, heroRimColor),
                            shadowElevation = if (isDark) 0.dp else PhoneSpaceElevation.hero,
                        ) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .background(heroBrush)
                                    .drawWithContent {
                                        drawContent()
                                        // 顶部 1px 金属折光高光边（两端水平羽化透明），贴合哑光黑曜石曲面
                                        val insetPx = PhoneSpaceCornerRadius.xxl.toPx().coerceAtMost(size.width * 0.4f)
                                        val spanWidth = (size.width - insetPx * 2f).coerceAtLeast(0f)
                                        if (spanWidth > 1f) {
                                            drawRect(
                                                brush = Brush.horizontalGradient(
                                                    colors = listOf(Color.Transparent, extColors.heroTopSpecular, Color.Transparent),
                                                    startX = insetPx,
                                                    endX = insetPx + spanWidth,
                                                ),
                                                topLeft = Offset(insetPx, 0f),
                                                size = Size(spanWidth, 1.dp.toPx()),
                                            )
                                        }
                                    }
                                    .padding(PhoneSpaceSpacing.heroPadding),
                            ) {
                                val useFourColumns = maxWidth >= 560.dp
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = "已用手机空间",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = extColors.heroOnSurface.copy(alpha = 0.92f),
                                            )
                                            StatusPillBadge(
                                                text = if (isExact) "精确口径" else "估算口径",
                                                containerColor = extColors.heroOnSurface.copy(alpha = 0.18f),
                                                contentColor = extColors.heroOnSurface,
                                                pillShape = true,
                                            )
                                        }
                                        Text(
                                            text = "$usedPercent%",
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = extColors.heroOnSurface,
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Bottom,
                                    ) {
                                        Row(verticalAlignment = Alignment.Bottom) {
                                            Text(
                                                text = usedStructured.valueText,
                                                style = MaterialTheme.typography.displayMedium,
                                                color = extColors.heroOnSurface,
                                            )
                                            Text(
                                                text = " ${usedStructured.unitText}",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = extColors.heroOnSurface.copy(alpha = 0.85f),
                                                modifier = Modifier.padding(bottom = 6.dp),
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "总容量 ${StorageSizeFormatter.format(rec.totalBytes)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = extColors.heroOnSurface.copy(alpha = 0.78f),
                                            )
                                            Text(
                                                text = "剩余可用 ${StorageSizeFormatter.format(rec.freeBytes)}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (isCriticalStorage) extColors.heroCriticalAccent else extColors.heroFreeAccent,
                                            )
                                        }
                                    }

                                    MacroStorageBarCanvas(
                                        segments = snapshot.macroSegments,
                                        totalBytes = rec.totalBytes,
                                        selectedSegmentId = selectedSegmentId,
                                        onSelectSegment = { seg ->
                                            selectedSegmentId = if (selectedSegmentId == seg.id) null else seg.id
                                        },
                                        showLegend = false,
                                        onDarkSurface = true,
                                    )

                                    HorizontalDivider(color = extColors.heroOnSurface.copy(alpha = 0.16f))

                                    if (useFourColumns) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            HeroInlineStat(
                                                label = "已安装应用(UID去重)",
                                                value = StorageSizeFormatter.format(rec.appsTotalBytes),
                                                modifier = Modifier.weight(1f),
                                            )
                                            HeroInlineStat(
                                                label = "公共文件(真实扫描)",
                                                value = StorageSizeFormatter.format(rec.publicFilesTotalBytes),
                                                modifier = Modifier.weight(1f),
                                            )
                                            HeroInlineStat(
                                                label = "回收站(30天占空间)",
                                                value = StorageSizeFormatter.format(rec.trashedTotalBytes),
                                                modifier = Modifier.weight(1f),
                                            )
                                            HeroInlineStat(
                                                label = "系统与其他(真实差额)",
                                                value = StorageSizeFormatter.format(rec.systemAndOtherBytes),
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                HeroInlineStat(
                                                    label = "已安装应用(UID去重)",
                                                    value = StorageSizeFormatter.format(rec.appsTotalBytes),
                                                    modifier = Modifier.weight(1f),
                                                )
                                                HeroInlineStat(
                                                    label = "公共文件(真实扫描)",
                                                    value = StorageSizeFormatter.format(rec.publicFilesTotalBytes),
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                HeroInlineStat(
                                                    label = "回收站(30天占空间)",
                                                    value = StorageSizeFormatter.format(rec.trashedTotalBytes),
                                                    modifier = Modifier.weight(1f),
                                                )
                                                HeroInlineStat(
                                                    label = "系统与其他(真实差额)",
                                                    value = StorageSizeFormatter.format(rec.systemAndOtherBytes),
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                    }

                                    if (isCriticalStorage) {
                                        HorizontalDivider(color = extColors.heroOnSurface.copy(alpha = 0.16f))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Warning,
                                                contentDescription = "存储告急",
                                                tint = extColors.heroWarningIcon,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = "空间已用 $usedPercent%，接近满容！建议优先清理应用缓存、下载残留与相册连拍废片。",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = extColors.heroOnSurface,
                                            )
                                        }
                                    }

                                    if (rec.isPartitionOnlyEstimate) {
                                        HorizontalDivider(color = extColors.heroOnSurface.copy(alpha = 0.16f))
                                        Text(
                                            text = "口径说明：当前仅统计可用存储分区，授予“使用情况访问权限”后即可对齐手机标称总容量。",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extColors.heroOnSurface.copy(alpha = 0.92f),
                                        )
                                    }
                                }
                            }
                        }

                        // 拉开「已占用手机空间」与「为什么叫系统与其他」两张胶囊的呼吸间隙
                        Spacer(modifier = Modifier.height(18.dp))

                        val explainPillShape = RoundedCornerShape(PhoneSpaceCornerRadius.full)
                        // 升级为光学精瓷全圆胶囊卡：自带触觉微按压缩放、浅色微影/深色顶光，并保留视觉左图标补偿边距
                        PremiumCardSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = explainPillShape,
                            onClick = {
                                // 点击“为什么叫系统与其他”胶囊时给予轻量点击反馈
                                haptics.tapTick()
                                showSystemOtherDialog = true
                            },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "为什么叫“系统与其他”？",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "透明口径说明",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }

                        // 温和权限补充提示：外框 20dp 圆角 + 12dp 内边距，内部按钮采用 8dp 同心圆角（20 - 12 = 8dp）
                        if (!hasCoreScanPermissions) {
                            Spacer(modifier = Modifier.height(14.dp))
                            val noticeOuterRadius = PhoneSpaceCornerRadius.xl
                            val noticePadding = PhoneSpaceSpacing.md
                            val noticeButtonShape = RoundedCornerShape(
                                PhoneSpaceCornerRadius.concentric(noticeOuterRadius, noticePadding),
                            )
                            PremiumCardSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(noticeOuterRadius),
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f),
                                elevated = false,
                            ) {
                                Column(
                                    modifier = Modifier.padding(noticePadding),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "补充两项系统授权，即可算清与“系统设置”对齐的完整空间总账",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (!usageStatsGranted) {
                                            val usageInteractionSource = remember { MutableInteractionSource() }
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        val action = systemStatusFacade.createPermissionRequestAction(
                                                            SystemActionKind.REQUEST_USAGE_STATS
                                                        )
                                                        val granted = actionLauncher.launch(action)
                                                        systemStatusFacade.onSystemActionResult(action.id, granted)
                                                        overviewFacade.startOrRefreshScan(forceFullRecalibration = true)
                                                    }
                                                },
                                                shape = noticeButtonShape,
                                                interactionSource = usageInteractionSource,
                                                modifier = Modifier
                                                    .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                                                    .tactilePressScale(interactionSource = usageInteractionSource),
                                            ) {
                                                Text("授权看 App 体积")
                                            }
                                        }
                                        if (!allFilesGranted) {
                                            val allFilesInteractionSource = remember { MutableInteractionSource() }
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        val action = systemStatusFacade.createPermissionRequestAction(
                                                            SystemActionKind.REQUEST_ALL_FILES_ACCESS
                                                        )
                                                        val granted = actionLauncher.launch(action)
                                                        systemStatusFacade.onSystemActionResult(action.id, granted)
                                                        overviewFacade.startOrRefreshScan(forceFullRecalibration = true)
                                                    }
                                                },
                                                shape = noticeButtonShape,
                                                interactionSource = allFilesInteractionSource,
                                                modifier = Modifier
                                                    .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                                                    .tactilePressScale(interactionSource = allFilesInteractionSource),
                                            ) {
                                                Text("授权扫公共目录")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 呼吸占位：让初进概览页时「空间构成明细」恰好悬停在底部菜单胶囊左上方，下方明细卡片先隐去
                    Spacer(modifier = Modifier.height(with(density) { breathingSpacerPx.toDp() }))
                }
            }

            // Item 1：空间构成明细（文字随上推从左下放大滑移到屏幕中间，下方明细卡同步拉伸升起并压住上方双胶囊）
            item(key = "macro_reveal_section") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(2f),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(titleBandHeightDp)
                            .onSizeChanged { titleRowWidthPx = it.width }
                            .clickable(enabled = revealProgress < 0.45f) {
                                haptics.tapTick()
                                scope.launch { listState.animateScrollToItem(index = 1) }
                            },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        val easeP = FastOutSlowInEasing.transform(revealProgress)
                        val textScale = lerp(1.0f, 1.32f, easeP)
                        val centerOffset = if (titleRowWidthPx > 0 && titleTextWidthPx > 0) {
                            ((titleRowWidthPx - titleTextWidthPx * textScale) / 2f).coerceAtLeast(0f)
                        } else {
                            0f
                        }
                        Text(
                            text = "空间构成明细",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier
                                .onSizeChanged { titleTextWidthPx = it.width }
                                .graphicsLayer {
                                    scaleX = textScale
                                    scaleY = textScale
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                    translationX = lerp(0f, centerOffset, easeP)
                                },
                        )
                    }

                    // 初始隐藏不占视线，随着文字向中央放大伸展，明细大卡片同步从下方优雅拉伸展现
                    // 外层 Box 承载冻结的 graphicsLayer 缩放位移动效且不裁剪内部 PremiumCardSurface 阴影与顶光
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = (cardEase * 1.2f).coerceIn(0f, 1f)
                                scaleY = lerp(0.68f, 1f, cardEase)
                                scaleX = lerp(0.94f, 1f, cardEase)
                                translationY = lerp(with(density) { 32.dp.toPx() }, 0f, cardEase)
                                transformOrigin = TransformOrigin(0.5f, 0f)
                            },
                    ) {
                        PremiumCardSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.extraLarge,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.extraLarge),
                            ) {
                                snapshot.macroSegments.forEachIndexed { idx, seg ->
                                    val isSelected = seg.id == selectedSegmentId
                                    val ratio = if (rec.totalBytes > 0L) (seg.sizeBytes * 100.0 / rec.totalBytes) else 0.0
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            thickness = 0.8.dp,
                                            color = extColors.dividerHairline,
                                        )
                                    }
                                    val targetRowBg = when {
                                        isSelected -> extColors.capsuleSelectedBg
                                        seg.isPrivateLocked -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
                                        else -> Color.Transparent
                                    }
                                    // 选中分段行底色采用临界阻尼 EffectsFast（0% 过冲）平滑渐变，避免生硬闪烁
                                    val rowBg by animateColorAsState(
                                        targetValue = targetRowBg,
                                        animationSpec = PhoneSpaceMotion.effectsFast(),
                                        label = "macroSegmentRowBg_${seg.id}",
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(rowBg)
                                            .clickable(enabled = cardEase > 0.25f) {
                                                // 点选空间构成明细项触发清脆点击反馈并切换高亮
                                                haptics.tapTick()
                                                selectedSegmentId = if (selectedSegmentId == seg.id) null else seg.id
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(segmentColorFor(seg, extColors)),
                                            )
                                            Column {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    if (seg.isPrivateLocked) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Lock,
                                                            contentDescription = "系统锁定",
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(13.dp),
                                                        )
                                                    }
                                                    Text(
                                                        text = seg.label,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (seg.isPrivateLocked) {
                                                            MaterialTheme.colorScheme.error
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurface
                                                        },
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                Text(
                                                    text = "${sourceLabel(seg.dataSource)} · ${accuracyLabel(seg.accuracy)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = StorageSizeFormatter.format(seg.sizeBytes),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                text = String.format("%.1f%%", ratio),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(
                                    thickness = 0.8.dp,
                                    color = extColors.dividerHairline,
                                )
                                Text(
                                    text = rec.explanationText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Tier 3：空间归属概念图（随明细卡同步浮现，初始首屏绝不抢戏）
            item(key = "ownership_header") {
                SectionHeader(
                    title = "空间归属概念图",
                    subtitle = "标红上锁区域受系统保护，点击任意节点可看来源与百科",
                    modifier = Modifier
                        .zIndex(2f)
                        .graphicsLayer { alpha = (cardEase * 1.25f).coerceIn(0f, 1f) },
                )
            }

            item(key = "ownership_graph") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(2f)
                        .graphicsLayer { alpha = (cardEase * 1.25f).coerceIn(0f, 1f) },
                ) {
                    OwnershipGraphView(
                        root = snapshot.ownershipRoot,
                        totalBytes = rec.totalBytes,
                        onNodeClick = { activeOwnershipNode = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroInlineStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val heroInk = LocalPhoneSpaceColors.current.heroOnSurface
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = heroInk.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = heroInk,
            maxLines = 1,
        )
    }
}

private const val DIRECTORY_SELECTION_OWNER = "dashboard_directory"

/**
 * 目录透视子视图：
 * - 修复大目录性能：列表条目改用 LazyColumn 的 itemsIndexed 真正按需虚拟化回收，流畅承载 5000+ 项；
 * - 面包屑提升至 40dp 易点击高度，支持列表与面积树图切换；
 * - 支持公共文件点击立即调用系统应用打开预览，长按后卡片左滑呈现朱红多选圈并联动底栏「取消 / 转发 / 删除」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DirectoryAndTreemapStage3SubView(
    overviewFacade: StorageOverviewFacade,
    actionLauncher: SystemActionLauncher,
    isFakeMode: Boolean,
    snapshot: StorageOverviewSnapshot,
    listState: LazyListState,
    selectionBarHostState: FileSelectionBarHostState?,
    onShowTip: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val bottomInset = LocalBottomBarInset.current
    // 目录透视触觉反馈控制器，用于面包屑与列表按钮交互
    val haptics = rememberPhoneSpaceHaptics()
    var currentPath by rememberSaveable(snapshot.rootDirectoryPath) { mutableStateOf(snapshot.rootDirectoryPath) }
    var useTreemapMode by rememberSaveable { mutableStateOf(false) }
    var useTopNCollapse by rememberSaveable { mutableStateOf(true) }
    var listingState by remember { mutableStateOf<TaskState<DirectoryListing>>(TaskState.Loading(message = "加载目录中…")) }
    var loadedEntries by remember { mutableStateOf<List<DirectoryEntry>>(emptyList()) }
    var folderDialogExplanation by remember { mutableStateOf<FolderExplanation?>(null) }

    // 长按多选状态（记录路径与大小，便于弹窗汇总精准展示释放空间）
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedSizes by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var showConfirmDelete by remember { mutableStateOf(false) }

    fun exitSelection() {
        isSelectionMode = false
        selectedPaths = emptySet()
        selectedSizes = emptyMap()
        showConfirmDelete = false
        selectionBarHostState?.clearIfOwner(DIRECTORY_SELECTION_OWNER)
    }

    fun toggleFileSelection(entry: DirectoryEntry) {
        if (!entry.isOperableFile) return
        if (entry.path in selectedPaths) {
            selectedPaths = selectedPaths - entry.path
            selectedSizes = selectedSizes - entry.path
        } else {
            selectedPaths = selectedPaths + entry.path
            selectedSizes = selectedSizes + (entry.path to entry.sizeBytes)
        }
    }

    fun openFile(path: String) {
        scope.launch {
            when (val res = overviewFacade.createOpenFileAction(path)) {
                is TaskState.Success -> {
                    if (isFakeMode) {
                        onShowTip(res.data.userHint)
                    } else {
                        val launched = actionLauncher.launch(res.data)
                        if (!launched) {
                            onShowTip("未找到可打开「${res.data.payloadSummary}」的系统应用")
                        }
                    }
                }

                is TaskState.Error -> onShowTip(res.userMessage)
                else -> Unit
            }
        }
    }

    fun shareSelectedFiles() {
        val targets = selectedPaths.toList()
        if (targets.isEmpty()) return
        if (targets.size > PublicFileActionLimits.MAX_SHARE_BATCH_COUNT) {
            onShowTip("单次最多支持同时转发 ${PublicFileActionLimits.MAX_SHARE_BATCH_COUNT} 个文件，请分批操作。")
            return
        }
        scope.launch {
            when (val res = overviewFacade.createShareFilesAction(targets)) {
                is TaskState.Success -> {
                    if (isFakeMode) {
                        onShowTip(res.data.userHint)
                    } else {
                        actionLauncher.launch(res.data)
                    }
                    exitSelection()
                }

                is TaskState.Error -> onShowTip(res.userMessage)
                else -> Unit
            }
        }
    }

    folderDialogExplanation?.let { exp ->
        FolderExplanationDialog(
            explanation = exp,
            onDismiss = { folderDialogExplanation = null },
        )
    }

    suspend fun loadDir(path: String, offset: Int, append: Boolean) {
        val topN = if (useTopNCollapse) 10 else null
        val res = overviewFacade.listDirectory(
            path = path,
            page = PageRequest(offset = offset, limit = 30),
            topNCollapseLimit = topN,
        )
        listingState = res
        if (res is TaskState.Success) {
            loadedEntries = if (append) loadedEntries + res.data.entries else res.data.entries
        }
    }

    if (showConfirmDelete && selectedPaths.isNotEmpty()) {
        val selectedBytes = selectedPaths.sumOf { selectedSizes[it] ?: 0L }
        PermanentDeleteFilesConfirmDialog(
            fileCount = selectedPaths.size,
            totalBytes = selectedBytes,
            onConfirm = {
                showConfirmDelete = false
                val targets = selectedPaths.toList()
                scope.launch {
                    when (val res = overviewFacade.deletePublicFiles(targets)) {
                        is TaskState.Success -> {
                            exitSelection()
                            val deletedCount = res.data.deletedPaths.size
                            val failedCount = res.data.failedPaths.size
                            val freedText = StorageSizeFormatter.format(res.data.freedBytes)
                            val tip = buildString {
                                append("已永久删除 $deletedCount 个文件，释放 $freedText 手机空间")
                                if (failedCount > 0) {
                                    append("（另有 $failedCount 个受保护或失效项被跳过）")
                                }
                            }
                            onShowTip(tip)
                            loadDir(currentPath, offset = 0, append = false)
                        }

                        is TaskState.Error -> onShowTip(res.userMessage)
                        else -> Unit
                    }
                }
            },
            onDismiss = { showConfirmDelete = false },
        )
    }

    // 同步向主壳底栏汇报多选态（或接收主壳「取消」与返回键回调）
    LaunchedEffect(isSelectionMode, selectedPaths, selectionBarHostState) {
        if (isSelectionMode) {
            selectionBarHostState?.update(
                FileSelectionBarConfig(
                    ownerId = DIRECTORY_SELECTION_OWNER,
                    selectedCount = selectedPaths.size,
                    canShare = selectedPaths.isNotEmpty(),
                    canDelete = selectedPaths.isNotEmpty(),
                    onCancel = { exitSelection() },
                    onShare = { shareSelectedFiles() },
                    onDelete = {
                        if (selectedPaths.isNotEmpty()) {
                            showConfirmDelete = true
                        }
                    },
                )
            )
        } else {
            selectionBarHostState?.clearIfOwner(DIRECTORY_SELECTION_OWNER)
        }
    }

    DisposableEffect(selectionBarHostState) {
        onDispose {
            selectionBarHostState?.clearIfOwner(DIRECTORY_SELECTION_OWNER)
        }
    }

    LaunchedEffect(currentPath, useTopNCollapse, snapshot.scanGeneration) {
        exitSelection()
        loadDir(currentPath, offset = 0, append = false)
    }

    // 切换到「树图」时，丝滑自动滚动回列表顶部，让用户无需手动下拉即可直接看到展开的树图
    LaunchedEffect(useTreemapMode) {
        if (useTreemapMode) {
            listState.animateScrollToItem(index = 0, scrollOffset = 0)
        }
    }

    // 在树图模式下进入子目录时同样平滑回到顶部，避免停在列表底部
    LaunchedEffect(currentPath) {
        if (useTreemapMode) {
            listState.animateScrollToItem(index = 0, scrollOffset = 0)
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val viewOptions = listOf("列表", "树图")
            FrostedCapsuleSegmentedControl(
                options = viewOptions,
                selectedIndex = if (useTreemapMode) 1 else 0,
                onSelect = { useTreemapMode = it == 1 },
                height = 42.dp,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "前10折叠",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Switch(
                    checked = useTopNCollapse,
                    onCheckedChange = {
                        haptics.tapTick()
                        useTopNCollapse = it
                    },
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }

        when (val state = listingState) {
            is TaskState.Loading -> {
                SkeletonLoadingCard(message = state.message, rowCount = 4)
            }

            is TaskState.Error -> {
                FeedbackStateCard(
                    title = "无法浏览目录",
                    message = state.userMessage,
                    icon = Icons.Rounded.Warning,
                    isWarning = true,
                )
            }

            is TaskState.Success -> {
                val listing = state.data
                val extColors = LocalPhoneSpaceColors.current
                val breadcrumbBarShape = RoundedCornerShape(PhoneSpaceCornerRadius.full)
                val innerCrumbShape = RoundedCornerShape(PhoneSpaceCornerRadius.full)
                // 面包屑导航外层包裹精瓷胶囊容器，内部选中态胶囊与外轮廓同为全圆同心贴合
                PremiumCardSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = breadcrumbBarShape,
                    elevated = false,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listing.breadcrumbs.forEachIndexed { idx, crumb ->
                            if (idx > 0) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val isCurrent = crumb.path == listing.currentPath
                            val crumbBg = if (isCurrent) extColors.capsuleSelectedBg else Color.Transparent
                            val crumbBorder = if (isCurrent) {
                                BorderStroke(0.8.dp, extColors.capsuleSelectedBorder)
                            } else {
                                null
                            }
                            val crumbText = if (isCurrent) extColors.capsuleSelectedInk else MaterialTheme.colorScheme.onSurfaceVariant
                            val crumbInteractionSource = remember { MutableInteractionSource() }
                            Surface(
                                color = crumbBg,
                                shape = innerCrumbShape,
                                border = crumbBorder,
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .tactilePressScale(interactionSource = crumbInteractionSource)
                                    .clip(innerCrumbShape)
                                    .clickable(
                                        interactionSource = crumbInteractionSource,
                                        indication = null,
                                    ) {
                                        // 点击面包屑层级导航触发轻量点击反馈
                                        haptics.tapTick()
                                        currentPath = crumb.path
                                    },
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = crumb.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = crumbText,
                                    )
                                }
                            }
                        }
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = bottomInset + 28.dp),
                ) {
                    // 始终固定占位于 index=0，避免按条件插入条目导致 LazyColumn 锚定在列表首项而把树图顶到视野上方
                    item(key = "treemap_slot") {
                        // 采用非对称进出场：入场 SpatialDefault + EffectsDefault，退场升档为 SpatialFast + EffectsFast
                        AnimatedVisibility(
                            visible = useTreemapMode,
                            enter = expandVertically(
                                expandFrom = Alignment.Top,
                                animationSpec = PhoneSpaceMotion.spatialDefault(),
                            ) + fadeIn(animationSpec = PhoneSpaceMotion.effectsDefault()),
                            exit = shrinkVertically(
                                shrinkTowards = Alignment.Top,
                                animationSpec = PhoneSpaceMotion.spatialFast(),
                            ) + fadeOut(animationSpec = PhoneSpaceMotion.effectsFast()),
                        ) {
                            Column {
                                DirectoryTreemapView(
                                    entries = loadedEntries,
                                    collapsedOtherCount = listing.collapsedOtherCount,
                                    collapsedOtherBytes = listing.collapsedOtherBytes,
                                    onEntryClick = { entry ->
                                        if (isSelectionMode) {
                                            if (entry.isOperableFile) {
                                                toggleFileSelection(entry)
                                            }
                                        } else {
                                            when {
                                                entry.isDirectory -> currentPath = entry.path
                                                entry.isOperableFile -> openFile(entry.path)
                                                entry.isTrashed -> onShowTip("回收站里的文件暂不支持直接打开，请先去「滑卡 -> 回收站」还原。")
                                            }
                                        }
                                    },
                                    onExpandCollapsed = { useTopNCollapse = false },
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }
                    }

                    // 真正的 LazyColumn 虚拟化分组条目，流畅支撑 5000+ 文件目录不卡顿
                    if (loadedEntries.isNotEmpty()) {
                        itemsIndexed(loadedEntries, key = { _, entry -> entry.path }) { idx, entry ->
                            GroupedListItemSurface(
                                isFirst = idx == 0,
                                isLast = idx == loadedEntries.lastIndex,
                            ) {
                                if (entry.isOperableFile) {
                                    SelectableFileCardRow(
                                        fileName = entry.name,
                                        sizeText = StorageSizeFormatter.format(entry.sizeBytes),
                                        selectionMode = isSelectionMode,
                                        selected = entry.path in selectedPaths,
                                        sizeColor = MaterialTheme.colorScheme.onSurface,
                                        onClick = {
                                            if (isSelectionMode) {
                                                toggleFileSelection(entry)
                                            } else {
                                                openFile(entry.path)
                                            }
                                        },
                                        onLongClick = {
                                            focusManager.clearFocus()
                                            if (!isSelectionMode) {
                                                isSelectionMode = true
                                                selectedPaths = setOf(entry.path)
                                                selectedSizes = mapOf(entry.path to entry.sizeBytes)
                                            } else {
                                                toggleFileSelection(entry)
                                            }
                                        },
                                        normalLeading = {
                                            StatusPillBadge(
                                                text = "文件",
                                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        },
                                        normalSubtitle = {
                                            val subInfo = if (entry.logicalBytes != entry.sizeBytes) {
                                                "实际占坑 ${StorageSizeFormatter.format(entry.sizeBytes)}（逻辑 ${StorageSizeFormatter.format(entry.logicalBytes)}）"
                                            } else {
                                                "公共文件 · 点击打开"
                                            }
                                            Text(
                                                text = subInfo,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                    )
                                } else {
                                    // 目录与回收站条目不可作为公共文件直删/转发；多选态下使用临界阻尼 EffectsFast 柔和降透明度避免误触
                                    val rowAlpha by animateFloatAsState(
                                        targetValue = if (isSelectionMode) 0.45f else 1f,
                                        animationSpec = PhoneSpaceMotion.EffectsFast,
                                        label = "nonOperableEntryAlpha",
                                    )
                                    DirectoryEntryRow(
                                        entry = entry,
                                        interactionEnabled = !isSelectionMode,
                                        onClick = {
                                            haptics.tapTick()
                                            if (entry.isDirectory) {
                                                currentPath = entry.path
                                            } else if (entry.isTrashed) {
                                                onShowTip("回收站里的文件暂不支持直接打开，请先去「滑卡 -> 回收站」还原。")
                                            }
                                        },
                                        onExplain = {
                                            haptics.tapTick()
                                            scope.launch {
                                                folderDialogExplanation = overviewFacade.explainFolder(entry.path)
                                            }
                                        },
                                        modifier = Modifier.graphicsLayer { alpha = rowAlpha },
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "empty_dir") {
                            FeedbackStateCard(
                                title = "当前目录为空",
                                message = "这个文件夹里暂时没有任何可统计的文件或子目录。",
                            )
                        }
                    }

                    if (listing.collapsedOtherCount > 0) {
                        item(key = "collapsed_others") {
                            Spacer(modifier = Modifier.size(10.dp))
                            OutlinedButton(
                                onClick = {
                                    haptics.tapTick()
                                    useTopNCollapse = false
                                },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = PhoneSpaceSpacing.minTouchTarget),
                            ) {
                                Text(
                                    "其余 ${listing.collapsedOtherCount} 项已折叠（共占 ${StorageSizeFormatter.format(listing.collapsedOtherBytes)}），点击展开"
                                )
                            }
                        }
                    }

                    if (listing.hasMore) {
                        item(key = "load_more") {
                            Spacer(modifier = Modifier.size(10.dp))
                            OutlinedButton(
                                onClick = {
                                    haptics.tapTick()
                                    scope.launch {
                                        loadDir(currentPath, offset = loadedEntries.size, append = true)
                                    }
                                },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = PhoneSpaceSpacing.minTouchTarget),
                            ) {
                                Text("加载更多（已显示 ${loadedEntries.size}/${listing.totalEntries}）")
                            }
                        }
                    }
                }
            }

            else -> Unit
        }
    }
}

@Composable
private fun DirectoryEntryRow(
    entry: DirectoryEntry,
    interactionEnabled: Boolean,
    onClick: () -> Unit,
    onExplain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (badgeText, badgeBg, badgeFg) = when {
        entry.isDirectory -> Triple("目录", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        entry.isTrashed -> Triple("回收站", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        else -> Triple("文件", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = interactionEnabled && (entry.isDirectory || entry.isTrashed), onClick = onClick)
            .padding(start = 14.dp, end = if (entry.isDirectory) 4.dp else 14.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusPillBadge(
            text = badgeText,
            containerColor = badgeBg,
            contentColor = badgeFg,
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subInfo = if (entry.isDirectory) {
                "含 ${entry.itemCount} 个直属项"
            } else if (entry.logicalBytes != entry.sizeBytes) {
                "实际占坑 ${StorageSizeFormatter.format(entry.sizeBytes)}（逻辑 ${StorageSizeFormatter.format(entry.logicalBytes)}）"
            } else {
                "公共文件"
            }
            Text(
                text = subInfo,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Text(
            text = StorageSizeFormatter.format(entry.sizeBytes),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = if (entry.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )

        if (entry.isDirectory) {
            IconButton(
                onClick = onExplain,
                enabled = interactionEnabled,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = "目录百科",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * 文件夹“说人话百科”弹窗：明确风险级别、里面存什么、常见来源与误删影响。
 */
@Composable
private fun FolderExplanationDialog(
    explanation: FolderExplanation,
    onDismiss: () -> Unit,
) {
    val riskLabel: String
    val riskBg: Color
    val riskColor: Color
    when (explanation.riskLevel) {
        FolderRiskLevel.SAFE_TO_INSPECT -> {
            riskLabel = "公共目录 · 可放心查看"
            riskBg = MaterialTheme.colorScheme.secondaryContainer
            riskColor = MaterialTheme.colorScheme.onSecondaryContainer
        }

        FolderRiskLevel.CAUTION_APP_DATA -> {
            riskLabel = "软件数据 · 删除需核实"
            riskBg = MaterialTheme.colorScheme.tertiaryContainer
            riskColor = MaterialTheme.colorScheme.onTertiaryContainer
        }

        FolderRiskLevel.SYSTEM_PROTECTED -> {
            riskLabel = "系统保护 · 请勿整删"
            riskBg = MaterialTheme.colorScheme.errorContainer
            riskColor = MaterialTheme.colorScheme.onErrorContainer
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(explanation.displayName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPillBadge(
                    text = riskLabel,
                    containerColor = riskBg,
                    contentColor = riskColor,
                )
                Text("里面一般存什么：${explanation.whatIsInside}", style = MaterialTheme.typography.bodySmall)
                Text("常见来源：${explanation.commonSource}", style = MaterialTheme.typography.bodySmall)
                Text("删了有什么影响：${explanation.deleteImpact}", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("知道了") }
        },
    )
}

private fun sourceLabel(kind: DataSourceKind): String = when (kind) {
    DataSourceKind.TRAVERSED -> "遍历得到"
    DataSourceKind.STATS_SYNTHESIZED -> "统计合成"
    DataSourceKind.INFERRED -> "推算"
}

private fun accuracyLabel(level: AccuracyLevel): String = when (level) {
    AccuracyLevel.EXACT -> "精确"
    AccuracyLevel.ESTIMATED -> "估算"
}
