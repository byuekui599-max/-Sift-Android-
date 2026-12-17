package com.phonespace.core.contract

/**
 * 公共文件批量操作与第三方选文件回传的容量上限约定。
 *
 * 设计目的：防止单次向 Android 系统跨进程传递过多 URI 触发 `TransactionTooLargeException`。
 */
object PublicFileActionLimits {
    /** 单次批量转发/分享最多允许选择的公共文件个数 */
    const val MAX_SHARE_BATCH_COUNT: Int = 50

    /** 单次第三方选文件（上传）最多允许回传的公共文件个数 */
    const val MAX_EXTERNAL_PICK_COUNT: Int = 50
}

/**
 * 第三方应用通过系统标准选择器协议（如 ACTION_GET_CONTENT）拉起“找文件”时的请求描述。
 *
 * @property allowMultiple 是否允许一次勾选多个文件上传
 * @property mimeTypes 调用方声明的可接受 MIME 类型列表（例如图片通配或 "application/pdf"）
 * @property suggestedCategory 根据 [mimeTypes] 自动推导的推荐分类大类（混合类型或通配全部类型时为 null）
 * @property callerDisplayName 可选的调用方应用显示名称，用于界面提示“正在为 XX 选择文件”
 */
data class ExternalFilePickRequest(
    val allowMultiple: Boolean = false,
    val mimeTypes: List<String> = listOf("*/*"),
    val suggestedCategory: StorageFileCategory? = null,
    val callerDisplayName: String? = null,
)

/**
 * 第三方选文件勾选结果的校验回报。
 *
 * @property acceptedPaths 通过安全校验且符合 MIME 要求的公共文件路径列表
 * @property rejectedPaths 未通过校验（不存在、受保护目录、回收站或格式不符）的路径列表
 * @property warningMessage 如有部分拦截或截断时的温和中文提示；全部合法时为 null
 */
data class ExternalPickValidationResult(
    val acceptedPaths: List<String>,
    val rejectedPaths: List<String>,
    val warningMessage: String? = null,
)
