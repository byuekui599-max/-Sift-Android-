package com.phonespace.feature.apps

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phonespace.core.common.PageRequest
import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.AppCleanGuide
import com.phonespace.core.contract.AppSortBy
import com.phonespace.core.contract.AppSpaceFacade
import com.phonespace.core.contract.AppSpaceItem
import com.phonespace.core.contract.PendingSystemAction
import com.phonespace.core.contract.SystemActionKind
import com.phonespace.core.contract.SystemActionLauncher
import com.phonespace.core.contract.SystemStatusFacade
import com.phonespace.core.contract.TaskState
import com.phonespace.core.designsystem.CapsuleFilterChip
import com.phonespace.core.designsystem.CapsuleTabTransitionContainer
import com.phonespace.core.designsystem.CollapsibleHeaderContainer
import com.phonespace.core.designsystem.FeedbackStateCard
import com.phonespace.core.designsystem.FrostedCapsuleSegmentedControl
import com.phonespace.core.designsystem.GroupedListItemSurface
import com.phonespace.core.designsystem.LocalBottomBarInset
import com.phonespace.core.designsystem.LocalPhoneSpaceColors
import com.phonespace.core.designsystem.PageHeaderBar
import com.phonespace.core.designsystem.PhoneSpaceCornerRadius
import com.phonespace.core.designsystem.PhoneSpaceSpacing
import com.phonespace.core.designsystem.PremiumCardSurface
import com.phonespace.core.designsystem.SearchInputField
import com.phonespace.core.designsystem.SectionHeader
import com.phonespace.core.designsystem.SettingsEntryButton
import com.phonespace.core.designsystem.SkeletonLoadingCard
import com.phonespace.core.designsystem.StatusPillBadge
import com.phonespace.core.designsystem.rememberPhoneSpaceHaptics
import com.phonespace.core.designsystem.tactilePressScale
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 阶段 3 精修版 App 私有空间透视页面（设计系统统一版）：
 * - 统一使用 PageHeaderBar / SettingsEntryButton / SearchInputField / SkeletonLoadingCard / GroupedListItemSurface；
 * - 清理攻略折叠区添加平滑 AnimatedVisibility 动效；
 * - 单行三笔账指标改用 FlowRow 自动换行，适应大字号与小屏，彻底消除截断风险。
 */
