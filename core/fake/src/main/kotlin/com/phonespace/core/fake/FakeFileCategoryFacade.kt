package com.phonespace.core.fake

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

/**
 * 纯 Kotlin 假数据分类找文件与 Download 残留清理门面。
 */
class FakeFileCategoryFacade(
    initialPreset: FakePreset = FakePreset.NORMAL,
    private val sharedFileState: FakePublicFileState = FakePublicFileState(),
) : FileCategoryFacade {

    private var currentPreset: FakePreset = initialPreset

    fun switchPreset(preset: FakePreset) {
        currentPreset = preset
        sharedFileState.reset()
    }

    override suspend fun getCategorySummaries(
        mimeTypes: List<String>,
    ): TaskState<List<CategorySummaryItem>> {
        if (currentPreset == FakePreset.ALL_DENIED) {
            return TaskState.Error(
                code = ContractErrorCode.PERMISSION_REQUIRED,
                userMessage = "【模拟未授权】未授予所有文件访问权限，请先去设置页授权。",
            )
        }

        val allFiles = buildSampleFiles()
            .filterNot { it.path in sharedFileState.deletedPaths }
            .filter { sharedFileState.matchesMimeFilter(it.name, mimeTypes) }

        val meta = listOf(
            StorageFileCategory.IMAGE to "图片",
            StorageFileCategory.VIDEO to "视频",
            StorageFileCategory.AUDIO to "音频",
            StorageFileCategory.DOCUMENT to "文档",
            StorageFileCategory.APK to "安装包 (APK)",
            StorageFileCategory.ARCHIVE to "压缩包",
            StorageFileCategory.OTHER to "其他文件",
        )
        return TaskState.Success(
            meta.map { (cat, name) ->
                val matched = allFiles.filter { it.category == cat }
                CategorySummaryItem(cat, name, matched.size, matched.sumOf { it.sizeBytes })
            }
        )
    }

    override suspend fun listFilesByCategory(
        category: StorageFileCategory,
        page: PageRequest,
        sortBy: FileSortBy,
        query: String,
        mimeTypes: List<String>,
    ): TaskState<PageResult<IndexedFileItem>> {
        if (currentPreset == FakePreset.ALL_DENIED) {
            return TaskState.Error(ContractErrorCode.PERMISSION_REQUIRED, "【模拟未授权】无法检索文件")
        }

        val trimmed = query.trim()
        val filtered = buildSampleFiles()
            .filterNot { it.path in sharedFileState.deletedPaths }
            .filter { it.category == category }
            .filter { sharedFileState.matchesMimeFilter(it.name, mimeTypes) }
            .filter { trimmed.isEmpty() || it.name.contains(trimmed, true) || it.parentPath.contains(trimmed, true) }

        return paginateSorted(filtered, sortBy, page)
    }

    override suspend fun searchPublicFiles(
        page: PageRequest,
        sortBy: FileSortBy,
        query: String,
        categories: Set<StorageFileCategory>,
        mimeTypes: List<String>,
    ): TaskState<PageResult<IndexedFileItem>> {
        if (currentPreset == FakePreset.ALL_DENIED) {
            return TaskState.Error(ContractErrorCode.PERMISSION_REQUIRED, "【模拟未授权】无法检索文件")
        }

        val trimmed = query.trim()
        val filtered = buildSampleFiles()
            .filterNot { it.path in sharedFileState.deletedPaths }
            .filter { categories.isEmpty() || it.category in categories }
            .filter { sharedFileState.matchesMimeFilter(it.name, mimeTypes) }
            .filter { trimmed.isEmpty() || it.name.contains(trimmed, true) || it.parentPath.contains(trimmed, true) }

        return paginateSorted(filtered, sortBy, page)
    }

    private fun paginateSorted(
        filtered: List<IndexedFileItem>,
        sortBy: FileSortBy,
        page: PageRequest,
    ): TaskState<PageResult<IndexedFileItem>> {
        val sorted = when (sortBy) {
            FileSortBy.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
            FileSortBy.MODIFIED_DESC -> filtered.sortedByDescending { it.modifiedAtMillis }
            FileSortBy.NAME_ASC -> filtered.sortedBy { it.name }
        }
        val total = sorted.size
        val from = page.offset.coerceAtMost(total)
        val to = (from + page.limit).coerceAtMost(total)
        return TaskState.Success(PageResult(sorted.subList(from, to), total, from, to < total))
    }

    override suspend fun scanDownloadResiduals(forceRescan: Boolean): TaskState<DownloadCleanupSnapshot> {
        if (currentPreset == FakePreset.ALL_DENIED) {
            return TaskState.Error(ContractErrorCode.PERMISSION_REQUIRED, "【模拟未授权】无法扫描 Download 目录")
        }

        val apks = listOf(
            DownloadResidualItem(
                path = "/storage/emulated/0/Download/wechat_8.0.50.apk",
                name = "wechat_8.0.50.apk",
                parentPath = "/storage/emulated/0/Download",
                sizeBytes = 268_000_000L,
                modifiedAtMillis = 1_765_400_000_000L,
                kind = CleanupItemKind.APK_INSTALLER,
                sourceHint = "手机已安装相同版本（com.tencent.mm）",
                safetyNote = "软件已经装好了，删除这个安装包完全不影响使用",
                apkStatus = ApkInstallStatus.INSTALLED_SAME_VERSION,
                apkPackageName = "com.tencent.mm",
                apkVersionName = "8.0.50",
            ),
            DownloadResidualItem(
                path = "/storage/emulated/0/Download/bilibili_7.1.0_old.apk",
                name = "bilibili_7.1.0_old.apk",
                parentPath = "/storage/emulated/0/Download",
                sizeBytes = 142_000_000L,
                modifiedAtMillis = 1_764_800_000_000L,
                kind = CleanupItemKind.APK_INSTALLER,
                sourceHint = "手机已安装更新版本（tv.danmaku.bili）",
                safetyNote = "属于旧版废弃安装包，可放心删除",
                apkStatus = ApkInstallStatus.INSTALLED_NEWER_VERSION,
                apkPackageName = "tv.danmaku.bili",
                apkVersionName = "7.1.0",
            ),
        ).filterNot { it.path in sharedFileState.deletedPaths }

        val archives = listOf(
            DownloadResidualItem(
                path = "/storage/emulated/0/Download/game_assets_backup.zip",
                name = "game_assets_backup.zip",
                parentPath = "/storage/emulated/0/Download",
                sizeBytes = 4_300_000_000L,
                modifiedAtMillis = 1_765_100_000_000L,
                kind = CleanupItemKind.LARGE_ARCHIVE,
                sourceHint = "Download 目录的大体积压缩包",
                safetyNote = "若已解压使用，可以放心删掉",
            )
        ).filterNot { it.path in sharedFileState.deletedPaths }

        val temps = listOf(
            DownloadResidualItem(
                path = "/storage/emulated/0/Download/movie_part.crdownload",
                name = "movie_part.crdownload",
                parentPath = "/storage/emulated/0/Download",
                sizeBytes = 680_000_000L,
                modifiedAtMillis = 1_765_200_000_000L,
                kind = CleanupItemKind.TEMP_FILE,
                sourceHint = "浏览器下载中断留下的临时残片",
                safetyNote = "无法直接打开的残片文件，可放心删",
            )
        ).filterNot { it.path in sharedFileState.deletedPaths }

        val dupFiles = listOf(
            DownloadResidualItem(
                path = "/storage/emulated/0/Download/2026产品白皮书.pdf",
                name = "2026产品白皮书.pdf",
                parentPath = "/storage/emulated/0/Download",
                sizeBytes = 48_000_000L,
                modifiedAtMillis = 1_765_000_000_000L,
                kind = CleanupItemKind.DUPLICATE_FILE,
                sourceHint = "最早保存的一份（建议保留）",
                safetyNote = "重复组内保留一份即可",
                duplicateGroupId = "fake_dup_1",
            ),
            DownloadResidualItem(
                path = "/storage/emulated/0/Download/2026产品白皮书(1).pdf",
                name = "2026产品白皮书(1).pdf",
                parentPath = "/storage/emulated/0/Download",
                sizeBytes = 48_000_000L,
                modifiedAtMillis = 1_765_300_000_000L,
                kind = CleanupItemKind.DUPLICATE_FILE,
                sourceHint = "内容与首份 100% 相同的重复副本",
                safetyNote = "删掉副本完全不影响原文件",
                duplicateGroupId = "fake_dup_1",
            ),
        ).filterNot { it.path in sharedFileState.deletedPaths }

        val dupGroups = if (dupFiles.size >= 2) {
            listOf(DuplicateFileGroup("fake_dup_1", "a3f9c021b8e1", 48_000_000L, dupFiles))
        } else {
            emptyList()
        }

        val reclaimable = apks.sumOf { it.sizeBytes } + temps.sumOf { it.sizeBytes } + dupGroups.sumOf { it.reclaimableBytes }
        return TaskState.Success(
            DownloadCleanupSnapshot(
                totalReclaimableBytes = reclaimable,
                apkItems = apks,
                largeArchives = archives,
                tempFiles = temps,
                duplicateGroups = dupGroups,
                scannedAtMillis = 1_765_500_000_000L,
            )
        )
    }

    override suspend fun deletePublicFiles(paths: List<String>): TaskState<DeleteFilesResult> {
        val allKnown = (buildSampleFiles().associate { it.path to it.sizeBytes } +
            mapOf(
                "/storage/emulated/0/Download/wechat_8.0.50.apk" to 268_000_000L,
                "/storage/emulated/0/Download/bilibili_7.1.0_old.apk" to 142_000_000L,
                "/storage/emulated/0/Download/game_assets_backup.zip" to 4_300_000_000L,
                "/storage/emulated/0/Download/movie_part.crdownload" to 680_000_000L,
                "/storage/emulated/0/Download/2026产品白皮书(1).pdf" to 48_000_000L,
            ))

        return sharedFileState.deletePublicFiles(
            paths = paths,
            knownSizes = allKnown,
            isAllDenied = currentPreset == FakePreset.ALL_DENIED,
        )
    }

    override suspend fun createOpenFileAction(path: String): TaskState<PendingSystemAction> {
        return sharedFileState.createOpenFileAction(
            path = path,
            isAllDenied = currentPreset == FakePreset.ALL_DENIED,
        )
    }

    override suspend fun createShareFilesAction(paths: List<String>): TaskState<PendingSystemAction> {
        return sharedFileState.createShareFilesAction(
            paths = paths,
            isAllDenied = currentPreset == FakePreset.ALL_DENIED,
        )
    }

    override suspend fun validateExternalPickSelection(
        paths: List<String>,
        request: ExternalFilePickRequest,
    ): TaskState<ExternalPickValidationResult> {
        return sharedFileState.validateExternalPickSelection(
            paths = paths,
            request = request,
            isAllDenied = currentPreset == FakePreset.ALL_DENIED,
        )
    }

    private fun buildSampleFiles(): List<IndexedFileItem> = listOf(
        IndexedFileItem(
            "/fake/media/IMG_trip_001.jpg",
            "IMG_trip_001.jpg",
            "/storage/emulated/0/DCIM/Camera",
            "jpg",
            StorageFileCategory.IMAGE,
            8_400_000L,
            1_765_490_000_000L,
            MediaThumbnailKey(101L, "/fake/media/IMG_trip_001.jpg", MediaKind.IMAGE),
        ),
        IndexedFileItem(
            "/fake/media/Screenshot_2026.png",
            "Screenshot_2026.png",
            "/storage/emulated/0/DCIM/Screenshots",
            "png",
            StorageFileCategory.IMAGE,
            3_200_000L,
            1_765_480_000_000L,
            MediaThumbnailKey(102L, "/fake/media/Screenshot_2026.png", MediaKind.IMAGE),
        ),
        IndexedFileItem(
            "/fake/media/concert_4k.mp4",
            "concert_4k.mp4",
            "/storage/emulated/0/DCIM/Camera",
            "mp4",
            StorageFileCategory.VIDEO,
            2_450_000_000L,
            1_765_470_000_000L,
            MediaThumbnailKey(201L, "/fake/media/concert_4k.mp4", MediaKind.VIDEO),
        ),
        IndexedFileItem(
            "/storage/emulated/0/Movies/vlog_final.mp4",
            "vlog_final.mp4",
            "/storage/emulated/0/Movies",
            "mp4",
            StorageFileCategory.VIDEO,
            1_120_000_000L,
            1_765_420_000_000L,
            MediaThumbnailKey(202L, "/storage/emulated/0/Movies/vlog_final.mp4", MediaKind.VIDEO),
        ),
        IndexedFileItem(
            "/storage/emulated/0/Music/lossless_album.flac",
            "lossless_album.flac",
            "/storage/emulated/0/Music",
            "flac",
            StorageFileCategory.AUDIO,
            48_000_000L,
            1_765_300_000_000L,
            null,
        ),
        IndexedFileItem(
            "/storage/emulated/0/Download/2026产品白皮书.pdf",
            "2026产品白皮书.pdf",
            "/storage/emulated/0/Download",
            "pdf",
            StorageFileCategory.DOCUMENT,
            48_000_000L,
            1_765_000_000_000L,
            null,
        ),
        IndexedFileItem(
            "/storage/emulated/0/Download/wechat_8.0.50.apk",
            "wechat_8.0.50.apk",
            "/storage/emulated/0/Download",
            "apk",
            StorageFileCategory.APK,
            268_000_000L,
            1_765_400_000_000L,
            null,
        ),
        IndexedFileItem(
            "/storage/emulated/0/Download/game_assets_backup.zip",
            "game_assets_backup.zip",
            "/storage/emulated/0/Download",
            "zip",
            StorageFileCategory.ARCHIVE,
            4_300_000_000L,
            1_765_100_000_000L,
            null,
        ),
    )
}
