package com.phonespace.feature.apps

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.coroutines.launch

/**
 * 阶段 1 App 私有空间透视验证界面（三笔账 + 共享 UID 标注 + 应用信息页清理引导）。
 */
@Composable
fun AppsStage1Screen(
    appSpaceFacade: AppSpaceFacade,
    systemStatusFacade: SystemStatusFacade,
    actionLauncher: SystemActionLauncher,
    isFakeMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val summaryState by appSpaceFacade.summaryState.collectAsStateWithLifecycle()

    var sortBy by remember { mutableStateOf(AppSortBy.TOTAL_DESC) }
    var includeSystem by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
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

    // 跳转到系统“应用信息”页前的白话引导弹窗
    pendingGuideAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingGuideAction = null },
            title = { Text("去系统里清理缓存") },
            text = { Text(action.userHint) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingGuideAction = null
                        scope.launch { actionLauncher.launch(action) }
                    },
                ) {
                    Text("去应用信息页")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingGuideAction = null }) {
                    Text("先不去")
                }
            },
        )
    }

    // 头部软件一句话清理攻略弹窗
    activeCleanGuide?.let { guide ->
        AlertDialog(
            onDismissRequest = { activeCleanGuide = null },
            title = { Text("${guide.appName} · 内部清理攻略") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("操作路径：${guide.oneLinePath}", style = MaterialTheme.typography.bodyMedium)
                    Text("避坑提醒：${guide.safetyNote}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { activeCleanGuide = null }) { Text("收到了") }
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = if (isFakeMode) "App 三笔账透视（假数据）" else "App 三笔账透视（真机）",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )

        // 1. 顶部去重总账卡
        when (val s = summaryState) {
            is TaskState.Success -> {
                val summary = s.data
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (!summary.hasUsageStatsPermission) {
                            Text("未授予“使用情况访问权限”，暂无法读取各软件体积", style = MaterialTheme.typography.bodySmall)
                            Button(
                                onClick = {
                                    scope.launch {
                                        val act = systemStatusFacade.createPermissionRequestAction(
                                            SystemActionKind.REQUEST_USAGE_STATS
                                        )
                                        val granted = actionLauncher.launch(act)
                                        systemStatusFacade.onSystemActionResult(act.id, granted)
                                        appSpaceFacade.refreshAppStats()
                                    }
                                },
                            ) {
                                Text("去授予使用情况权限")
                            }
                        } else {
                            Text(
                                text = "共 ${summary.totalAppCount} 个软件（按 ${summary.distinctUidCount} 个独立账号 UID 去重）总计 ${StorageSizeFormatter.format(summary.deduplicatedTotalBytes)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "软件本体 ${StorageSizeFormatter.format(summary.deduplicatedAppBytes)}  |  " +
                                    "私有数据(已扣缓存) ${StorageSizeFormatter.format(summary.deduplicatedPrivateDataBytes)}  |  " +
                                    "临时缓存 ${StorageSizeFormatter.format(summary.deduplicatedCacheBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            is TaskState.Loading -> Text(s.message, style = MaterialTheme.typography.bodySmall)
            is TaskState.Error -> Text(s.userMessage, color = MaterialTheme.colorScheme.error)
            else -> Unit
        }

        // 2. 搜索、排序与系统应用开关
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("搜应用名称或包名") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                AppSortBy.TOTAL_DESC to "总占用",
                AppSortBy.PRIVATE_DATA_DESC to "私有数据",
                AppSortBy.CACHE_DESC to "缓存",
                AppSortBy.APP_SIZE_DESC to "本体",
                AppSortBy.NAME_ASC to "名称",
            ).forEach { (option, label) ->
                FilterChip(
                    selected = sortBy == option,
                    onClick = { sortBy = option },
                    label = { Text(label) },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("显示系统应用与系统组件（当前共 $totalCount 项）", style = MaterialTheme.typography.bodySmall)
            Switch(checked = includeSystem, onCheckedChange = { includeSystem = it })
        }

        // 3. 分页应用列表
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items, key = { it.packageName }) { app ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.appName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                text = StorageSizeFormatter.format(app.totalBytes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        Text(
                            text = "本体 ${StorageSizeFormatter.format(app.appBytes)}  ·  " +
                                "私有数据 ${StorageSizeFormatter.format(app.privateDataBytes)}  ·  " +
                                "缓存 ${StorageSizeFormatter.format(app.cacheBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val badge = if (app.sharedUidPackageCount > 1) {
                                "系统共享 UID(${app.uid}) · ${app.sharedUidPackageCount}个包总账只算一次"
                            } else {
                                "私有目录由系统锁定，不直接修改内部文件"
                            }
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f),
                            )
                            val guideMatch = allGuides.firstOrNull { it.packageName == app.packageName }
                            if (guideMatch != null) {
                                TextButton(onClick = { activeCleanGuide = guideMatch }) {
                                    Text("攻略")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        pendingGuideAction = appSpaceFacade.createOpenAppDetailsAction(
                                            packageName = app.packageName,
                                            appName = app.appName,
                                        )
                                    }
                                },
                            ) {
                                Text("去清缓存")
                            }
                        }
                    }
                }
            }

            if (hasMore) {
                item {
                    OutlinedButton(
                        onClick = { scope.launch { reloadApps(offset = items.size, append = true) } },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("加载更多（${items.size}/$totalCount）")
                    }
                }
            }
        }
    }
}
