package com.phonespace.core.fake

import com.phonespace.core.contract.ContractErrorCode
import com.phonespace.core.contract.DeleteFilesResult
import com.phonespace.core.contract.ExternalFilePickRequest
import com.phonespace.core.contract.ExternalPickValidationResult
import com.phonespace.core.contract.PendingSystemAction
import com.phonespace.core.contract.PublicFileActionLimits
import com.phonespace.core.contract.SystemActionKind
import com.phonespace.core.contract.TaskState
import java.util.Locale

/**
 * 假数据环境共享的公共文件操作状态与校验器（纯 Kotlin，绝不依赖 android.*）。
 *
 * 工程作用：
 * 让“目录透视”（FakeStorageOverviewFacade）与“找文件”（FakeFileCategoryFacade）共享同一份已删路径集合，
 * 以便 UI 调试时在一处删除文件后，另一处立即同步消失并更新目录体积。
 */
class FakePublicFileState {

    /** 已被模拟删除的公共文件路径集合 */
    val deletedPaths: MutableSet<String> = mutableSetOf()

    /** 已被模拟删除文件的路径 -> 大小映射（用于动态扣减目录模拟体积） */
    val deletedSizes: MutableMap<String, Long> = mutableMapOf()

    private var actionSeq: Int = 0

    /** 切换测试预设时清空模拟删除记录 */
    fun reset() {
        deletedPaths.clear()
        deletedSizes.clear()
    }

    /**
     * 模拟批量删除公共文件，并与真机保持一致的护栏校验规则。
     */
    fun deletePublicFiles(
        paths: List<String>,
        knownSizes: Map<String, Long>,
        isAllDenied: Boolean,
    ): TaskState<DeleteFilesResult> {
        val cleaned = paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) {
            return TaskState.Success(DeleteFilesResult(emptyList(), emptyList(), 0L))
        }
        if (isAllDenied) {
            return TaskState.Error(
                code = ContractErrorCode.PERMISSION_REQUIRED,
                userMessage = "【模拟未授权】未授予所有文件访问权限，无法删除文件。",
                recoverable = true,
            )
        }

        val deleted = mutableListOf<String>()
        val failed = mutableListOf<String>()
        var freed = 0L

