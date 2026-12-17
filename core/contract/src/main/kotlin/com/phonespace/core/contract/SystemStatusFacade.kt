package com.phonespace.core.contract

import kotlinx.coroutines.flow.StateFlow

/**
 * 零联网隐私与合规自检报告：在“设置/关于”和引导页向用户做硬核透明证明。
 *
 * @property hasInternetPermission 运行时从包清单自检是否含有 INTERNET 权限（正常恒为 false）
 * @property summaryHeadline 一句话大白话声明
 * @property detailNotes 补充说明条款
 */
data class OfflinePrivacyReport(
    val hasInternetPermission: Boolean,
    val summaryHeadline: String,
    val detailNotes: List<String>,
)

/**
 * 本地排障日志导出结果（不含 Android Uri，仅返回凭证路径与脱敏后的文件大小）。
 *
 * @property logFilePath 应用私有目录下准备好的待分享日志文件绝对路径
 * @property fileName 建议展示给用户的文件名
 * @property sizeBytes 日志文件字节数
 */
data class LogExportResult(
    val logFilePath: String,
    val fileName: String,
    val sizeBytes: Long,
)

/**
 * 系统权限状态、零联网自检与本地离线排障日志门面接口。
 */
interface SystemStatusFacade : SystemActionResultReceiver {
    /** 实时观察当前所有权限状态 */
    val permissionsState: StateFlow<AppPermissionsSnapshot>

    /** 主动重新核对一次系统权限（例如从系统设置切回应用时） */
    suspend fun refreshPermissions(): AppPermissionsSnapshot

    /** 为指定权限生成纯 Kotlin 的系统引导凭证 */
    suspend fun createPermissionRequestAction(kind: SystemActionKind): PendingSystemAction

    /** 获取零联网权限自检报告 */
    suspend fun getOfflinePrivacyReport(): OfflinePrivacyReport

    /** 准备一份已脱敏的本地排障日志文件，供系统分享面板导出 */
    suspend fun prepareLogExport(): TaskState<LogExportResult>
}
