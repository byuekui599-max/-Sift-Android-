package com.phonespace.core.contract

/**
 * 单项系统权限的实时状态。
 */
enum class PermissionState {
    /** 用户已授予 */
    GRANTED,

    /** 用户尚未授予或已拒绝 */
    DENIED,

    /** 当前设备系统版本不涉及此权限（例如 Android 11 上不涉及 MANAGE_MEDIA） */
    NOT_APPLICABLE,
}

/**
 * 应用关注的核心系统权限实时快照。
 *
 * @property allFilesAccess 所有文件访问权限（MANAGE_EXTERNAL_STORAGE）：用于完整公共目录扫描与文件找回
 * @property usageStatsAccess 使用情况访问权限（PACKAGE_USAGE_STATS）：用于统计各 App 体积三笔账与真实总容量
 * @property manageMediaAccess 媒体管理权限（MANAGE_MEDIA，仅 Android 12+）：用于滑卡批量移入回收站免弹窗
 * @property queryAllPackagesDeclared 清单是否已声明 QUERY_ALL_PACKAGES（用于列出全部 App 与比对 APK）
 * @property androidApiLevel 当前运行设备的 Android API 级别（如 30 代表 Android 11）
 */
data class AppPermissionsSnapshot(
    val allFilesAccess: PermissionState,
    val usageStatsAccess: PermissionState,
    val manageMediaAccess: PermissionState,
    val queryAllPackagesDeclared: Boolean,
    val androidApiLevel: Int,
) {
    /** 是否已经具备跑通完整可视化与对账的核心两项权限 */
    val hasCoreScanPermissions: Boolean
        get() = allFilesAccess == PermissionState.GRANTED && usageStatsAccess == PermissionState.GRANTED
}
