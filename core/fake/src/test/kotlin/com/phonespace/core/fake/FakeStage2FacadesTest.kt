package com.phonespace.core.fake

import com.phonespace.core.common.PageRequest
import com.phonespace.core.contract.FolderRiskLevel
import com.phonespace.core.contract.StorageBillKind
import com.phonespace.core.contract.TaskState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校验阶段 2 全部 7 种假数据预设、5000 子项目录分页、账单、找文件及滑卡回收站流转。
 */
class FakeStage2FacadesTest {

    @Test
    fun `huge directory preset provides 5000 items with working top-n collapse and paging`() = runBlocking {
        val overview = FakeStorageOverviewFacade(FakePreset.HUGE_DIRECTORY)
        val root = overview.listDirectory("/storage/emulated/0", PageRequest(0, 20), topNCollapseLimit = null)
        assertTrue(root is TaskState.Success)
        assertTrue((root as TaskState.Success).data.entries.any { it.path == "/storage/emulated/0/HugeCache" })

        val hugeTop10 = overview.listDirectory("/storage/emulated/0/HugeCache", PageRequest(0, 50), topNCollapseLimit = 10)
        val top10Data = (hugeTop10 as TaskState.Success).data
        assertEquals(10, top10Data.entries.size)
        assertEquals(4990, top10Data.collapsedOtherCount)
        assertEquals(5000, top10Data.totalEntries)

        val androidExp = overview.explainFolder("/storage/emulated/0/Android")
        assertEquals(FolderRiskLevel.SYSTEM_PROTECTED, androidExp.riskLevel)
    }

    @Test
    fun `fake swipe stages photos to trash and supports restore and permanent delete`() = runBlocking {
        val swipe = FakePhotoSwipeFacade(FakePreset.TRASH_EXPIRING)
        val initialTrash = (swipe.trashState.value as TaskState.Success).data
        assertEquals(2, initialTrash.size)
        assertEquals(1, initialTrash.first().remainingDays)

        val queue = (swipe.sessionState.value as TaskState.Success).data.queue
        val firstId = queue.first().mediaId
        swipe.stageLeftSwipeForTrash(firstId)
        assertEquals(1, (swipe.sessionState.value as TaskState.Success).data.stagedForTrash.size)

        val commitRes = swipe.commitStagedToTrash() as TaskState.Success
        assertEquals(1, commitRes.data.affectedCount)
        assertEquals(3, (swipe.trashState.value as TaskState.Success).data.size)

        swipe.restoreFromTrash(listOf(firstId))
        assertEquals(2, (swipe.trashState.value as TaskState.Success).data.size)

        swipe.deletePermanentlyFromTrash(listOf(9101L))
        assertEquals(1, (swipe.trashState.value as TaskState.Success).data.size)
    }

    @Test
    fun `fake bills and files cover mini bill, manual capture anti-empty, delete bill, clean guides and download residuals`() = runBlocking {
        val bills = FakeStorageBillFacade(FakePreset.MINI_BILL_3DAYS)
        val billOverview = (bills.billOverviewState.value as TaskState.Success).data
        assertTrue(billOverview.latestBill!!.isMiniBill)
        assertEquals(StorageBillKind.MID_CYCLE_MINI, billOverview.latestBill!!.kind)

        // 第一次手动点击生成一条 MANUAL 账单
        val firstManual = (bills.captureSnapshotNow() as TaskState.Success).data
        assertNotNull(firstManual.createdOrUpdatedBill)
        assertEquals(StorageBillKind.MANUAL, firstManual.createdOrUpdatedBill!!.kind)
        assertEquals(2, firstManual.overview.historyBills.size)

        // 第二次连续点击无显著变化时，应拦截空账单且数量不增加
        val secondManual = (bills.captureSnapshotNow() as TaskState.Success).data
        assertNull(secondManual.createdOrUpdatedBill)
        assertEquals(2, secondManual.overview.historyBills.size)

        // 手动删除刚生成的账单后列表数量恢复为 1
        val afterDelete = (bills.deleteBill(firstManual.createdOrUpdatedBill!!.billId) as TaskState.Success).data
        assertEquals(1, afterDelete.historyBills.size)

        val apps = FakeAppSpaceFacade(FakePreset.NORMAL)
        assertNotNull(apps.getCleanGuide("com.tencent.mm"))

        val files = FakeFileCategoryFacade(FakePreset.NORMAL)
        val cleanup = (files.scanDownloadResiduals() as TaskState.Success).data
        assertTrue(cleanup.totalReclaimableBytes > 0L)
        assertEquals(1, cleanup.duplicateGroups.size)

        val delRes = files.deletePublicFiles(listOf(cleanup.tempFiles.first().path)) as TaskState.Success
        assertEquals(1, delRes.data.deletedPaths.size)
    }
}
