package com.phonespace.core.impl

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.phonespace.core.impl.provider.PublicStorageFileProvider
import com.phonespace.core.impl.reconcile.StoragePathRules
import java.io.File

/**
 * 公共文件解析失败原因分类，方便上层映射为准确的提示文案与错误码。
 */
enum class PublicFileResolveFailure {
    /** 缺少所有文件访问权限或当前无读取权限 */
    PERMISSION_DENIED,

    /** 位于 /Android/data、/Android/obb 等受系统保护路径或外部根目录之外 */
    PROTECTED_PATH,

    /** 文件不存在 */
    NOT_FOUND,

    /** 目标是一个文件夹而非单个文件 */
    IS_DIRECTORY,

    /** 属于回收站（.trashed-）文件，不可当作普通公共文件直接操作 */
    IS_TRASHED,

    /** 无法生成 FileProvider content:// URI */
    URI_GENERATION_FAILED,
}

/**
 * 校验并解析成功的公共文件描述。
 */
data class ResolvedPublicFile(
    val file: File,
    val canonicalPath: String,
    val uri: Uri,
    val mimeType: String,
    val sizeBytes: Long,
)

sealed interface PublicFileResolveResult {
    data class Success(val value: ResolvedPublicFile) : PublicFileResolveResult
    data class Failure(val reason: PublicFileResolveFailure, val path: String) : PublicFileResolveResult
}

/**
 * 公共存储路径安全校验与只读 `content://` URI 解析器。
 *
 * 所有对外分享、系统应用打开与第三方选文件回传，均必须经过此类做 `canonicalPath` 规范化、
 * 边界核验与 MIME 识别，严禁直接拼接或暴露 `file://` URI。
 */
class PublicFileUriResolver(
    private val context: Context,
) {

    fun resolve(rawPath: String): PublicFileResolveResult {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty()) {
            return PublicFileResolveResult.Failure(PublicFileResolveFailure.NOT_FOUND, rawPath)
        }

        val rootDir = Environment.getExternalStorageDirectory()
        val rootCanonical = runCatching { rootDir.canonicalPath }
            .getOrDefault(rootDir.absolutePath)
            .trimEnd('/', '\\')

        val targetFile = File(trimmed)
        val canonicalPath = runCatching { targetFile.canonicalPath }.getOrNull()
            ?: return PublicFileResolveResult.Failure(PublicFileResolveFailure.NOT_FOUND, rawPath)

        // 先做路径安全边界校验，绝对禁止越出公共目录或触碰 /Android/data、/Android/obb
        if (!StoragePathRules.isWithinPublicRoot(rootCanonical, canonicalPath)) {
            return PublicFileResolveResult.Failure(PublicFileResolveFailure.PROTECTED_PATH, rawPath)
        }

        val canonicalFile = File(canonicalPath)
        if (StoragePathRules.isTrashedName(canonicalFile.name)) {
            return PublicFileResolveResult.Failure(PublicFileResolveFailure.IS_TRASHED, rawPath)
        }

        if (!canonicalFile.exists()) {
            val reason = if (!Environment.isExternalStorageManager()) {
                PublicFileResolveFailure.PERMISSION_DENIED
            } else {
                PublicFileResolveFailure.NOT_FOUND
            }
            return PublicFileResolveResult.Failure(reason, rawPath)
        }

        if (canonicalFile.isDirectory) {
            return PublicFileResolveResult.Failure(PublicFileResolveFailure.IS_DIRECTORY, rawPath)
        }

        if (!canonicalFile.canRead()) {
            return PublicFileResolveResult.Failure(PublicFileResolveFailure.PERMISSION_DENIED, rawPath)
        }

        val mimeType = StoragePathRules.resolveMimeType(
            fileNameOrPath = canonicalFile.name,
            systemMimeLookup = { ext -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) },
        )

        val uri = runCatching {
            FileProvider.getUriForFile(
                context,
                PublicStorageFileProvider.authority(context),
                canonicalFile,
            )
        }.getOrNull()
            ?: return PublicFileResolveResult.Failure(PublicFileResolveFailure.URI_GENERATION_FAILED, rawPath)

        return PublicFileResolveResult.Success(
            ResolvedPublicFile(
                file = canonicalFile,
                canonicalPath = canonicalPath,
                uri = uri,
                mimeType = mimeType,
                sizeBytes = maxOf(0L, canonicalFile.length()),
            )
        )
    }
}
