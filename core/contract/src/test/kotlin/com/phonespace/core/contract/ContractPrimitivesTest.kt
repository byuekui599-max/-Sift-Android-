package com.phonespace.core.contract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校验 :core:contract 纯 Kotlin 基元的语义正确性。
 */
class ContractPrimitivesTest {

    @Test
    fun `taskState supports needsUserAction with partial data`() {
        val action = PendingSystemAction(
            id = "act-1",
            kind = SystemActionKind.REQUEST_ALL_FILES_ACCESS,
            userHint = "需要开启所有文件访问权限才能查看隐藏缩略图与安装包",
        )
        val state: TaskState<String> = TaskState.NeedsUserAction(
            action = action,
            partialData = "快速媒体概览已就绪",
        )

        assertTrue(state is TaskState.NeedsUserAction)
        val needs = state as TaskState.NeedsUserAction
        assertEquals(SystemActionKind.REQUEST_ALL_FILES_ACCESS, needs.action.kind)
        assertEquals("快速媒体概览已就绪", needs.partialData)
    }

    @Test
    fun `appPermissionsSnapshot computes core permission readiness`() {
        val denied = AppPermissionsSnapshot(
            allFilesAccess = PermissionState.GRANTED,
            usageStatsAccess = PermissionState.DENIED,
            manageMediaAccess = PermissionState.NOT_APPLICABLE,
            queryAllPackagesDeclared = true,
            androidApiLevel = 30,
        )
        assertFalse(denied.hasCoreScanPermissions)

        val granted = denied.copy(usageStatsAccess = PermissionState.GRANTED)
        assertTrue(granted.hasCoreScanPermissions)
    }

    @Test
    fun `mediaThumbnailKey keeps pure value semantics`() {
        val key = MediaThumbnailKey(
            mediaId = 42L,
            filePath = "/storage/emulated/0/DCIM/Camera/IMG_001.jpg",
            mediaKind = MediaKind.IMAGE,
            isTrashed = true,
        )
        assertEquals(42L, key.mediaId)
        assertEquals(MediaKind.IMAGE, key.mediaKind)
        assertTrue(key.isTrashed)
    }

    @Test
    fun `directoryEntry isOperableFile excludes directories and trashed entries`() {
        val dir = DirectoryEntry(
            path = "/storage/emulated/0/Download",
            name = "Download",
            isDirectory = true,
            sizeBytes = 100L,
            logicalBytes = 100L,
            itemCount = 3,
            modifiedAtMillis = 1L,
            dataSource = DataSourceKind.TRAVERSED,
            accuracy = AccuracyLevel.EXACT,
            isTrashed = false,
        )
        val trashedFile = dir.copy(
            path = "/storage/emulated/0/Download/.trashed-1-a.jpg",
            name = ".trashed-1-a.jpg",
            isDirectory = false,
            isTrashed = true,
        )
        val normalFile = dir.copy(
            path = "/storage/emulated/0/Download/report.pdf",
            name = "report.pdf",
            isDirectory = false,
            isTrashed = false,
        )

        assertFalse(dir.isOperableFile)
        assertFalse(trashedFile.isOperableFile)
        assertTrue(normalFile.isOperableFile)
    }

    @Test
    fun `publicFileActionKinds and externalPickRequest keep expected defaults`() {
        assertTrue(SystemActionKind.OPEN_PUBLIC_FILE != SystemActionKind.SHARE_PUBLIC_FILES)
        assertEquals(50, PublicFileActionLimits.MAX_SHARE_BATCH_COUNT)
        assertEquals(50, PublicFileActionLimits.MAX_EXTERNAL_PICK_COUNT)

        val request = ExternalFilePickRequest()
        assertFalse(request.allowMultiple)
        assertEquals(listOf("*/*"), request.mimeTypes)
        assertEquals(null, request.suggestedCategory)
    }
}
