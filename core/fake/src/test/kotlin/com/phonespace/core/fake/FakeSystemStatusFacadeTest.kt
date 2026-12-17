package com.phonespace.core.fake

import com.phonespace.core.contract.PermissionState
import com.phonespace.core.contract.SystemActionKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验证假数据系统状态门面可脱离 Android 设备独立模拟授权流转。
 */
class FakeSystemStatusFacadeTest {

    @Test
    fun `simulates granting denied permissions through voucher flow`() = runBlocking {
        val facade = FakeSystemStatusFacade(FakePreset.ALL_DENIED)
        assertFalse(facade.permissionsState.value.hasCoreScanPermissions)

        val action1 = facade.createPermissionRequestAction(SystemActionKind.REQUEST_ALL_FILES_ACCESS)
        facade.onSystemActionResult(action1.id, granted = true)
        assertEquals(PermissionState.GRANTED, facade.permissionsState.value.allFilesAccess)

        val action2 = facade.createPermissionRequestAction(SystemActionKind.REQUEST_USAGE_STATS)
        facade.onSystemActionResult(action2.id, granted = true)
        assertTrue(facade.permissionsState.value.hasCoreScanPermissions)

        val report = facade.getOfflinePrivacyReport()
        assertFalse(report.hasInternetPermission)
    }
}
