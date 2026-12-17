package com.phonespace.core.fake

import com.phonespace.core.contract.AppPermissionsSnapshot
import com.phonespace.core.contract.LogExportResult
import com.phonespace.core.contract.OfflinePrivacyReport
import com.phonespace.core.contract.PendingSystemAction
import com.phonespace.core.contract.PermissionState
import com.phonespace.core.contract.SystemActionKind
import com.phonespace.core.contract.SystemStatusFacade
import com.phonespace.core.contract.TaskState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 假数据工厂 7 种测试预设，用于在阶段 2/3 脱离真机调试各类极端场景。
 */
enum class FakePreset {
    /** 1. 常规健康手机（核心权限已就绪） */
    NORMAL,

    /** 2. 98% 存储告急（空间红线预警场景） */
    STORAGE_CRITICAL,

    /** 3. 权限全部被拒（温和降级引导场景） */
    ALL_DENIED,

    /** 4. 5000 子项超大目录（检验 Top-N 折叠与分页防卡顿） */
    HUGE_DIRECTORY,

    /** 5. 冷启动满 3 天首份迷你账单 */
    MINI_BILL_3DAYS,

    /** 6. 多周连续历史账单与趋势回顾 */
    MULTI_WEEK_BILLS,

    /** 7. 回收站即将到期（含 1 天/3 天临期照片） */
    TRASH_EXPIRING,
}

/**
 * 纯 Kotlin 假数据版 SystemStatusFacade：不碰任何 Android API，可在 JVM 单测与 UI 调试中直接模拟授权切换。
 */
class FakeSystemStatusFacade(
    initialPreset: FakePreset = FakePreset.NORMAL,
) : SystemStatusFacade {

    private var currentPreset: FakePreset = initialPreset
    private val pendingKindById = mutableMapOf<String, SystemActionKind>()
    private var seq = 0

    private val _permissionsState = MutableStateFlow(snapshotForPreset(initialPreset))
    override val permissionsState: StateFlow<AppPermissionsSnapshot> = _permissionsState.asStateFlow()

    /** 切换假数据测试预设 */
    fun switchPreset(preset: FakePreset) {
        currentPreset = preset
        _permissionsState.value = snapshotForPreset(preset)
    }

    override suspend fun refreshPermissions(): AppPermissionsSnapshot = _permissionsState.value

    override suspend fun createPermissionRequestAction(kind: SystemActionKind): PendingSystemAction {
        seq++
        val id = "fake-action-$seq"
        pendingKindById[id] = kind
        return PendingSystemAction(
            id = id,
            kind = kind,
            userHint = "【模拟模式】点击确认将模拟授予权限: $kind",
        )
    }

    override suspend fun onSystemActionResult(actionId: String, granted: Boolean) {
        val kind = pendingKindById.remove(actionId) ?: return
        if (!granted) return
        val current = _permissionsState.value
        _permissionsState.value = when (kind) {
            SystemActionKind.REQUEST_ALL_FILES_ACCESS -> current.copy(allFilesAccess = PermissionState.GRANTED)
            SystemActionKind.REQUEST_USAGE_STATS -> current.copy(usageStatsAccess = PermissionState.GRANTED)
            SystemActionKind.REQUEST_MANAGE_MEDIA -> current.copy(manageMediaAccess = PermissionState.GRANTED)
            else -> current
        }
    }

    override suspend fun getOfflinePrivacyReport(): OfflinePrivacyReport {
        return OfflinePrivacyReport(
            hasInternetPermission = false,
            summaryHeadline = "【模拟模式】本 App 未声明 INTERNET 联网权限，全本地运行",
            detailNotes = listOf(
                "当前运行预设: $currentPreset",
                "所有数据来自 :core:fake 假数据工厂，方便无真机快速调优界面",
            ),
        )
    }

    override suspend fun prepareLogExport(): TaskState<LogExportResult> {
        return TaskState.Success(
            LogExportResult(
                logFilePath = "/fake/logs/phonespace-diagnostic-export.txt",
                fileName = "phonespace-diagnostic-export.txt",
                sizeBytes = 2_048L,
            )
        )
    }

    private fun snapshotForPreset(preset: FakePreset): AppPermissionsSnapshot {
        return when (preset) {
            FakePreset.ALL_DENIED -> AppPermissionsSnapshot(
                allFilesAccess = PermissionState.DENIED,
                usageStatsAccess = PermissionState.DENIED,
                manageMediaAccess = PermissionState.DENIED,
                queryAllPackagesDeclared = true,
                androidApiLevel = 34,
            )

            else -> AppPermissionsSnapshot(
                allFilesAccess = PermissionState.GRANTED,
                usageStatsAccess = PermissionState.GRANTED,
                manageMediaAccess = PermissionState.GRANTED,
                queryAllPackagesDeclared = true,
                androidApiLevel = 34,
            )
        }
    }
}
