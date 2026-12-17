package com.phonespace.core.impl.reconcile

import com.phonespace.core.contract.AccuracyLevel
import com.phonespace.core.contract.ScanStage
import com.phonespace.core.contract.StorageFileCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验证全盘对账核心算法：共享 UID 去重、缓存防重复计算、负数保护与未授权口径标注。
 */
class ReconciliationCalculatorTest {

    @Test
    fun `compute deduplicates shared UID stats and prevents negative private data`() {
        // 两个包共用 UID 1000（如系统设置与系统界面），总账里 UID 1000 只能算一次
        val uidStats = listOf(
            RawUidStat(uid = 1000, appBytes = 200L, dataBytes = 500L, cacheBytes = 100L),
            RawUidStat(uid = 1000, appBytes = 200L, dataBytes = 500L, cacheBytes = 100L),
            // 极端异常 ROM 场景：cacheBytes > dataBytes，私有数据必须钳制为 0
            RawUidStat(uid = 10200, appBytes = 300L, dataBytes = 100L, cacheBytes = 150L),
        )
        val pkgStats = listOf(
            RawPackageStat("com.android.settings", "设置", 1000, 200L, 500L, 100L, isSystemApp = true),
            RawPackageStat("com.android.systemui", "桌面", 1000, 200L, 500L, 100L, isSystemApp = true),
            RawPackageStat("com.example.weird", "异常缓存软件", 10200, 300L, 100L, 150L, isSystemApp = false),
        )
        val categories = listOf(
            CategoryTotal(StorageFileCategory.IMAGE, sizeBytes = 400L, fileCount = 2),
            CategoryTotal(StorageFileCategory.TRASHED, sizeBytes = 50L, fileCount = 1),
        )

        val result = ReconciliationCalculator.compute(
            totalBytes = 2_100L,
            freeBytes = 500L,
            hasUsageStatsPermission = true,
            uidStats = uidStats,
            packageStats = pkgStats,
            categoryTotals = categories,
            scanStage = ScanStage.CALIBRATED,
            scannedFileCount = 3,
            rootDirectoryPath = "/storage/emulated/0",
            scanGeneration = 99L,
            lastCalibratedAtMillis = 123456L,
        )

        // UID 1000 总计 = 200 + (500-100) + 100 = 700
        // UID 10200 总计 = 300 + max(0, 100-150) + 150 = 450
        // 去重后应用总空间 = 700 + 450 = 1150（绝不是 700 + 700 + 450 = 1850）
        assertEquals(1150L, result.snapshot.reconciliation.appsTotalBytes)
        assertEquals(2, result.appSummary.distinctUidCount)
        assertEquals(3, result.appSummary.totalAppCount)

        // 单包列表仍能显示正确共享包数及非负私有数据
        val weirdItem = result.appItems.first { it.packageName == "com.example.weird" }
        assertEquals(0L, weirdItem.privateDataBytes)
        val settingsItem = result.appItems.first { it.packageName == "com.android.settings" }
        assertEquals(2, settingsItem.sharedUidPackageCount)

        // 总账平衡验证：used=1600, apps=1150, public=400, trashed=50 => systemAndOther = 0
        assertEquals(0L, result.snapshot.reconciliation.systemAndOtherBytes)
        assertFalse(result.snapshot.reconciliation.isPartitionOnlyEstimate)
        assertEquals(AccuracyLevel.EXACT, result.snapshot.reconciliation.overallAccuracy)
    }

    @Test
    fun `compute clamps negative discrepancy to zero and marks partition estimate when usage permission denied`() {
        val result = ReconciliationCalculator.compute(
            totalBytes = 1_000L,
            freeBytes = 800L, // used = 200
            hasUsageStatsPermission = false,
            uidStats = emptyList(),
            packageStats = emptyList(),
            categoryTotals = listOf(CategoryTotal(StorageFileCategory.VIDEO, 300L, 1)),
            scanStage = ScanStage.QUICK_MEDIASTORE,
            scannedFileCount = 1,
            rootDirectoryPath = "/storage/emulated/0",
            scanGeneration = 0L,
            lastCalibratedAtMillis = null,
        )

        assertTrue(result.snapshot.reconciliation.isPartitionOnlyEstimate)
        assertEquals(AccuracyLevel.ESTIMATED, result.snapshot.reconciliation.overallAccuracy)
        assertEquals(0L, result.snapshot.reconciliation.systemAndOtherBytes)
        assertEquals(-100L, result.rawSystemDiscrepancyBytes)
    }
}
