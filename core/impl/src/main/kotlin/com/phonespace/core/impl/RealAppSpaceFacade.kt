package com.phonespace.core.impl

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.UserHandle
import android.os.storage.StorageManager
import android.provider.Settings
import com.phonespace.core.common.PageRequest
import com.phonespace.core.common.PageResult
import com.phonespace.core.contract.AppCleanGuide
import com.phonespace.core.contract.AppSortBy
import com.phonespace.core.contract.AppSpaceFacade
import com.phonespace.core.contract.AppSpaceItem
import com.phonespace.core.contract.AppSpaceSummary
import com.phonespace.core.contract.ContractErrorCode
import com.phonespace.core.contract.PendingSystemAction
import com.phonespace.core.contract.SystemActionKind
import com.phonespace.core.contract.TaskState
import com.phonespace.core.impl.knowledge.KnowledgeAssetRepository
import com.phonespace.core.impl.reconcile.RawPackageStat
import com.phonespace.core.impl.reconcile.RawUidStat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * 一次采集得到的系统原始容量与各应用底层统计结果（仅在 :core:impl 内部共享给对账模块）。
 */
data class CollectedSystemStorage(
    val totalBytes: Long,
    val freeBytes: Long,
    val hasUsageStatsPermission: Boolean,
    val uidStats: List<RawUidStat>,
    val packageStats: List<RawPackageStat>,
)

/**
 * 真实 Android App 空间统计门面：
 * - 通过 QUERY_ALL_PACKAGES 完整列出全部已安装应用；
 * - 通过 StorageStatsManager 按 UID 去重汇总总账，按包名输出三笔账（本体 / 私有扣缓存 / 缓存）；
 * - 跳转系统“应用信息”页前提供温和操作提示。
 */
