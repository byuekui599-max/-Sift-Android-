package com.phonespace.core.impl

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import com.phonespace.core.common.PageRequest
import com.phonespace.core.common.PageResult
import com.phonespace.core.contract.ApkInstallStatus
import com.phonespace.core.contract.CategorySummaryItem
import com.phonespace.core.contract.CleanupItemKind
import com.phonespace.core.contract.ContractErrorCode
import com.phonespace.core.contract.DeleteFilesResult
import com.phonespace.core.contract.DownloadCleanupSnapshot
import com.phonespace.core.contract.DownloadResidualItem
import com.phonespace.core.contract.DuplicateFileGroup
import com.phonespace.core.contract.ExternalFilePickRequest
import com.phonespace.core.contract.ExternalPickValidationResult
import com.phonespace.core.contract.FileCategoryFacade
import com.phonespace.core.contract.FileSortBy
import com.phonespace.core.contract.IndexedFileItem
import com.phonespace.core.contract.MediaKind
import com.phonespace.core.contract.MediaThumbnailKey
import com.phonespace.core.contract.PendingSystemAction
import com.phonespace.core.contract.StorageFileCategory
import com.phonespace.core.contract.TaskState
import com.phonespace.core.impl.db.FileIndexDao
import com.phonespace.core.impl.db.FileIndexEntity
import com.phonespace.core.impl.files.DuplicateCandidate
import com.phonespace.core.impl.files.DuplicateFileDetector
import com.phonespace.core.impl.reconcile.StoragePathRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * 按文件类型快速找文件 & 公共 Download 长尾残留清理门面实现。
 */
