package com.phonespace.core.fake

import com.phonespace.core.contract.AppDeltaItem
import com.phonespace.core.contract.BillTrendPoint
import com.phonespace.core.contract.ManualBillCaptureOutcome
import com.phonespace.core.contract.StorageBillFacade
import com.phonespace.core.contract.StorageBillItem
import com.phonespace.core.contract.StorageBillKind
import com.phonespace.core.contract.StorageBillOverview
import com.phonespace.core.contract.TaskState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 纯 Kotlin 假数据空间变化账单门面：
 * 支持冷启动倒计时、周期中期迷你账单、7 天周期账单、手动对比（含防空拦截）与单条删除。
 */
class FakeStorageBillFacade(
    initialPreset: FakePreset = FakePreset.NORMAL,
) : StorageBillFacade {

    private var currentPreset: FakePreset = initialPreset
    private var currentOverview: StorageBillOverview = buildOverview(initialPreset)
    // 用于在假数据模式下模拟“第一次手动对比有变化 -> 第二次连续点击无变化触发防空拦截”
    private var manualTapInterceptToggle: Boolean = false

    private val _billOverviewState = MutableStateFlow<TaskState<StorageBillOverview>>(
        TaskState.Success(currentOverview)
    )
    override val billOverviewState: StateFlow<TaskState<StorageBillOverview>> = _billOverviewState.asStateFlow()

    fun switchPreset(preset: FakePreset) {
        currentPreset = preset
        manualTapInterceptToggle = false
        currentOverview = buildOverview(preset)
        _billOverviewState.value = TaskState.Success(currentOverview)
    }

    override suspend fun checkAndCaptureSnapshotIfNeeded() {
        _billOverviewState.value = TaskState.Success(currentOverview)
    }

    override suspend fun captureSnapshotNow(): TaskState<ManualBillCaptureOutcome> {
        // 连续第二次点击时模拟“空间无显著变化”，验证防空账单拦截效果
        if (manualTapInterceptToggle) {
            return TaskState.Success(
                ManualBillCaptureOutcome(
                    overview = currentOverview,
                    createdOrUpdatedBill = null,
                    feedbackMessage = "当前与上次记录相比空间几乎无变化（净变化 +1.8 MB），已自动拦截空账单",
                )
            )
        }

        val now = 1_765_550_000_000L
        val manualId = 900L
        val manualBill = StorageBillItem(
            billId = manualId,
            startTimeMillis = now - 3_600_000L,
            endTimeMillis = now,
            periodLabel = "12 月 13 日（同日对比）",
            isMiniBill = false,
            totalDeltaBytes = 420_000_000L,
            mediaPhotoDeltaBytes = 60_000_000L,
            mediaVideoDeltaBytes = 210_000_000L,
            downloadApkDeltaCount = 1,
            headlineConclusion = "手动对比账单（12 月 13 日（同日对比））共多占 420 MB：新增了 210 MB 视频、微信多占了 150 MB。",
            detailBullets = listOf(
                "视频体积增加 210 MB（拍摄或保存的新视频）",
                "微信空间增长 150 MB（当前共占 48.75 GB）",
                "照片图库增加 60 MB",
                "Download 目录新增了 1 个 .apk 安装包",
            ),
            topAppDeltas = listOf(
                AppDeltaItem("com.tencent.mm", "微信", 150_000_000L, 48_750_000_000L),
            ),
            kind = StorageBillKind.MANUAL,
        )

        // 若列表里已存在同日手动账单则覆盖更新，否则插到最前面
        val withoutOldManual = currentOverview.historyBills.filterNot { it.billId == manualId }
        val updatedBills = listOf(manualBill) + withoutOldManual
        currentOverview = currentOverview.copy(
            latestBill = updatedBills.firstOrNull(),
            historyBills = updatedBills,
        )
        manualTapInterceptToggle = true
        _billOverviewState.value = TaskState.Success(currentOverview)
        return TaskState.Success(
            ManualBillCaptureOutcome(
                overview = currentOverview,
                createdOrUpdatedBill = manualBill,
                feedbackMessage = "已生成手动对比账单（净变化 +420 MB）",
            )
        )
    }

    override suspend fun deleteBill(billId: Long): TaskState<StorageBillOverview> {
        val remaining = currentOverview.historyBills.filterNot { it.billId == billId }
        if (billId == 900L) {
            manualTapInterceptToggle = false
        }
        currentOverview = currentOverview.copy(
            latestBill = remaining.firstOrNull(),
            historyBills = remaining,
            trendPoints = currentOverview.trendPoints.filterNot { it.billId == billId },
        )
        _billOverviewState.value = TaskState.Success(currentOverview)
        return TaskState.Success(currentOverview)
    }

    override suspend fun refreshBills() {
        _billOverviewState.value = TaskState.Success(currentOverview)
    }

    private fun buildOverview(preset: FakePreset): StorageBillOverview {
        val now = 1_765_550_000_000L
        val day = 86_400_000L

        return when (preset) {
            // 新装第 1 天场景：还没有账单，显示倒计时与基线已拍好提示
            FakePreset.ALL_DENIED -> StorageBillOverview(
                hasBaseline = true,
                baselineCapturedAtMillis = now - day,
                daysSinceBaseline = 1,
                daysUntilMiniBill = 2,
                latestBill = null,
                historyBills = emptyList(),
                trendPoints = emptyList(),
                daysUntilNextWeeklyBill = 6,
            )

            // 满 3 天周期中期迷你账单场景
            FakePreset.MINI_BILL_3DAYS -> {
                val mini = StorageBillItem(
                    billId = 1L,
                    startTimeMillis = now - 3 * day,
                    endTimeMillis = now,
                    periodLabel = "12 月 10 日 – 12 月 13 日",
                    isMiniBill = true,
                    totalDeltaBytes = 1_950_000_000L,
                    mediaPhotoDeltaBytes = 320_000_000L,
                    mediaVideoDeltaBytes = 680_000_000L,
                    downloadApkDeltaCount = 1,
                    headlineConclusion = "周期中期迷你账单（12 月 10 日 – 12 月 13 日）共多占 1.95 GB：微信多占了 850 MB、新增了 680 MB 视频、下载目录多出 1 个安装包。",
                    detailBullets = listOf(
                        "微信空间增长 850 MB（当前共占 48.6 GB）",
                        "视频体积增加 680 MB（拍摄或保存的新视频）",
                        "照片图库增加 320 MB",
                        "Download 目录新增了 1 个 .apk 安装包",
                    ),
                    topAppDeltas = listOf(
                        AppDeltaItem("com.tencent.mm", "微信", 850_000_000L, 48_600_000_000L),
                        AppDeltaItem("com.ss.android.ugc.aweme", "抖音", 410_000_000L, 8_170_000_000L),
                    ),
                    kind = StorageBillKind.MID_CYCLE_MINI,
                )
                StorageBillOverview(
                    hasBaseline = true,
                    baselineCapturedAtMillis = now - 3 * day,
                    daysSinceBaseline = 3,
                    daysUntilMiniBill = 0,
                    latestBill = mini,
                    historyBills = listOf(mini),
                    trendPoints = listOf(BillTrendPoint(1L, "12/10–12/13", 1_950_000_000L, 183_500_000_000L)),
                    daysUntilNextWeeklyBill = 4,
                )
            }

            // 常规或多周历史趋势场景：同时演示 7 天周期、中期迷你、手动对比三种账单视觉区分
            else -> {
                val manualDemo = StorageBillItem(
                    billId = 4L,
                    startTimeMillis = now - 1 * day,
                    endTimeMillis = now,
                    periodLabel = "12 月 12 日 – 12 月 13 日",
                    isMiniBill = false,
                    totalDeltaBytes = -380_000_000L,
                    mediaPhotoDeltaBytes = -180_000_000L,
                    mediaVideoDeltaBytes = -200_000_000L,
                    downloadApkDeltaCount = 0,
                    headlineConclusion = "手动对比账单（12 月 12 日 – 12 月 13 日）净腾出了 380 MB 宝贵空间！",
                    detailBullets = listOf(
                        "清理或移除了 200 MB 视频",
                        "精简照片释放了 180 MB",
                    ),
                    topAppDeltas = emptyList(),
                    kind = StorageBillKind.MANUAL,
                )
                val week3 = StorageBillItem(
                    billId = 3L,
                    startTimeMillis = now - 7 * day,
                    endTimeMillis = now,
                    periodLabel = "12 月 6 日 – 12 月 13 日",
                    isMiniBill = false,
                    totalDeltaBytes = 4_800_000_000L,
                    mediaPhotoDeltaBytes = 450_000_000L,
                    mediaVideoDeltaBytes = 1_600_000_000L,
                    downloadApkDeltaCount = 3,
                    headlineConclusion = "7 天周期账单（12 月 6 日 – 12 月 13 日）共多占 4.8 GB：微信多占了 2.6 GB、新增了 1.6 GB 视频、下载目录多出 3 个安装包。",
                    detailBullets = listOf(
                        "微信空间增长 2.6 GB（当前共占 48.6 GB）",
                        "视频体积增加 1.6 GB（拍摄或保存的新视频）",
                        "Download 目录新增了 3 个 .apk 安装包",
                    ),
                    topAppDeltas = listOf(
                        AppDeltaItem("com.tencent.mm", "微信", 2_600_000_000L, 48_600_000_000L),
                        AppDeltaItem("tv.danmaku.bili", "哔哩哔哩", 720_000_000L, 7_440_000_000L),
                    ),
                    kind = StorageBillKind.WEEKLY_CYCLE,
                )
                val midMini = StorageBillItem(
                    billId = 2L,
                    startTimeMillis = now - 7 * day,
                    endTimeMillis = now - 4 * day,
                    periodLabel = "12 月 6 日 – 12 月 9 日",
                    isMiniBill = true,
                    totalDeltaBytes = 1_900_000_000L,
                    mediaPhotoDeltaBytes = 240_000_000L,
                    mediaVideoDeltaBytes = 750_000_000L,
                    downloadApkDeltaCount = 1,
                    headlineConclusion = "周期中期迷你账单（12 月 6 日 – 12 月 9 日）共多占 1.9 GB：微信多占了 900 MB、新增了 750 MB 视频。",
                    detailBullets = listOf(
                        "微信空间增长 900 MB",
                        "视频体积增加 750 MB（拍摄或保存的新视频）",
                        "Download 目录新增了 1 个 .apk 安装包",
                    ),
                    topAppDeltas = listOf(AppDeltaItem("com.tencent.mm", "微信", 900_000_000L, 46_900_000_000L)),
                    kind = StorageBillKind.MID_CYCLE_MINI,
                )
                val week1 = StorageBillItem(
                    billId = 1L,
                    startTimeMillis = now - 14 * day,
                    endTimeMillis = now - 7 * day,
                    periodLabel = "11 月 29 日 – 12 月 6 日",
                    isMiniBill = false,
                    totalDeltaBytes = -1_400_000_000L,
                    mediaPhotoDeltaBytes = -600_000_000L,
                    mediaVideoDeltaBytes = -900_000_000L,
                    downloadApkDeltaCount = -2,
                    headlineConclusion = "7 天周期账单（11 月 29 日 – 12 月 6 日）净腾出了 1.4 GB 宝贵空间！",
                    detailBullets = listOf(
                        "清理或移除了 900 MB 视频",
                        "精简照片释放了 600 MB",
                        "从下载目录清掉了 2 个安装包",
                    ),
                    topAppDeltas = emptyList(),
                    kind = StorageBillKind.WEEKLY_CYCLE,
                )
                StorageBillOverview(
                    hasBaseline = true,
                    baselineCapturedAtMillis = now - 14 * day,
                    daysSinceBaseline = 14,
                    daysUntilMiniBill = 0,
                    latestBill = manualDemo,
                    historyBills = listOf(manualDemo, week3, midMini, week1),
                    trendPoints = listOf(
                        BillTrendPoint(1L, "11/29–12/6", -1_400_000_000L, 178_700_000_000L),
                        BillTrendPoint(3L, "12/6–12/13", 4_800_000_000L, 183_500_000_000L),
                    ),
                    daysUntilNextWeeklyBill = 7,
                )
            }
        }
    }
}
