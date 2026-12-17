package com.phonespace.feature.files

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.phonespace.core.common.PageRequest
import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.ApkInstallStatus
import com.phonespace.core.contract.CategorySummaryItem
import com.phonespace.core.contract.DownloadCleanupSnapshot
import com.phonespace.core.contract.DownloadResidualItem
import com.phonespace.core.contract.FileCategoryFacade
import com.phonespace.core.contract.FileSortBy
import com.phonespace.core.contract.IndexedFileItem
import com.phonespace.core.contract.StorageFileCategory
import com.phonespace.core.contract.TaskState
import kotlinx.coroutines.launch

/**
 * 阶段 2 按文件类型找文件 & 公共 Download 残留清理验证页面。
 */
@Composable
fun FilesStage2Screen(
    fileCategoryFacade: FileCategoryFacade,
    isFakeMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var subTab by remember { mutableIntStateOf(0) } // 0 = 分类找文件, 1 = Download 残留清理
    var resultMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = if (isFakeMode) "分类找文件与下载清理（假数据）" else "分类找文件与下载清理（真机）",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = subTab == 0, onClick = { subTab = 0 }, label = { Text("按类型找文件") })
            FilterChip(selected = subTab == 1, onClick = { subTab = 1 }, label = { Text("下载残留清理") })
        }

        resultMessage?.let { msg ->
            Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }

        if (subTab == 0) {
            CategoryFilesSubView(fileCategoryFacade = fileCategoryFacade, isFakeMode = isFakeMode)
        } else {
            DownloadResidualsSubView(
                fileCategoryFacade = fileCategoryFacade,
                isFakeMode = isFakeMode,
                onResultTip = { resultMessage = it },
            )
        }
    }
}

