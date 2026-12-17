package com.phonespace.core.contract

import com.phonespace.core.common.PageRequest
import com.phonespace.core.common.PageResult
import kotlinx.coroutines.flow.StateFlow

/**
 * App 私有空间透视与清理指路门面接口（只看账、不越权读写私有目录）。
 */
interface AppSpaceFacade {
    /** 观察按 UID 去重后的全盘应用空间总账 */
    val summaryState: StateFlow<TaskState<AppSpaceSummary>>

    /** 重新采集已安装应用列表与 StorageStatsManager 三笔账统计 */
    suspend fun refreshAppStats()

    /**
     * 分页查询应用列表，支持排序、系统应用过滤与名称/包名关键字检索。
     */
    suspend fun listApps(
        page: PageRequest = PageRequest(0, 40),
        sortBy: AppSortBy = AppSortBy.TOTAL_DESC,
        includeSystemApps: Boolean = false,
        query: String = "",
    ): TaskState<PageResult<AppSpaceItem>>

    /**
     * 生成跳转到指定 App“应用信息”系统页的纯 Kotlin 凭证，
     * 提示用户“进入后点击「存储」→「清除缓存」”。
     */
    suspend fun createOpenAppDetailsAction(
        packageName: String,
        appName: String,
    ): PendingSystemAction

    /**
     * 查询指定包名内置的“一句话软件内清理攻略”（未收录返回 null）。
     */
    suspend fun getCleanGuide(packageName: String): AppCleanGuide?

    /**
     * 列出全部内置的头部软件清理攻略，供统一查阅。
     */
    suspend fun listAllCleanGuides(): List<AppCleanGuide>
}
