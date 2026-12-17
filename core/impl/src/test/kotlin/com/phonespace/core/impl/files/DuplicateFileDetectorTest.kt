package com.phonespace.core.impl.files

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * 校验三段式重复文件识别：大小过滤 -> 首尾4KB哈希 -> 全量SHA-256（能辨别仅中间字节不同的同大小文件）。
 */
class DuplicateFileDetectorTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun `detects exact duplicates while distinguishing files that differ only in middle bytes`() {
        val dir = tempFolder.newFolder("downloads")
        val size = 32 * 1024 // 32KB > 8KB，触发首尾4KB采样后全量确认

        val baseBytes = ByteArray(size) { (it % 251).toByte() }
        val f1 = File(dir, "doc_original.pdf").apply { writeBytes(baseBytes) }
        val f2 = File(dir, "doc_copy(1).pdf").apply { writeBytes(baseBytes) }

        // 构造一个大小完全一样、首尾4KB也完全一样、但中间位置篡改了1个字节的陷阱文件
        val middleModified = baseBytes.copyOf().apply {
            this[16 * 1024] = (this[16 * 1024].toInt() xor 0x55).toByte()
        }
        val f3 = File(dir, "doc_diff_middle.pdf").apply { writeBytes(middleModified) }

        val candidates = listOf(f1, f2, f3).map {
            DuplicateCandidate(
                path = it.absolutePath,
                name = it.name,
                parentPath = dir.absolutePath,
                sizeBytes = it.length(),
                modifiedAtMillis = it.lastModified(),
            )
        }

        val groups = DuplicateFileDetector.detect(candidates)
        assertEquals(1, groups.size)
        val matchedNames = groups.first().candidates.map { it.name }.toSet()
        assertEquals(setOf("doc_original.pdf", "doc_copy(1).pdf"), matchedNames)
    }
}
