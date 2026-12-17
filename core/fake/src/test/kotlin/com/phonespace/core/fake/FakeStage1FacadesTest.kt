package com.phonespace.core.fake

import com.phonespace.core.common.PageRequest
import com.phonespace.core.contract.AppSortBy
import com.phonespace.core.contract.TaskState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验证阶段 1 假数据工厂的目录折叠、下钻及共享 UID 去重行为。
 */
class FakeStage1FacadesTest {

    @Test
    fun `fake overview supports top-n collapse and directory drilldown`() = runBlocking {
        val overview = FakeStorageOverviewFacade(FakePreset.NORMAL)
        val rootTop3 = overview.listDirectory("/storage/emulated/0", PageRequest(0, 30), topNCollapseLimit = 3)
        assertTrue(rootTop3 is TaskState.Success)
        val listing = (rootTop3 as TaskState.Success).data
        assertEquals(3, listing.entries.size)
        assertTrue(listing.collapsedOtherCount > 0)
        assertTrue(listing.collapsedOtherBytes > 0L)

        val dcim = overview.listDirectory("/storage/emulated/0/DCIM", PageRequest(0, 30))
        assertTrue(dcim is TaskState.Success)
        val dcimData = (dcim as TaskState.Success).data
        assertEquals(2, dcimData.breadcrumbs.size)
        assertEquals("DCIM", dcimData.breadcrumbs.last().name)
    }

    @Test
    fun `fake app space deduplicates shared UID in summary while listing both packages`() = runBlocking {
        val apps = FakeAppSpaceFacade(FakePreset.NORMAL)
        val summary = (apps.summaryState.value as TaskState.Success).data
        assertTrue(summary.totalAppCount > summary.distinctUidCount)

        val systemIncluded = apps.listApps(includeSystemApps = true, sortBy = AppSortBy.TOTAL_DESC)
        assertTrue(systemIncluded is TaskState.Success)
        val list = (systemIncluded as TaskState.Success).data.items
        assertTrue(list.any { it.sharedUidPackageCount > 1 })

        val searchResult = apps.listApps(query = "微信")
        assertEquals(1, (searchResult as TaskState.Success).data.totalCount)
    }
}
