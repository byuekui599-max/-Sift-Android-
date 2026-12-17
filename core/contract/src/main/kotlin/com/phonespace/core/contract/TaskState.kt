package com.phonespace.core.contract

/**
 * 统一的契约层错误码，避免把底层异常类名直接暴露给界面层。
 */
enum class ContractErrorCode {
    /** 需要用户授予必要权限后才能继续 */
    PERMISSION_REQUIRED,

    /** 目标文件或目录不存在或已被外部移除 */
    TARGET_NOT_FOUND,

    /** 底层存储读写或系统查询失败 */
    STORAGE_IO_FAILED,

    /** 当前系统版本或设备不支持该能力 */
    UNSUPPORTED_ON_DEVICE,

    /** 未知或意外错误 */
    UNKNOWN,
}

/**
 * 统一任务状态机：所有跨层异步操作均通过此状态对外汇报，
 * 既支持两阶段扫描边扫边出，也支持通过纯 Kotlin 凭证触发系统弹窗。
 */
sealed interface TaskState<out T> {
    /** 初始未开始状态 */
    data object Idle : TaskState<Nothing>

    /**
     * 正在执行中。
     *
     * @property progress 可选进度（0.0f..1.0f），未知进度时为 null
     * @property message 给用户看的直白阶段提示，如“正在快速读取媒体概览…”
     */
    data class Loading(
        val progress: Float? = null,
        val message: String = "",
    ) : TaskState<Nothing>

    /** 任务完成并产出完整结果 */
    data class Success<out T>(
        val data: T,
    ) : TaskState<T>

    /**
     * 需要用户在系统界面完成一次授权或确认（如开启所有文件访问权限、确认移入回收站）。
     *
     * @property action 纯 Kotlin 操作凭证（不含 Intent/IntentSender）
     * @property partialData 若在等待用户操作期间仍有可先展示的部分结果，可随此状态保留显示
     */
    data class NeedsUserAction<out T>(
        val action: PendingSystemAction,
        val partialData: T? = null,
    ) : TaskState<T>

    /** 执行失败 */
    data class Error(
        val code: ContractErrorCode,
        val userMessage: String,
        val recoverable: Boolean = true,
    ) : TaskState<Nothing>
}
