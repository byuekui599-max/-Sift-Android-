package com.phonespace.core.contract

import kotlinx.coroutines.flow.StateFlow

/**
 * 每周空间变化账单与轻量快照采集门面接口。
 */
interface StorageBillFacade {
    /** 持续观察当前账单状态（包含冷启动基线倒计时与历史账单） */
    val billOverviewState: StateFlow<TaskState<StorageBillOverview>>

    /**
     * 前台打开或后台定时触发：
     * - 首次安装自动拍下基线快照（作为首个 7 天周期锚点）；
     * - 每个 7 天周期内，距周期起点满 3 天自动产出 1 份“周期中期迷你账单”；
     * - 距周期起点满 7 天自动拍下新的周期锚点快照，产出完整的 7 天周期账单（不被中期迷你或手动账单截断）。
     */
    suspend fun checkAndCaptureSnapshotIfNeeded()

    /**
     * 手动点击生成即时对比账单：
     * - 若与对比起点相比空间几乎无变化，则直接拦截不落库，避免产生无用空账单；
     * - 若当天已经存在手动对比账单且又有新变化，则覆盖更新当天那条手动账单，避免同日刷屏。
     */
    suspend fun captureSnapshotNow(): TaskState<ManualBillCaptureOutcome>

    /**
     * 删除指定编号的历史账单（同时安全清理不再被引用的手动孤立快照，绝不破坏 7 天周期锚点）。
     */
    suspend fun deleteBill(billId: Long): TaskState<StorageBillOverview>

    /** 从本地数据库重新加载已有快照与账单记录 */
    suspend fun refreshBills()
}
