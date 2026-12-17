package com.phonespace.core.impl.files

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * 参与重复文件比对的轻量文件条目。
 */
data class DuplicateCandidate(
    val path: String,
    val name: String,
    val parentPath: String,
    val sizeBytes: Long,
    val modifiedAtMillis: Long,
)

/**
 * 已 100% 验证内容完全一致的重复文件组。
 */
data class DetectedDuplicateGroup(
    val sha256Hex: String,
    val singleSizeBytes: Long,
    val candidates: List<DuplicateCandidate>,
)

/**
 * 三段式重复文件检测器（纯 Kotlin，可直接跑 JVM 单测）：
 * 1. 先按文件体积预分组（大小不同绝不可能重复，一分钱 IO 不花）；
 * 2. 同大小的文件只读“头部 4KB + 尾部 4KB”算局部哈希，淘汰 99% 假碰撞；
 * 3. 仅对局部哈希仍然一致的文件做全量 SHA-256 逐字节确认，绝不误删相似但不同的文件。
 */
object DuplicateFileDetector {

    private const val SAMPLE_CHUNK_BYTES = 4096
    private const val STREAM_BUFFER_BYTES = 64 * 1024

    fun detect(candidates: List<DuplicateCandidate>): List<DetectedDuplicateGroup> {
        // 第 1 阶段：忽略 0 字节空文件，按实际大小分组
        val sameSizeGroups = candidates
            .filter { it.sizeBytes > 0L }
            .groupBy { it.sizeBytes }
            .values
            .filter { it.size >= 2 }

        val result = mutableListOf<DetectedDuplicateGroup>()

        for (sizeGroup in sameSizeGroups) {
            // 第 2 阶段：首尾 4KB 局部采样哈希
            val byEdgeHash = sizeGroup.groupBy { candidate ->
                runCatching { computeEdgeHashHex(File(candidate.path)) }.getOrNull()
            }.filterKeys { it != null }

            for (edgeGroup in byEdgeHash.values) {
                if (edgeGroup.size < 2) continue

                // 第 3 阶段：全量 SHA-256 逐字节兜底确认
                val byFullHash = edgeGroup.groupBy { candidate ->
                    runCatching { computeFullSha256Hex(File(candidate.path)) }.getOrNull()
                }.filterKeys { it != null }

                for ((fullHash, exactMatches) in byFullHash) {
                    if (fullHash != null && exactMatches.size >= 2) {
                        result += DetectedDuplicateGroup(
                            sha256Hex = fullHash,
                            singleSizeBytes = exactMatches.first().sizeBytes,
                            candidates = exactMatches.sortedBy { it.modifiedAtMillis },
                        )
                    }
                }
            }
        }

        return result.sortedByDescending { it.singleSizeBytes * (it.candidates.size - 1) }
    }

    private fun computeEdgeHashHex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val length = file.length()
        RandomAccessFile(file, "r").use { raf ->
            if (length <= SAMPLE_CHUNK_BYTES * 2L) {
                val buf = ByteArray(length.toInt())
                raf.readFully(buf)
                digest.update(buf)
            } else {
                val head = ByteArray(SAMPLE_CHUNK_BYTES)
                raf.readFully(head)
                digest.update(head)

                val tail = ByteArray(SAMPLE_CHUNK_BYTES)
                raf.seek(length - SAMPLE_CHUNK_BYTES)
                raf.readFully(tail)
                digest.update(tail)
            }
        }
        return digest.digest().toHex()
    }

    private fun computeFullSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(STREAM_BUFFER_BYTES)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String = joinToString(separator = "") { b ->
        "%02x".format(b.toInt() and 0xFF)
    }
}
