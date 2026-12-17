package com.phonespace.core.impl

import android.content.ClipData
import android.content.Context
import android.content.Intent
import com.phonespace.core.contract.ExternalFilePickRequest
import com.phonespace.core.impl.reconcile.StoragePathRules

/**
 * 第三方软件选文件 Intent 编解码器（供未来 UI 阶段在 Activity 接入 ACTION_GET_CONTENT 时直接调用）。
 *
 * 作用：
 * 1. 把第三方 App 传入的 Intent（MIME 类型、单/多选标记）解析为纯 Kotlin [ExternalFilePickRequest]；
 * 2. 把用户在“找文件”选中的公共文件路径，安全编码为带只读授权（FLAG_GRANT_READ_URI_PERMISSION）的回传 Intent。
 */
object ExternalFilePickerCodec {

    private val SUPPORTED_PICK_ACTIONS = setOf(
        Intent.ACTION_GET_CONTENT,
        Intent.ACTION_OPEN_DOCUMENT,
        Intent.ACTION_PICK,
    )

    /**
     * 解析启动当前 Activity 的选文件 Intent；若不是第三方选文件请求，返回 null。
     */
    fun parseIncomingPickIntent(
        intent: Intent?,
        callerLabel: String? = null,
    ): ExternalFilePickRequest? {
        if (intent == null || intent.action !in SUPPORTED_PICK_ACTIONS) {
            return null
        }

        val allowMultiple = intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
        val extraMimeTypes = intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        val singleMime = intent.type?.trim()?.takeIf { it.isNotEmpty() }
        val mimeTypes = when {
            extraMimeTypes.isNotEmpty() -> extraMimeTypes
            singleMime != null -> listOf(singleMime)
            else -> listOf("*/*")
        }

        return ExternalFilePickRequest(
            allowMultiple = allowMultiple,
            mimeTypes = mimeTypes,
            suggestedCategory = StoragePathRules.suggestCategoryForMimeTypes(mimeTypes),
            callerDisplayName = callerLabel,
        )
    }

    /**
     * 把通过校验的文件路径转为只读 `content://` URI 并封装为 `Activity.setResult(RESULT_OK, result)` 所需 Intent。
     * 若没有合法文件可回传，返回 null。
     */
    fun buildPickResultIntent(
        context: Context,
        acceptedPaths: List<String>,
        allowMultiple: Boolean,
    ): Intent? {
        val resolver = PublicFileUriResolver(context)
        val resolvedFiles = acceptedPaths
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .mapNotNull { path -> (resolver.resolve(path) as? PublicFileResolveResult.Success)?.value }

        if (resolvedFiles.isEmpty()) return null

        return if (!allowMultiple || resolvedFiles.size == 1) {
            val first = resolvedFiles.first()
            Intent().apply {
                data = first.uri
                clipData = ClipData.newRawUri(first.file.name, first.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val first = resolvedFiles.first()
            val clipData = ClipData.newRawUri(first.file.name, first.uri).apply {
                resolvedFiles.drop(1).forEach { next ->
                    addItem(ClipData.Item(next.uri))
                }
            }
            Intent().apply {
                this.clipData = clipData
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
}
