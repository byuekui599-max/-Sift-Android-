package com.phonespace.core.impl.swipe

import com.phonespace.core.contract.PhotoIssueTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校验本地相册废片识别数学核心：dHash 汉明距离、模糊检测防纯色误判与相似图聚类推荐。
 */
class PhotoFeatureMathTest {

    @Test
    fun `dHash and hammingDistance distinguish identical and inverted gradients`() {
        // 从左到右亮度递增的 9x8 灰度矩阵 -> 相邻左<右，dHash 全 0
        val asc = IntArray(72) { idx -> (idx % 9) * 20 }
        // 从左到右亮度递减 -> 相邻左>右，dHash 全 1（64位全置位）
        val desc = IntArray(72) { idx -> (8 - (idx % 9)) * 20 }

        val h1 = PhotoFeatureMath.computeDHash64(asc)
        val h2 = PhotoFeatureMath.computeDHash64(desc)
        assertEquals(0, PhotoFeatureMath.hammingDistance(h1, h1))
        assertEquals(64, PhotoFeatureMath.hammingDistance(h1, h2))
    }

    @Test
    fun `blur check protects low-texture uniform images while catching genuine blur`() {
        // 纯白纸/纯蓝天：拉普拉斯方差极低但亮度标准差也很低 -> 不误判为模糊废片
        assertFalse(PhotoFeatureMath.isLikelyBlurry(laplacianVar = 10f, lumaStdDev = 5f))
        // 有明暗层次的画面但边缘极其肉（方差低） -> 判定为模糊废片
        assertTrue(PhotoFeatureMath.isLikelyBlurry(laplacianVar = 40f, lumaStdDev = 35f))
        // 锐利正常照片
        assertFalse(PhotoFeatureMath.isLikelyBlurry(laplacianVar = 220f, lumaStdDev = 45f))
    }

    @Test
    fun `clusterAndClassify picks sharpest photo as recommended keep in burst group`() {
        val inputs = listOf(
            PhotoClusteringInput(1L, 1_000_000L, dHash = 0b1111L, blurScore = 90f, lumaStdDev = 40f, isScreenshot = false),
            PhotoClusteringInput(2L, 1_003_000L, dHash = 0b1110L, blurScore = 260f, lumaStdDev = 42f, isScreenshot = false),
            PhotoClusteringInput(3L, 1_500_000L, dHash = -1L, blurScore = 25f, lumaStdDev = 38f, isScreenshot = false),
            PhotoClusteringInput(4L, 1_600_000L, dHash = 0L, blurScore = 200f, lumaStdDev = 40f, isScreenshot = true),
        )

        val output = PhotoFeatureMath.clusterAndClassify(inputs)
        assertEquals(PhotoIssueTag.BURST_SIMILAR, output[1L]?.issueTag)
        assertFalse(output[1L]!!.isRecommendedKeep)
        assertEquals(PhotoIssueTag.BURST_SIMILAR, output[2L]?.issueTag)
        assertTrue(output[2L]!!.isRecommendedKeep) // 第 2 张最清晰，被推荐保留

        assertEquals(PhotoIssueTag.BLURRY, output[3L]?.issueTag)
        assertEquals(PhotoIssueTag.SCREENSHOT, output[4L]?.issueTag)
    }
}
