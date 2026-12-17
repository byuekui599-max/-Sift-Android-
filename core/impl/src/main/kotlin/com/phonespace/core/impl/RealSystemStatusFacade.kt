package com.phonespace.core.impl

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.MediaStore
import android.provider.Settings
import com.phonespace.core.contract.AppPermissionsSnapshot
import com.phonespace.core.contract.ContractErrorCode
import com.phonespace.core.contract.LogExportResult
import com.phonespace.core.contract.OfflinePrivacyReport
import com.phonespace.core.contract.PendingSystemAction
import com.phonespace.core.contract.PermissionState
import com.phonespace.core.contract.SystemActionKind
import com.phonespace.core.contract.SystemStatusFacade
import com.phonespace.core.contract.TaskState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * 真实 Android 系统的权限状态核查、零联网自检与排障日志导出实现。
 */
class RealSystemStatusFacade(
    private val context: Context,
    private val actionRegistry: AndroidSystemActionRegistry,
    private val logStore: LocalLogStore,
) : SystemStatusFacade {

    private val _permissionsState = MutableStateFlow(readPermissionsSnapshot())
    override val permissionsState: StateFlow<AppPermissionsSnapshot> = _permissionsState.asStateFlow()

    override suspend fun refreshPermissions(): AppPermissionsSnapshot {
        val latest = readPermissionsSnapshot()
        _permissionsState.value = latest
        logStore.log(
            tag = "Permission",
            message = "刷新权限快照: allFiles=${latest.allFilesAccess}, usageStats=${latest.usageStatsAccess}, manageMedia=${latest.manageMediaAccess}",
        )
        return latest
    }

    override suspend fun createPermissionRequestAction(kind: SystemActionKind): PendingSystemAction {
        val packageUri = Uri.fromParts("package", context.packageName, null)
        val (intent, hint) = when (kind) {
            SystemActionKind.REQUEST_ALL_FILES_ACCESS -> {
                val targetIntent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, packageUri)
                targetIntent to "用于完整扫描公共存储目录与识别废弃安装包，绝不读取其他软件私有目录"
            }

            SystemActionKind.REQUEST_USAGE_STATS -> {
                val targetIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                    // Android 10+ 部分机型支持带包名直达具体应用开关，若不支持则由下方兜底或系统页打开
                    data = packageUri
                }
                targetIntent to "用于读取手机总容量及各 App 的本体/私有数据/缓存三笔账"
            }

            SystemActionKind.REQUEST_MANAGE_MEDIA -> {
                val targetIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, packageUri)
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
                }
                targetIntent to "可选权限（Android 12+）：开启后批量移入回收站不再反复弹确认框"
            }

            else -> {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri) to "打开系统应用设置页面"
            }
        }

        // 如果带 package URI 的意图在当前定制 ROM 找不到接收页面，则回退到通用设置列表页，防止崩溃
        val resolvedIntent = if (intent.resolveActivity(context.packageManager) != null) {
            intent
        } else {
            when (kind) {
                SystemActionKind.REQUEST_ALL_FILES_ACCESS -> Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                SystemActionKind.REQUEST_USAGE_STATS -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
            }
        }

        val actionId = actionRegistry.registerIntent(resolvedIntent)
        logStore.log("SystemAction", "生成系统引导凭证: kind=$kind, id=$actionId")
        return PendingSystemAction(
            id = actionId,
            kind = kind,
            userHint = hint,
        )
    }

    override suspend fun onSystemActionResult(actionId: String, granted: Boolean) {
        logStore.log("SystemAction", "系统交互返回: id=$actionId, activityResultGranted=$granted")
        refreshPermissions()
    }

    override suspend fun getOfflinePrivacyReport(): OfflinePrivacyReport = withContext(Dispatchers.IO) {
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        val requestedPermissions = packageInfo.requestedPermissions?.toList().orEmpty()
        val hasInternet = requestedPermissions.contains(Manifest.permission.INTERNET)

        OfflinePrivacyReport(
            hasInternetPermission = hasInternet,
            summaryHeadline = if (!hasInternet) {
                "本 App 没有申请联网权限（INTERNET），从系统层面无法上传任何照片或目录结构"
            } else {
                "警告：检测到清单中存在 INTERNET 权限，请立即检查依赖配置"
            },
            detailNotes = listOf(
                "所有扫描、账单统计、相似/模糊图分析均在本地完成",
                "绝不读取其他 App 的 /Android/data、/Android/obb 与 /data/data 私有目录",
                "已声明查询应用列表权限仅用于核对安装包是否已安装及展示完整软件空间占用",
            ),
        )
    }

    override suspend fun prepareLogExport(): TaskState<LogExportResult> = withContext(Dispatchers.IO) {
        try {
            val file = logStore.exportToShareableFile()
            TaskState.Success(
                LogExportResult(
                    logFilePath = file.absolutePath,
                    fileName = file.name,
                    sizeBytes = file.length(),
                )
            )
        } catch (t: Throwable) {
            TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "生成离线排障日志失败：${t.message ?: "存储读写异常"}",
                recoverable = true,
            )
        }
    }

    private fun readPermissionsSnapshot(): AppPermissionsSnapshot {
        val allFiles = if (Environment.isExternalStorageManager()) {
            PermissionState.GRANTED
        } else {
            PermissionState.DENIED
        }

        val usageStats = if (hasUsageStatsPermission()) {
            PermissionState.GRANTED
        } else {
            PermissionState.DENIED
        }

        val manageMedia = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (MediaStore.canManageMedia(context)) {
                PermissionState.GRANTED
            } else {
                PermissionState.DENIED
            }
        } else {
            PermissionState.NOT_APPLICABLE
        }

        val hasQueryAllPackages = runCatching {
            val info = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_PERMISSIONS,
            )
            info.requestedPermissions?.contains(Manifest.permission.QUERY_ALL_PACKAGES) == true
        }.getOrDefault(false)

        return AppPermissionsSnapshot(
            allFilesAccess = allFiles,
            usageStatsAccess = usageStats,
            manageMediaAccess = manageMedia,
            queryAllPackagesDeclared = hasQueryAllPackages,
            androidApiLevel = Build.VERSION.SDK_INT,
        )
    }

    @Suppress("DEPRECATION")
    private fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
