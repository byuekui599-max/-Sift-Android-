package com.phonespace.feature.files

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.phonespace.core.common.PageRequest
import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.ApkInstallStatus
import com.phonespace.core.contract.CategorySummaryItem
import com.phonespace.core.contract.DownloadCleanupSnapshot
import com.phonespace.core.contract.DownloadResidualItem
import com.phonespace.core.contract.DuplicateFileGroup
import com.phonespace.core.contract.FileCategoryFacade
import com.phonespace.core.contract.FileSortBy
import com.phonespace.core.contract.IndexedFileItem
import com.phonespace.core.contract.PublicFileActionLimits
import com.phonespace.core.contract.StorageFileCategory
import com.phonespace.core.contract.SystemActionLauncher
import com.phonespace.core.contract.TaskState
import com.phonespace.core.designsystem.CapsuleFilterChip
import com.phonespace.core.designsystem.CapsuleTabTransitionContainer
import com.phonespace.core.designsystem.CollapsibleHeaderContainer
import com.phonespace.core.designsystem.FeedbackStateCard
import com.phonespace.core.designsystem.FileSelectionBarConfig
import com.phonespace.core.designsystem.FileSelectionBarHostState
import com.phonespace.core.designsystem.FileSelectionRowStyle
import com.phonespace.core.designsystem.FrostedCapsuleSegmentedControl
import com.phonespace.core.designsystem.GroupedListItemSurface
import com.phonespace.core.designsystem.LocalBottomBarInset
import com.phonespace.core.designsystem.LocalPhoneSpaceColors
import com.phonespace.core.designsystem.PageHeaderBar
import com.phonespace.core.designsystem.PermanentDeleteFilesConfirmDialog
import com.phonespace.core.designsystem.PhoneSpaceCornerRadius
import com.phonespace.core.designsystem.PhoneSpaceExtendedColors
import com.phonespace.core.designsystem.PhoneSpaceMotion
import com.phonespace.core.designsystem.PhoneSpaceSpacing
import com.phonespace.core.designsystem.PremiumCardSurface
import com.phonespace.core.designsystem.SearchInputField
import com.phonespace.core.designsystem.SelectableFileCardRow
import com.phonespace.core.designsystem.SettingsEntryButton
import com.phonespace.core.designsystem.SkeletonLoadingCard
import com.phonespace.core.designsystem.StatusPillBadge
import com.phonespace.core.designsystem.rememberPhoneSpaceHaptics
import com.phonespace.core.designsystem.tactilePressScale
import kotlinx.coroutines.launch

private const val FILES_CATEGORY_SELECTION_OWNER = "files_category"
private const val FILES_RESIDUALS_SELECTION_OWNER = "files_residuals"

