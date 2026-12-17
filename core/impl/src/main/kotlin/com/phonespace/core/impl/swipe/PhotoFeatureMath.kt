package com.phonespace.core.impl.swipe

import com.phonespace.core.contract.PhotoIssueTag
import kotlin.math.sqrt

/**
 * 参与相似图聚类与最佳推荐判定的轻量特征条目（纯 Kotlin，可直接跑 JVM 单测）。
 */
data class PhotoClusteringInput(
    val mediaId: Long,
    val takenAtMillis: Long,
    val dHash: Long,
    val blurScore: Float,
    val lumaStdDev: Float,
    val isScreenshot: Boolean,
)

/**
 * 聚类打标输出结果。
 */
data class PhotoClusteringResult(
    val issueTag: PhotoIssueTag,
    val clusterId: String?,
    val isRecommendedKeep: Boolean,
)

/**
 * 本地相册废片识别数学核心（纯 Kotlin）：
 * 1. 9×8 灰度图计算 64-bit 差异哈希（dHash）与汉明距离；
 * 2. 256px 灰度图计算拉普拉斯方差（Laplacian Variance）评估清晰度；
 * 3. 增加亮度标准差（Luma StdDev）保护，防止把纯蓝天空、白纸、极简留白误判成“糊片”；
 * 4. 60 秒时间窗 + dHash 汉明距离聚类连拍/高度相似照片，自动标出最清晰的一张推荐保留。
 */
object PhotoFeatureMath {

    private const val SIMILAR_TIME_WINDOW_MILLIS = 60_000L
    private const val DHASH_HAMMING_THRESHOLD = 6
    private const val MIN_LUMA_STD_FOR_BLUR_CHECK = 18f
    private const val BLUR_LAPLACIAN_THRESHOLD = 85f

    /**
     * 基于 9×8 灰度像素数组（长度至少 72）计算 64 位水平梯度哈希。
     * 每行 9 个像素比较 8 次相邻亮度，共 8 行 × 8 位 = 64 位。
     */
    fun computeDHash64(gray9x8: IntArray): Long {
        require(gray9x8.size >= 72) { "计算 9x8 dHash 至少需要 72 个灰度像素，当前: ${gray9x8.size}" }
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            val rowOffset = y * 9
            for (x in 0 until 8) {
                if (gray9x8[rowOffset + x] > gray9x8[rowOffset + x + 1]) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        return hash
    }

    /**
     * 计算两个 64 位 dHash 的汉明距离（不同比特位数，越小越相似）。
     */
    fun hammingDistance(a: Long, b: Long): Int {
        return java.lang.Long.bitCount(a xor b)
    }

    /**
     * 计算灰度图像素亮度标准差，用来识别大面积纯色/白纸/夜空等低纹理画面。
     */
    fun computeLumaStdDev(gray: IntArray): Float {
        if (gray.isEmpty()) return 0f
        var sum = 0.0
        for (v in gray) {
            sum += v
        }
        val mean = sum / gray.size
        var sqSum = 0.0
        for (v in gray) {
            val diff = v - mean
            sqSum += diff * diff
        }
        return sqrt(sqSum / gray.size).toFloat()
    }

    /**
     * 计算标准 3×3 拉普拉斯卷积响应方差，数值越大说明边缘越锐利、越清晰。
     */
    fun computeLaplacianVariance(gray: IntArray, width: Int, height: Int): Float {
        if (width < 3 || height < 3 || gray.size < width * height) return 0f
        val count = (width - 2) * (height - 2)
        val responses = DoubleArray(count)
        var idx = 0
        var sum = 0.0

        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val center = gray[row + x]
                val lap = (
                    gray[row - width + x] +
                        gray[row + width + x] +
                        gray[row + x - 1] +
                        gray[row + x + 1] -
                        4 * center
                    ).toDouble()
                responses[idx++] = lap
                sum += lap
            }
        }

        val mean = sum / count
        var varianceSum = 0.0
        for (r in responses) {
            val d = r - mean
            varianceSum += d * d
        }
        return (varianceSum / count).toFloat()
    }

    /**
     * 综合纹理强度与拉普拉斯方差判断是否为模糊废片。
     */
    fun isLikelyBlurry(laplacianVar: Float, lumaStdDev: Float): Boolean {
        if (lumaStdDev < MIN_LUMA_STD_FOR_BLUR_CHECK) {
            // 纯色背景、蓝天、纯白文档留白纹理极少，不适合直接判成模糊废片
            return false
        }
        return laplacianVar < BLUR_LAPLACIAN_THRESHOLD
    }

    /**
     * 对一组近期照片做相似聚类与废片打标：返回 mediaId -> 判定结果映射。
     */
    fun clusterAndClassify(items: List<PhotoClusteringInput>): Map<Long, PhotoClusteringResult> {
        val result = HashMap<Long, PhotoClusteringResult>(items.size)
        val nonScreenshots = mutableListOf<PhotoClusteringInput>()

        for (item in items) {
            if (item.isScreenshot) {
                result[item.mediaId] = PhotoClusteringResult(
                    issueTag = PhotoIssueTag.SCREENSHOT,
                    clusterId = null,
                    isRecommendedKeep = false,
                )
            } else {
                nonScreenshots += item
            }
        }

        // 先按拍摄时间升序，用 60 秒窗口切片再在窗口内做 dHash 连通聚类
        val sorted = nonScreenshots.sortedBy { it.takenAtMillis }
        var groupSeq = 0
        var idx = 0

        while (idx < sorted.size) {
            val anchor = sorted[idx]
            val windowItems = mutableListOf(anchor)
            var scan = idx + 1
            while (scan < sorted.size && (sorted[scan].takenAtMillis - anchor.takenAtMillis) <= SIMILAR_TIME_WINDOW_MILLIS) {
                windowItems += sorted[scan]
                scan++
            }

            // 在时间窗口内用贪心单链把与组首 dHash 距离 <= 阈值的照片聚为同组
            val assigned = BooleanArray(windowItems.size)
            for (i in windowItems.indices) {
                if (assigned[i]) continue
                val seed = windowItems[i]
                val cluster = mutableListOf(seed)
                assigned[i] = true

                for (j in i + 1 until windowItems.size) {
                    if (assigned[j]) continue
                    if (hammingDistance(seed.dHash, windowItems[j].dHash) <= DHASH_HAMMING_THRESHOLD) {
                        cluster += windowItems[j]
                        assigned[j] = true
                    }
                }

                if (cluster.size >= 2) {
                    groupSeq++
                    val clusterId = "cluster_$groupSeq"
                    // 同一组连拍/相似图里，挑最清晰（blurScore 最大）的一张打“推荐保留”
                    val bestMediaId = cluster.maxByOrNull { it.blurScore }?.mediaId
                    for (member in cluster) {
                        result[member.mediaId] = PhotoClusteringResult(
                            issueTag = PhotoIssueTag.BURST_SIMILAR,
                            clusterId = clusterId,
                            isRecommendedKeep = member.mediaId == bestMediaId,
                        )
                    }
                } else {
                    val single = seed
                    val blurry = isLikelyBlurry(single.blurScore, single.lumaStdDev)
                    result[single.mediaId] = PhotoClusteringResult(
                        issueTag = if (blurry) PhotoIssueTag.BLURRY else PhotoIssueTag.NORMAL,
                        clusterId = null,
                        isRecommendedKeep = false,
                    )
                }
            }

            idx = scan
        }

        return result
    }
}