@Composable
fun AppsStage3Screen(
    appSpaceFacade: AppSpaceFacade,
    systemStatusFacade: SystemStatusFacade,
    actionLauncher: SystemActionLauncher,
    isFakeMode: Boolean,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
    hasPermissionAlert: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val extColors = LocalPhoneSpaceColors.current
    val haptics = rememberPhoneSpaceHaptics()
    val summaryState by appSpaceFacade.summaryState.collectAsStateWithLifecycle()

    var sortByName by rememberSaveable { mutableStateOf(AppSortBy.TOTAL_DESC.name) }
    val sortBy = runCatching { AppSortBy.valueOf(sortByName) }.getOrDefault(AppSortBy.TOTAL_DESC)
    var includeSystem by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    // 顶部磨玻璃胶囊分页：0 = 总览与攻略（默认常驻展开大户攻略），1 = 应用搜索与筛选列表
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<AppSpaceItem>>(emptyList()) }
    var totalCount by remember { mutableStateOf(0) }
    var hasMore by remember { mutableStateOf(false) }
    var pendingGuideAction by remember { mutableStateOf<PendingSystemAction?>(null) }
    var activeCleanGuide by remember { mutableStateOf<AppCleanGuide?>(null) }
    var allGuides by remember { mutableStateOf<List<AppCleanGuide>>(emptyList()) }

    suspend fun reloadApps(offset: Int, append: Boolean) {
        val result = appSpaceFacade.listApps(
            page = PageRequest(offset = offset, limit = 40),
            sortBy = sortBy,
            includeSystemApps = includeSystem,
            query = searchQuery,
        )
        if (result is TaskState.Success) {
            totalCount = result.data.totalCount
            hasMore = result.data.hasMore
            items = if (append) items + result.data.items else result.data.items
        }
    }

    LaunchedEffect(appSpaceFacade, isFakeMode) {
        appSpaceFacade.refreshAppStats()
        allGuides = appSpaceFacade.listAllCleanGuides()
        reloadApps(offset = 0, append = false)
    }

    LaunchedEffect(sortBy, includeSystem, searchQuery, summaryState) {
        reloadApps(offset = 0, append = false)
    }

    pendingGuideAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingGuideAction = null },
            title = { Text("去系统页安全清理缓存") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(action.userHint, style = MaterialTheme.typography.bodyMedium)
                    // 弹窗内嵌提示块：改用低饱和表面底色与发丝描边，避免大面积色块喧宾夺主
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(0.8.dp, extColors.cardBorderHairline),
                    ) {
                        Text(
                            text = "操作指引：进入系统页面后，点击「存储和缓存」→「清除缓存」。只清缓存不会删除聊天记录或退出登录。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            },
            confirmButton = {
                val confirmInteractionSource = remember { MutableInteractionSource() }
                Button(
                    onClick = {
                        haptics.tapTick()
                        pendingGuideAction = null
                        scope.launch { actionLauncher.launch(action) }
                    },
                    shape = MaterialTheme.shapes.medium,
                    interactionSource = confirmInteractionSource,
                    modifier = Modifier.tactilePressScale(interactionSource = confirmInteractionSource),
                ) {
                    Text("去应用信息页")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        haptics.tapTick()
                        pendingGuideAction = null
                    },
                ) { Text("先不去") }
            },
        )
    }

    activeCleanGuide?.let { guide ->
        AlertDialog(
            onDismissRequest = { activeCleanGuide = null },
            title = { Text("${guide.appName} · 内部清理攻略") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPillBadge(
                        text = guide.category,
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        contentColor = MaterialTheme.colorScheme.primary,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                    )
                    Text("怎么清理：${guide.oneLinePath}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "避坑提醒：${guide.safetyNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.tapTick()
                        activeCleanGuide = null
                    },
                ) { Text("收到了") }
            },
        )
    }

    val appBodyColor = MaterialTheme.colorScheme.primary
    val privateDataColor = MaterialTheme.colorScheme.error
    val cacheColor = MaterialTheme.colorScheme.tertiary
    val bottomInset = LocalBottomBarInset.current
    val overviewListState = rememberLazyListState()
    val appsListState = rememberLazyListState()
    val isAtTop by remember {
        derivedStateOf {
            val st = if (subTab == 0) overviewListState else appsListState
            st.firstVisibleItemIndex == 0 && st.firstVisibleItemScrollOffset == 0
        }
    }
    // 控制上层标题与胶囊分页栏是否随下滑向上隐去，滑回最顶部或点击顶部倒三角自动拉回
    var isHeaderCollapsed by rememberSaveable { mutableStateOf(false) }

    CollapsibleHeaderContainer(
        isCollapsed = isHeaderCollapsed,
        onCollapsedChange = { isHeaderCollapsed = it },
        isContentAtTop = isAtTop,
        modifier = modifier
            .imePadding()
            .padding(horizontal = PhoneSpaceSpacing.screenHorizontal),
        headerContent = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PageHeaderBar(
                    title = "应用空间",
                    subtitle = "软件本体 · 私有数据 · 临时缓存三笔账",
                    actions = {
                        IconButton(
                            onClick = {
                                haptics.tapTick()
                                scope.launch { appSpaceFacade.refreshAppStats() }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "刷新应用统计",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (onOpenSettings != null) {
                            SettingsEntryButton(
                                hasAlert = hasPermissionAlert,
                                onClick = onOpenSettings,
                            )
                        }
                    },
                )

                FrostedCapsuleSegmentedControl(
                    options = listOf("总览与攻略", "应用搜索"),
                    selectedIndex = subTab,
                    onSelect = { subTab = it },
                )
            }
        },
        content = { contentModifier ->
            CapsuleTabTransitionContainer(
                targetTab = subTab,
                label = "appsSubTabTransition",
                modifier = contentModifier,
            ) { activeSubTab ->
                if (activeSubTab == 0) {
                    // ==================== 分区 1：应用空间总账 + 隐私声明 + 常驻展开大户清理攻略 ====================
                    LazyColumn(
                        state = overviewListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 10.dp, bottom = bottomInset + 28.dp),
                    ) {
                    // Tier 1：Material 3 Tonal 总账卡片
                    item(key = "summary_card") {
                        when (val s = summaryState) {
                            is TaskState.Success -> {
                                val summary = s.data
                                if (!summary.hasUsageStatsPermission) {
                                    // 权限引导卡：使用精瓷 surface 卡片承托，通过顶部低饱和告警徽章与主按钮建立焦点，避免整卡高饱和底色压迫
                                    val permInteractionSource = remember { MutableInteractionSource() }
                                    PremiumCardSurface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = MaterialTheme.shapes.large,
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(PhoneSpaceSpacing.cardPadding),
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = "未授予“使用情况访问权限”",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                StatusPillBadge(
                                                    text = "待授权",
                                                    containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f),
                                                    contentColor = MaterialTheme.colorScheme.tertiary,
                                                    borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f),
                                                    leadingIcon = Icons.Rounded.Warning,
                                                )
                                            }
                                            Text(
                                                text = "受 Android 系统隔离限制，需您手动开启该权限后才能统计各 App 本体、私有数据与缓存占用（本工具绝不越权读取聊天内容）。",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            // 内嵌按钮采用 12dp 同心圆角（16dp 卡片内留白），并接入微按压回弹手感
                                            Button(
                                                onClick = {
                                                    // 触发权限申请动作时给予轻触反馈
                                                    haptics.tapTick()
                                                    scope.launch {
                                                        val act = systemStatusFacade.createPermissionRequestAction(
                                                            SystemActionKind.REQUEST_USAGE_STATS
                                                        )
                                                        val granted = actionLauncher.launch(act)
                                                        systemStatusFacade.onSystemActionResult(act.id, granted)
                                                        appSpaceFacade.refreshAppStats()
                                                    }
                                                },
                                                shape = MaterialTheme.shapes.medium,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.primary,
                                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                                ),
                                                interactionSource = permInteractionSource,
                                                modifier = Modifier
                                                    .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                                                    .tactilePressScale(interactionSource = permInteractionSource),
                                            ) {
                                                Text("去授予使用情况权限")
                                            }
                                        }
                                    }
                                } else {
                                    val totalStructured = StorageSizeFormatter.formatStructured(summary.deduplicatedTotalBytes)
                                    // 应用总账头图卡：升级为 24dp 圆角精瓷卡片，高对比读数 + 克制微染色徽章
                                    PremiumCardSurface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = MaterialTheme.shapes.extraLarge,
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(PhoneSpaceSpacing.heroPadding),
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = "已安装应用总计（UID 去重）",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                StatusPillBadge(
                                                    text = "${summary.totalAppCount} 个包 · ${summary.distinctUidCount} UID",
                                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                                    contentColor = MaterialTheme.colorScheme.primary,
                                                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                                    pillShape = true,
                                                )
                                            }

                                            Row(verticalAlignment = Alignment.Bottom) {
                                                Text(
                                                    text = totalStructured.valueText,
                                                    style = MaterialTheme.typography.displaySmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = " ${totalStructured.unitText}",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = extColors.mutedInk,
                                                    modifier = Modifier.padding(bottom = 5.dp),
                                                )
                                            }

                                            ThreeAccountRatioBar(
                                                appBytes = summary.deduplicatedAppBytes,
                                                privateDataBytes = summary.deduplicatedPrivateDataBytes,
                                                cacheBytes = summary.deduplicatedCacheBytes,
                                                height = 12.dp,
                                                appColor = appBodyColor,
                                                privateColor = privateDataColor,
                                                cacheColor = cacheColor,
                                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            )

                                            HorizontalDivider(
                                                thickness = 0.8.dp,
                                                color = extColors.dividerHairline,
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                HeroAccountColumn("软件本体", summary.deduplicatedAppBytes, appBodyColor)
                                                HeroAccountColumn("私有数据", summary.deduplicatedPrivateDataBytes, privateDataColor)
                                                HeroAccountColumn("临时缓存", summary.deduplicatedCacheBytes, cacheColor)
                                            }
                                        }
                                    }
                                }
                            }

                            is TaskState.Loading -> {
                                SkeletonLoadingCard(message = s.message, rowCount = 2)
                            }

                            is TaskState.Error -> {
                                FeedbackStateCard(
                                    title = "应用统计失败",
                                    message = s.userMessage,
                                    icon = Icons.Rounded.Warning,
                                    isError = true,
                                    actionLabel = "重新统计",
                                    onAction = {
                                        haptics.tapTick()
                                        scope.launch { appSpaceFacade.refreshAppStats() }
                                    },
                                )
                            }

                            else -> Unit
                        }
                    }

                    // 单次全局系统边界声明：去除整卡红色洗色，改用素瓷卡片 + 左侧点睛微染色安全徽章
                    item(key = "privacy_boundary_notice") {
                        Spacer(modifier = Modifier.height(10.dp))
                        PremiumCardSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            elevated = false,
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                StatusPillBadge(
                                    text = "系统锁定保护",
                                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.10f),
                                    contentColor = MaterialTheme.colorScheme.error,
                                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.18f),
                                    leadingIcon = Icons.Rounded.Lock,
                                )
                                Text(
                                    text = "所有 App 私有目录均受系统锁定保护，本工具绝不越权删改；安全清缓存请切到「应用搜索」点击应用右侧「去清缓存」。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // 常用大户清理攻略卡片：改用温润素瓷 PremiumCardSurface 并保持默认展开，呈现完整信息密度
                    if (allGuides.isNotEmpty()) {
                        item(key = "clean_guides") {
                            Spacer(modifier = Modifier.height(12.dp))
                            PremiumCardSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "常用大户内部清理攻略（微信 / 抖音等）",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        StatusPillBadge(
                                            text = "共 ${allGuides.size} 个",
                                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                            contentColor = MaterialTheme.colorScheme.primary,
                                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                            pillShape = true,
                                        )
                                    }
                                    HorizontalDivider(
                                        thickness = 0.8.dp,
                                        color = extColors.dividerHairline,
                                    )
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        allGuides.forEachIndexed { idx, guide ->
                                            if (idx > 0) {
                                                HorizontalDivider(
                                                    thickness = 0.8.dp,
                                                    color = extColors.dividerHairline,
                                                )
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = guide.appName,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                    )
                                                    StatusPillBadge(
                                                        text = guide.category,
                                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        borderColor = extColors.cardBorderHairline,
                                                    )
                                                }
                                                Text(
                                                    text = "操作路径：${guide.oneLinePath}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = "避坑提醒：${guide.safetyNote}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.tertiary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                } else {
                    // ==================== 分区 2：应用搜索、排序芯片与全部应用明细列表 ====================
                    val noUsagePermission = (summaryState as? TaskState.Success)?.data?.hasUsageStatsPermission == false
                    LazyColumn(
                        state = appsListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 10.dp, bottom = bottomInset + 28.dp),
                    ) {
                    // 筛选控制区（统一 SearchInputField + 排序芯片 + SectionHeader）
                    item(key = "controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SearchInputField(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                placeholder = "搜索应用名称或包名",
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                listOf(
                                    AppSortBy.TOTAL_DESC to "总占用",
                                    AppSortBy.PRIVATE_DATA_DESC to "私有数据",
                                    AppSortBy.CACHE_DESC to "临时缓存",
                                    AppSortBy.APP_SIZE_DESC to "软件本体",
                                    AppSortBy.NAME_ASC to "按名称",
                                ).forEach { (option, label) ->
                                    CapsuleFilterChip(
                                        selected = sortBy == option,
                                        onClick = { sortByName = option.name },
                                        label = label,
                                    )
                                }
                                CapsuleFilterChip(
                                    selected = includeSystem,
                                    onClick = { includeSystem = !includeSystem },
                                    label = "含系统应用",
                                )
                            }
                            SectionHeader(
                                title = "应用列表",
                                trailingText = "共 $totalCount 项",
                                modifier = Modifier.padding(top = 4.dp, bottom = 0.dp),
                            )
                        }
                    }

                    // 虚拟化连续分组列表：既保留 LazyColumn 滑动性能，又消除卡片割裂感
                    if (items.isEmpty()) {
                        item(key = "empty_apps") {
                            Spacer(modifier = Modifier.height(8.dp))
                            FeedbackStateCard(
                                title = "暂无匹配的应用",
                                message = if (noUsagePermission) {
                                    "您尚未开启「使用情况访问权限」，授权后即可检索全部已安装应用的体积明细。"
                                } else {
                                    "当前条件下暂无可显示的应用（搜索词没有匹配项，可尝试清空或切换「含系统应用」）。"
                                },
                                actionLabel = when {
                                    searchQuery.isNotEmpty() -> "清空搜索词"
                                    noUsagePermission -> "去授予使用情况权限"
                                    else -> null
                                },
                                onAction = when {
                                    searchQuery.isNotEmpty() -> ({
                                        haptics.tapTick()
                                        searchQuery = ""
                                    })
                                    noUsagePermission -> ({
                                        // 权限引导动作触发轻触反馈
                                        haptics.tapTick()
                                        scope.launch {
                                            val act = systemStatusFacade.createPermissionRequestAction(
                                                SystemActionKind.REQUEST_USAGE_STATS
                                            )
                                            val granted = actionLauncher.launch(act)
                                            systemStatusFacade.onSystemActionResult(act.id, granted)
                                            appSpaceFacade.refreshAppStats()
                                        }
                                    })
                                    else -> null
                                },
                            )
                        }
                    } else {
                        itemsIndexed(items, key = { _, app -> app.packageName }) { idx, app ->
                            val guideMatch = allGuides.firstOrNull { it.packageName == app.packageName }
                            GroupedListItemSurface(
                                isFirst = idx == 0,
                                isLast = idx == items.lastIndex,
                            ) {
                                AppDetailRow(
                                    app = app,
                                    guide = guideMatch,
                                    appBodyColor = appBodyColor,
                                    privateDataColor = privateDataColor,
                                    cacheColor = cacheColor,
                                    onOpenGuide = {
                                        if (guideMatch != null) {
                                            // 点击应用清理攻略时触发轻触震动
                                            haptics.tapTick()
                                            activeCleanGuide = guideMatch
                                        }
                                    },
                                    onClearCacheClick = {
                                        // 点击去清缓存触发轻触震动后弹出系统应用信息引导
                                        haptics.tapTick()
                                        scope.launch {
                                            pendingGuideAction = appSpaceFacade.createOpenAppDetailsAction(
                                                packageName = app.packageName,
                                                appName = app.appName,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }

                    if (hasMore) {
                        item(key = "load_more") {
                            Spacer(modifier = Modifier.height(10.dp))
                            val loadMoreInteractionSource = remember { MutableInteractionSource() }
                            OutlinedButton(
                                onClick = {
                                    haptics.tapTick()
                                    scope.launch { reloadApps(offset = items.size, append = true) }
                                },
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(0.8.dp, extColors.cardBorderHairline),
                                interactionSource = loadMoreInteractionSource,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                                    .tactilePressScale(interactionSource = loadMoreInteractionSource),
                            ) {
                                Text("加载更多（${items.size}/$totalCount）")
                            }
                        }
                    }
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppDetailRow(
    app: AppSpaceItem,
    guide: AppCleanGuide?,
    appBodyColor: Color,
    privateDataColor: Color,
    cacheColor: Color,
    onOpenGuide: () -> Unit,
    onClearCacheClick: () -> Unit,
) {
    val avatarPalette = LocalPhoneSpaceColors.current.appAvatarPalette
    val avatarColor = remember(app.packageName, avatarPalette) {
        avatarPalette[abs(app.packageName.hashCode()) % avatarPalette.size]
    }
    val initialChar = app.appName.firstOrNull()?.uppercaseChar()?.toString() ?: "A"
    val hasLargeCache = app.cacheBytes >= 100_000_000L

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                        .size(40.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(avatarColor.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = initialChar,
                        color = avatarColor,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = StorageSizeFormatter.format(app.totalBytes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        ThreeAccountRatioBar(
            appBytes = app.appBytes,
            privateDataBytes = app.privateDataBytes,
            cacheBytes = app.cacheBytes,
            height = 7.dp,
            appColor = appBodyColor,
            privateColor = privateDataColor,
            cacheColor = cacheColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )

        // 使用 FlowRow 承载三笔账圆点指标，大字号或 360dp 窄屏时自动换行不截断
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            InlineAccountDot("本体", StorageSizeFormatter.format(app.appBytes), appBodyColor)
            InlineAccountDot("私有", StorageSizeFormatter.format(app.privateDataBytes), privateDataColor)
            InlineAccountDot("缓存", StorageSizeFormatter.format(app.cacheBytes), cacheColor)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                when {
                    app.sharedUidPackageCount > 1 -> {
                        StatusPillBadge(
                            text = "共享 UID(${app.uid}) · ${app.sharedUidPackageCount} 包只算 1 次",
                            containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.10f),
                            contentColor = MaterialTheme.colorScheme.tertiary,
                            borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.20f),
                        )
                    }

                    hasLargeCache -> {
                        StatusPillBadge(
                            text = "可清缓存 ${StorageSizeFormatter.format(app.cacheBytes)}",
                            containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.10f),
                            contentColor = MaterialTheme.colorScheme.tertiary,
                            borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.20f),
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (guide != null) {
                    val guideInteractionSource = remember { MutableInteractionSource() }
                    TextButton(
                        onClick = onOpenGuide,
                        interactionSource = guideInteractionSource,
                        modifier = Modifier
                            .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                            .tactilePressScale(interactionSource = guideInteractionSource),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Text("清理攻略")
                    }
                }
                val clearInteractionSource = remember { MutableInteractionSource() }
                // 列表行内按钮采用 12dp 圆角与发丝描边，并加入轻按缩放回弹
                OutlinedButton(
                    onClick = onClearCacheClick,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(0.8.dp, LocalPhoneSpaceColors.current.cardBorderHairline),
                    interactionSource = clearInteractionSource,
                    modifier = Modifier
                        .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                        .tactilePressScale(interactionSource = clearInteractionSource),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Text("去清缓存")
                }
            }
        }
    }
}

@Composable
private fun InlineAccountDot(
    label: String,
    value: String,
    color: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = "$label $value",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun HeroAccountColumn(
    label: String,
    bytes: Long,
    dotColor: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = StorageSizeFormatter.format(bytes),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * 自绘 Canvas 三笔账比例条：按软件本体 / 私有数据 / 临时缓存的比例横向填充圆角分段。
 */
@Composable
private fun ThreeAccountRatioBar(
    appBytes: Long,
    privateDataBytes: Long,
    cacheBytes: Long,
    height: Dp,
    appColor: Color,
    privateColor: Color,
    cacheColor: Color,
    trackColor: Color,
) {
    val safeApp = maxOf(0L, appBytes)
    val safePriv = maxOf(0L, privateDataBytes)
    val safeCache = maxOf(0L, cacheBytes)
    val total = safeApp + safePriv + safeCache

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(PhoneSpaceCornerRadius.full))
            .background(trackColor),
    ) {
        if (total <= 0L) return@Canvas
        val w = size.width
        val h = size.height
        val gap = 2f
        val appW = (safeApp.toDouble() / total.toDouble()).toFloat() * w
        val privW = (safePriv.toDouble() / total.toDouble()).toFloat() * w
        val cacheW = (w - appW - privW).coerceAtLeast(0f)

        var x = 0f
        if (appW > 0f) {
            drawRoundRect(
                color = appColor,
                topLeft = Offset(x, 0f),
                size = Size((appW - gap).coerceAtLeast(1f), h),
                cornerRadius = CornerRadius(h / 2f, h / 2f),
            )
            x += appW
        }
        if (privW > 0f) {
            drawRoundRect(
                color = privateColor,
                topLeft = Offset(x, 0f),
                size = Size((privW - gap).coerceAtLeast(1f), h),
                cornerRadius = CornerRadius(h / 2f, h / 2f),
            )
            x += privW
        }
        if (cacheW > 0f) {
            drawRoundRect(
                color = cacheColor,
                topLeft = Offset(x, 0f),
                size = Size(cacheW, h),
                cornerRadius = CornerRadius(h / 2f, h / 2f),
            )
        }
    }
}
