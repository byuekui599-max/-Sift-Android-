package com.phonespace.core.fake

import com.phonespace.core.common.PageRequest
import com.phonespace.core.contract.ContractErrorCode
import com.phonespace.core.contract.ExternalFilePickRequest
import com.phonespace.core.contract.PublicFileActionLimits
import com.phonespace.core.contract.StorageFileCategory
import com.phonespace.core.contract.SystemActionKind
import com.phonespace.core.contract.TaskState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验证“目录透视”与“找文件”的批量删除联动、批量转发、单文件打开及第三方选文件校验逻辑。
 */
class FakePublicFileActionsTest {

    @Test
    fun `deleting files in overview syncs with file category and deducts directory size`() = runBlocking {
        val sharedState = FakePublicFileState()
        val overview = FakeStorageOverviewFacade(FakePreset.NORMAL, sharedState)
        val files = FakeFileCategoryFacade(FakePreset.NORMAL, sharedState)

        val rootBefore = (overview.listDirectory("/storage/emulated/0", PageRequest(0, 30)) as TaskState.Success).data
        val downloadSizeBefore = rootBefore.entries.first { it.path == "/storage/emulated/0/Download" }.sizeBytes

        // 在目录透视删除 wechat_8.0.50.apk
        val delRes = overview.deletePublicFiles(listOf("/storage/emulated/0/Download/wechat_8.0.50.apk")) as TaskState.Success
        assertEquals(listOf("/storage/emulated/0/Download/wechat_8.0.50.apk"), delRes.data.deletedPaths)
        assertEquals(268_000_000L, delRes.data.freedBytes)

        // 目录透视的 Download 体积扣减且子项列表立即消失
        val rootAfter = (overview.listDirectory("/storage/emulated/0", PageRequest(0, 30)) as TaskState.Success).data
        val downloadSizeAfter = rootAfter.entries.first { it.path == "/storage/emulated/0/Download" }.sizeBytes
        assertEquals(downloadSizeBefore - 268_000_000L, downloadSizeAfter)

        val downloadChild = (overview.listDirectory("/storage/emulated/0/Download", PageRequest(0, 30)) as TaskState.Success).data
        assertFalse(downloadChild.entries.any { it.name == "wechat_8.0.50.apk" })

        // 找文件分类结果同步消失
        val apkList = (files.listFilesByCategory(StorageFileCategory.APK) as TaskState.Success).data
        assertEquals(0, apkList.totalCount)
    }

    @Test
    fun `share and open actions enforce limits and reject protected or trashed targets`() = runBlocking {
        val sharedState = FakePublicFileState()
        val overview = FakeStorageOverviewFacade(FakePreset.NORMAL, sharedState)
        val files = FakeFileCategoryFacade(FakePreset.NORMAL, sharedState)

        // 单文件打开正常公共文件成功
        val openOk = overview.createOpenFileAction("/storage/emulated/0/Download/2026财务报表.pdf") as TaskState.Success
        assertEquals(SystemActionKind.OPEN_PUBLIC_FILE, openOk.data.kind)

        // 拦截文件夹、回收站文件与私有目录
        val openDir = overview.createOpenFileAction("/storage/emulated/0/Download")
        assertTrue(openDir is TaskState.Error)

        val openTrashed = overview.createOpenFileAction("/storage/emulated/0/DCIM/.trashed-1734000000-old.jpg")
        assertTrue(openTrashed is TaskState.Error)

        val openPrivate = files.createOpenFileAction("/storage/emulated/0/Android/data/com.tencent.mm/a.txt")
        assertTrue(openPrivate is TaskState.Error)

        // 批量转发单文件/多文件成功
        val shareOk = files.createShareFilesAction(
            listOf(
                "/storage/emulated/0/Download/wechat_8.0.50.apk",
                "/storage/emulated/0/Download/2026产品白皮书.pdf",
            )
        ) as TaskState.Success
        assertEquals(SystemActionKind.SHARE_PUBLIC_FILES, shareOk.data.kind)

        // 超过 50 个上限拦截
        val tooMany = (1..(PublicFileActionLimits.MAX_SHARE_BATCH_COUNT + 1)).map {
            "/storage/emulated/0/HugeCache/item_${it.toString().padStart(4, '0')}.dat"
        }
        val shareOverLimit = overview.createShareFilesAction(tooMany)
        assertTrue(shareOverLimit is TaskState.Error)
        assertEquals(ContractErrorCode.STORAGE_IO_FAILED, (shareOverLimit as TaskState.Error).code)
    }

    @Test
    fun `external file picking filters by mime types, searches across categories, and validates selection`() = runBlocking {
        val files = FakeFileCategoryFacade(FakePreset.NORMAL)

        // 仅允许图片时，汇总与检索只保留图片
        val imageSummaries = (files.getCategorySummaries(mimeTypes = listOf("image/*")) as TaskState.Success).data
        assertEquals(2, imageSummaries.first { it.category == StorageFileCategory.IMAGE }.fileCount)
        assertEquals(0, imageSummaries.first { it.category == StorageFileCategory.APK }.fileCount)

        // 跨分类关键词检索
        val pdfSearch = (files.searchPublicFiles(query = "白皮书", mimeTypes = listOf("application/pdf")) as TaskState.Success).data
        assertEquals(1, pdfSearch.totalCount)
        assertEquals("2026产品白皮书.pdf", pdfSearch.items.first().name)

        // 单选模式拦截多选
        val singleRejected = files.validateExternalPickSelection(
            paths = listOf("/fake/media/IMG_trip_001.jpg", "/fake/media/Screenshot_2026.png"),
            request = ExternalFilePickRequest(allowMultiple = false, mimeTypes = listOf("image/*")),
        )
        assertTrue(singleRejected is TaskState.Error)

        // 多选模式自动过滤不匹配 MIME 的文件并保留合法项
        val multiValidated = files.validateExternalPickSelection(
            paths = listOf(
                "/fake/media/IMG_trip_001.jpg",
                "/storage/emulated/0/Download/wechat_8.0.50.apk",
            ),
            request = ExternalFilePickRequest(allowMultiple = true, mimeTypes = listOf("image/*")),
        ) as TaskState.Success
        assertEquals(listOf("/fake/media/IMG_trip_001.jpg"), multiValidated.data.acceptedPaths)
        assertEquals(listOf("/storage/emulated/0/Download/wechat_8.0.50.apk"), multiValidated.data.rejectedPaths)
    }
}
