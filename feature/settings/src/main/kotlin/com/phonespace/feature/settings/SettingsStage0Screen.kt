package com.phonespace.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.OfflinePrivacyReport
import com.phonespace.core.contract.PermissionState
import com.phonespace.core.contract.SystemActionKind
import com.phonespace.core.contract.SystemActionLauncher
import com.phonespace.core.contract.SystemStatusFacade
import com.phonespace.core.contract.TaskState
import kotlinx.coroutines.launch

/**
 * 阶段 0 设置与权限验证页：真实打通契约凭证流、零联网实时自检与离线日志导出。
 *
 * @param systemStatusFacade 仅通过纯 Kotlin 接口获取系统状态（完全不知道底层是真实实现还是假数据）
 * @param actionLauncher 界面层系统交互执行器（负责用凭证 id 换取系统设置跳转）
 * @param onShareExportedLog 将脱敏日志文件交给系统分享面板
 */
@Composable
fun SettingsStage0Screen(
    systemStatusFacade: SystemStatusFacade,
    actionLauncher: SystemActionLauncher,
    onShareExportedLog: (filePath: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val permissions by systemStatusFacade.permissionsState.collectAsStateWithLifecycle()
    var privacyReport by remember { mutableStateOf<OfflinePrivacyReport?>(null) }
    var statusTip by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        systemStatusFacade.refreshPermissions()
        privacyReport = systemStatusFacade.getOfflinePrivacyReport()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "权限与零联网声明（阶段 0 验证）",
            style = MaterialTheme.typography.titleLarge,
        )

        // 1. 零联网隐私证明卡片
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("零联网硬核自检", style = MaterialTheme.typography.titleMedium)
                val report = privacyReport
                if (report != null) {
                    Text(report.summaryHeadline, style = MaterialTheme.typography.bodyMedium)
                    report.detailNotes.forEach { note ->
                        Text("• $note", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Text("正在检查清单权限…", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // 2. 权限状态与凭证流转测试卡片
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("系统权限状态（Android API ${permissions.androidApiLevel}）", style = MaterialTheme.typography.titleMedium)

                PermissionActionRow(
                    title = "所有文件访问权限",
                    state = permissions.allFilesAccess,
                    onRequest = {
                        scope.launch {
                            val action = systemStatusFacade.createPermissionRequestAction(
                                SystemActionKind.REQUEST_ALL_FILES_ACCESS
                            )
                            val granted = actionLauncher.launch(action)
                            systemStatusFacade.onSystemActionResult(action.id, granted)
                        }
                    },
                )

                PermissionActionRow(
                    title = "使用情况访问权限",
                    state = permissions.usageStatsAccess,
                    onRequest = {
                        scope.launch {
                            val action = systemStatusFacade.createPermissionRequestAction(
                                SystemActionKind.REQUEST_USAGE_STATS
                            )
                            val granted = actionLauncher.launch(action)
                            systemStatusFacade.onSystemActionResult(action.id, granted)
                        }
                    },
                )

                PermissionActionRow(
                    title = "媒体管理权限（可选）",
                    state = permissions.manageMediaAccess,
                    onRequest = {
                        scope.launch {
                            val action = systemStatusFacade.createPermissionRequestAction(
                                SystemActionKind.REQUEST_MANAGE_MEDIA
                            )
                            val granted = actionLauncher.launch(action)
                            systemStatusFacade.onSystemActionResult(action.id, granted)
                        }
                    },
                )

                OutlinedButton(
                    onClick = { scope.launch { systemStatusFacade.refreshPermissions() } },
                ) {
                    Text("刷新权限状态")
                }
            }
        }

        // 3. 本地排障日志导出卡片
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("本地排障日志", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "日志仅存在手机本地（上限 5MB）并自动脱敏个人目录，可手动导出给开发者排查问题。",
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(
                    onClick = {
                        scope.launch {
                            when (val result = systemStatusFacade.prepareLogExport()) {
                                is TaskState.Success -> {
                                    val sizeLabel = StorageSizeFormatter.format(result.data.sizeBytes)
                                    statusTip = "已生成日志 ${result.data.fileName}（$sizeLabel）"
                                    onShareExportedLog(result.data.logFilePath)
                                }

                                is TaskState.Error -> statusTip = result.userMessage
                                else -> Unit
                            }
                        }
                    },
                ) {
                    Text("生成并导出本地排障日志")
                }
                statusTip?.let { tip ->
                    Text(tip, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun PermissionActionRow(
    title: String,
    state: PermissionState,
    onRequest: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = when (state) {
                    PermissionState.GRANTED -> "状态：已授予"
                    PermissionState.DENIED -> "状态：未授予"
                    PermissionState.NOT_APPLICABLE -> "状态：当前系统版本不需要"
                },
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (state == PermissionState.DENIED) {
            OutlinedButton(onClick = onRequest) {
                Text("去开启")
            }
        }
    }
}