class RealAppSpaceFacade(
    private val context: Context,
    private val actionRegistry: AndroidSystemActionRegistry,
    private val knowledgeRepo: KnowledgeAssetRepository,
    private val logStore: LocalLogStore,
) : AppSpaceFacade {

    private val _summaryState = MutableStateFlow<TaskState<AppSpaceSummary>>(TaskState.Idle)
    override val summaryState: StateFlow<TaskState<AppSpaceSummary>> = _summaryState.asStateFlow()

    @Volatile
    private var cachedItems: List<AppSpaceItem> = emptyList()

    /**
     * 仅内部使用的采集接口：一次性拿到总容量、UID 去重列表与单包清单，
     * 供全盘对账与 App 列表页共用，避免重复多次调用 StorageStatsManager。
     */
    suspend fun collectSystemStorage(): CollectedSystemStorage = withContext(Dispatchers.IO) {
        val hasUsageStats = hasUsageStatsPermission()
        val pm = context.packageManager
        val storageStatsManager = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager

        // 1. 统一获取设备总容量与可用空间：
        // 已授权时用 StorageStatsManager 对齐系统设置标称容量（例如 256GB）；未授权时退回 StatFs 并明示差异
        var totalBytes = 0L
        var freeBytes = 0L
        if (hasUsageStats && storageStatsManager != null) {
            runCatching {
                totalBytes = storageStatsManager.getTotalBytes(StorageManager.UUID_DEFAULT)
                freeBytes = storageStatsManager.getFreeBytes(StorageManager.UUID_DEFAULT)
            }.onFailure { err ->
                logStore.log("AppStats", "StorageStatsManager 读取总容量失败，回退 StatFs: ${err.message}")
            }
        }
        if (totalBytes <= 0L) {
            val statFs = StatFs(Environment.getDataDirectory().absolutePath)
            totalBytes = statFs.totalBytes
            freeBytes = statFs.availableBytes
        }

        // 2. 获取完整已安装应用清单（依赖 QUERY_ALL_PACKAGES）
        @Suppress("DEPRECATION")
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val uidStatsList = mutableListOf<RawUidStat>()
        val packageStatsList = mutableListOf<RawPackageStat>()

        if (hasUsageStats && storageStatsManager != null) {
            // 按 UID 去重查询，供总账使用
            val distinctUids = apps.map { it.uid }.distinct()
            for (uid in distinctUids) {
                runCatching {
                    val stat = storageStatsManager.queryStatsForUid(StorageManager.UUID_DEFAULT, uid)
                    uidStatsList.add(
                        RawUidStat(
                            uid = uid,
                            appBytes = stat.appBytes,
                            dataBytes = stat.dataBytes,
                            cacheBytes = stat.cacheBytes,
                        )
                    )
                }
            }

            // 单包逐个查询，供用户列表展示（单包异常不拖垮整体）
            val currentUser: UserHandle = Process.myUserHandle()
            for (appInfo in apps) {
                val appLabel = runCatching { pm.getApplicationLabel(appInfo).toString() }
                    .getOrDefault(appInfo.packageName)
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0

                val pkgStat = runCatching {
                    storageStatsManager.queryStatsForPackage(
                        StorageManager.UUID_DEFAULT,
                        appInfo.packageName,
                        currentUser,
                    )
                }.getOrNull()

                packageStatsList.add(
                    RawPackageStat(
                        packageName = appInfo.packageName,
                        appName = appLabel,
                        uid = appInfo.uid,
                        appBytes = pkgStat?.appBytes ?: 0L,
                        dataBytes = pkgStat?.dataBytes ?: 0L,
                        cacheBytes = pkgStat?.cacheBytes ?: 0L,
                        isSystemApp = isSystem,
                    )
                )
            }
        } else {
            // 未授权使用情况访问权限时，仅列出应用名称与包名并全部置 0，界面提示用户去授权
            for (appInfo in apps) {
                val appLabel = runCatching { pm.getApplicationLabel(appInfo).toString() }
                    .getOrDefault(appInfo.packageName)
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                packageStatsList.add(
                    RawPackageStat(
                        packageName = appInfo.packageName,
                        appName = appLabel,
                        uid = appInfo.uid,
                        appBytes = 0L,
                        dataBytes = 0L,
                        cacheBytes = 0L,
                        isSystemApp = isSystem,
                    )
                )
            }
        }

        CollectedSystemStorage(
            totalBytes = totalBytes,
            freeBytes = freeBytes,
            hasUsageStatsPermission = hasUsageStats,
            uidStats = uidStatsList,
            packageStats = packageStatsList,
        )
    }

    /**
     * 供对账完成后回写已算好的汇总与单包列表，保持两个模块数据口径 100% 同步。
     */
    internal fun publishComputedStats(summary: AppSpaceSummary, items: List<AppSpaceItem>) {
        cachedItems = items
        _summaryState.value = TaskState.Success(summary)
    }

    override suspend fun refreshAppStats() {
        _summaryState.value = TaskState.Loading(message = "正在读取已安装应用空间占用…")
        runCatching {
            val collected = collectSystemStorage()
            val uidCountMap = collected.packageStats.groupingBy { it.uid }.eachCount()
            val items = collected.packageStats.map { pkg ->
                val safeApp = maxOf(0L, pkg.appBytes)
                val safeCache = maxOf(0L, pkg.cacheBytes)
                val safePrivate = maxOf(0L, pkg.dataBytes - safeCache)
                AppSpaceItem(
                    packageName = pkg.packageName,
                    appName = pkg.appName,
                    uid = pkg.uid,
                    appBytes = safeApp,
                    privateDataBytes = safePrivate,
                    cacheBytes = safeCache,
                    isSystemApp = pkg.isSystemApp,
                    sharedUidPackageCount = uidCountMap[pkg.uid] ?: 1,
                )
            }

            var dedupApp = 0L
            var dedupPrivate = 0L
            var dedupCache = 0L
            if (collected.hasUsageStatsPermission) {
                for (u in collected.uidStats.distinctBy { it.uid }) {
                    val c = maxOf(0L, u.cacheBytes)
                    dedupApp += maxOf(0L, u.appBytes)
                    dedupPrivate += maxOf(0L, u.dataBytes - c)
                    dedupCache += c
                }
            }

            val summary = AppSpaceSummary(
                totalAppCount = items.size,
                distinctUidCount = collected.uidStats.distinctBy { it.uid }.size,
                deduplicatedTotalBytes = dedupApp + dedupPrivate + dedupCache,
                deduplicatedAppBytes = dedupApp,
                deduplicatedPrivateDataBytes = dedupPrivate,
                deduplicatedCacheBytes = dedupCache,
                hasUsageStatsPermission = collected.hasUsageStatsPermission,
            )
            publishComputedStats(summary, items)
        }.onFailure { err ->
            logStore.log("AppStats", "刷新应用统计失败: ${err.message}")
            _summaryState.value = TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "读取应用占用失败：${err.message ?: "未知错误"}",
            )
        }
    }

    override suspend fun listApps(
        page: PageRequest,
        sortBy: AppSortBy,
        includeSystemApps: Boolean,
        query: String,
    ): TaskState<PageResult<AppSpaceItem>> {
        if (cachedItems.isEmpty()) {
            refreshAppStats()
        }
        val trimmedQuery = query.trim()
        val filtered = cachedItems.asSequence()
            .filter { includeSystemApps || !it.isSystemApp }
            .filter {
                trimmedQuery.isEmpty() ||
                    it.appName.contains(trimmedQuery, ignoreCase = true) ||
                    it.packageName.contains(trimmedQuery, ignoreCase = true)
            }
            .toList()

        val sorted = when (sortBy) {
            AppSortBy.TOTAL_DESC -> filtered.sortedByDescending { it.totalBytes }
            AppSortBy.PRIVATE_DATA_DESC -> filtered.sortedByDescending { it.privateDataBytes }
            AppSortBy.CACHE_DESC -> filtered.sortedByDescending { it.cacheBytes }
            AppSortBy.APP_SIZE_DESC -> filtered.sortedByDescending { it.appBytes }
            AppSortBy.NAME_ASC -> filtered.sortedBy { it.appName.lowercase() }
        }

        val total = sorted.size
        val from = page.offset.coerceAtMost(total)
        val to = (from + page.limit).coerceAtMost(total)
        val slice = sorted.subList(from, to)
        return TaskState.Success(
            PageResult(
                items = slice,
                totalCount = total,
                offset = from,
                hasMore = to < total,
            )
        )
    }

    override suspend fun createOpenAppDetailsAction(
        packageName: String,
        appName: String,
    ): PendingSystemAction {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        val actionId = actionRegistry.registerIntent(intent)
        logStore.log("AppGuide", "生成应用信息页跳转凭证: pkg=$packageName")
        return PendingSystemAction(
            id = actionId,
            kind = SystemActionKind.OPEN_APP_DETAILS_SETTINGS,
            userHint = "即将打开「$appName」的系统应用信息页，进入后请点击「存储」→「清除缓存」（安全不丢聊天记录）",
            payloadSummary = packageName,
        )
    }

    override suspend fun getCleanGuide(packageName: String): AppCleanGuide? {
        return knowledgeRepo.getCleanGuide(packageName)
    }

    override suspend fun listAllCleanGuides(): List<AppCleanGuide> {
        return knowledgeRepo.listAllCleanGuides()
    }

    @Suppress("DEPRECATION")
    private fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
