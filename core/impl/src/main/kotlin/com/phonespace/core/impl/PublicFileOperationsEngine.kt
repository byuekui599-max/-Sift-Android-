package com.phonespace.core.impl

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Environment
import android.provider.MediaStore
import com.phonespace.core.contract.ContractErrorCode
import com.phonespace.core.contract.DeleteFilesResult
import com.phonespace.core.contract.ExternalFilePickRequest
import com.phonespace.core.contract.ExternalPickValidationResult
import com.phonespace.core.contract.PendingSystemAction
import com.phonespace.core.contract.PublicFileActionLimits
import com.phonespace.core.contract.SystemActionKind
import com.phonespace.core.contract.TaskState
import com.phonespace.core.impl.db.FileIndexDao
import com.phonespace.core.impl.reconcile.StoragePathRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 公共文件通用操作引擎（供“目录透视”与“找文件”两大门面共享，避免重复实现）。
 *
 * 统一承担 4 项职责：
 * 1. 批量安全删除公共文件 + 同步更新 MediaStore 与 Room 索引汇总；
 * 2. 生成“用系统应用打开单文件”的只读 Intent 凭证；
 * 3. 生成“批量转发单个/多个文件”的系统分享面板凭证；
 * 4. 校验第三方软件拉起选文件时用户勾选的文件与 MIME 合规性。
 */
