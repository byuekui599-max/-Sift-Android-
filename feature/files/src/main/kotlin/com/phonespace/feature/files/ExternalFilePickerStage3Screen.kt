package com.phonespace.feature.files

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.phonespace.core.common.PageRequest
import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.CategorySummaryItem
import com.phonespace.core.contract.ContractErrorCode
import com.phonespace.core.contract.ExternalFilePickRequest
import com.phonespace.core.contract.FileCategoryFacade
import com.phonespace.core.contract.FileSortBy
import com.phonespace.core.contract.IndexedFileItem
import com.phonespace.core.contract.PermissionState
import com.phonespace.core.contract.PublicFileActionLimits
import com.phonespace.core.contract.ScanStage
import com.phonespace.core.contract.StorageFileCategory
import com.phonespace.core.contract.StorageOverviewFacade
import com.phonespace.core.contract.SystemActionKind
import com.phonespace.core.contract.SystemActionLauncher
import com.phonespace.core.contract.SystemStatusFacade
import com.phonespace.core.contract.TaskState
import com.phonespace.core.designsystem.CapsuleFilterChip
import com.phonespace.core.designsystem.CollapsibleHeaderContainer
import com.phonespace.core.designsystem.FeedbackStateCard
import com.phonespace.core.designsystem.FileSelectionRowStyle
import com.phonespace.core.designsystem.FrostedPickerOkCapsule
import com.phonespace.core.designsystem.GroupedListItemSurface
import com.phonespace.core.designsystem.LocalPhoneSpaceColors
import com.phonespace.core.designsystem.PageHeaderBar
import com.phonespace.core.designsystem.PhoneSpaceMotion
import com.phonespace.core.designsystem.PhoneSpaceSpacing
import com.phonespace.core.designsystem.SearchInputField
import com.phonespace.core.designsystem.SelectableFileCardRow
import com.phonespace.core.designsystem.SkeletonLoadingCard
import com.phonespace.core.designsystem.rememberPhoneSpaceHaptics
import com.phonespace.core.designsystem.tactilePressScale
import kotlinx.coroutines.launch

/**
 * 第三方选文件独立页的外部可观察状态，供宿主页监听返回键并先优雅退出多选态。
 */
@Stable
class ExternalFilePickerState {
    var isMultiSelectMode by mutableStateOf(false)
    var selectedPaths by mutableStateOf<Set<String>>(emptySet())

    /** 退出多选态并清空勾选集 */
    fun exitMultiSelect() {
        isMultiSelectMode = false
        selectedPaths = emptySet()
    }
}

/**
 * 第三方软件调用（ACTION_GET_CONTENT 等）独立选文件上传页：
 * - 完全独立于主大厅，不展示底部导航胶囊、下载清理、设置入口及调试条；
 * - 视觉复用「按类型找」分类格子与搜索排序体系，并支持按调用方 MIME 过滤与跨类全局检索；
 * - 单击任意文件立即触发上传回传；支持多选时，长按卡片执行与大厅页完全一致的左滑朱红多选动画，
 *   同时底部中央优雅浮现悬浮磨玻璃「OK」胶囊，点击即回传已选文件列表。
 */
