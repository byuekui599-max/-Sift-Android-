package com.phonespace.core.fake

import com.phonespace.core.common.PageRequest
import com.phonespace.core.common.PageResult
import com.phonespace.core.contract.AppCleanGuide
import com.phonespace.core.contract.AppSortBy
import com.phonespace.core.contract.AppSpaceFacade
import com.phonespace.core.contract.AppSpaceItem
import com.phonespace.core.contract.AppSpaceSummary
import com.phonespace.core.contract.PendingSystemAction
import com.phonespace.core.contract.SystemActionKind
import com.phonespace.core.contract.TaskState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 纯 Kotlin 假数据 App 空间透视门面：包含共享 UID 系统组件测试样例。
 */
class FakeAppSpaceFacade(
    initialPreset: FakePreset = FakePreset.NORMAL,
) : AppSpaceFacade {

    private var currentPreset: FakePreset = initialPreset
    private val sampleApps = buildSampleApps()

    private val _summaryState = MutableStateFlow<TaskState<AppSpaceSummary>>(
        TaskState.Success(buildSummary(initialPreset))
    )
    override val summaryState: StateFlow<TaskState<AppSpaceSummary>> = _summaryState.asStateFlow()

    fun switchPreset(preset: FakePreset) {
        currentPreset = preset
        _summaryState.value = TaskState.Success(buildSummary(preset))
    }

    override suspend fun refreshAppStats() {
        _summaryState.value = TaskState.Success(buildSummary(currentPreset))
    }

    override suspend fun listApps(
        page: PageRequest,
        sortBy: AppSortBy,
        includeSystemApps: Boolean,
        query: String,
    ): TaskState<PageResult<AppSpaceItem>> {
        val baseList = if (currentPreset == FakePreset.ALL_DENIED) {
            sampleApps.map { it.copy(appBytes = 0L, privateDataBytes = 0L, cacheBytes = 0L) }
        } else {
            sampleApps
        }
        val trimmed = query.trim()
        val filtered = baseList.filter { item ->
            (includeSystemApps || !item.isSystemApp) &&
                (trimmed.isEmpty() || item.appName.contains(trimmed, true) || item.packageName.contains(trimmed, true))
        }
        val sorted = when (sortBy) {
            AppSortBy.TOTAL_DESC -> filtered.sortedByDescending { it.totalBytes }
            AppSortBy.PRIVATE_DATA_DESC -> filtered.sortedByDescending { it.privateDataBytes }
            AppSortBy.CACHE_DESC -> filtered.sortedByDescending { it.cacheBytes }
            AppSortBy.APP_SIZE_DESC -> filtered.sortedByDescending { it.appBytes }
            AppSortBy.NAME_ASC -> filtered.sortedBy { it.appName }
        }
        val total = sorted.size
        val from = page.offset.coerceAtMost(total)
        val to = (from + page.limit).coerceAtMost(total)
        return TaskState.Success(
            PageResult(
                items = sorted.subList(from, to),
                totalCount = total,
                offset = from,
                hasMore = to < total,
            )
        )
    }

    override suspend fun createOpenAppDetailsAction(packageName: String, appName: String): PendingSystemAction {
        return PendingSystemAction(
            id = "fake-open-app-$packageName",
            kind = SystemActionKind.OPEN_APP_DETAILS_SETTINGS,
            userHint = "【模拟模式】将打开「$appName」应用信息页，请再点「存储」→「清除缓存」",
            payloadSummary = packageName,
        )
    }

    private fun buildSummary(preset: FakePreset): AppSpaceSummary {
        if (preset == FakePreset.ALL_DENIED) {
            return AppSpaceSummary(
                totalAppCount = sampleApps.size,
                distinctUidCount = 0,
                deduplicatedTotalBytes = 0L,
                deduplicatedAppBytes = 0L,
                deduplicatedPrivateDataBytes = 0L,
                deduplicatedCacheBytes = 0L,
                hasUsageStatsPermission = false,
            )
        }
        // 按 UID 去重计算汇总，模拟真实防重复机制
        val dedup = sampleApps.distinctBy { it.uid }
        val appSum = dedup.sumOf { it.appBytes }
        val privSum = dedup.sumOf { it.privateDataBytes }
        val cacheSum = dedup.sumOf { it.cacheBytes }
        return AppSpaceSummary(
            totalAppCount = sampleApps.size,
            distinctUidCount = dedup.size,
            deduplicatedTotalBytes = appSum + privSum + cacheSum,
            deduplicatedAppBytes = appSum,
            deduplicatedPrivateDataBytes = privSum,
            deduplicatedCacheBytes = cacheSum,
            hasUsageStatsPermission = true,
        )
    }

    private fun buildSampleApps(): List<AppSpaceItem> = listOf(
        AppSpaceItem("com.tencent.mm", "微信", 10240, 820_000_000L, 45_200_000_000L, 2_580_000_000L, false, 1),
        AppSpaceItem("com.miHoYo.Yuanshen", "原神", 10241, 1_100_000_000L, 27_900_000_000L, 400_000_000L, false, 1),
        AppSpaceItem("com.ss.android.ugc.aweme", "抖音", 10242, 420_000_000L, 4_100_000_000L, 3_650_000_000L, false, 1),
        AppSpaceItem("tv.danmaku.bili", "哔哩哔哩", 10243, 390_000_000L, 5_200_000_000L, 1_850_000_000L, false, 1),
        AppSpaceItem("com.xingin.xhs", "小红书", 10244, 310_000_000L, 2_100_000_000L, 1_900_000_000L, false, 1),
        AppSpaceItem("com.tencent.mobileqq", "QQ", 10245, 510_000_000L, 8_400_000_000L, 1_450_000_000L, false, 1),
        // 故意构造两个共用 uid=1000 的系统组件，验证 UI 提示“共享 UID”且总账只计一次
        AppSpaceItem("com.android.settings", "系统设置", 1000, 120_000_000L, 380_000_000L, 25_000_000L, true, 2),
        AppSpaceItem("com.android.systemui", "系统桌面与界面", 1000, 120_000_000L, 380_000_000L, 25_000_000L, true, 2),
    )

    private val guides = listOf(
        AppCleanGuide(
            packageName = "com.tencent.mm",
            appName = "微信",
            category = "社交聊天",
            oneLinePath = "微信 → 我 → 设置 → 通用 → 存储空间 → 清理缓存 / 管理聊天记录大文件",
            safetyNote = "缓存可放心全清；聊天记录只勾不需要的大视频即可。",
        ),
        AppCleanGuide(
            packageName = "com.miHoYo.Yuanshen",
            appName = "原神",
            category = "大型手游",
            oneLinePath = "派蒙菜单 → 设置 → 资源 → 过往任务资源管理 → 一键卸载",
            safetyNote = "用游戏内置功能瘦身，不影响账号和存档。",
        ),
        AppCleanGuide(
            packageName = "com.ss.android.ugc.aweme",
            appName = "抖音",
            category = "短视频",
            oneLinePath = "我 → 右上角菜单 → 设置 → 清理占用空间",
            safetyNote = "临时观看缓存可全清，草稿箱作品请留神。",
        ),
        AppCleanGuide(
            packageName = "tv.danmaku.bili",
            appName = "哔哩哔哩",
            category = "视频社区",
            oneLinePath = "我的 → 设置 → 其他设置 → 清理缓存；同步检查「离线缓存」",
            safetyNote = "已看完的离线番剧往往占十几 GB。",
        ),
    )

    override suspend fun getCleanGuide(packageName: String): AppCleanGuide? {
        return guides.firstOrNull { it.packageName == packageName }
    }

    override suspend fun listAllCleanGuides(): List<AppCleanGuide> = guides
}