class PublicFileOperationsEngine(
    private val context: Context,
    private val fileIndexDao: FileIndexDao,
    private val actionRegistry: AndroidSystemActionRegistry,
    private val logStore: LocalLogStore,
) {

    private val uriResolver = PublicFileUriResolver(context)
    private val postDeleteListeners = CopyOnWriteArrayList<suspend () -> Unit>()

    /** 注册文件删除后的回调（例如清理 Download 残留缓存、刷新概览页总账） */
    fun addOnFilesDeletedListener(listener: suspend () -> Unit) {
        postDeleteListeners.add(listener)
    }

    /**
     * 安全批量删除公共文件，并在单个 Room 事务内扣减祖先目录的体积汇总与扫描元信息。
     */
    suspend fun deletePublicFiles(paths: List<String>): TaskState<DeleteFilesResult> = withContext(Dispatchers.IO) {
        val cleanedPaths = paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanedPaths.isEmpty()) {
            return@withContext TaskState.Success(DeleteFilesResult(emptyList(), emptyList(), 0L))
        }

        if (!Environment.isExternalStorageManager()) {
            return@withContext TaskState.Error(
                code = ContractErrorCode.PERMISSION_REQUIRED,
                userMessage = "删除公共文件需要“所有文件访问权限”，请先前往设置页开启。",
                recoverable = true,
            )
        }

        val rootDir = Environment.getExternalStorageDirectory()
        val rootCanonical = runCatching { rootDir.canonicalPath }
            .getOrDefault(rootDir.absolutePath)
            .trimEnd('/', '\\')

        val deletedRawPaths = mutableListOf<String>()
        val deletedCanonicalPaths = mutableListOf<String>()
        val failedPaths = mutableListOf<String>()
        var freedBytes = 0L

        for (rawPath in cleanedPaths) {
            val rawFile = File(rawPath)
            val canonicalPath = runCatching { rawFile.canonicalPath }.getOrNull()
            if (canonicalPath == null || !StoragePathRules.isWithinPublicRoot(rootCanonical, canonicalPath)) {
                failedPaths += rawPath
                continue
            }

            val canonicalFile = File(canonicalPath)
            // 不允许删除目录、回收站（.trashed-）文件或不存在的目标
            if (!canonicalFile.exists() || !canonicalFile.isFile || StoragePathRules.isTrashedName(canonicalFile.name)) {
                failedPaths += rawPath
                continue
            }

            val size = maxOf(0L, canonicalFile.length())
            val deletedOk = runCatching { canonicalFile.delete() }.getOrDefault(false)
            if (deletedOk) {
                deletedRawPaths += rawPath
                deletedCanonicalPaths += canonicalPath
                freedBytes += size
                removeFromMediaStore(rawPath, canonicalPath)
            } else {
                failedPaths += rawPath
            }
        }

        if (deletedRawPaths.isNotEmpty()) {
            val meta = fileIndexDao.getScanMeta()
            if (meta != null && meta.activeGeneration > 0L) {
                val allIndexKeys = (deletedRawPaths + deletedCanonicalPaths).distinct()
                fileIndexDao.removeDeletedFilesAndUpdateSummaries(
                    generation = meta.activeGeneration,
                    rootPath = meta.rootPath,
                    deletedPaths = allIndexKeys,
                )
            }

            // 通知各门面同步失效缓存 / 重算宏观总账
            for (listener in postDeleteListeners) {
                runCatching { listener() }.onFailure { err ->
                    logStore.log("PublicFileOps", "删除回调刷新异常: ${err.message}")
                }
            }

            logStore.log(
                tag = "PublicFileOps",
                message = "已安全删除公共文件 ${deletedRawPaths.size} 个（失败 ${failedPaths.size} 个），释放 $freedBytes B",
            )
        }

        TaskState.Success(
            DeleteFilesResult(
                deletedPaths = deletedRawPaths,
                failedPaths = failedPaths,
                freedBytes = freedBytes,
            )
        )
    }

    /**
     * 生成“用系统应用打开单个公共文件”的纯 Kotlin 凭证。
     */
    suspend fun createOpenFileAction(path: String): TaskState<PendingSystemAction> = withContext(Dispatchers.IO) {
        when (val resolvedResult = uriResolver.resolve(path)) {
            is PublicFileResolveResult.Failure -> mapResolveFailureToError(resolvedResult.reason, isSingleOpen = true)
            is PublicFileResolveResult.Success -> {
                val resolved = resolvedResult.value
                val pm = context.packageManager

                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(resolved.uri, resolved.mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                // 若当前 MIME 没有匹配的应用，尝试降级为 "*/*" 让用户从系统列表自选
                @Suppress("DEPRECATION")
                val hasExactTarget = pm.queryIntentActivities(viewIntent, PackageManager.MATCH_DEFAULT_ONLY).isNotEmpty()
                if (!hasExactTarget && resolved.mimeType != "*/*") {
                    viewIntent.setDataAndType(resolved.uri, "*/*")
                }

                @Suppress("DEPRECATION")
                val hasAnyTarget = hasExactTarget ||
                    pm.queryIntentActivities(viewIntent, PackageManager.MATCH_DEFAULT_ONLY).isNotEmpty()
                if (!hasAnyTarget) {
                    return@withContext TaskState.Error(
                        code = ContractErrorCode.UNSUPPORTED_ON_DEVICE,
                        userMessage = "手机上暂未安装可打开「${resolved.file.name}」的应用。",
                        recoverable = true,
                    )
                }

                val chooser = Intent.createChooser(viewIntent, "选择应用打开 ${resolved.file.name}").apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                val isApk = resolved.file.extension.equals("apk", ignoreCase = true)
                val hint = if (isApk) {
                    "将调用系统安装器打开安装包（若系统拦截，请在弹窗中允许安装未知应用）"
                } else {
                    "将调用手机里已安装的软件打开「${resolved.file.name}」"
                }

                val actionId = actionRegistry.registerIntent(chooser)
                logStore.log("PublicFileOps", "生成打开单文件凭证: id=$actionId, mime=${resolved.mimeType}")
                TaskState.Success(
                    PendingSystemAction(
                        id = actionId,
                        kind = SystemActionKind.OPEN_PUBLIC_FILE,
                        userHint = hint,
                        payloadSummary = resolved.file.name,
                    )
                )
            }
        }
    }

    /**
     * 生成“批量转发/分享公共文件”的纯 Kotlin 凭证（单次最多 50 个）。
     */
    suspend fun createShareFilesAction(paths: List<String>): TaskState<PendingSystemAction> = withContext(Dispatchers.IO) {
        val cleaned = paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) {
            return@withContext TaskState.Error(
                code = ContractErrorCode.TARGET_NOT_FOUND,
                userMessage = "请先勾选至少 1 个需要转发的文件。",
                recoverable = true,
            )
        }

        if (cleaned.size > PublicFileActionLimits.MAX_SHARE_BATCH_COUNT) {
            return@withContext TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "单次最多支持同时转发 ${PublicFileActionLimits.MAX_SHARE_BATCH_COUNT} 个文件，请分批操作。",
                recoverable = true,
            )
        }

        val validFiles = mutableListOf<ResolvedPublicFile>()
        val failureReasons = mutableListOf<PublicFileResolveFailure>()

        for (p in cleaned) {
            when (val res = uriResolver.resolve(p)) {
                is PublicFileResolveResult.Success -> validFiles += res.value
                is PublicFileResolveResult.Failure -> failureReasons += res.reason
            }
        }

        if (validFiles.isEmpty()) {
            val primaryReason = failureReasons.firstOrNull() ?: PublicFileResolveFailure.NOT_FOUND
            return@withContext mapResolveFailureToError(primaryReason, isSingleOpen = false)
        }

        val commonMime = StoragePathRules.resolveCommonMimeType(validFiles.map { it.mimeType })
        val shareIntent = if (validFiles.size == 1) {
            val item = validFiles.first()
            Intent(Intent.ACTION_SEND).apply {
                type = commonMime
                putExtra(Intent.EXTRA_STREAM, item.uri)
                clipData = ClipData.newRawUri(item.file.name, item.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val uris = ArrayList(validFiles.map { it.uri })
            val clipData = ClipData.newRawUri(validFiles.first().file.name, validFiles.first().uri).apply {
                validFiles.drop(1).forEach { addItem(ClipData.Item(it.uri)) }
            }
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = commonMime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                this.clipData = clipData
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val chooser = Intent.createChooser(shareIntent, "转发 ${validFiles.size} 个文件").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val skippedNote = if (failureReasons.isNotEmpty()) {
            "（已自动跳过 ${failureReasons.size} 个失效或受保护项）"
        } else {
            ""
        }

        val actionId = actionRegistry.registerIntent(chooser)
        logStore.log("PublicFileOps", "生成批量转发凭证: id=$actionId, count=${validFiles.size}, mime=$commonMime")
        TaskState.Success(
            PendingSystemAction(
                id = actionId,
                kind = SystemActionKind.SHARE_PUBLIC_FILES,
                userHint = "即将打开系统分享面板，转发 ${validFiles.size} 个文件$skippedNote",
                payloadSummary = "共 ${validFiles.size} 个文件",
            )
        )
    }

    /**
     * 校验第三方软件选文件模式下用户勾选的路径列表是否合法且符合 MIME 要求。
     */
    suspend fun validateExternalPickSelection(
        paths: List<String>,
        request: ExternalFilePickRequest,
    ): TaskState<ExternalPickValidationResult> = withContext(Dispatchers.IO) {
        val cleaned = paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) {
            return@withContext TaskState.Error(
                code = ContractErrorCode.TARGET_NOT_FOUND,
                userMessage = "请先选择需要上传的文件。",
                recoverable = true,
            )
        }

        if (!request.allowMultiple && cleaned.size > 1) {
            return@withContext TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "当前软件只允许上传 1 个文件，请取消多余勾选。",
                recoverable = true,
            )
        }

        if (cleaned.size > PublicFileActionLimits.MAX_EXTERNAL_PICK_COUNT) {
            return@withContext TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "单次最多支持同时上传 ${PublicFileActionLimits.MAX_EXTERNAL_PICK_COUNT} 个文件，请精简后再试。",
                recoverable = true,
            )
        }

        val accepted = mutableListOf<String>()
        val rejected = mutableListOf<String>()
        var hasPermissionIssue = false

        for (path in cleaned) {
            when (val res = uriResolver.resolve(path)) {
                is PublicFileResolveResult.Failure -> {
                    rejected += path
                    if (res.reason == PublicFileResolveFailure.PERMISSION_DENIED) {
                        hasPermissionIssue = true
                    }
                }

                is PublicFileResolveResult.Success -> {
                    val file = res.value
                    val mimeOk = StoragePathRules.matchesMimeFilter(
                        fileMimeType = file.mimeType,
                        extension = file.file.extension,
                        acceptedMimeTypes = request.mimeTypes,
                    )
                    if (mimeOk) {
                        accepted += file.canonicalPath
                    } else {
                        rejected += path
                    }
                }
            }
        }

        if (accepted.isEmpty()) {
            if (hasPermissionIssue) {
                return@withContext TaskState.Error(
                    code = ContractErrorCode.PERMISSION_REQUIRED,
                    userMessage = "暂无读取该文件的权限，请先授予“所有文件访问权限”。",
                    recoverable = true,
                )
            }
            return@withContext TaskState.Error(
                code = ContractErrorCode.TARGET_NOT_FOUND,
                userMessage = "所选文件不符合发起方要求的格式，或文件已不存在。",
                recoverable = true,
            )
        }

        val warning = if (rejected.isNotEmpty()) {
            "已自动过滤 ${rejected.size} 个不符合格式或已失效的文件。"
        } else {
            null
        }
        TaskState.Success(
            ExternalPickValidationResult(
                acceptedPaths = accepted,
                rejectedPaths = rejected,
                warningMessage = warning,
            )
        )
    }

    private fun removeFromMediaStore(rawPath: String, canonicalPath: String) {
        val candidates = listOf(rawPath, canonicalPath).distinct()
        for (p in candidates) {
            runCatching {
                context.contentResolver.delete(
                    MediaStore.Files.getContentUri("external"),
                    "${MediaStore.MediaColumns.DATA} = ?",
                    arrayOf(p),
                )
            }
        }
    }

    private fun mapResolveFailureToError(
        reason: PublicFileResolveFailure,
        isSingleOpen: Boolean,
    ): TaskState.Error {
        val actionWord = if (isSingleOpen) "打开" else "转发"
        return when (reason) {
            PublicFileResolveFailure.PERMISSION_DENIED -> TaskState.Error(
                code = ContractErrorCode.PERMISSION_REQUIRED,
                userMessage = "没有读取权限，无法${actionWord}该文件，请先开启“所有文件访问权限”。",
                recoverable = true,
            )

            PublicFileResolveFailure.PROTECTED_PATH -> TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "受系统保护的私有目录或越界路径不允许${actionWord}。",
                recoverable = false,
            )

            PublicFileResolveFailure.IS_DIRECTORY -> TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "只能${actionWord}具体文件，不能直接${actionWord}文件夹。",
                recoverable = true,
            )

            PublicFileResolveFailure.IS_TRASHED -> TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "回收站里的文件暂不支持直接${actionWord}，请先去“滑卡 -> 回收站”还原。",
                recoverable = true,
            )

            PublicFileResolveFailure.NOT_FOUND -> TaskState.Error(
                code = ContractErrorCode.TARGET_NOT_FOUND,
                userMessage = "目标文件已不存在或已被移动。",
                recoverable = true,
            )

            PublicFileResolveFailure.URI_GENERATION_FAILED -> TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "无法为该文件生成安全访问链接，暂不支持${actionWord}。",
                recoverable = true,
            )
        }
    }
}
