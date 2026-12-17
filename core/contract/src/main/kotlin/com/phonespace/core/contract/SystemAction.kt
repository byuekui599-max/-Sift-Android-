package com.phonespace.core.contract

/**
 * 需要交给系统层面处理的交互动作类型。
 *
 * 注意：契约层绝不直接引用 Intent 或 IntentSender，
 * 而是由核心层生成凭证 ID，界面层再通过 SystemActionLauncher 换取真正的系统弹窗。
 */
enum class SystemActionKind {
    /** 引导前往系统“所有文件访问权限”设置页（MANAGE_EXTERNAL_STORAGE） */
    REQUEST_ALL_FILES_ACCESS,

    /** 引导前往系统“使用情况访问权限”设置页（PACKAGE_USAGE_STATS） */
    REQUEST_USAGE_STATS,

    /** Android 12+ 可选引导前往“媒体管理”特殊权限页（MANAGE_MEDIA），用于批量删图免弹窗 */
    REQUEST_MANAGE_MEDIA,

    /** 跳转到指定 App 的系统“应用信息”页，提示用户“再点存储 -> 清除缓存” */
    OPEN_APP_DETAILS_SETTINGS,

    /** 未开启 MANAGE_MEDIA 时，弹出系统批量移入回收站确认框（createTrashRequest） */
    TRASH_MEDIA_BATCH,

    /** 回收站还原媒体时按需拉起的系统确认弹窗 */
    RESTORE_MEDIA_BATCH,

    /** 彻底删除媒体文件时按需拉起的系统确认弹窗 */
    DELETE_MEDIA_PERMANENTLY,

    /** 调用系统应用打开单个公共文件（ACTION_VIEW + 只读 content:// URI） */
    OPEN_PUBLIC_FILE,

    /** 通过系统分享面板批量转发单个或多个公共文件（ACTION_SEND / ACTION_SEND_MULTIPLE） */
    SHARE_PUBLIC_FILES,
}

/**
 * 纯 Kotlin 的系统操作凭证：不包含任何 Android SDK 对象，可安全在各模块间传递和单元测试。
 *
 * @property id 唯一凭证编号，界面层用它向 SystemActionLauncher 换取系统弹窗
 * @property kind 本次系统交互的语义分类
 * @property userHint 拉起系统页前/弹窗旁向用户展示的大白话说明
 * @property payloadSummary 可选补充摘要（如目标包名、涉及文件数和体积）
 */
data class PendingSystemAction(
    val id: String,
    val kind: SystemActionKind,
    val userHint: String,
    val payloadSummary: String? = null,
)

/**
 * 接收用户从系统设置页或系统确认弹窗返回结果的回调接口。
 */
fun interface SystemActionResultReceiver {
    /**
     * 当系统弹窗关闭或从系统设置页返回后调用。
     *
     * @param actionId 对应 PendingSystemAction.id
     * @param granted 用户是否完成了授权/确认（对于跳转设置页返回，底层会再以真实系统权限状态复核）
     */
    suspend fun onSystemActionResult(actionId: String, granted: Boolean)
}

/**
 * 界面层持有的系统动作执行器接口（由 :app 壳工程提供基于 Activity 的真实实现）。
 */
interface SystemActionLauncher {
    /**
     * 根据纯 Kotlin 凭证拉起对应系统页面或弹窗，并在结束后把结果传回核心层或回调。
     */
    suspend fun launch(action: PendingSystemAction): Boolean
}