/**
 * 阶段 3 精修版找文件与下载清理页面（设计系统统一版）：
 * - 响应式分类网格：按可视宽度自适应 2 列 (<360dp) / 3 列 / 6 列 (>=600dp)；
 * - 支持文件点击即用系统应用打开预览，长按后卡片左滑呈现朱红多选圈并联动底栏「取消 / 转发 / 删除」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesStage3Screen(
    fileCategoryFacade: FileCategoryFacade,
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
    var subTab by rememberSaveable { mutableIntStateOf(0) } // 0 = 按类型找, 1 = 下载清理
    // 控制上层标题与子标签区是否随下滑向上隐去，滑回最顶部或点击顶部倒三角自动拉回
    var isHeaderCollapsed by rememberSaveable { mutableStateOf(false) }
    val categoryListState = rememberLazyListState()
    val residualListState = rememberLazyListState()
    val activeContentAtTop by remember {
        derivedStateOf {
            val st = if (subTab == 0) categoryListState else residualListState
            st.firstVisibleItemIndex == 0 && st.firstVisibleItemScrollOffset == 0
        }
    }

    // 切换「按类型找」与「下载清理」时清理上一子页的底栏接管，让菜单胶囊丝滑右滑回归
    LaunchedEffect(subTab) {
        if (subTab == 0) {
            selectionBarHostState?.clearIfOwner(FILES_RESIDUALS_SELECTION_OWNER)
        } else {
            selectionBarHostState?.clearIfOwner(FILES_CATEGORY_SELECTION_OWNER)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        CollapsibleHeaderContainer(
            isCollapsed = isHeaderCollapsed,
            onCollapsedChange = { isHeaderCollapsed = it },
            isContentAtTop = activeContentAtTop,
            modifier = Modifier.padding(horizontal = PhoneSpaceSpacing.screenHorizontal),
            headerContent = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PageHeaderBar(
                        title = "找文件与下载清理",
                        subtitle = "6 大类型检索 · Download 残留与重复识别",
                        actions = {
                            if (onOpenSettings != null) {
                                SettingsEntryButton(
                                    hasAlert = hasPermissionAlert,
                                    onClick = onOpenSettings,
                                )
                            }
                        },
                    )

                    val tabs = listOf("按类型找", "下载清理")
                    FrostedCapsuleSegmentedControl(
                        options = tabs,
                        selectedIndex = subTab,
                        onSelect = { subTab = it },
                    )
                }
            },
            content = { contentModifier ->
                CapsuleTabTransitionContainer(
                    targetTab = subTab,
                    label = "filesSubTabTransition",
                    modifier = contentModifier,
                ) { activeSubTab ->
                    if (activeSubTab == 0) {
                        CategoryFilesStage3SubView(
                            fileCategoryFacade = fileCategoryFacade,
                            actionLauncher = actionLauncher,
                            isFakeMode = isFakeMode,
                            listState = categoryListState,
                            selectionBarHostState = selectionBarHostState,
                            onResultTip = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        DownloadResidualsStage3SubView(
                            fileCategoryFacade = fileCategoryFacade,
                            actionLauncher = actionLauncher,
                            isFakeMode = isFakeMode,
                            listState = residualListState,
                            selectionBarHostState = selectionBarHostState,
                            onResultTip = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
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

@Composable
private fun CategoryFilesStage3SubView(
    fileCategoryFacade: FileCategoryFacade,
    actionLauncher: SystemActionLauncher,
    isFakeMode: Boolean,
    listState: LazyListState,
    selectionBarHostState: FileSelectionBarHostState?,
    onResultTip: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val bottomInset = LocalBottomBarInset.current
    val haptics = rememberPhoneSpaceHaptics()
    var summariesState by remember { mutableStateOf<TaskState<List<CategorySummaryItem>>>(TaskState.Loading()) }
    var selectedCategoryName by rememberSaveable { mutableStateOf(StorageFileCategory.IMAGE.name) }
    val selectedCategory = runCatching { StorageFileCategory.valueOf(selectedCategoryName) }
        .getOrDefault(StorageFileCategory.IMAGE)
    var sortByName by rememberSaveable { mutableStateOf(FileSortBy.SIZE_DESC.name) }
    val sortBy = runCatching { FileSortBy.valueOf(sortByName) }.getOrDefault(FileSortBy.SIZE_DESC)
    var query by rememberSaveable { mutableStateOf("") }
    var items by remember { mutableStateOf<List<IndexedFileItem>>(emptyList()) }
    var totalCount by remember { mutableIntStateOf(0) }
    var hasMore by remember { mutableStateOf(false) }

    // 长按左滑多选状态：同时保存大小映射，切换分类/筛选后依然精准汇总待删除体积
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedSizes by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var showConfirmDelete by remember { mutableStateOf(false) }

    fun exitSelection() {
        isSelectionMode = false
        selectedPaths = emptySet()
        selectedSizes = emptyMap()
        showConfirmDelete = false
        selectionBarHostState?.clearIfOwner(FILES_CATEGORY_SELECTION_OWNER)
    }

    /**
     * 切换单条文件选中状态；[emitTapHaptic] 用于避免与长按触发的 thresholdActivate 震动叠加。
     */
    fun toggleSelection(item: IndexedFileItem, emitTapHaptic: Boolean = true) {
        if (emitTapHaptic) haptics.tapTick()
        if (item.path in selectedPaths) {
            selectedPaths = selectedPaths - item.path
            selectedSizes = selectedSizes - item.path
        } else {
            selectedPaths = selectedPaths + item.path
            selectedSizes = selectedSizes + (item.path to item.sizeBytes)
        }
    }

    fun openFile(path: String) {
        scope.launch {
            when (val res = fileCategoryFacade.createOpenFileAction(path)) {
                is TaskState.Success -> {
                    if (isFakeMode) {
                        onResultTip(res.data.userHint)
                    } else {
                        val launched = actionLauncher.launch(res.data)
                        if (!launched) {
                            onResultTip("未找到可打开「${res.data.payloadSummary}」的系统应用")
                        }
                    }
                }

                is TaskState.Error -> onResultTip(res.userMessage)
                else -> Unit
            }
        }
    }

    fun shareSelectedFiles() {
        val targets = selectedPaths.toList()
        if (targets.isEmpty()) return
        if (targets.size > PublicFileActionLimits.MAX_SHARE_BATCH_COUNT) {
            onResultTip("单次最多支持同时转发 ${PublicFileActionLimits.MAX_SHARE_BATCH_COUNT} 个文件，请分批操作。")
            return
        }
        scope.launch {
            when (val res = fileCategoryFacade.createShareFilesAction(targets)) {
                is TaskState.Success -> {
                    if (isFakeMode) {
                        onResultTip(res.data.userHint)
                    } else {
                        actionLauncher.launch(res.data)
                    }
                    exitSelection()
                }

                is TaskState.Error -> onResultTip(res.userMessage)
                else -> Unit
            }
        }
    }

    suspend fun loadFiles(offset: Int, append: Boolean) {
        val res = fileCategoryFacade.listFilesByCategory(
            category = selectedCategory,
            page = PageRequest(offset = offset, limit = 30),
            sortBy = sortBy,
            query = query,
        )
        if (res is TaskState.Success) {
            totalCount = res.data.totalCount
            hasMore = res.data.hasMore
            items = if (append) items + res.data.items else res.data.items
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
                    when (val res = fileCategoryFacade.deletePublicFiles(targets)) {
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
                            onResultTip(tip)
                            summariesState = fileCategoryFacade.getCategorySummaries()
                            loadFiles(offset = 0, append = false)
                        }

                        is TaskState.Error -> onResultTip(res.userMessage)
                        else -> Unit
                    }
                }
            },
            onDismiss = { showConfirmDelete = false },
        )
    }

    LaunchedEffect(isSelectionMode, selectedPaths, selectionBarHostState) {
        if (isSelectionMode) {
            selectionBarHostState?.update(
                FileSelectionBarConfig(
                    ownerId = FILES_CATEGORY_SELECTION_OWNER,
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
            selectionBarHostState?.clearIfOwner(FILES_CATEGORY_SELECTION_OWNER)
        }
    }

    DisposableEffect(selectionBarHostState) {
        onDispose {
            selectionBarHostState?.clearIfOwner(FILES_CATEGORY_SELECTION_OWNER)
        }
    }

    LaunchedEffect(fileCategoryFacade, isFakeMode) {
        exitSelection()
        summariesState = fileCategoryFacade.getCategorySummaries()
        loadFiles(offset = 0, append = false)
    }

    LaunchedEffect(selectedCategory, sortBy, query, isFakeMode) {
        loadFiles(offset = 0, append = false)
    }

    when (val s = summariesState) {
        is TaskState.Loading -> {
            Box(modifier = modifier.padding(top = 12.dp)) {
                SkeletonLoadingCard(message = "正在汇总 6 大类文件…", rowCount = 4)
            }
        }

        is TaskState.Error -> {
            Box(modifier = modifier.padding(top = 12.dp)) {
                FeedbackStateCard(
                    title = "文件汇总暂不可用",
                    message = s.userMessage,
                    icon = Icons.Rounded.Warning,
                    isWarning = true,
                )
            }
        }

        is TaskState.Success -> {
            val categories = s.data
            val extColors = LocalPhoneSpaceColors.current
            val (activeBadgeShort, activeBadgeColor) = categoryVisualStyle(selectedCategory, extColors)

            LazyColumn(
                state = listState,
                modifier = modifier,
                contentPadding = PaddingValues(top = 10.dp, bottom = bottomInset + 28.dp),
            ) {
                // 自适应响应式分类网格：<360dp 为 2 列，常规手机为 3 列，宽屏/平板为 6 列
                item(key = "category_grid") {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val columns = when {
                            maxWidth >= 600.dp -> 6
                            maxWidth < 340.dp -> 2
                            else -> 3
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            categories.chunked(columns).forEach { rowCats ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    rowCats.forEach { cat ->
                                        CompactCategoryTile(
                                            item = cat,
                                            selected = selectedCategory == cat.category,
                                            onClick = { selectedCategoryName = cat.category.name },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    repeat((columns - rowCats.size).coerceAtLeast(0)) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                // 搜索与单行排序控制条
                item(key = "search_sort") {
                    Spacer(modifier = Modifier.height(16.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SearchInputField(
                            query = query,
                            onQueryChange = { query = it },
                            placeholder = "按文件名或目录关键词过滤",
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(
                                    FileSortBy.SIZE_DESC to "大小 ↓",
                                    FileSortBy.MODIFIED_DESC to "最新",
                                    FileSortBy.NAME_ASC to "名称",
                                ).forEach { (opt, label) ->
                                    CapsuleFilterChip(
                                        selected = sortBy == opt,
                                        onClick = { sortByName = opt.name },
                                        label = label,
                                    )
                                }
                            }
                            Text(
                                text = "共 $totalCount 项",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                if (items.isEmpty()) {
                    item(key = "empty_files") {
                        FeedbackStateCard(
                            title = "该分类下暂无匹配文件",
                            message = "可尝试清空搜索关键词、切换其他文件类型或检查文件访问权限。",
                            actionLabel = if (query.isNotEmpty()) "清空关键词" else null,
                            onAction = if (query.isNotEmpty()) ({ query = "" }) else null,
                        )
                    }
                } else {
                    itemsIndexed(items, key = { _, item -> item.path }) { idx, item ->
                        GroupedListItemSurface(
                            isFirst = idx == 0,
                            isLast = idx == items.lastIndex,
                        ) {
                            SelectableFileCardRow(
                                fileName = item.name,
                                sizeText = StorageSizeFormatter.format(item.sizeBytes),
                                selectionMode = isSelectionMode,
                                selected = item.path in selectedPaths,
                                selectionStyle = FileSelectionRowStyle.SLIDE_SIZE_RIGHT_POP_CIRCLE,
                                onClick = {
                                    if (isSelectionMode) {
                                        toggleSelection(item, emitTapHaptic = true)
                                    } else {
                                        openFile(item.path)
                                    }
                                },
                                onLongClick = {
                                    focusManager.clearFocus()
                                    if (!isSelectionMode) {
                                        isSelectionMode = true
                                        selectedPaths = setOf(item.path)
                                        selectedSizes = mapOf(item.path to item.sizeBytes)
                                    } else {
                                        // 长按已由 SelectableFileCardRow 触发 thresholdActivate，不重复震动
                                        toggleSelection(item, emitTapHaptic = false)
                                    }
                                },
                                normalLeading = {
                                    // 缩略图与类型徽标统一采用 8dp 圆角，与外层 16dp 分组卡片形成同心圆角关系
                                    if (item.thumbnailKey != null) {
                                        AsyncImage(
                                            model = item.thumbnailKey,
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(MaterialTheme.shapes.small)
                                                .border(0.8.dp, extColors.cardBorderHairline, MaterialTheme.shapes.small),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(MaterialTheme.shapes.small)
                                                .background(activeBadgeColor.copy(alpha = 0.14f))
                                                .border(0.8.dp, activeBadgeColor.copy(alpha = 0.24f), MaterialTheme.shapes.small),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = activeBadgeShort,
                                                color = activeBadgeColor,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                },
                                normalSubtitle = {
                                    Text(
                                        text = item.parentPath,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                }

                if (hasMore) {
                    item(key = "load_more") {
                        val loadMoreInteraction = remember { MutableInteractionSource() }
                        Spacer(modifier = Modifier.height(10.dp))
                        // 加载更多按钮接入极细发丝描边与微按压回弹，与精瓷列表容器保持一致手感
                        OutlinedButton(
                            onClick = {
                                haptics.tapTick()
                                scope.launch { loadFiles(offset = items.size, append = true) }
                            },
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(0.8.dp, extColors.cardBorderHairline),
                            interactionSource = loadMoreInteraction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                                .tactilePressScale(interactionSource = loadMoreInteraction),
                        ) {
                            Text("加载更多（${items.size}/$totalCount）")
                        }
                    }
                }
            }
        }

        else -> Unit
    }
}

internal fun categoryVisualStyle(
    category: StorageFileCategory,
    extColors: PhoneSpaceExtendedColors,
): Pair<String, Color> = when (category) {
    StorageFileCategory.IMAGE -> "图" to extColors.fileCatImage
    StorageFileCategory.VIDEO -> "视" to extColors.fileCatVideo
    StorageFileCategory.AUDIO -> "音" to extColors.fileCatAudio
    StorageFileCategory.DOCUMENT -> "文" to extColors.fileCatDocument
    StorageFileCategory.APK -> "包" to extColors.fileCatApk
    StorageFileCategory.ARCHIVE -> "压" to extColors.fileCatArchive
    else -> "其" to extColors.segmentOtherPublic
}

@Composable
internal fun CompactCategoryTile(
    item: CategorySummaryItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extColors = LocalPhoneSpaceColors.current
    val haptics = rememberPhoneSpaceHaptics()
    val (badgeShort, badgeColor) = categoryVisualStyle(item.category, extColors)
    // 卡片采用 16dp 规整圆角，与内部 12dp/14dp 间距及列表卡片层级严格协调
    val tileShape = MaterialTheme.shapes.large
    val selectedInk = extColors.capsuleSelectedInk

    // 使用 EffectsFast（临界阻尼 1.0f，0% 过冲）平滑过渡背景色、描边色与文字颜色，避免高亮切换闪跳
    val animatedContainerColor by animateColorAsState(
        targetValue = if (selected) extColors.capsuleSelectedBg else MaterialTheme.colorScheme.surface,
        animationSpec = PhoneSpaceMotion.effectsFast(),
        label = "categoryTileBg",
    )
    val animatedBorderColor by animateColorAsState(
        targetValue = if (selected) extColors.capsuleSelectedBorder else extColors.cardBorderHairline,
        animationSpec = PhoneSpaceMotion.effectsFast(),
        label = "categoryTileBorder",
    )
    val animatedTextColor by animateColorAsState(
        targetValue = if (selected) selectedInk else MaterialTheme.colorScheme.onSurface,
        animationSpec = PhoneSpaceMotion.effectsFast(),
        label = "categoryTileText",
    )

    // 使用精瓷卡片容器：未选中态浮起轻阴影+发丝描边；选中态落回中性微灰胶囊底色并取消阴影防止透底发灰，同时自带触觉按压缩放
    PremiumCardSurface(
        modifier = modifier,
        shape = tileShape,
        containerColor = animatedContainerColor,
        borderColor = animatedBorderColor,
        elevated = !selected,
        onClick = {
            // 切换分类格子时提供清脆点击震动反馈（同时惠及外部分享选文件独立页）
            haptics.tapTick()
            onClick()
        },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // 克制淡染色圆形类型小徽章：14% 淡底色配合细描边，保持低饱和矿石质感
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(badgeColor.copy(alpha = 0.14f))
                        .border(0.8.dp, badgeColor.copy(alpha = 0.24f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badgeShort,
                        color = badgeColor,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    color = animatedTextColor,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = StorageSizeFormatter.format(item.totalBytes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                color = animatedTextColor,
                maxLines = 1,
            )
            Text(
                text = "${item.fileCount} 项",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DownloadResidualsStage3SubView(
    fileCategoryFacade: FileCategoryFacade,
    actionLauncher: SystemActionLauncher,
    isFakeMode: Boolean,
    listState: LazyListState,
    selectionBarHostState: FileSelectionBarHostState?,
    onResultTip: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val bottomInset = LocalBottomBarInset.current
    val haptics = rememberPhoneSpaceHaptics()
    var snapshotState by remember { mutableStateOf<TaskState<DownloadCleanupSnapshot>>(TaskState.Loading()) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showConfirmDelete by remember { mutableStateOf(false) }

    fun exitSelection() {
        isSelectionMode = false
        selectedPaths = emptySet()
        showConfirmDelete = false
        selectionBarHostState?.clearIfOwner(FILES_RESIDUALS_SELECTION_OWNER)
    }

    fun openFile(path: String) {
        scope.launch {
            when (val res = fileCategoryFacade.createOpenFileAction(path)) {
                is TaskState.Success -> {
                    if (isFakeMode) {
                        onResultTip(res.data.userHint)
                    } else {
                        val launched = actionLauncher.launch(res.data)
                        if (!launched) {
                            onResultTip("未找到可打开「${res.data.payloadSummary}」的系统应用")
                        }
                    }
                }

                is TaskState.Error -> onResultTip(res.userMessage)
                else -> Unit
            }
        }
    }

    fun shareSelectedFiles() {
        val targets = selectedPaths.toList()
        if (targets.isEmpty()) return
        if (targets.size > PublicFileActionLimits.MAX_SHARE_BATCH_COUNT) {
            onResultTip("单次最多支持同时转发 ${PublicFileActionLimits.MAX_SHARE_BATCH_COUNT} 个文件，请分批操作。")
            return
        }
        scope.launch {
            when (val res = fileCategoryFacade.createShareFilesAction(targets)) {
                is TaskState.Success -> {
                    if (isFakeMode) {
                        onResultTip(res.data.userHint)
                    } else {
                        actionLauncher.launch(res.data)
                    }
                    exitSelection()
                }

                is TaskState.Error -> onResultTip(res.userMessage)
                else -> Unit
            }
        }
    }

    LaunchedEffect(isSelectionMode, selectedPaths, selectionBarHostState) {
        if (isSelectionMode) {
            selectionBarHostState?.update(
                FileSelectionBarConfig(
                    ownerId = FILES_RESIDUALS_SELECTION_OWNER,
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
            selectionBarHostState?.clearIfOwner(FILES_RESIDUALS_SELECTION_OWNER)
        }
    }

    DisposableEffect(selectionBarHostState) {
        onDispose {
            selectionBarHostState?.clearIfOwner(FILES_RESIDUALS_SELECTION_OWNER)
        }
    }

    LaunchedEffect(fileCategoryFacade, isFakeMode) {
        exitSelection()
        snapshotState = fileCategoryFacade.scanDownloadResiduals(forceRescan = false)
    }

    when (val s = snapshotState) {
        is TaskState.Loading -> {
            Box(modifier = modifier.padding(top = 12.dp)) {
                SkeletonLoadingCard(
                    message = "正在检查 Download 目录中的 APK、大压缩包与重复文件…",
                    rowCount = 4,
                )
            }
        }

        is TaskState.Error -> {
            Box(modifier = modifier.padding(top = 12.dp)) {
                FeedbackStateCard(
                    title = "扫描下载残留失败",
                    message = s.userMessage,
                    icon = Icons.Rounded.Warning,
                    isWarning = true,
                )
            }
        }

        is TaskState.Success -> {
            val snap = s.data
            val extColors = LocalPhoneSpaceColors.current
            val allPathBytes = remember(snap) {
                buildMap<String, Long> {
                    snap.apkItems.forEach { put(it.path, it.sizeBytes) }
                    snap.tempFiles.forEach { put(it.path, it.sizeBytes) }
                    snap.largeArchives.forEach { put(it.path, it.sizeBytes) }
                    snap.duplicateGroups.forEach { g -> g.files.forEach { put(it.path, it.sizeBytes) } }
                }
            }
            val selectedBytes = remember(selectedPaths, allPathBytes) {
                selectedPaths.sumOf { allPathBytes[it] ?: 0L }
            }
            val reclaimStructured = remember(snap.totalReclaimableBytes) {
                StorageSizeFormatter.formatStructured(snap.totalReclaimableBytes)
            }

            if (showConfirmDelete && selectedPaths.isNotEmpty()) {
                PermanentDeleteFilesConfirmDialog(
                    fileCount = selectedPaths.size,
                    totalBytes = selectedBytes,
                    onConfirm = {
                        showConfirmDelete = false
                        val targets = selectedPaths.toList()
                        scope.launch {
                            when (val res = fileCategoryFacade.deletePublicFiles(targets)) {
                                is TaskState.Success -> {
                                    exitSelection()
                                    val deletedCount = res.data.deletedPaths.size
                                    val failedCount = res.data.failedPaths.size
                                    val freedText = StorageSizeFormatter.format(res.data.freedBytes)
                                    val tip = buildString {
                                        append("已永久删除 $deletedCount 个下载残留，释放 $freedText 手机空间")
                                        if (failedCount > 0) {
                                            append("（另有 $failedCount 个失效或受保护项被跳过）")
                                        }
                                    }
                                    onResultTip(tip)
                                    snapshotState = fileCategoryFacade.scanDownloadResiduals(forceRescan = true)
                                }

                                is TaskState.Error -> onResultTip(res.userMessage)
                                else -> Unit
                            }
                        }
                    },
                    onDismiss = { showConfirmDelete = false },
                )
            }

            LazyColumn(
                state = listState,
                modifier = modifier,
                contentPadding = PaddingValues(top = 10.dp, bottom = bottomInset + 28.dp),
            ) {
                // Tier 1：精瓷容器回收总览卡（淡松绿语义底色 + 发丝描边 + 内部操作微按压回弹）
                item(key = "residual_hero") {
                    val refreshInteraction = remember { MutableInteractionSource() }
                    val safeSelectInteraction = remember { MutableInteractionSource() }
                    PremiumCardSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        borderColor = extColors.dividerHairline,
                        elevated = true,
                    ) {
                        Column(
                            modifier = Modifier.padding(PhoneSpaceSpacing.heroPadding),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "预计可安全回收空间",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                IconButton(
                                    onClick = {
                                        haptics.tapTick()
                                        exitSelection()
                                        scope.launch {
                                            snapshotState = fileCategoryFacade.scanDownloadResiduals(forceRescan = true)
                                        }
                                    },
                                    interactionSource = refreshInteraction,
                                    modifier = Modifier.tactilePressScale(interactionSource = refreshInteraction),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "重新扫描",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = reclaimStructured.valueText,
                                    style = MaterialTheme.typography.displaySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = " ${reclaimStructured.unitText}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(bottom = 5.dp),
                                )
                            }

                            HorizontalDivider(
                                thickness = 0.8.dp,
                                color = extColors.dividerHairline,
                            )

                            Button(
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary,
                                ),
                                shape = MaterialTheme.shapes.medium,
                                interactionSource = safeSelectInteraction,
                                onClick = {
                                    focusManager.clearFocus()
                                    // 快捷勾选安全项时给出轻触确认反馈
                                    haptics.tapTick()
                                    val safeSet = mutableSetOf<String>()
                                    snap.apkItems.filter {
                                        it.apkStatus == ApkInstallStatus.INSTALLED_SAME_VERSION ||
                                            it.apkStatus == ApkInstallStatus.INSTALLED_NEWER_VERSION
                                    }.forEach { safeSet += it.path }
                                    snap.tempFiles.forEach { safeSet += it.path }
                                    snap.duplicateGroups.forEach { g ->
                                        g.files.sortedByDescending { it.modifiedAtMillis }
                                            .drop(1)
                                            .forEach { safeSet += it.path }
                                    }
                                    if (safeSet.isEmpty()) {
                                        onResultTip("当前没有可自动勾选的安全残留项，可长按单条自定义多选。")
                                    } else {
                                        isSelectionMode = true
                                        selectedPaths = safeSet
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                                    .tactilePressScale(interactionSource = safeSelectInteraction),
                            ) {
                                Text("一键勾选安全项", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (snap.apkItems.isNotEmpty()) {
                    item(key = "sec_apk") {
                        SectionCountHeader(
                            title = "安装包 APK",
                            count = snap.apkItems.size,
                            totalBytes = snap.apkItems.sumOf { it.sizeBytes },
                        )
                    }
                    itemsIndexed(snap.apkItems, key = { _, it -> it.path }) { idx, item ->
                        val (badgeLabel, badgeBg, badgeFg) = when (item.apkStatus) {
                            ApkInstallStatus.INSTALLED_SAME_VERSION -> Triple(
                                "可放心删 · 已装同版",
                                MaterialTheme.colorScheme.secondaryContainer,
                                MaterialTheme.colorScheme.onSecondaryContainer,
                            )

                            ApkInstallStatus.INSTALLED_NEWER_VERSION -> Triple(
                                "可放心删 · 已装新版",
                                MaterialTheme.colorScheme.secondaryContainer,
                                MaterialTheme.colorScheme.onSecondaryContainer,
                            )

                            ApkInstallStatus.INSTALLED_OLDER_VERSION -> Triple(
                                "谨慎 · 新版升级包",
                                MaterialTheme.colorScheme.errorContainer,
                                MaterialTheme.colorScheme.onErrorContainer,
                            )

                            ApkInstallStatus.NOT_INSTALLED -> Triple(
                                "需核对 · 未安装",
                                MaterialTheme.colorScheme.tertiaryContainer,
                                MaterialTheme.colorScheme.onTertiaryContainer,
                            )

                            else -> Triple(
                                "异常安装包",
                                MaterialTheme.colorScheme.tertiaryContainer,
                                MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                        val checked = item.path in selectedPaths
                        GroupedResidualRow(
                            item = item,
                            isFirst = idx == 0,
                            isLast = idx == snap.apkItems.lastIndex,
                            selectionMode = isSelectionMode,
                            checked = checked,
                            onClick = {
                                if (isSelectionMode) {
                                    haptics.tapTick()
                                    selectedPaths = if (checked) selectedPaths - item.path else selectedPaths + item.path
                                } else {
                                    openFile(item.path)
                                }
                            },
                            onLongClick = {
                                focusManager.clearFocus()
                                if (!isSelectionMode) {
                                    isSelectionMode = true
                                    selectedPaths = setOf(item.path)
                                } else {
                                    selectedPaths = if (checked) selectedPaths - item.path else selectedPaths + item.path
                                }
                            },
                            badgeLabel = badgeLabel,
                            badgeBg = badgeBg,
                            badgeFg = badgeFg,
                        )
                    }
                }

                if (snap.duplicateGroups.isNotEmpty()) {
                    item(key = "sec_dup") {
                        SectionCountHeader(
                            title = "完全重复的下载文件",
                            count = snap.duplicateGroups.size,
                            totalBytes = snap.duplicateGroups.sumOf { it.reclaimableBytes },
                            unitSuffix = "组 · 可省",
                        )
                    }
                    items(snap.duplicateGroups, key = { it.groupId }) { group ->
                        DuplicateGroupCard(
                            group = group,
                            selectionMode = isSelectionMode,
                            selectedPaths = selectedPaths,
                            onItemClick = { path ->
                                if (isSelectionMode) {
                                    haptics.tapTick()
                                    selectedPaths = if (path in selectedPaths) {
                                        selectedPaths - path
                                    } else {
                                        selectedPaths + path
                                    }
                                } else {
                                    openFile(path)
                                }
                            },
                            onItemLongClick = { path ->
                                focusManager.clearFocus()
                                if (!isSelectionMode) {
                                    isSelectionMode = true
                                    selectedPaths = setOf(path)
                                } else {
                                    selectedPaths = if (path in selectedPaths) {
                                        selectedPaths - path
                                    } else {
                                        selectedPaths + path
                                    }
                                }
                            },
                            onSelectExtraCopies = {
                                focusManager.clearFocus()
                                // 一键只选多余副本时触发轻触震动
                                haptics.tapTick()
                                val sorted = group.files.sortedByDescending { it.modifiedAtMillis }
                                val keepPath = sorted.firstOrNull()?.path
                                val extraPaths = sorted.drop(1).map { it.path }
                                isSelectionMode = true
                                selectedPaths = (selectedPaths - setOfNotNull(keepPath)) + extraPaths
                            },
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                if (snap.tempFiles.isNotEmpty()) {
                    item(key = "sec_temp") {
                        SectionCountHeader(
                            title = "临时下载残留",
                            count = snap.tempFiles.size,
                            totalBytes = snap.tempFiles.sumOf { it.sizeBytes },
                        )
                    }
                    itemsIndexed(snap.tempFiles, key = { _, it -> it.path }) { idx, item ->
                        val checked = item.path in selectedPaths
                        GroupedResidualRow(
                            item = item,
                            isFirst = idx == 0,
                            isLast = idx == snap.tempFiles.lastIndex,
                            selectionMode = isSelectionMode,
                            checked = checked,
                            onClick = {
                                if (isSelectionMode) {
                                    haptics.tapTick()
                                    selectedPaths = if (checked) selectedPaths - item.path else selectedPaths + item.path
                                } else {
                                    openFile(item.path)
                                }
                            },
                            onLongClick = {
                                focusManager.clearFocus()
                                if (!isSelectionMode) {
                                    isSelectionMode = true
                                    selectedPaths = setOf(item.path)
                                } else {
                                    selectedPaths = if (checked) selectedPaths - item.path else selectedPaths + item.path
                                }
                            },
                            badgeLabel = "可放心删 · 无效残片",
                            badgeBg = MaterialTheme.colorScheme.secondaryContainer,
                            badgeFg = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }

                if (snap.largeArchives.isNotEmpty()) {
                    item(key = "sec_archive") {
                        SectionCountHeader(
                            title = "大体积压缩包",
                            count = snap.largeArchives.size,
                            totalBytes = snap.largeArchives.sumOf { it.sizeBytes },
                        )
                    }
                    itemsIndexed(snap.largeArchives, key = { _, it -> it.path }) { idx, item ->
                        val checked = item.path in selectedPaths
                        GroupedResidualRow(
                            item = item,
                            isFirst = idx == 0,
                            isLast = idx == snap.largeArchives.lastIndex,
                            selectionMode = isSelectionMode,
                            checked = checked,
                            onClick = {
                                if (isSelectionMode) {
                                    haptics.tapTick()
                                    selectedPaths = if (checked) selectedPaths - item.path else selectedPaths + item.path
                                } else {
                                    openFile(item.path)
                                }
                            },
                            onLongClick = {
                                focusManager.clearFocus()
                                if (!isSelectionMode) {
                                    isSelectionMode = true
                                    selectedPaths = setOf(item.path)
                                } else {
                                    selectedPaths = if (checked) selectedPaths - item.path else selectedPaths + item.path
                                }
                            },
                            badgeLabel = "需核对 · 大压缩包",
                            badgeBg = MaterialTheme.colorScheme.tertiaryContainer,
                            badgeFg = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }
        }

        else -> Unit
    }
}

@Composable
private fun SectionCountHeader(
    title: String,
    count: Int,
    totalBytes: Long,
    unitSuffix: String = "项 ·",
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = PhoneSpaceSpacing.sectionTop, bottom = PhoneSpaceSpacing.sectionBottom),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
            text = "$count $unitSuffix ${StorageSizeFormatter.format(totalBytes)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicateFileGroup,
    selectionMode: Boolean,
    selectedPaths: Set<String>,
    onItemClick: (String) -> Unit,
    onItemLongClick: (String) -> Unit,
    onSelectExtraCopies: () -> Unit,
) {
    val extColors = LocalPhoneSpaceColors.current
    val selectExtraInteraction = remember { MutableInteractionSource() }

    // 重复文件组卡片：使用精瓷卡片容器承托，顶部头栏改用沉稳的 surfaceContainerLow + 发丝分割线，避免杂色抢戏
    PremiumCardSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        elevated = true,
    ) {
        Column(modifier = Modifier.clip(MaterialTheme.shapes.large)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "完全一致副本 · 共 ${group.files.size} 份",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "保留 1 份即可省出 ${StorageSizeFormatter.format(group.reclaimableBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = onSelectExtraCopies,
                    interactionSource = selectExtraInteraction,
                    modifier = Modifier
                        .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                        .tactilePressScale(interactionSource = selectExtraInteraction),
                ) {
                    Text("只选多余", fontWeight = FontWeight.SemiBold)
                }
            }

            HorizontalDivider(thickness = 0.8.dp, color = extColors.dividerHairline)

            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                group.files.forEachIndexed { idx, file ->
                    // 组内多条副本之间补画 16dp 缩进发丝分割线，与 GroupedListItemSurface 视觉节奏对齐
                    if (idx > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.8.dp,
                            color = extColors.dividerHairline,
                        )
                    }
                    val checked = file.path in selectedPaths
                    SelectableFileCardRow(
                        fileName = file.name,
                        sizeText = StorageSizeFormatter.format(file.sizeBytes),
                        selectionMode = selectionMode,
                        selected = checked,
                        selectionStyle = FileSelectionRowStyle.SLIDE_SIZE_RIGHT_POP_CIRCLE,
                        sizeColor = MaterialTheme.colorScheme.onSurface,
                        onClick = { onItemClick(file.path) },
                        onLongClick = { onItemLongClick(file.path) },
                        normalSubtitle = {
                            Text(
                                text = file.parentPath,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupedResidualRow(
    item: DownloadResidualItem,
    isFirst: Boolean,
    isLast: Boolean,
    selectionMode: Boolean,
    checked: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    badgeLabel: String,
    badgeBg: Color,
    badgeFg: Color,
) {
    GroupedListItemSurface(
        isFirst = isFirst,
        isLast = isLast,
    ) {
        SelectableFileCardRow(
            fileName = item.name,
            sizeText = StorageSizeFormatter.format(item.sizeBytes),
            selectionMode = selectionMode,
            selected = checked,
            selectionStyle = FileSelectionRowStyle.SLIDE_SIZE_RIGHT_POP_CIRCLE,
            onClick = onClick,
            onLongClick = onLongClick,
            normalSubtitle = {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusPillBadge(
                            text = badgeLabel,
                            containerColor = badgeBg,
                            contentColor = badgeFg,
                        )
                        Text(
                            text = item.sourceHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = item.safetyNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
        )
    }
}