@Composable
fun ExternalFilePickerStage3Screen(
    pickRequest: ExternalFilePickRequest,
    fileCategoryFacade: FileCategoryFacade,
    storageOverviewFacade: StorageOverviewFacade,
    systemStatusFacade: SystemStatusFacade,
    actionLauncher: SystemActionLauncher,
    onSubmitSelection: suspend (List<String>) -> String?,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    pickerState: ExternalFilePickerState = remember { ExternalFilePickerState() },
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val extColors = LocalPhoneSpaceColors.current
    val haptics = rememberPhoneSpaceHaptics()
    val snackbarHostState = remember { SnackbarHostState() }

    val overviewState by storageOverviewFacade.overviewState.collectAsStateWithLifecycle()
    val permissions by systemStatusFacade.permissionsState.collectAsStateWithLifecycle()

    var summariesState by remember { mutableStateOf<TaskState<List<CategorySummaryItem>>>(TaskState.Loading(message = "正在汇总可用文件…")) }
    var selectedCategoryName by rememberSaveable(pickRequest.suggestedCategory?.name) {
        mutableStateOf((pickRequest.suggestedCategory ?: StorageFileCategory.IMAGE).name)
    }
    var userPickedCategory by rememberSaveable { mutableStateOf(false) }
    val selectedCategory = runCatching { StorageFileCategory.valueOf(selectedCategoryName) }
        .getOrDefault(StorageFileCategory.IMAGE)

    var sortByName by rememberSaveable { mutableStateOf(FileSortBy.MODIFIED_DESC.name) }
    val sortBy = runCatching { FileSortBy.valueOf(sortByName) }.getOrDefault(FileSortBy.MODIFIED_DESC)
    var query by rememberSaveable { mutableStateOf("") }
    var items by remember { mutableStateOf<List<IndexedFileItem>>(emptyList()) }
    var totalCount by remember { mutableIntStateOf(0) }
    var hasMore by remember { mutableStateOf(false) }

    // 独立页多选态（由外部共享状态托管，方便 Activity 层拦截系统返回键先退出多选）
    val isMultiSelectMode = pickerState.isMultiSelectMode
    val selectedPaths = pickerState.selectedPaths
    var isSubmitting by remember { mutableStateOf(false) }

    // 用于在冷启动校准或授权完成后驱动界面重新拉取分类与文件列表
    var reloadSignal by remember { mutableIntStateOf(0) }
    var autoCalibrationTriggered by remember { mutableStateOf(false) }

    var isHeaderCollapsed by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val isAtTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
    }

    fun exitMultiSelect() {
        pickerState.exitMultiSelect()
    }

    fun submitPaths(paths: List<String>) {
        if (isSubmitting) return
        scope.launch {
            isSubmitting = true
            try {
                val errorMsg = onSubmitSelection(paths)
                if (!errorMsg.isNullOrBlank()) {
                    // 回传失败时给出否定触觉反馈并弹出提示
                    haptics.reject()
                    snackbarHostState.showSnackbar(errorMsg)
                }
            } finally {
                isSubmitting = false
            }
        }
    }

    /**
     * 切换多选文件勾选状态；[emitTapHaptic] 用于区分普通点击与已自带长按震动的长按操作，避免重复震动。
     */
    fun toggleMultiSelection(path: String, emitTapHaptic: Boolean = true) {
        if (path in pickerState.selectedPaths) {
            if (emitTapHaptic) haptics.tapTick()
            pickerState.selectedPaths = pickerState.selectedPaths - path
        } else if (pickerState.selectedPaths.size >= PublicFileActionLimits.MAX_EXTERNAL_PICK_COUNT) {
            // 达到单次上传数量上限时触发否定触觉反馈
            haptics.reject()
            scope.launch {
                snackbarHostState.showSnackbar(
                    "单次最多支持同时上传 ${PublicFileActionLimits.MAX_EXTERNAL_PICK_COUNT} 个文件"
                )
            }
        } else {
            if (emitTapHaptic) haptics.tapTick()
            pickerState.selectedPaths = pickerState.selectedPaths + path
        }
    }

    suspend fun loadFiles(offset: Int, append: Boolean) {
        val isGlobalSearch = query.isNotBlank()
        val res = if (isGlobalSearch) {
            fileCategoryFacade.searchPublicFiles(
                page = PageRequest(offset = offset, limit = 30),
                sortBy = sortBy,
                query = query,
                mimeTypes = pickRequest.mimeTypes,
            )
        } else {
            fileCategoryFacade.listFilesByCategory(
                category = selectedCategory,
                page = PageRequest(offset = offset, limit = 30),
                sortBy = sortBy,
                query = "",
                mimeTypes = pickRequest.mimeTypes,
            )
        }
        if (res is TaskState.Success) {
            totalCount = res.data.totalCount
            hasMore = res.data.hasMore
            items = if (append) items + res.data.items else res.data.items
        }
    }

    LaunchedEffect(fileCategoryFacade, pickRequest, reloadSignal) {
        val summaryRes = fileCategoryFacade.getCategorySummaries(mimeTypes = pickRequest.mimeTypes)
        summariesState = summaryRes

        if (summaryRes is TaskState.Error && summaryRes.code == ContractErrorCode.PERMISSION_REQUIRED) {
            val freshPerms = systemStatusFacade.refreshPermissions()
            if (freshPerms.allFilesAccess == PermissionState.GRANTED && !autoCalibrationTriggered) {
                autoCalibrationTriggered = true
                storageOverviewFacade.startOrRefreshScan(forceFullRecalibration = false)
            }
            return@LaunchedEffect
        }

        if (summaryRes is TaskState.Success) {
            if (!userPickedCategory && pickRequest.suggestedCategory == null) {
                val activeItem = summaryRes.data.firstOrNull { it.category == selectedCategory }
                if ((activeItem?.fileCount ?: 0) == 0) {
                    val firstNonEmpty = summaryRes.data.firstOrNull { it.fileCount > 0 }
                    if (firstNonEmpty != null) {
                        selectedCategoryName = firstNonEmpty.category.name
                    }
                }
            }
            loadFiles(offset = 0, append = false)
        }
    }

    // 后台校准完成后如果原先停留在等待索引提示，自动重拉统计与文件列表
    val scanStage = (overviewState as? TaskState.Success)?.data?.scanStage
    LaunchedEffect(scanStage) {
        if (scanStage == ScanStage.CALIBRATED && summariesState is TaskState.Error) {
            reloadSignal++
        }
    }

    LaunchedEffect(selectedCategory, sortBy, query, reloadSignal) {
        if (summariesState is TaskState.Success) {
            loadFiles(offset = 0, append = false)
        }
    }

    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = if (isMultiSelectMode && !isImeVisible) navBottom + 92.dp else navBottom + 24.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        CollapsibleHeaderContainer(
            isCollapsed = isHeaderCollapsed,
            onCollapsedChange = { isHeaderCollapsed = it },
            isContentAtTop = isAtTop,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = PhoneSpaceSpacing.screenHorizontal),
            headerContent = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val callerTitle = pickRequest.callerDisplayName
                        ?.takeIf { it.isNotBlank() }
                        ?.let { "为 $it 选择文件" }
                        ?: "选择要上传的文件"
                    val headerSubtitle = if (isMultiSelectMode) {
                        "已选 ${selectedPaths.size} 项 · 最多可选 ${PublicFileActionLimits.MAX_EXTERNAL_PICK_COUNT} 项"
                    } else if (pickRequest.allowMultiple) {
                        "点击文件立即上传 · 长按可多选上传"
                    } else {
                        "点击文件立即上传"
                    }

                    PageHeaderBar(
                        title = callerTitle,
                        subtitle = headerSubtitle,
                        actions = {
                            if (isMultiSelectMode) {
                                val cancelMultiSelectInteraction = remember { MutableInteractionSource() }
                                // 取消多选按钮接入触觉按压缩放与轻触反馈，与大厅页交互质感一致
                                TextButton(
                                    onClick = {
                                        haptics.tapTick()
                                        exitMultiSelect()
                                    },
                                    interactionSource = cancelMultiSelectInteraction,
                                    modifier = Modifier.tactilePressScale(interactionSource = cancelMultiSelectInteraction),
                                ) {
                                    Text(
                                        text = "取消多选",
                                        color = extColors.selectionVermilion,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            } else {
                                val closeInteraction = remember { MutableInteractionSource() }
                                IconButton(
                                    onClick = {
                                        haptics.tapTick()
                                        onCancel()
                                    },
                                    interactionSource = closeInteraction,
                                    modifier = Modifier.tactilePressScale(interactionSource = closeInteraction),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "取消选择",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                    )
                }
            },
            content = { contentModifier ->
                when (val s = summariesState) {
                    is TaskState.Loading -> {
                        Box(modifier = contentModifier.padding(top = 12.dp)) {
                            SkeletonLoadingCard(message = "正在整理手机里的可选文件…", rowCount = 4)
                        }
                    }

                    is TaskState.Error -> {
                        val hasAllFiles = permissions.allFilesAccess == PermissionState.GRANTED
                        val isCalibrating = scanStage == ScanStage.FULL_CALIBRATING
                        Box(modifier = contentModifier.padding(top = 12.dp)) {
                            if (hasAllFiles) {
                                FeedbackStateCard(
                                    title = if (isCalibrating) "正在建立手机文件索引…" else "首次索引准备中",
                                    message = "正在扫描公共存储目录以便按类型快速筛选，完成后会自动展示文件列表。",
                                    icon = Icons.Rounded.Info,
                                    actionLabel = if (!isCalibrating) "立即刷新" else null,
                                    onAction = if (!isCalibrating) {
                                        {
                                            scope.launch {
                                                storageOverviewFacade.startOrRefreshScan(forceFullRecalibration = false)
                                                reloadSignal++
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                )
                            } else {
                                FeedbackStateCard(
                                    title = "需要文件访问权限",
                                    message = s.userMessage,
                                    icon = Icons.Rounded.Warning,
                                    isWarning = true,
                                    actionLabel = "前往授权",
                                    onAction = {
                                        scope.launch {
                                            val action = systemStatusFacade.createPermissionRequestAction(
                                                SystemActionKind.REQUEST_ALL_FILES_ACCESS
                                            )
                                            val granted = actionLauncher.launch(action)
                                            systemStatusFacade.onSystemActionResult(action.id, granted)
                                            val refreshed = systemStatusFacade.refreshPermissions()
                                            if (refreshed.allFilesAccess == PermissionState.GRANTED) {
                                                storageOverviewFacade.startOrRefreshScan(forceFullRecalibration = false)
                                            }
                                            reloadSignal++
                                        }
                                    },
                                )
                            }
                        }
                    }

                    is TaskState.Success -> {
                        val categories = s.data
                        val isGlobalSearch = query.isNotBlank()

                        LazyColumn(
                            state = listState,
                            modifier = contentModifier,
                            contentPadding = PaddingValues(top = 8.dp, bottom = listBottomPadding),
                        ) {
                            // 响应式分类格子：与大厅页「按类型找」视觉完全统一
                            item(key = "picker_category_grid") {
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
                                                        selected = !isGlobalSearch && selectedCategory == cat.category,
                                                        onClick = {
                                                            userPickedCategory = true
                                                            selectedCategoryName = cat.category.name
                                                            if (query.isNotEmpty()) {
                                                                query = ""
                                                            }
                                                        },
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

                            // 跨分类关键词搜索与排序条
                            item(key = "picker_search_sort") {
                                Spacer(modifier = Modifier.height(16.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SearchInputField(
                                        query = query,
                                        onQueryChange = { query = it },
                                        placeholder = "跨全部分类按文件名或目录搜索",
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
                                                FileSortBy.MODIFIED_DESC to "最新",
                                                FileSortBy.SIZE_DESC to "大小 ↓",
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
                                            text = if (isGlobalSearch) "全局共 $totalCount 项" else "共 $totalCount 项",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 8.dp),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                            }

                            if (items.isEmpty()) {
                                item(key = "picker_empty") {
                                    FeedbackStateCard(
                                        title = "暂无可选文件",
                                        message = "可尝试清空搜索关键词、切换其他文件大类，或检查调用方限制的文件格式。",
                                        actionLabel = if (query.isNotEmpty()) "清空关键词" else null,
                                        onAction = if (query.isNotEmpty()) ({ query = "" }) else null,
                                    )
                                }
                            } else {
                                itemsIndexed(items, key = { _, item -> item.path }) { idx, item ->
                                    val (itemBadgeShort, itemBadgeColor) = categoryVisualStyle(item.category, extColors)
                                    GroupedListItemSurface(
                                        isFirst = idx == 0,
                                        isLast = idx == items.lastIndex,
                                    ) {
                                        SelectableFileCardRow(
                                            fileName = item.name,
                                            sizeText = StorageSizeFormatter.format(item.sizeBytes),
                                            selectionMode = isMultiSelectMode,
                                            selected = item.path in selectedPaths,
                                            selectionStyle = FileSelectionRowStyle.SLIDE_SIZE_RIGHT_POP_CIRCLE,
                                            onClick = {
                                                if (isMultiSelectMode) {
                                                    toggleMultiSelection(item.path, emitTapHaptic = true)
                                                } else {
                                                    // 单击直传文件时给予明确的确认触觉反馈
                                                    haptics.confirm()
                                                    submitPaths(listOf(item.path))
                                                }
                                            },
                                            onLongClick = {
                                                focusManager.clearFocus()
                                                if (!pickRequest.allowMultiple) {
                                                    haptics.reject()
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar("当前应用仅支持选择单个文件，点击即可直接上传")
                                                    }
                                                } else if (!isMultiSelectMode) {
                                                    pickerState.isMultiSelectMode = true
                                                    pickerState.selectedPaths = setOf(item.path)
                                                } else {
                                                    // SelectableFileCardRow 长按已触发 thresholdActivate，这里不再重复触发 tapTick
                                                    toggleMultiSelection(item.path, emitTapHaptic = false)
                                                }
                                            },
                                            normalLeading = {
                                                // 缩略图与类型小徽标采用 8dp 圆角与发丝细边，嵌入 16dp 分组卡片中保持同心圆角比例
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
                                                            .background(itemBadgeColor.copy(alpha = 0.14f))
                                                            .border(0.8.dp, itemBadgeColor.copy(alpha = 0.24f), MaterialTheme.shapes.small),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Text(
                                                            text = itemBadgeShort,
                                                            color = itemBadgeColor,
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
                                item(key = "picker_load_more") {
                                    val loadMoreInteraction = remember { MutableInteractionSource() }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    // 加载更多按钮接入极细发丝描边与触觉回弹，保持全页统一的精瓷触感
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
            },
        )

        // 多选态底部悬浮「OK」磨玻璃胶囊（单选态彻底隐藏，与底层大厅菜单胶囊完全隔离）
        // 入场采用灵动弹簧 + 临界阻尼淡入，退场采用更快的 SpatialFast + EffectsFast 非对称收起节奏
        AnimatedVisibility(
            visible = isMultiSelectMode && !isImeVisible,
            enter = slideInVertically(
                animationSpec = PhoneSpaceMotion.expressiveDefault(),
            ) { it / 2 } +
                fadeIn(PhoneSpaceMotion.effectsDefault()) +
                scaleIn(
                    initialScale = 0.92f,
                    animationSpec = PhoneSpaceMotion.expressiveDefault(),
                ),
            exit = slideOutVertically(
                animationSpec = PhoneSpaceMotion.spatialFast(),
            ) { it / 2 } +
                fadeOut(PhoneSpaceMotion.effectsFast()) +
                scaleOut(
                    targetScale = 0.92f,
                    animationSpec = PhoneSpaceMotion.spatialFast(),
                ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            // FrostedPickerOkCapsule 内部点击时已内置触发 haptics.confirm()，此处无需重复震动
            FrostedPickerOkCapsule(
                selectedCount = selectedPaths.size,
                enabled = !isSubmitting,
                onClick = { submitPaths(selectedPaths.toList()) },
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = if (isMultiSelectMode && !isImeVisible) 84.dp else 12.dp,
                ),
        )
    }
}
