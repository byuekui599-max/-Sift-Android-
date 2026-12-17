package com.phonespace.feature.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import com.phonespace.core.contract.ScanStage
import com.phonespace.core.contract.StorageOverviewFacade
import com.phonespace.core.contract.StorageOverviewSnapshot
import com.phonespace.core.contract.SystemActionKind
import com.phonespace.core.contract.SystemActionLauncher
import com.phonespace.core.contract.SystemStatusFacade
import com.phonespace.core.contract.TaskState
import kotlinx.coroutines.launch

/**
 * 阶段 1 全盘可视化与对账验证界面（极简工程验证版，阶段 3 再上 Canvas 精装修图表）。
 *
 * 重点验证：
 * 1. 两阶段扫描（秒级 MediaStore 估算 -> 后台 Room 全盘校准）；
 * 2. 总账对账模型（总容量、已用、剩余、UID 去重应用、公共文件、回收站、系统与其他）；
 * 3. 概念层归属关系（标红系统锁定私有目录 + 数据来源标注）；
 * 4. 真实目录分页下钻与 Top-N 折叠“其余 N 项”。
 */
@Composable
fun DashboardStage1Screen(
    overviewFacade: StorageOverviewFacade,
    systemStatusFacade: SystemStatusFacade,
    actionLauncher: SystemActionLauncher,
    isFakeMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val overviewState by overviewFacade.overviewState.collectAsStateWithLifecycle()
    val permissions by systemStatusFacade.permissionsState.collectAsStateWithLifecycle()

    var subTab by remember { mutableIntStateOf(0) } // 0 = 总账与归属, 1 = 真实目录浏览

    LaunchedEffect(overviewFacade, isFakeMode) {
        systemStatusFacade.refreshPermissions()
        overviewFacade.startOrRefreshScan(forceFullRecalibration = false)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 顶部扫描状态条
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val snapshot = (overviewState as? TaskState.Success)?.data
            val stageText = when (snapshot?.scanStage) {
                ScanStage.QUICK_MEDIASTORE -> "阶段 A：MediaStore 快速估算"
                ScanStage.FULL_CALIBRATING -> "阶段 B 后台校准中：已扫 ${snapshot.scannedFileCount} 个文件"
                ScanStage.CALIBRATED -> "已精确校准（共 ${snapshot.scannedFileCount} 个文件）"
                else -> if (overviewState is TaskState.Loading) "正在初始化扫描…" else "准备扫描"
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isFakeMode) "全盘对账概览（假数据）" else "全盘对账概览（真机核对）",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(stageText, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(
                onClick = { scope.launch { overviewFacade.startOrRefreshScan(forceFullRecalibration = true) } },
            ) {
                Text("重新校准")
            }
        }

        if ((overviewState as? TaskState.Success)?.data?.scanStage == ScanStage.FULL_CALIBRATING) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        // 若缺少关键权限，内联提供温和一键授权入口
        if (!permissions.hasCoreScanPermissions) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("为了算出与“系统设置”一致的完整总账，还差下面权限：", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (permissions.usageStatsAccess != PermissionState.GRANTED) {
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
                            ) {
                                Text("授权看App容量")
                            }
                        }
                        if (permissions.allFilesAccess != PermissionState.GRANTED) {
                            Button(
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
                            ) {
                                Text("授权扫目录")
                            }
                        }
                    }
                }
            }
        }

        // 双子视图切换
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = subTab == 0,
                onClick = { subTab = 0 },
                label = { Text("总账与归属树") },
            )
            FilterChip(
                selected = subTab == 1,
                onClick = { subTab = 1 },
                label = { Text("真实目录浏览") },
            )
        }

        when (val state = overviewState) {
            is TaskState.Idle, is TaskState.Loading -> {
                val msg = (state as? TaskState.Loading)?.message ?: "正在加载全盘存储信息…"
                Text(msg, style = MaterialTheme.typography.bodyMedium)
            }

            is TaskState.Error -> {
                Text(
                    text = state.userMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            is TaskState.NeedsUserAction -> {
                Text(state.action.userHint, style = MaterialTheme.typography.bodyMedium)
            }

            is TaskState.Success -> {
                val snapshot = state.data
                if (subTab == 0) {
                    OverviewAndOwnershipSubView(snapshot = snapshot)
                } else {
                    DirectoryBrowserSubView(
                        overviewFacade = overviewFacade,
                        snapshot = snapshot,
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewAndOwnershipSubView(snapshot: StorageOverviewSnapshot) {
    val rec = snapshot.reconciliation
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 1. 总账对账卡片
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("手机空间总账", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (rec.overallAccuracy == AccuracyLevel.EXACT) "精确" else "估算",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    if (rec.isPartitionOnlyEstimate) {
                        Text(
                            text = "口径提醒：当前未授使用情况权限，总容量暂按可用分区估算（可能比标称容量少十几 GB）",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB45309),
                        )
                    }

                    Text(
                        text = "总容量 ${StorageSizeFormatter.format(rec.totalBytes)}  |  " +
                            "已用 ${StorageSizeFormatter.format(rec.usedBytes)}  |  " +
                            "剩余 ${StorageSizeFormatter.format(rec.freeBytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    HorizontalDivider()
                    Text("• 已安装应用（按 UID 去重）：${StorageSizeFormatter.format(rec.appsTotalBytes)}", style = MaterialTheme.typography.bodySmall)
                    Text("• 公共目录文件：${StorageSizeFormatter.format(rec.publicFilesTotalBytes)}", style = MaterialTheme.typography.bodySmall)
                    Text("• 回收站暂存（30天内仍占空间）：${StorageSizeFormatter.format(rec.trashedTotalBytes)}", style = MaterialTheme.typography.bodySmall)
                    Text("• 系统与其他（推算差额）：${StorageSizeFormatter.format(rec.systemAndOtherBytes)}", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    Text(rec.explanationText, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // 2. 宏观占比分项列表
        item {
            Text("宏观占比分项", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        items(snapshot.macroSegments, key = { it.id }) { seg ->
            val ratio = if (rec.totalBytes > 0L) (seg.sizeBytes * 100.0 / rec.totalBytes) else 0.0
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = seg.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (seg.isPrivateLocked) Color(0xFFC62828) else Color.Unspecified,
                        )
                        Text(
                            text = "来源：${sourceLabel(seg.dataSource)} · 精度：${accuracyLabel(seg.accuracy)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(StorageSizeFormatter.format(seg.sizeBytes), fontWeight = FontWeight.SemiBold)
                        Text(String.format("%.1f%%", ratio), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // 3. 概念层归属关系树
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text("空间归属概念图（红色代表系统锁定私有区）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        item {
            OwnershipNodeTreeCard(node = snapshot.ownershipRoot, depth = 0)
        }
    }
}

@Composable
private fun OwnershipNodeTreeCard(node: OwnershipNode, depth: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (depth * 14).dp, top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val containerColor = if (node.isPrivateLocked) {
            Color(0xFFFFEBEE)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = containerColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = node.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (node.isPrivateLocked) Color(0xFFB71C1C) else Color.Unspecified,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = StorageSizeFormatter.format(node.sizeBytes),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = "${sourceLabel(node.dataSource)} · ${accuracyLabel(node.accuracy)} | ${node.description}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        node.children.forEach { child ->
            OwnershipNodeTreeCard(node = child, depth = depth + 1)
        }
    }
}

@Composable
private fun DirectoryBrowserSubView(
    overviewFacade: StorageOverviewFacade,
    snapshot: StorageOverviewSnapshot,
) {
    val scope = rememberCoroutineScope()
    var currentPath by remember(snapshot.rootDirectoryPath) { mutableStateOf(snapshot.rootDirectoryPath) }
    var useTopNCollapse by remember { mutableStateOf(true) }
    var listingState by remember { mutableStateOf<TaskState<DirectoryListing>>(TaskState.Loading(message = "加载目录中…")) }
    var loadedEntries by remember { mutableStateOf<List<DirectoryEntry>>(emptyList()) }
    var folderDialogExplanation by remember { mutableStateOf<FolderExplanation?>(null) }

    folderDialogExplanation?.let { exp ->
        val riskLabel = when (exp.riskLevel) {
            FolderRiskLevel.SAFE_TO_INSPECT -> "公共目录 · 可放心查看"
            FolderRiskLevel.CAUTION_APP_DATA -> "软件数据 · 删除需核实"
            FolderRiskLevel.SYSTEM_PROTECTED -> "系统保护 · 请勿整删"
        }
        AlertDialog(
            onDismissRequest = { folderDialogExplanation = null },
            title = { Text(exp.displayName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(riskLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("里面一般存什么：${exp.whatIsInside}", style = MaterialTheme.typography.bodySmall)
                    Text("常见来源：${exp.commonSource}", style = MaterialTheme.typography.bodySmall)
                    Text("删了有什么影响：${exp.deleteImpact}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { folderDialogExplanation = null }) { Text("知道了") }
            },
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

    LaunchedEffect(currentPath, useTopNCollapse, snapshot.scanGeneration) {
        loadDir(currentPath, offset = 0, append = false)
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 折叠开关与面包屑
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("每层仅显示前 10 大项（防卡顿）", style = MaterialTheme.typography.bodySmall)
            Switch(
                checked = useTopNCollapse,
                onCheckedChange = { useTopNCollapse = it },
            )
        }

        when (val state = listingState) {
            is TaskState.Loading -> Text(state.message, style = MaterialTheme.typography.bodyMedium)
            is TaskState.Error -> Text(state.userMessage, color = MaterialTheme.colorScheme.error)
            is TaskState.Success -> {
                val listing = state.data
                // 可点击的面包屑导航
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listing.breadcrumbs.forEachIndexed { idx, crumb ->
                        if (idx > 0) Text(">", style = MaterialTheme.typography.bodySmall)
                        FilterChip(
                            selected = crumb.path == listing.currentPath,
                            onClick = { currentPath = crumb.path },
                            label = { Text(crumb.name) },
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(loadedEntries, key = { it.path }) { entry ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = entry.isDirectory) {
                                    currentPath = entry.path
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    val prefix = when {
                                        entry.isDirectory -> "[文件夹] "
                                        entry.isTrashed -> "[回收站] "
                                        else -> "[文件] "
                                    }
                                    Text(prefix + entry.name, style = MaterialTheme.typography.bodyMedium)
                                    val subInfo = if (entry.isDirectory) {
                                        "含 ${entry.itemCount} 个直属项"
                                    } else if (entry.logicalBytes != entry.sizeBytes) {
                                        "实际占坑 ${StorageSizeFormatter.format(entry.sizeBytes)}（逻辑 ${StorageSizeFormatter.format(entry.logicalBytes)}）"
                                    } else {
                                        "文件"
                                    }
                                    Text(subInfo, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    text = StorageSizeFormatter.format(entry.sizeBytes),
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (entry.isDirectory) {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                folderDialogExplanation = overviewFacade.explainFolder(entry.path)
                                            }
                                        },
                                    ) {
                                        Text("解释")
                                    }
                                }
                            }
                        }
                    }

                    if (listing.collapsedOtherCount > 0) {
                        item {
                            OutlinedButton(
                                onClick = { useTopNCollapse = false },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    "其余 ${listing.collapsedOtherCount} 项已折叠（共占 ${StorageSizeFormatter.format(listing.collapsedOtherBytes)}），点击展开"
                                )
                            }
                        }
                    }

                    if (listing.hasMore) {
                        item {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        loadDir(currentPath, offset = loadedEntries.size, append = true)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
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

private fun sourceLabel(kind: DataSourceKind): String = when (kind) {
    DataSourceKind.TRAVERSED -> "遍历得到"
    DataSourceKind.STATS_SYNTHESIZED -> "统计合成"
    DataSourceKind.INFERRED -> "推算"
}

private fun accuracyLabel(level: AccuracyLevel): String = when (level) {
    AccuracyLevel.EXACT -> "精确"
    AccuracyLevel.ESTIMATED -> "估算"
}