class RealFileCategoryFacade(
    private val context: Context,
    private val fileIndexDao: FileIndexDao,
    private val fileOperationsEngine: PublicFileOperationsEngine,
    private val logStore: LocalLogStore,
) : FileCategoryFacade {

    @Volatile
    private var cachedDownloadSnapshot: DownloadCleanupSnapshot? = null

    init {
        // 无论从“找文件”还是“目录透视”删了文件，都统一失效 Download 残留快照缓存
        fileOperationsEngine.addOnFilesDeletedListener {
            cachedDownloadSnapshot = null
        }
    }

    override suspend fun getCategorySummaries(
        mimeTypes: List<String>,
    ): TaskState<List<CategorySummaryItem>> = withContext(Dispatchers.IO) {
        val meta = fileIndexDao.getScanMeta()
        if (meta == null || meta.activeGeneration <= 0L) {
            return@withContext TaskState.Error(
                code = ContractErrorCode.PERMISSION_REQUIRED,
                userMessage = "尚未完成公共目录全盘校准，请先在「概览」页授予所有文件权限并扫描一遍。",
                recoverable = true,
            )
        }

        val targetCategories = listOf(
            StorageFileCategory.IMAGE to "图片",
            StorageFileCategory.VIDEO to "视频",
            StorageFileCategory.AUDIO to "音频",
            StorageFileCategory.DOCUMENT to "文档",
            StorageFileCategory.APK to "安装包 (APK)",
            StorageFileCategory.ARCHIVE to "压缩包",
            StorageFileCategory.OTHER to "其他文件",
        )

        if (!hasEffectiveMimeFilter(mimeTypes)) {
            val rows = fileIndexDao.queryCategoryTotals(meta.activeGeneration)
                .associateBy { it.category }

            val result = targetCategories.map { (cat, label) ->
                val row = rows[cat.name]
                CategorySummaryItem(
                    category = cat,
                    displayName = label,
                    fileCount = row?.fileCount ?: 0,
                    totalBytes = row?.totalSizeBytes ?: 0L,
                )
            }
            return@withContext TaskState.Success(result)
        }

        // 带 MIME 过滤（例如第三方只要求图片或 PDF）时，按规则过滤并实时汇总各分类数量与体积
        val allRows = fileIndexDao.queryAllNonTrashedFiles(
            generation = meta.activeGeneration,
            keyword = "",
            sortMode = FileSortBy.SIZE_DESC.name,
        ).filter { row -> matchesMime(row, mimeTypes) }

        val grouped = allRows.groupBy { it.category }
        val result = targetCategories.map { (cat, label) ->
            val matched = grouped[cat.name].orEmpty()
            CategorySummaryItem(
                category = cat,
                displayName = label,
                fileCount = matched.size,
                totalBytes = matched.sumOf { it.sizeBytes },
            )
        }
        TaskState.Success(result)
    }

    override suspend fun listFilesByCategory(
        category: StorageFileCategory,
        page: PageRequest,
        sortBy: FileSortBy,
        query: String,
        mimeTypes: List<String>,
    ): TaskState<PageResult<IndexedFileItem>> = withContext(Dispatchers.IO) {
        val meta = fileIndexDao.getScanMeta()
        if (meta == null || meta.activeGeneration <= 0L) {
            return@withContext TaskState.Error(
                code = ContractErrorCode.PERMISSION_REQUIRED,
                userMessage = "请先完成一次全盘索引扫描，再来按分类查找文件。",
                recoverable = true,
            )
        }

        val keyword = query.trim()
        if (!hasEffectiveMimeFilter(mimeTypes)) {
            val total = fileIndexDao.countFilesByCategory(
                generation = meta.activeGeneration,
                category = category.name,
                keyword = keyword,
            )
            val rows = fileIndexDao.queryFilesByCategory(
                generation = meta.activeGeneration,
                category = category.name,
                keyword = keyword,
                sortMode = sortBy.name,
                limit = page.limit,
                offset = page.offset,
            )
            val items = rows.map(::toIndexedFileItem)
            return@withContext TaskState.Success(
                PageResult(
                    items = items,
                    totalCount = total,
                    offset = page.offset,
                    hasMore = page.offset + items.size < total,
                )
            )
        }

        val filtered = fileIndexDao.queryAllFilesByCategory(
            generation = meta.activeGeneration,
            category = category.name,
            keyword = keyword,
            sortMode = sortBy.name,
        ).filter { row -> matchesMime(row, mimeTypes) }

        paginateEntities(filtered, page)
    }

    override suspend fun searchPublicFiles(
        page: PageRequest,
        sortBy: FileSortBy,
        query: String,
        categories: Set<StorageFileCategory>,
        mimeTypes: List<String>,
    ): TaskState<PageResult<IndexedFileItem>> = withContext(Dispatchers.IO) {
        val meta = fileIndexDao.getScanMeta()
        if (meta == null || meta.activeGeneration <= 0L) {
            return@withContext TaskState.Error(
                code = ContractErrorCode.PERMISSION_REQUIRED,
                userMessage = "请先完成一次全盘索引扫描，再来检索公共文件。",
                recoverable = true,
            )
        }

        val keyword = query.trim()
        val hasMime = hasEffectiveMimeFilter(mimeTypes)
        if (categories.isEmpty() && !hasMime) {
            val total = fileIndexDao.countNonTrashedFiles(
                generation = meta.activeGeneration,
                keyword = keyword,
            )
            val rows = fileIndexDao.queryNonTrashedFiles(
                generation = meta.activeGeneration,
                keyword = keyword,
                sortMode = sortBy.name,
                limit = page.limit,
                offset = page.offset,
            )
            val items = rows.map(::toIndexedFileItem)
            return@withContext TaskState.Success(
                PageResult(
                    items = items,
                    totalCount = total,
                    offset = page.offset,
                    hasMore = page.offset + items.size < total,
                )
            )
        }

        val categoryNames = categories.map { it.name }.toSet()
        val filtered = fileIndexDao.queryAllNonTrashedFiles(
            generation = meta.activeGeneration,
            keyword = keyword,
            sortMode = sortBy.name,
        ).filter { row ->
            val catOk = categoryNames.isEmpty() || row.category in categoryNames
            val mimeOk = !hasMime || matchesMime(row, mimeTypes)
            catOk && mimeOk
        }

        paginateEntities(filtered, page)
    }

    override suspend fun scanDownloadResiduals(forceRescan: Boolean): TaskState<DownloadCleanupSnapshot> =
        withContext(Dispatchers.IO) {
            if (!forceRescan) {
                cachedDownloadSnapshot?.let { return@withContext TaskState.Success(it) }
            }

            if (!Environment.isExternalStorageManager()) {
                return@withContext TaskState.Error(
                    code = ContractErrorCode.PERMISSION_REQUIRED,
                    userMessage = "扫描 Download 残留需要“所有文件访问权限”，请先在设置或概览页授权。",
                    recoverable = true,
                )
            }

            val rootDir = Environment.getExternalStorageDirectory()
            val downloadDir = File(rootDir, Environment.DIRECTORY_DOWNLOADS)
            if (!downloadDir.exists() || !downloadDir.isDirectory) {
                val empty = DownloadCleanupSnapshot(
                    totalReclaimableBytes = 0L,
                    apkItems = emptyList(),
                    largeArchives = emptyList(),
                    tempFiles = emptyList(),
                    duplicateGroups = emptyList(),
                    scannedAtMillis = System.currentTimeMillis(),
                )
                cachedDownloadSnapshot = empty
                return@withContext TaskState.Success(empty)
            }

            val installedVersions = loadInstalledPackageVersions()
            val apkItems = mutableListOf<DownloadResidualItem>()
            val largeArchives = mutableListOf<DownloadResidualItem>()
            val tempFiles = mutableListOf<DownloadResidualItem>()
            val duplicateCandidates = mutableListOf<DuplicateCandidate>()

            // 安全遍历 Download 目录（跳过隐藏系统垃圾目录与 .trashed- 文件）
            downloadDir.walkTopDown()
                .maxDepth(6)
                .onEnter { dir -> !dir.name.startsWith(".") }
                .forEach { file ->
                    if (!file.isFile) return@forEach
                    val name = file.name
                    if (StoragePathRules.isTrashedName(name)) return@forEach

                    val sizeBytes = maxOf(0L, file.length())
                    val parentPath = file.parentFile?.absolutePath ?: downloadDir.absolutePath
                    val modifiedAt = file.lastModified()
                    val ext = StoragePathRules.extractExtension(name).lowercase(Locale.US)

                    // 加入重复文件检测候选池（过滤极小文件提升效率）
                    if (sizeBytes >= 10_000L) {
                        duplicateCandidates += DuplicateCandidate(
                            path = file.absolutePath,
                            name = name,
                            parentPath = parentPath,
                            sizeBytes = sizeBytes,
                            modifiedAtMillis = modifiedAt,
                        )
                    }

                    when {
                        ext == "apk" -> {
                            apkItems += inspectApkFile(file, parentPath, sizeBytes, modifiedAt, installedVersions)
                        }

                        ext in ARCHIVE_EXTS && sizeBytes >= LARGE_ARCHIVE_THRESHOLD_BYTES -> {
                            largeArchives += DownloadResidualItem(
                                path = file.absolutePath,
                                name = name,
                                parentPath = parentPath,
                                sizeBytes = sizeBytes,
                                modifiedAtMillis = modifiedAt,
                                kind = CleanupItemKind.LARGE_ARCHIVE,
                                sourceHint = "来自 Download 目录的大体积压缩包",
                                safetyNote = "若里面的内容已经解压使用完毕，可以安全删除",
                            )
                        }

                        ext in TEMP_EXTS -> {
                            tempFiles += DownloadResidualItem(
                                path = file.absolutePath,
                                name = name,
                                parentPath = parentPath,
                                sizeBytes = sizeBytes,
                                modifiedAtMillis = modifiedAt,
                                kind = CleanupItemKind.TEMP_FILE,
                                sourceHint = "浏览器或下载器中断后留下的临时半成品文件",
                                safetyNote = "属于无效临时文件，可放心删除",
                            )
                        }
                    }
                }

            val detectedDuplicates = DuplicateFileDetector.detect(duplicateCandidates)
            val duplicateGroups = detectedDuplicates.mapIndexed { idx, group ->
                val groupId = "dup_${idx}_${group.sha256Hex.take(8)}"
                DuplicateFileGroup(
                    groupId = groupId,
                    sha256Prefix = group.sha256Hex.take(12),
                    singleFileSizeBytes = group.singleSizeBytes,
                    files = group.candidates.mapIndexed { fileIdx, candidate ->
                        DownloadResidualItem(
                            path = candidate.path,
                            name = candidate.name,
                            parentPath = candidate.parentPath,
                            sizeBytes = candidate.sizeBytes,
                            modifiedAtMillis = candidate.modifiedAtMillis,
                            kind = CleanupItemKind.DUPLICATE_FILE,
                            sourceHint = if (fileIdx == 0) "最早保存的一份（建议保留）" else "内容与首份 100% 相同的重复副本",
                            safetyNote = "经全量 SHA-256 逐字节比对完全一致，删掉多余副本不影响原文件",
                            duplicateGroupId = groupId,
                        )
                    },
                )
            }

            // 预估可安全回收体积：已装同版/旧版 APK + 临时文件 + 重复文件多余副本 + 大压缩包不盲算或单独列出
            val safeApkBytes = apkItems
                .filter {
                    it.apkStatus == ApkInstallStatus.INSTALLED_SAME_VERSION ||
                        it.apkStatus == ApkInstallStatus.INSTALLED_NEWER_VERSION
                }
                .sumOf { it.sizeBytes }
            val tempBytes = tempFiles.sumOf { it.sizeBytes }
            val duplicateReclaim = duplicateGroups.sumOf { it.reclaimableBytes }

            val snapshot = DownloadCleanupSnapshot(
                totalReclaimableBytes = safeApkBytes + tempBytes + duplicateReclaim,
                apkItems = apkItems.sortedByDescending { it.sizeBytes },
                largeArchives = largeArchives.sortedByDescending { it.sizeBytes },
                tempFiles = tempFiles.sortedByDescending { it.sizeBytes },
                duplicateGroups = duplicateGroups,
                scannedAtMillis = System.currentTimeMillis(),
            )
            cachedDownloadSnapshot = snapshot
            logStore.log(
                tag = "DownloadClean",
                message = "Download 扫描完成: apk=${apkItems.size}, archives=${largeArchives.size}, temp=${tempFiles.size}, dupGroups=${duplicateGroups.size}",
            )
            TaskState.Success(snapshot)
        }

    override suspend fun deletePublicFiles(paths: List<String>): TaskState<DeleteFilesResult> {
        return fileOperationsEngine.deletePublicFiles(paths)
    }

    override suspend fun createOpenFileAction(path: String): TaskState<PendingSystemAction> {
        return fileOperationsEngine.createOpenFileAction(path)
    }

    override suspend fun createShareFilesAction(paths: List<String>): TaskState<PendingSystemAction> {
        return fileOperationsEngine.createShareFilesAction(paths)
    }

    override suspend fun validateExternalPickSelection(
        paths: List<String>,
        request: ExternalFilePickRequest,
    ): TaskState<ExternalPickValidationResult> {
        return fileOperationsEngine.validateExternalPickSelection(paths, request)
    }

    private fun hasEffectiveMimeFilter(mimeTypes: List<String>): Boolean {
        return mimeTypes.any {
            val cleaned = it.trim()
            cleaned.isNotEmpty() && cleaned != "*/*" && cleaned != "*"
        }
    }

    private fun matchesMime(row: FileIndexEntity, acceptedMimeTypes: List<String>): Boolean {
        val fileMime = StoragePathRules.resolveMimeType(row.name)
        return StoragePathRules.matchesMimeFilter(
            fileMimeType = fileMime,
            extension = row.extension,
            acceptedMimeTypes = acceptedMimeTypes,
        )
    }

    private fun paginateEntities(
        entities: List<FileIndexEntity>,
        page: PageRequest,
    ): TaskState<PageResult<IndexedFileItem>> {
        val total = entities.size
        val from = page.offset.coerceAtMost(total)
        val to = (from + page.limit).coerceAtMost(total)
        val items = entities.subList(from, to).map(::toIndexedFileItem)
        return TaskState.Success(
            PageResult(
                items = items,
                totalCount = total,
                offset = from,
                hasMore = to < total,
            )
        )
    }

    private fun toIndexedFileItem(row: FileIndexEntity): IndexedFileItem {
        val category = runCatching { StorageFileCategory.valueOf(row.category) }
            .getOrDefault(StorageFileCategory.OTHER)
        val mediaKind = when (category) {
            StorageFileCategory.IMAGE -> MediaKind.IMAGE
            StorageFileCategory.VIDEO -> MediaKind.VIDEO
            StorageFileCategory.AUDIO -> MediaKind.AUDIO
            else -> MediaKind.OTHER
        }
        val thumb = if (mediaKind == MediaKind.IMAGE || mediaKind == MediaKind.VIDEO) {
            MediaThumbnailKey(
                mediaId = row.mediaStoreId,
                filePath = row.path,
                mediaKind = mediaKind,
                isTrashed = row.isTrashed,
            )
        } else {
            null
        }
        return IndexedFileItem(
            path = row.path,
            name = row.name,
            parentPath = row.parentPath,
            extension = row.extension,
            category = category,
            sizeBytes = row.sizeBytes,
            modifiedAtMillis = row.modifiedAtMillis,
            thumbnailKey = thumb,
        )
    }

    private fun loadInstalledPackageVersions(): Map<String, Long> {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val packages = pm.getInstalledPackages(0)
        return packages.associate { pkg -> pkg.packageName to extractLongVersionCode(pkg) }
    }

    private fun inspectApkFile(
        file: File,
        parentPath: String,
        sizeBytes: Long,
        modifiedAtMillis: Long,
        installedVersions: Map<String, Long>,
    ): DownloadResidualItem {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val info = runCatching { pm.getPackageArchiveInfo(file.absolutePath, 0) }.getOrNull()
        if (info == null || info.packageName.isNullOrEmpty()) {
            return DownloadResidualItem(
                path = file.absolutePath,
                name = file.name,
                parentPath = parentPath,
                sizeBytes = sizeBytes,
                modifiedAtMillis = modifiedAtMillis,
                kind = CleanupItemKind.APK_INSTALLER,
                sourceHint = "安装包解析失败（可能未下载完整或已损坏）",
                safetyNote = "无法识别应用信息，若确认是废弃下载可删除",
                apkStatus = ApkInstallStatus.INVALID_APK,
            )
        }

        val apkPkg = info.packageName
        val apkVersionCode = extractLongVersionCode(info)
        val installedCode = installedVersions[apkPkg]
        val status = when {
            installedCode == null -> ApkInstallStatus.NOT_INSTALLED
            installedCode == apkVersionCode -> ApkInstallStatus.INSTALLED_SAME_VERSION
            installedCode > apkVersionCode -> ApkInstallStatus.INSTALLED_NEWER_VERSION
            else -> ApkInstallStatus.INSTALLED_OLDER_VERSION
        }

        val (sourceHint, safetyNote) = when (status) {
            ApkInstallStatus.INSTALLED_SAME_VERSION ->
                "手机已安装相同版本（$apkPkg）" to "软件已经装好了，这个安装包删掉完全不影响正常使用"
            ApkInstallStatus.INSTALLED_NEWER_VERSION ->
                "手机已安装更新版本（$apkPkg）" to "属于旧版废弃安装包，可以放心删除"
            ApkInstallStatus.INSTALLED_OLDER_VERSION ->
                "比当前已安装版本更低或更新的升级包（$apkPkg）" to "这是新版待安装安装包，如果还没升级请先别删"
            ApkInstallStatus.NOT_INSTALLED ->
                "当前手机未安装此应用（$apkPkg）" to "如果以后不打算装它，可以安全删掉"
            ApkInstallStatus.INVALID_APK ->
                "无效安装包" to "建议核实后删除"
        }

        return DownloadResidualItem(
            path = file.absolutePath,
            name = file.name,
            parentPath = parentPath,
            sizeBytes = sizeBytes,
            modifiedAtMillis = modifiedAtMillis,
            kind = CleanupItemKind.APK_INSTALLER,
            sourceHint = sourceHint,
            safetyNote = safetyNote,
            apkStatus = status,
            apkPackageName = apkPkg,
            apkVersionName = info.versionName,
        )
    }

    @Suppress("DEPRECATION")
    private fun extractLongVersionCode(info: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            info.versionCode.toLong()
        }
    }

    private companion object {
        val ARCHIVE_EXTS = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz")
        val TEMP_EXTS = setOf("tmp", "temp", "crdownload", "part", "download", "bak")
        const val LARGE_ARCHIVE_THRESHOLD_BYTES = 50_000_000L // 50 MB 以上标记为大压缩包
    }
}
