package com.phonespace.core.impl.bills

import com.phonespace.core.contract.StorageBillKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * 校验人话空间账单翻译引擎：
 * - 实际跨月日期区间；
 * - 7 天周期账单、周期中期迷你账单、手动对比账单三类前缀；
 * - 防空账单判定 hasMeaningfulChange（微弱波动拦截 vs 显著变化放行）。
 */
class BillNarrativeEngineTest {

    @Test
    fun `generates readable mid-cycle mini bill across actual timestamps`() {
        val cal = Calendar.getInstance(TimeZone.getDefault())
        cal.set(2026, Calendar.DECEMBER, 1, 10, 0, 0)
        val startMs = cal.timeInMillis
        cal.set(2026, Calendar.DECEMBER, 4, 15, 0, 0)
        val endMs = cal.timeInMillis

        val start = BillSnapshotInput(
            snapshotId = 1L,
            capturedAtMillis = startMs,
            isBaseline = true,
            usedBytes = 100_000_000_000L,
            mediaPhotoBytes = 10_000_000_000L,
            mediaVideoBytes = 20_000_000_000L,
            downloadBytes = 1_000_000_000L,
            apkCountInDownload = 1,
            apps = listOf(
                BillSnapshotAppInput("com.tencent.mm", "微信", 40_000_000_000L),
            ),
        )
        val end = BillSnapshotInput(
            snapshotId = 2L,
            capturedAtMillis = endMs,
            isBaseline = false,
            usedBytes = 104_800_000_000L,
            mediaPhotoBytes = 10_200_000_000L,
            mediaVideoBytes = 21_600_000_000L,
            downloadBytes = 1_800_000_000L,
            apkCountInDownload = 4,
            apps = listOf(
                BillSnapshotAppInput("com.tencent.mm", "微信", 42_600_000_000L),
            ),
        )

        val bill = BillNarrativeEngine.generateBill(
            billId = 10L,
            start = start,
            end = end,
            billKind = StorageBillKind.MID_CYCLE_MINI,
        )

        assertTrue(bill.isMiniBill)
        assertEquals(StorageBillKind.MID_CYCLE_MINI, bill.kind)
        assertEquals("12 月 1 日 – 12 月 4 日", bill.periodLabel)
        assertEquals(4_800_000_000L, bill.totalDeltaBytes)
        assertEquals(3, bill.downloadApkDeltaCount)
        assertTrue(bill.headlineConclusion.contains("周期中期迷你账单"))
        assertTrue(bill.headlineConclusion.contains("4.8 GB"))
        assertTrue(bill.headlineConclusion.contains("微信"))
        assertTrue(bill.headlineConclusion.contains("1.6 GB 视频"))
        assertTrue(bill.headlineConclusion.contains("3 个安装包"))
    }

    @Test
    fun `generates weekly cycle and manual bill prefixes distinctly`() {
        val start = BillSnapshotInput(1L, 1_765_000_000_000L, false, 150_000_000_000L, 20_000_000_000L, 30_000_000_000L, 0L, 3, emptyList())
        val end = BillSnapshotInput(2L, 1_765_500_000_000L, false, 146_500_000_000L, 19_000_000_000L, 27_500_000_000L, 0L, 1, emptyList())

        val weekly = BillNarrativeEngine.generateBill(2L, start, end, billKind = StorageBillKind.WEEKLY_CYCLE)
        assertFalse(weekly.isMiniBill)
        assertEquals(StorageBillKind.WEEKLY_CYCLE, weekly.kind)
        assertEquals(-3_500_000_000L, weekly.totalDeltaBytes)
        assertTrue(weekly.headlineConclusion.contains("7 天周期账单"))
        assertTrue(weekly.headlineConclusion.contains("净腾出了 3.5 GB"))

        val manual = BillNarrativeEngine.generateBill(3L, start, end, billKind = StorageBillKind.MANUAL)
        assertFalse(manual.isMiniBill)
        assertEquals(StorageBillKind.MANUAL, manual.kind)
        assertTrue(manual.headlineConclusion.contains("手动对比账单"))
    }

    @Test
    fun `hasMeaningfulChange blocks tiny noise and allows real storage changes`() {
        val base = BillSnapshotInput(
            snapshotId = 1L,
            capturedAtMillis = 1_765_000_000_000L,
            isBaseline = true,
            usedBytes = 100_000_000_000L,
            mediaPhotoBytes = 10_000_000_000L,
            mediaVideoBytes = 20_000_000_000L,
            downloadBytes = 500_000_000L,
            apkCountInDownload = 2,
            apps = listOf(BillSnapshotAppInput("com.tencent.mm", "微信", 40_000_000_000L)),
        )

        // 总空间仅涨 2MB、微信仅涨 1MB，无新安装包：属于微弱波动，必须拦截空账单
        val tinyNoise = base.copy(
            snapshotId = 2L,
            capturedAtMillis = base.capturedAtMillis + 60_000L,
            usedBytes = base.usedBytes + 2_000_000L,
            apps = listOf(BillSnapshotAppInput("com.tencent.mm", "微信", 40_001_000_000L)),
        )
        assertFalse(BillNarrativeEngine.hasMeaningfulChange(base, tinyNoise))

        // 单个 App 体积增长超过 5MB（例如微信涨了 8MB）：即使总空间未到 10MB 也允许出账
        val appGrown = base.copy(
            snapshotId = 3L,
            usedBytes = base.usedBytes + 8_000_000L,
            apps = listOf(BillSnapshotAppInput("com.tencent.mm", "微信", 40_008_000_000L)),
        )
        assertTrue(BillNarrativeEngine.hasMeaningfulChange(base, appGrown))

        // 下载目录 APK 安装包数量发生变化：允许出账
        val apkChanged = base.copy(
            snapshotId = 4L,
            apkCountInDownload = 3,
        )
        assertTrue(BillNarrativeEngine.hasMeaningfulChange(base, apkChanged))
    }
}