@Composable
private fun CategoryFilesSubView(
    fileCategoryFacade: FileCategoryFacade,
    isFakeMode: Boolean,
) {
    val scope = rememberCoroutineScope()
    var summariesState by remember { mutableStateOf<TaskState<List<CategorySummaryItem>>>(TaskState.Loading()) }
    var selectedCategory by remember { mutableStateOf(StorageFileCategory.IMAGE) }
    var sortBy by remember { mutableStateOf(FileSortBy.SIZE_DESC) }
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<IndexedFileItem>>(emptyList()) }
    var totalCount by remember { mutableIntStateOf(0) }
    var hasMore by remember { mutableStateOf(false) }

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

    LaunchedEffect(fileCategoryFacade, isFakeMode) {
        summariesState = fileCategoryFacade.getCategorySummaries()
        loadFiles(offset = 0, append = false)
    }

    LaunchedEffect(selectedCategory, sortBy, query, isFakeMode) {
        loadFiles(offset = 0, append = false)
    }

    when (val s = summariesState) {
        is TaskState.Loading -> Text("正在汇总分类…", style = MaterialTheme.typography.bodySmall)
        is TaskState.Error -> Text(s.userMessage, color = MaterialTheme.colorScheme.error)
        is TaskState.Success -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                s.data.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat.category,
                        onClick = { selectedCategory = cat.category },
                        label = {
                            Text("${cat.displayName}(${cat.fileCount} · ${StorageSizeFormatter.format(cat.totalBytes)})")
                        },
                    )
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("按文件名或目录关键词过滤") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    FileSortBy.SIZE_DESC to "从大到小",
                    FileSortBy.MODIFIED_DESC to "最近修改",
                    FileSortBy.NAME_ASC to "按名称",
                ).forEach { (opt, label) ->
                    FilterChip(selected = sortBy == opt, onClick = { sortBy = opt }, label = { Text(label) })
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(items, key = { it.path }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            item.thumbnailKey?.let { key ->
                                AsyncImage(
                                    model = key,
                                    contentDescription = item.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(48.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(item.parentPath, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(StorageSizeFormatter.format(item.sizeBytes), fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (hasMore) {
                    item {
                        OutlinedButton(
                            onClick = { scope.launch { loadFiles(offset = items.size, append = true) } },
                            modifier = Modifier.fillMaxWidth(),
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

@Composable
private fun DownloadResidualsSubView(
    fileCategoryFacade: FileCategoryFacade,
    isFakeMode: Boolean,
    onResultTip: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var snapshotState by remember { mutableStateOf<TaskState<DownloadCleanupSnapshot>>(TaskState.Loading()) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showConfirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(fileCategoryFacade, isFakeMode) {
        selectedPaths = emptySet()
        snapshotState = fileCategoryFacade.scanDownloadResiduals(forceRescan = false)
    }

    if (showConfirmDelete && selectedPaths.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            title = { Text("确认清理选中的下载文件？") },
            text = { Text("共选中 ${selectedPaths.size} 个公共目录残留文件，删除后将立即释放对应手机空间。") },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDelete = false
                        val targets = selectedPaths.toList()
                        scope.launch {
                            when (val res = fileCategoryFacade.deletePublicFiles(targets)) {
                                is TaskState.Success -> {
                                    onResultTip(
                                        "已清理 ${res.data.deletedPaths.size} 个文件，释放 ${StorageSizeFormatter.format(res.data.freedBytes)}"
                                    )
                                    selectedPaths = emptySet()
                                    snapshotState = fileCategoryFacade.scanDownloadResiduals(forceRescan = true)
                                }

                                is TaskState.Error -> onResultTip(res.userMessage)
                                else -> Unit
                            }
                        }
                    },
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) { Text("取消") }
            },
        )
    }

    when (val s = snapshotState) {
        is TaskState.Loading -> Text("正在检查 Download 目录中的 APK、大压缩包与重复文件…")
        is TaskState.Error -> Text(s.userMessage, color = MaterialTheme.colorScheme.error)
        is TaskState.Success -> {
            val snap = s.data
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "可安全回收约 ${StorageSizeFormatter.format(snap.totalReclaimableBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            scope.launch { snapshotState = fileCategoryFacade.scanDownloadResiduals(forceRescan = true) }
                        },
                    ) {
                        Text("重扫")
                    }
                    if (selectedPaths.isNotEmpty()) {
                        Button(onClick = { showConfirmDelete = true }) {
                            Text("删(${selectedPaths.size})")
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (snap.apkItems.isNotEmpty()) {
                    item { Text("安装包 (APK)（${snap.apkItems.size}）", fontWeight = FontWeight.Bold) }
                    items(snap.apkItems, key = { it.path }) { item ->
                        ResidualCheckRow(
                            item = item,
                            checked = item.path in selectedPaths,
                            onToggle = { checked ->
                                selectedPaths = if (checked) selectedPaths + item.path else selectedPaths - item.path
                            },
                            extraTag = when (item.apkStatus) {
                                ApkInstallStatus.INSTALLED_SAME_VERSION -> "已安装同版·可删"
                                ApkInstallStatus.INSTALLED_NEWER_VERSION -> "已装新版·可删"
                                ApkInstallStatus.INSTALLED_OLDER_VERSION -> "升级包·谨慎"
                                ApkInstallStatus.NOT_INSTALLED -> "未安装"
                                else -> "异常包"
                            },
                        )
                    }
                }

                if (snap.tempFiles.isNotEmpty()) {
                    item { Text("临时下载残留（${snap.tempFiles.size}）", fontWeight = FontWeight.Bold) }
                    items(snap.tempFiles, key = { it.path }) { item ->
                        ResidualCheckRow(
                            item = item,
                            checked = item.path in selectedPaths,
                            onToggle = { checked ->
                                selectedPaths = if (checked) selectedPaths + item.path else selectedPaths - item.path
                            },
                            extraTag = "无效残片",
                        )
                    }
                }

                if (snap.duplicateGroups.isNotEmpty()) {
                    item { Text("完全重复的下载文件（${snap.duplicateGroups.size} 组）", fontWeight = FontWeight.Bold) }
                    snap.duplicateGroups.forEach { group ->
                        items(group.files, key = { it.path }) { item ->
                            ResidualCheckRow(
                                item = item,
                                checked = item.path in selectedPaths,
                                onToggle = { checked ->
                                    selectedPaths = if (checked) selectedPaths + item.path else selectedPaths - item.path
                                },
                                extraTag = "SHA256相同",
                            )
                        }
                    }
                }

                if (snap.largeArchives.isNotEmpty()) {
                    item { Text("大体积压缩包（${snap.largeArchives.size}）", fontWeight = FontWeight.Bold) }
                    items(snap.largeArchives, key = { it.path }) { item ->
                        ResidualCheckRow(
                            item = item,
                            checked = item.path in selectedPaths,
                            onToggle = { checked ->
                                selectedPaths = if (checked) selectedPaths + item.path else selectedPaths - item.path
                            },
                            extraTag = "压缩包",
                        )
                    }
                }
            }
        }

        else -> Unit
    }
}

@Composable
private fun ResidualCheckRow(
    item: DownloadResidualItem,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    extraTag: String,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = onToggle)
            Column(modifier = Modifier.weight(1f)) {
                Text("${item.name} [$extraTag]", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(item.sourceHint, style = MaterialTheme.typography.bodySmall)
                Text(item.safetyNote, style = MaterialTheme.typography.labelSmall)
            }
            Text(StorageSizeFormatter.format(item.sizeBytes), fontWeight = FontWeight.Bold)
        }
    }
}