        for (p in cleaned) {
            if (isProtectedOrInvalidPath(p) || isKnownDirectory(p) || isTrashedFakePath(p) || p in deletedPaths) {
                failed += p
                continue
            }
            val size = knownSizes[p] ?: estimateFallbackSize(p)
            deletedPaths.add(p)
            deletedSizes[p] = size
            deleted += p
            freed += size
        }
        return TaskState.Success(DeleteFilesResult(deleted, failed, freed))
    }

    /**
     * 生成模拟“用系统应用打开单文件”凭证。
     */
    fun createOpenFileAction(
        path: String,
        isAllDenied: Boolean,
    ): TaskState<PendingSystemAction> {
        val trimmed = path.trim()
        if (isAllDenied) {
            return TaskState.Error(
                code = ContractErrorCode.PERMISSION_REQUIRED,
                userMessage = "【模拟未授权】没有读取权限，无法打开文件。",
                recoverable = true,
            )
        }
        if (trimmed.isEmpty() || trimmed in deletedPaths) {
            return TaskState.Error(
                code = ContractErrorCode.TARGET_NOT_FOUND,
                userMessage = "目标文件已不存在或已被删除。",
                recoverable = true,
            )
        }
        if (isKnownDirectory(trimmed)) {
            return TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "只能打开具体文件，不能直接打开文件夹。",
                recoverable = true,
            )
        }
        if (isTrashedFakePath(trimmed)) {
            return TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "回收站里的文件暂不支持直接打开，请先去“滑卡 -> 回收站”还原。",
                recoverable = true,
            )
        }
        if (isProtectedOrInvalidPath(trimmed)) {
            return TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "受系统保护的私有目录或越界路径不允许打开。",
                recoverable = false,
            )
        }

        val fileName = trimmed.substringAfterLast('/')
        return TaskState.Success(
            PendingSystemAction(
                id = "fake-open-${++actionSeq}",
                kind = SystemActionKind.OPEN_PUBLIC_FILE,
                userHint = "【模拟模式】将调用系统应用打开「$fileName」",
                payloadSummary = fileName,
            )
        )
    }

    /**
     * 生成模拟“批量转发/分享公共文件”凭证。
     */
    fun createShareFilesAction(
        paths: List<String>,
        isAllDenied: Boolean,
    ): TaskState<PendingSystemAction> {
        if (isAllDenied) {
            return TaskState.Error(
                code = ContractErrorCode.PERMISSION_REQUIRED,
                userMessage = "【模拟未授权】没有读取权限，无法转发文件。",
                recoverable = true,
            )
        }
        val cleaned = paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) {
            return TaskState.Error(
                code = ContractErrorCode.TARGET_NOT_FOUND,
                userMessage = "请先勾选至少 1 个需要转发的文件。",
                recoverable = true,
            )
        }
        if (cleaned.size > PublicFileActionLimits.MAX_SHARE_BATCH_COUNT) {
            return TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "单次最多支持同时转发 ${PublicFileActionLimits.MAX_SHARE_BATCH_COUNT} 个文件，请分批操作。",
                recoverable = true,
            )
        }

        val valid = cleaned.filter {
            !isProtectedOrInvalidPath(it) && !isKnownDirectory(it) && !isTrashedFakePath(it) && it !in deletedPaths
        }
        if (valid.isEmpty()) {
            return TaskState.Error(
                code = ContractErrorCode.TARGET_NOT_FOUND,
                userMessage = "所选条目均为目录、回收站或受保护文件，无法转发。",
                recoverable = true,
            )
        }

        return TaskState.Success(
            PendingSystemAction(
                id = "fake-share-${++actionSeq}",
                kind = SystemActionKind.SHARE_PUBLIC_FILES,
                userHint = "【模拟模式】即将打开系统分享面板，转发 ${valid.size} 个文件",
                payloadSummary = "共 ${valid.size} 个文件",
            )
        )
    }

    /**
     * 模拟校验第三方软件选文件结果。
     */
    fun validateExternalPickSelection(
        paths: List<String>,
        request: ExternalFilePickRequest,
        isAllDenied: Boolean,
    ): TaskState<ExternalPickValidationResult> {
        if (isAllDenied) {
            return TaskState.Error(
                code = ContractErrorCode.PERMISSION_REQUIRED,
                userMessage = "【模拟未授权】没有读取权限，无法选择文件上传。",
                recoverable = true,
            )
        }
        val cleaned = paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) {
            return TaskState.Error(
                code = ContractErrorCode.TARGET_NOT_FOUND,
                userMessage = "请先选择需要上传的文件。",
                recoverable = true,
            )
        }
        if (!request.allowMultiple && cleaned.size > 1) {
            return TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "当前软件只允许上传 1 个文件，请取消多余勾选。",
                recoverable = true,
            )
        }
        if (cleaned.size > PublicFileActionLimits.MAX_EXTERNAL_PICK_COUNT) {
            return TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "单次最多支持同时上传 ${PublicFileActionLimits.MAX_EXTERNAL_PICK_COUNT} 个文件。",
                recoverable = true,
            )
        }

        val accepted = mutableListOf<String>()
        val rejected = mutableListOf<String>()
        for (p in cleaned) {
            val validFile = !isProtectedOrInvalidPath(p) &&
                !isKnownDirectory(p) &&
                !isTrashedFakePath(p) &&
                p !in deletedPaths
            val mimeOk = matchesMimeFilter(p, request.mimeTypes)
            if (validFile && mimeOk) {
                accepted += p
            } else {
                rejected += p
            }
        }

        if (accepted.isEmpty()) {
            return TaskState.Error(
                code = ContractErrorCode.TARGET_NOT_FOUND,
                userMessage = "所选文件不符合发起方要求的格式或已失效，请重新选择。",
                recoverable = true,
            )
        }
        val warning = if (rejected.isNotEmpty()) {
            "已自动过滤 ${rejected.size} 个不符合格式或无效的文件。"
        } else {
            null
        }
        return TaskState.Success(ExternalPickValidationResult(accepted, rejected, warning))
    }

    /** 判断文件是否满足 MIME 过滤条件（用于按类型找文件、跨类搜索及选文件校验） */
    fun matchesMimeFilter(fileNameOrPath: String, acceptedMimeTypes: List<String>): Boolean {
        val cleaned = acceptedMimeTypes.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty() || cleaned.any { it == "*/*" || it == "*" }) return true

        val fileMime = resolveFakeMime(fileNameOrPath)
        val filePrimary = fileMime.substringBefore('/')
        return cleaned.any { filter ->
            when {
                filter == fileMime -> true
                filter.endsWith("/*") -> filter.removeSuffix("/*") == filePrimary
                else -> false
            }
        }
    }

    /** 计算指定目录树下所有被模拟删除的文件大小与个数，用于动态调整目录体积 */
    fun deletedStatsUnderDirectory(dirPath: String): Pair<Long, Int> {
        val prefix = dirPath.trimEnd('/') + "/"
        var bytes = 0L
        var count = 0
        for ((path, size) in deletedSizes) {
            if (path.startsWith(prefix)) {
                bytes += size
                count++
            }
        }
        return bytes to count
    }

    private fun isProtectedOrInvalidPath(path: String): Boolean {
        val normalized = path.replace('\\', '/').trimEnd('/')
        if (normalized.isEmpty()) return true
        val inAllowedFakeRoot = normalized.startsWith("/storage/emulated/0/") || normalized.startsWith("/fake/")
        if (!inAllowedFakeRoot) return true
        if (normalized.split('/').any { it == ".." || it == "." }) return true

        val lower = normalized.lowercase(Locale.US)
        return lower == "/storage/emulated/0/android/data" ||
            lower.startsWith("/storage/emulated/0/android/data/") ||
            lower == "/storage/emulated/0/android/obb" ||
            lower.startsWith("/storage/emulated/0/android/obb/")
    }

    private fun isTrashedFakePath(path: String): Boolean {
        val name = path.replace('\\', '/').substringAfterLast('/')
        return name.startsWith(".trashed-", ignoreCase = true)
    }

    private fun isKnownDirectory(path: String): Boolean {
        val normalized = path.replace('\\', '/').trimEnd('/')
        if (normalized in KNOWN_DIRS) return true
        // 没有扩展名且不带文件后缀的已知模拟目录
        val name = normalized.substringAfterLast('/')
        return '.' !in name
    }

    private fun estimateFallbackSize(path: String): Long {
        val name = path.substringAfterLast('/')
        val match = Regex("""item_(\d{4})\.dat""").matchEntire(name)
        if (match != null) {
            val idx = match.groupValues[1].toLongOrNull() ?: 1L
            return (5_001L - idx) * 1_000L
        }
        return 10_000_000L
    }

    private fun resolveFakeMime(fileNameOrPath: String): String {
        val ext = fileNameOrPath.substringAfterLast('.').lowercase(Locale.US)
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "mp4" -> "video/mp4"
            "flac" -> "audio/flac"
            "mp3" -> "audio/mpeg"
            "pdf" -> "application/pdf"
            "apk" -> "application/vnd.android.package-archive"
            "zip" -> "application/zip"
            else -> "application/octet-stream"
        }
    }

    private companion object {
        val KNOWN_DIRS = setOf(
            "/storage/emulated/0",
            "/storage/emulated/0/DCIM",
            "/storage/emulated/0/DCIM/Camera",
            "/storage/emulated/0/DCIM/Screenshots",
            "/storage/emulated/0/DCIM/.thumbnails",
            "/storage/emulated/0/Download",
            "/storage/emulated/0/Pictures",
            "/storage/emulated/0/Movies",
            "/storage/emulated/0/Documents",
            "/storage/emulated/0/Music",
            "/storage/emulated/0/Android",
            "/storage/emulated/0/MIUI",
            "/storage/emulated/0/HugeCache",
        )
    }
}
