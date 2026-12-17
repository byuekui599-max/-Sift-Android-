package com.phonespace.core.contract

/**
 * 空间账单类型：用于严格区分系统自动生成的周期账单与用户手动触发的对比账单。
 */
enum class StorageBillKind {
    /** 完整 7 天周期自动账单 */
    WEEKLY_CYCLE,

    /** 每个 7 天周期内，距周期起点满 3 天自动生成的中期迷你账单 */
    MID_CYCLE_MINI,

    /** 用户手动点击生成的即时对比账单 */
    MANUAL,
}

/**
 * 单个 App 在账单周期内的空间增减明细。
 */
data class AppDeltaItem(
    val packageName: String,
    val appName: String,
    val deltaBytes: Long,
    val currentTotalBytes: Long,
)

/**
 * 空间变化账单条目（按相邻两次轻量快照的实际时间段计算，不硬凑整一周）。
 *
 * @property billId 账单编号
 * @property startTimeMillis 起始快照时间戳
 * @property endTimeMillis 结束快照时间戳
 * @property periodLabel 格式化后的日期区间（如 "12 月 1 日 – 12 月 9 日"）
 * @property isMiniBill 是否为安装满 3 天后生成的首份“迷你账单”
 * @property totalDeltaBytes 本期已用总空间变化量（正值表示多占，负值表示净腾出）
 * @property mediaPhotoDeltaBytes 新增照片占用变化
 * @property mediaVideoDeltaBytes 新增视频占用变化
 * @property downloadApkDeltaCount Download 新增 APK 安装包数量
 * @property headlineConclusion “人话账单”一句话总评
 * @property detailBullets 人话拆解要点列表
 * @property topAppDeltas 涨幅最大的前几个 App
 * @property kind 账单类型（7 天周期 / 中期迷你 / 手动对比）
 */
data class StorageBillItem(
    val billId: Long,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val periodLabel: String,
    val isMiniBill: Boolean,
    val totalDeltaBytes: Long,
    val mediaPhotoDeltaBytes: Long,
    val mediaVideoDeltaBytes: Long,
    val downloadApkDeltaCount: Int,
    val headlineConclusion: String,
    val detailBullets: List<String>,
    val topAppDeltas: List<AppDeltaItem>,
    // 默认值兼容已有代码：如果是迷你账单则归为 MID_CYCLE_MINI，否则归为 WEEKLY_CYCLE
    val kind: StorageBillKind = if (isMiniBill) StorageBillKind.MID_CYCLE_MINI else StorageBillKind.WEEKLY_CYCLE,
)

/**
 * 历史账单趋势点，用于绘制周期变化对比。
 */
data class BillTrendPoint(
    val billId: Long,
    val label: String,
    val totalDeltaBytes: Long,
    val usedBytesAtEnd: Long,
)

/**
 * 空间账单模块总览：含新装冷启动倒计时（满 3 天出迷你账单）与历史账单趋势。
 */
data class StorageBillOverview(
    val hasBaseline: Boolean,
    val baselineCapturedAtMillis: Long?,
    val daysSinceBaseline: Int,
    val daysUntilMiniBill: Int,
    val latestBill: StorageBillItem?,
    val historyBills: List<StorageBillItem>,
    val trendPoints: List<BillTrendPoint>,
    // 距离下一次完整 7 天周期账单还剩几天（提供默认值以兼容旧调用）
    val daysUntilNextWeeklyBill: Int = 0,
)

/**
 * 手动点击生成对比账单的结果包装：
 * - overview：操作后的最新账单总览；
 * - createdOrUpdatedBill：如果确实生成或更新了手动账单则非空；如果因无显著变化被防空拦截则为 null；
 * - feedbackMessage：直接展示给用户的明确中文提示（例如拦截原因或更新结果）。
 */
data class ManualBillCaptureOutcome(
    val overview: StorageBillOverview,
    val createdOrUpdatedBill: StorageBillItem?,
    val feedbackMessage: String,
)
