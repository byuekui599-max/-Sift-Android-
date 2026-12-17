package com.phonespace.core.impl.reconcile

import com.phonespace.core.contract.StorageFileCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验证公共路径过滤规则、稀疏文件物理占坑校准与扩展名分类。
 */
class StoragePathRulesTest {

    @Test
    fun `shouldSkipPublicPath strictly skips Android data and obb case-insensitively`() {
        val root = "/storage/emulated/0"
        assertTrue(StoragePathRules.shouldSkipPublicPath(root, "/storage/emulated/0/Android/data"))
        assertTrue(StoragePathRules.shouldSkipPublicPath(root, "/storage/emulated/0/android/data/com.tencent.mm/files"))
        assertTrue(StoragePathRules.shouldSkipPublicPath(root, "/storage/emulated/0/Android/obb/com.miHoYo.Yuanshen"))

        assertFalse(StoragePathRules.shouldSkipPublicPath(root, "/storage/emulated/0/Android"))
        assertFalse(StoragePathRules.shouldSkipPublicPath(root, "/storage/emulated/0/Android/media/com.tencent.mm"))
        assertFalse(StoragePathRules.shouldSkipPublicPath(root, "/storage/emulated/0/Download/android_data_backup.zip"))
    }

    @Test
    fun `resolveDiskSizeBytes calibrates sparse files while protecting inline small files`() {
        // 典型相册 .thumbdata4 稀疏文件：逻辑声称 4GB，实际物理只占 2MB
        assertEquals(2_000_000L, StoragePathRules.resolveDiskSizeBytes(4_000_000_000L, 2_000_000L))
        // 内联小文件（<= 4KB 且 st_blocks 为 0）：不能误算成 0 字节
        assertEquals(128L, StoragePathRules.resolveDiskSizeBytes(128L, 0L))
        // 普通大文件块大小略大于逻辑大小时，取逻辑大小
        assertEquals(10_000_000L, StoragePathRules.resolveDiskSizeBytes(10_000_000L, 10_002_432L))
    }

    @Test
    fun `classifyExtension isolates trashed files and maps common types`() {
        assertEquals(
            StorageFileCategory.TRASHED,
            StoragePathRules.classifyExtension("jpg", "image/jpeg", isTrashed = true),
        )
        assertEquals(StorageFileCategory.APK, StoragePathRules.classifyExtension("APK"))
        assertEquals(StorageFileCategory.IMAGE, StoragePathRules.classifyExtension("heic"))
        assertEquals(StorageFileCategory.ARCHIVE, StoragePathRules.classifyExtension("7z"))
        assertEquals(StorageFileCategory.DOCUMENT, StoragePathRules.classifyExtension("pdf"))
    }

    @Test
    fun `isWithinPublicRoot prevents prefix collision, traversal, root itself, and Android private dirs`() {
        val root = "/storage/emulated/0"
        assertTrue(StoragePathRules.isWithinPublicRoot(root, "/storage/emulated/0/Download/report.pdf"))
        assertTrue(StoragePathRules.isWithinPublicRoot(root, "/storage/emulated/0/Android/media/com.tencent.mm/a.jpg"))

        // 防止前缀撞车、根目录自身、相对路径穿越及系统私有目录
        assertFalse(StoragePathRules.isWithinPublicRoot(root, "/storage/emulated/0"))
        assertFalse(StoragePathRules.isWithinPublicRoot(root, "/storage/emulated/00/Download/a.pdf"))
        assertFalse(StoragePathRules.isWithinPublicRoot(root, "/storage/emulated/0/Download/../Android/data/a.txt"))
        assertFalse(StoragePathRules.isWithinPublicRoot(root, "/storage/emulated/0/Android/data/com.tencent.mm/a.txt"))
        assertFalse(StoragePathRules.isWithinPublicRoot(root, "/storage/emulated/0/Android/obb/com.game/main.obb"))
    }

    @Test
    fun `mime resolution, common mime, filter matching, and category suggestion behave accurately`() {
        assertEquals("application/pdf", StoragePathRules.resolveMimeType("/storage/emulated/0/Download/a.pdf"))
        assertEquals("image/webp", StoragePathRules.resolveMimeType("photo.WEBP"))

        assertEquals("application/pdf", StoragePathRules.resolveCommonMimeType(listOf("application/pdf", "application/pdf")))
        assertEquals("image/*", StoragePathRules.resolveCommonMimeType(listOf("image/jpeg", "image/png")))
        assertEquals("*/*", StoragePathRules.resolveCommonMimeType(listOf("image/jpeg", "application/pdf")))

        assertTrue(StoragePathRules.matchesMimeFilter("image/png", "png", listOf("image/*")))
        assertTrue(StoragePathRules.matchesMimeFilter("application/zip", "zip", listOf("application/x-zip-compressed")))
        assertFalse(StoragePathRules.matchesMimeFilter("application/pdf", "pdf", listOf("image/*")))

        assertEquals(StorageFileCategory.IMAGE, StoragePathRules.suggestCategoryForMimeTypes(listOf("image/*")))
        assertEquals(StorageFileCategory.DOCUMENT, StoragePathRules.suggestCategoryForMimeTypes(listOf("application/pdf")))
        assertEquals(StorageFileCategory.APK, StoragePathRules.suggestCategoryForMimeTypes(listOf("application/vnd.android.package-archive")))
        assertEquals(null, StoragePathRules.suggestCategoryForMimeTypes(listOf("image/*", "application/pdf")))
        assertEquals(null, StoragePathRules.suggestCategoryForMimeTypes(listOf("*/*")))
    }

    @Test
    fun `collectAncestorDirectories lists ancestors up to but excluding root`() {
        val ancestors = StoragePathRules.collectAncestorDirectories(
            rootPath = "/storage/emulated/0",
            parentPath = "/storage/emulated/0/DCIM/Camera/2026",
        )
        assertEquals(
            listOf(
                "/storage/emulated/0/DCIM/Camera/2026",
                "/storage/emulated/0/DCIM/Camera",
                "/storage/emulated/0/DCIM",
            ),
            ancestors,
        )
    }
}
