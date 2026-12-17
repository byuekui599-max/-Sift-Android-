package com.phonespace.core.impl

import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.AppDeltaItem
import com.phonespace.core.contract.BillTrendPoint
import com.phonespace.core.contract.ContractErrorCode
import com.phonespace.core.contract.ManualBillCaptureOutcome
import com.phonespace.core.contract.StorageBillFacade
import com.phonespace.core.contract.StorageBillItem
import com.phonespace.core.contract.StorageBillKind
import com.phonespace.core.contract.StorageBillOverview
import com.phonespace.core.contract.TaskState
import com.phonespace.core.impl.bills.BillNarrativeEngine
import com.phonespace.core.impl.bills.BillSnapshotAppInput
import com.phonespace.core.impl.bills.BillSnapshotInput
import com.phonespace.core.impl.db.SnapshotAppItemEntity
import com.phonespace.core.impl.db.StorageBillDao
import com.phonespace.core.impl.db.StorageBillEntity
import com.phonespace.core.impl.db.StorageSnapshotEntity
import com.phonespace.core.impl.reconcile.StoragePathRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar

@Serializable
private data class AppDeltaDto(
    val packageName: String,
    val appName: String,
    val deltaBytes: Long,
    val currentTotalBytes: Long,
)

/**
 * 真实空间变化账单门面：
 * - 轻量快照采集（绝不重扫全盘），仅采 App 统计 + MediaStore 增量 + Download 轻扫；
 * - 支持冷启动即拍基线、满 3 天首份迷你账单、以及打开 App 发现超时自动补拍（兜底国产 ROM 杀后台）。
 */
class RealStorageBillFacade(
    private val context: Context,
    private val billDao: StorageBillDao,
    private val appSpaceFacade: RealAppSpaceFacade,
    private val logStore: LocalLogStore,
) : StorageBillFacade {

    private val json = Json { ignoreUnknownKeys = true }
    private val snapshotMutex = Mutex()

    private val _billOverviewState = MutableStateFlow<TaskState<StorageBillOverview>>(TaskState.Idle)
    override val billOverviewState: StateFlow<TaskState<StorageBillOverview>> = _billOverviewState.asStateFlow()

    override suspend fun checkAndCaptureSnapshotIfNeeded() {
        snapshotMutex.withLock {
            runCatching {
                val now = System.currentTimeMillis()
                val baseline = withContext(Dispatchers.IO) { billDao.getBaselineSnapshot() }

                // 1. 首次启动：立刻拍下冷启动基线快照，作为首个 7 天周期的起点锚点
                if (baseline == null) {
                    captureAndPersistSnapshot(
                        isBaseline = true,
                        snapshotKind = StorageSnapshotEntity.SNAPSHOT_KIND_CYCLE_ANCHOR,
                        now = now,
                    )
                    logStore.log("Bills", "冷启动完成：已记录首张空间基线快照")
                    _billOverviewState.value = TaskState.Success(buildOverview(now))
                    return
                }

                // 始终以最近的“周期锚点快照”计算本轮 7 天周期进度，避免被中期迷你账单或手动账单截断周期
                val anchor = withContext(Dispatchers.IO) { billDao.getLatestCycleAnchorSnapshot() } ?: baseline
                val elapsedSinceAnchor = now - anchor.capturedAtMillis

                if (elapsedSinceAnchor >= SEVEN_DAYS_MILLIS) {
                    // 优先判定满 7 天：拍下新的周期锚点快照，产出完整 7 天周期账单
                    val newAnchor = captureAndPersistSnapshot(
                        isBaseline = false,
                        snapshotKind = StorageSnapshotEntity.SNAPSHOT_KIND_CYCLE_ANCHOR,
                        now = now,
                    )
                    generateAndSaveBill(
                        start = anchor,
                        end = newAnchor,
                        billKind = StorageBillKind.WEEKLY_CYCLE,
                    )
                    logStore.log("Bills", "已自动补拍周期锚点并生成 7 天周期账单")
                } else if (elapsedSinceAnchor >= THREE_DAYS_MILLIS) {
                    // 本 7 天周期内如果还没出过中期迷你快照，则在满 3 天时自动出 1 份中期迷你账单
                    val hasMidMiniInCycle = withContext(Dispatchers.IO) {
                        billDao.countSnapshotsByKindAfter(
                            kind = StorageSnapshotEntity.SNAPSHOT_KIND_MID_MINI,
                            afterMillis = anchor.capturedAtMillis,
                        ) > 0
                    }
                    if (!hasMidMiniInCycle) {
                        val midSnap = captureAndPersistSnapshot(
                            isBaseline = false,
                            snapshotKind = StorageSnapshotEntity.SNAPSHOT_KIND_MID_MINI,
                            now = now,
                        )
                        generateAndSaveBill(
                            start = anchor,
                            end = midSnap,
                            billKind = StorageBillKind.MID_CYCLE_MINI,
                        )
                        logStore.log("Bills", "已自动补拍中期快照并生成周期中期迷你账单")
                    }
                }

                _billOverviewState.value = TaskState.Success(buildOverview(now))
            }.onFailure { err ->
                logStore.log("Bills", "检查空间账单快照异常: ${err.message}")
            }
        }
    }

    override suspend fun captureSnapshotNow(): TaskState<ManualBillCaptureOutcome> = snapshotMutex.withLock {
        return try {
            val now = System.currentTimeMillis()
            val baseline = withContext(Dispatchers.IO) { billDao.getBaselineSnapshot() }

            if (baseline == null) {
                captureAndPersistSnapshot(
                    isBaseline = true,
                    snapshotKind = StorageSnapshotEntity.SNAPSHOT_KIND_CYCLE_ANCHOR,
                    now = now,
                )
                val overview = buildOverview(now)
                _billOverviewState.value = TaskState.Success(overview)
                return TaskState.Success(
                    ManualBillCaptureOutcome(
                        overview = overview,
                        createdOrUpdatedBill = null,
                        feedbackMessage = "已记录初始空间基线快照，后续空间有变化时再点击即可生成手动对比账单",
                    )
                )
            }

            // 先在内存里采集当前快照数据，确认真的有显著变化后再写库，防止空账单污染数据库
            val (liveSnap, liveApps) = collectLiveSnapshotData(
                isBaseline = false,
                snapshotKind = StorageSnapshotEntity.SNAPSHOT_KIND_MANUAL,
                now = now,
            )
            val liveInput = toNarrativeInput(liveSnap, liveApps)

            // 检查今天是否已经生成过手动对比账单：若今天已存在且有新变化，则直接覆盖更新今天那条
            val startOfTodayMillis = computeStartOfTodayMillis(now)
            val todayManualBill = withContext(Dispatchers.IO) {
                billDao.getLatestBillByKindSince(StorageBillKind.MANUAL.name, startOfTodayMillis)
            }

            if (todayManualBill != null) {
                val prevEndSnap = withContext(Dispatchers.IO) { billDao.getSnapshotById(todayManualBill.endSnapshotId) }
                if (prevEndSnap != null) {
                    val prevEndApps = withContext(Dispatchers.IO) { billDao.getAppsForSnapshot(prevEndSnap.snapshotId) }
                    val prevEndInput = toNarrativeInput(prevEndSnap, prevEndApps)
                    if (!BillNarrativeEngine.hasMeaningfulChange(prevEndInput, liveInput)) {
                        val overview = buildOverview(now)
                        _billOverviewState.value = TaskState.Success(overview)
                        val deltaText = StorageSizeFormatter.formatSignedDelta(liveSnap.usedBytes - prevEndSnap.usedBytes)
                        return TaskState.Success(
                            ManualBillCaptureOutcome(
                                overview = overview,
                                createdOrUpdatedBill = null,
                                feedbackMessage = "距离今天上次对比空间几乎无变化（净变化 $deltaText），已自动拦截空账单",
                            )
                        )
                    }
                }

                // 确实有新变化：持久化新手动快照，并覆盖更新今天已有的那条手动对比账单
                val newSnap = persistCollectedSnapshot(liveSnap, liveApps)
                val anchor = withContext(Dispatchers.IO) { billDao.getLatestCycleAnchorSnapshot() } ?: baseline
                val startSnap = withContext(Dispatchers.IO) {
                    billDao.getSnapshotById(todayManualBill.startSnapshotId)
                } ?: anchor

                val updatedBillId = updateExistingManualBill(
                    existing = todayManualBill,
                    start = startSnap,
                    end = newSnap,
                )
                // 清理被覆盖掉的旧手动结束快照，避免数据库积累无用快照
                cleanupManualSnapshotIfUnreferenced(todayManualBill.endSnapshotId)

                val overview = buildOverview(now)
                _billOverviewState.value = TaskState.Success(overview)
                val updatedBill = overview.historyBills.firstOrNull { it.billId == updatedBillId }
                val deltaText = StorageSizeFormatter.formatSignedDelta(updatedBill?.totalDeltaBytes ?: 0L)
                logStore.log("Bills", "已更新今日手动对比账单: billId=$updatedBillId")
                return TaskState.Success(
                    ManualBillCaptureOutcome(
                        overview = overview,
                        createdOrUpdatedBill = updatedBill,
                        feedbackMessage = "已更新今日手动对比账单（累计净变化 $deltaText）",
                    )
                )
            }

            // 今天还没有手动账单：用最近一次有效快照作为对比起点
            val compareStart = withContext(Dispatchers.IO) { billDao.getLatestSnapshot() } ?: baseline
            val compareStartApps = withContext(Dispatchers.IO) { billDao.getAppsForSnapshot(compareStart.snapshotId) }
            val compareStartInput = toNarrativeInput(compareStart, compareStartApps)

            if (!BillNarrativeEngine.hasMeaningfulChange(compareStartInput, liveInput)) {
                val overview = buildOverview(now)
                _billOverviewState.value = TaskState.Success(overview)
                val deltaText = StorageSizeFormatter.formatSignedDelta(liveSnap.usedBytes - compareStart.usedBytes)
                return TaskState.Success(
                    ManualBillCaptureOutcome(
                        overview = overview,
                        createdOrUpdatedBill = null,
                        feedbackMessage = "当前与上次记录相比空间几乎无变化（净变化 $deltaText），已自动拦截空账单",
                    )
                )
            }

            val newSnap = persistCollectedSnapshot(liveSnap, liveApps)
            val newBillId = generateAndSaveBill(
                start = compareStart,
                end = newSnap,
                billKind = StorageBillKind.MANUAL,
            )
            val overview = buildOverview(now)
            _billOverviewState.value = TaskState.Success(overview)
            val createdBill = overview.historyBills.firstOrNull { it.billId == newBillId }
            val deltaText = StorageSizeFormatter.formatSignedDelta(createdBill?.totalDeltaBytes ?: 0L)
            logStore.log("Bills", "已生成手动对比账单: billId=$newBillId")
            TaskState.Success(
                ManualBillCaptureOutcome(
                    overview = overview,
                    createdOrUpdatedBill = createdBill,
                    feedbackMessage = "已生成手动对比账单（净变化 $deltaText）",
                )
            )
        } catch (t: Throwable) {
            val err = TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "记录空间快照失败：${t.message ?: "未知错误"}",
            )
            _billOverviewState.value = err
            err
        }
    }

    override suspend fun deleteBill(billId: Long): TaskState<StorageBillOverview> = snapshotMutex.withLock {
        return try {
            val now = System.currentTimeMillis()
            withContext(Dispatchers.IO) {
                val target = billDao.getBillById(billId)
                if (target != null) {
                    billDao.deleteBillById(billId)
                    // 只安全清理不再被引用的手动快照；周期锚点和中期迷你快照保留，保证自动周期不被破坏也不反复重生
                    cleanupManualSnapshotIfUnreferenced(target.endSnapshotId)
                    logStore.log("Bills", "用户删除了账单: billId=$billId, kind=${target.billKind}")
                }
            }
            val overview = buildOverview(now)
            _billOverviewState.value = TaskState.Success(overview)
            TaskState.Success(overview)
        } catch (t: Throwable) {
            val err = TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "删除账单失败：${t.message ?: "未知错误"}",
            )
            _billOverviewState.value = err
            err
        }
    }

    override suspend fun refreshBills() {
        runCatching {
            val now = System.currentTimeMillis()
            _billOverviewState.value = TaskState.Success(buildOverview(now))
        }.onFailure { err ->
            _billOverviewState.value = TaskState.Error(
                code = ContractErrorCode.STORAGE_IO_FAILED,
                userMessage = "加载历史账单失败：${err.message ?: "未知错误"}",
            )
        }
    }

    /**
     * 仅在内存中采集当前实时空间快照数据，不直接写入数据库，方便先做“是否有显著变化”的防空拦截判断。
     */
    private suspend fun collectLiveSnapshotData(
        isBaseline: Boolean,
        snapshotKind: String,
        now: Long,
    ): Pair<StorageSnapshotEntity, List<SnapshotAppItemEntity>> = withContext(Dispatchers.IO) {
        val collected = appSpaceFacade.collectSystemStorage()
        val usedBytes = maxOf(0L, collected.totalBytes - collected.freeBytes)

        var appTotal = 0L
        if (collected.hasUsageStatsPermission) {
            for (u in collected.uidStats.distinctBy { it.uid }) {
                val cache = maxOf(0L, u.cacheBytes)
                val priv = maxOf(0L, u.dataBytes - cache)
                appTotal += maxOf(0L, u.appBytes) + priv + cache
            }
        }

        val photoBytes = queryMediaTotalBytes(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        val videoBytes = queryMediaTotalBytes(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        val audioBytes = queryMediaTotalBytes(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
        val (downloadBytes, apkCount) = lightScanDownloadDir()

        val entity = StorageSnapshotEntity(
            capturedAtMillis = now,
            isBaseline = isBaseline,
            snapshotKind = snapshotKind,
            totalBytes = collected.totalBytes,
            freeBytes = collected.freeBytes,
            usedBytes = usedBytes,
            appTotalBytes = appTotal,
            mediaPhotoBytes = photoBytes,
            mediaVideoBytes = videoBytes,
            mediaAudioBytes = audioBytes,
            downloadBytes = downloadBytes,
            apkCountInDownload = apkCount,
        )

        val appEntities = collected.packageStats.map { pkg ->
            val cache = maxOf(0L, pkg.cacheBytes)
            val priv = maxOf(0L, pkg.dataBytes - cache)
            val total = maxOf(0L, pkg.appBytes) + priv + cache
            SnapshotAppItemEntity(
                snapshotId = 0L,
                packageName = pkg.packageName,
                appName = pkg.appName,
                uid = pkg.uid,
                totalBytes = total,
            )
        }
        entity to appEntities
    }

    private suspend fun persistCollectedSnapshot(
        entity: StorageSnapshotEntity,
        appEntities: List<SnapshotAppItemEntity>,
    ): StorageSnapshotEntity = withContext(Dispatchers.IO) {
        val insertedId = billDao.insertSnapshotWithApps(entity, appEntities)
        entity.copy(snapshotId = insertedId)
    }

    private suspend fun captureAndPersistSnapshot(
        isBaseline: Boolean,
        snapshotKind: String,
        now: Long,
    ): StorageSnapshotEntity {
        val (entity, appEntities) = collectLiveSnapshotData(isBaseline, snapshotKind, now)
        return persistCollectedSnapshot(entity, appEntities)
    }

    private fun toNarrativeInput(
        snapshot: StorageSnapshotEntity,
        apps: List<SnapshotAppItemEntity>,
    ): BillSnapshotInput {
        return BillSnapshotInput(
            snapshotId = snapshot.snapshotId,
            capturedAtMillis = snapshot.capturedAtMillis,
            isBaseline = snapshot.isBaseline,
            usedBytes = snapshot.usedBytes,
            mediaPhotoBytes = snapshot.mediaPhotoBytes,
            mediaVideoBytes = snapshot.mediaVideoBytes,
            downloadBytes = snapshot.downloadBytes,
            apkCountInDownload = snapshot.apkCountInDownload,
            apps = apps.map { BillSnapshotAppInput(it.packageName, it.appName, it.totalBytes) },
        )
    }

    private suspend fun generateAndSaveBill(
        start: StorageSnapshotEntity,
        end: StorageSnapshotEntity,
        billKind: StorageBillKind,
    ): Long = withContext(Dispatchers.IO) {
        val entity = buildBillEntity(
            billId = 0L,
            start = start,
            end = end,
            billKind = billKind,
        )
        billDao.insertBill(entity)
    }

    private suspend fun updateExistingManualBill(
        existing: StorageBillEntity,
        start: StorageSnapshotEntity,
        end: StorageSnapshotEntity,
    ): Long = withContext(Dispatchers.IO) {
        val updated = buildBillEntity(
            billId = existing.billId,
            start = start,
            end = end,
            billKind = StorageBillKind.MANUAL,
        )
        billDao.updateBill(updated)
        existing.billId
    }

    private suspend fun buildBillEntity(
        billId: Long,
        start: StorageSnapshotEntity,
        end: StorageSnapshotEntity,
        billKind: StorageBillKind,
    ): StorageBillEntity {
        val startApps = billDao.getAppsForSnapshot(start.snapshotId)
        val endApps = billDao.getAppsForSnapshot(end.snapshotId)

        val generated = BillNarrativeEngine.generateBill(
            billId = billId,
            start = toNarrativeInput(start, startApps),
            end = toNarrativeInput(end, endApps),
            billKind = billKind,
        )

        val dtos = generated.topAppDeltas.map {
            AppDeltaDto(it.packageName, it.appName, it.deltaBytes, it.currentTotalBytes)
        }

        return StorageBillEntity(
            billId = billId,
            startSnapshotId = start.snapshotId,
            endSnapshotId = end.snapshotId,
            startTimeMillis = generated.startTimeMillis,
            endTimeMillis = generated.endTimeMillis,
            periodLabel = generated.periodLabel,
            isMiniBill = generated.isMiniBill,
            billKind = billKind.name,
            totalDeltaBytes = generated.totalDeltaBytes,
            mediaPhotoDeltaBytes = generated.mediaPhotoDeltaBytes,
            mediaVideoDeltaBytes = generated.mediaVideoDeltaBytes,
            downloadApkDeltaCount = generated.downloadApkDeltaCount,
            usedBytesAtEnd = end.usedBytes,
            headlineConclusion = generated.headlineConclusion,
            detailBulletsJson = json.encodeToString(generated.detailBullets),
            topAppDeltasJson = json.encodeToString(dtos),
        )
    }

    /**
     * 安全清理孤立的手动快照：仅当该快照是 MANUAL、非基线、且没有任何账单引用它时才删除，
     * 绝不误删周期锚点或中期迷你快照。
     */
    private suspend fun cleanupManualSnapshotIfUnreferenced(snapshotId: Long) {
        val snap = billDao.getSnapshotById(snapshotId) ?: return
        if (!snap.isBaseline &&
            snap.snapshotKind == StorageSnapshotEntity.SNAPSHOT_KIND_MANUAL &&
            billDao.countBillsReferencingSnapshot(snapshotId) == 0
        ) {
            billDao.deleteSnapshotById(snapshotId)
        }
    }

    private fun computeStartOfTodayMillis(nowMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private suspend fun buildOverview(now: Long): StorageBillOverview = withContext(Dispatchers.IO) {
        val baseline = billDao.getBaselineSnapshot()
        val anchor = billDao.getLatestCycleAnchorSnapshot() ?: baseline
        val billEntities = billDao.getAllBillsDesc()
        val bills = billEntities.map { it.toContract() }
        val daysSinceBaseline = if (baseline != null) {
            BillNarrativeEngine.elapsedWholeDays(baseline.capturedAtMillis, now)
        } else {
            0
        }
        val daysSinceAnchor = if (anchor != null) {
            BillNarrativeEngine.elapsedWholeDays(anchor.capturedAtMillis, now)
        } else {
            0
        }
        val hasMidMiniInCycle = if (anchor != null) {
            billDao.countSnapshotsByKindAfter(
                kind = StorageSnapshotEntity.SNAPSHOT_KIND_MID_MINI,
                afterMillis = anchor.capturedAtMillis,
            ) > 0
        } else {
            false
        }

        // 本 7 天周期内还没到 3 天且还没出过中期迷你账单时，给出剩余倒计时天数
        val daysUntilMini = if (anchor == null || hasMidMiniInCycle || daysSinceAnchor >= 7) {
            0
        } else {
            maxOf(0, 3 - daysSinceAnchor)
        }
        val daysUntilWeekly = if (anchor == null) {
            0
        } else {
            maxOf(0, 7 - daysSinceAnchor)
        }

        // 趋势折线优先只取完整 7 天周期账单；如果还没满第一个 7 天，再回退展示中期迷你账单
        val weeklyEntities = billEntities.filter { it.billKind == StorageBillKind.WEEKLY_CYCLE.name }
        val trendSource = if (weeklyEntities.isNotEmpty()) {
            weeklyEntities
        } else {
            billEntities.filter { it.billKind == StorageBillKind.MID_CYCLE_MINI.name || it.isMiniBill }
        }
        val trendPoints = trendSource
            .asReversed()
            .map { entity ->
                BillTrendPoint(
                    billId = entity.billId,
                    label = entity.periodLabel,
                    totalDeltaBytes = entity.totalDeltaBytes,
                    usedBytesAtEnd = entity.usedBytesAtEnd,
                )
            }

        StorageBillOverview(
            hasBaseline = baseline != null,
            baselineCapturedAtMillis = baseline?.capturedAtMillis,
            daysSinceBaseline = daysSinceBaseline,
            daysUntilMiniBill = daysUntilMini,
            latestBill = bills.firstOrNull(),
            historyBills = bills,
            trendPoints = trendPoints,
            daysUntilNextWeeklyBill = daysUntilWeekly,
        )
    }

    private fun StorageBillEntity.toContract(): StorageBillItem {
        val bullets = runCatching { json.decodeFromString<List<String>>(detailBulletsJson) }
            .getOrDefault(emptyList())
        val deltas = runCatching { json.decodeFromString<List<AppDeltaDto>>(topAppDeltasJson) }
            .getOrDefault(emptyList())
            .map { AppDeltaItem(it.packageName, it.appName, it.deltaBytes, it.currentTotalBytes) }
        val parsedKind = StorageBillKind.entries.firstOrNull { it.name == billKind }
            ?: if (isMiniBill) StorageBillKind.MID_CYCLE_MINI else StorageBillKind.WEEKLY_CYCLE
        return StorageBillItem(
            billId = billId,
            startTimeMillis = startTimeMillis,
            endTimeMillis = endTimeMillis,
            periodLabel = periodLabel,
            isMiniBill = (parsedKind == StorageBillKind.MID_CYCLE_MINI),
            totalDeltaBytes = totalDeltaBytes,
            mediaPhotoDeltaBytes = mediaPhotoDeltaBytes,
            mediaVideoDeltaBytes = mediaVideoDeltaBytes,
            downloadApkDeltaCount = downloadApkDeltaCount,
            headlineConclusion = headlineConclusion,
            detailBullets = bullets,
            topAppDeltas = deltas,
            kind = parsedKind,
        )
    }

    private fun queryMediaTotalBytes(uri: android.net.Uri): Long {
        var total = 0L
        runCatching {
            val projection = arrayOf(MediaStore.MediaColumns.SIZE)
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                while (cursor.moveToNext()) {
                    if (sizeCol >= 0) {
                        total += maxOf(0L, cursor.getLong(sizeCol))
                    }
                }
            }
        }
        return total
    }

    private fun lightScanDownloadDir(): Pair<Long, Int> {
        var totalBytes = 0L
        var apkCount = 0
        runCatching {
            val downloadDir = File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_DOWNLOADS)
            if (downloadDir.exists() && downloadDir.isDirectory) {
                downloadDir.walkTopDown()
                    .maxDepth(2)
                    .onEnter { !it.name.startsWith(".") }
                    .forEach { file ->
                        if (file.isFile && !StoragePathRules.isTrashedName(file.name)) {
                            totalBytes += maxOf(0L, file.length())
                            if (file.extension.equals("apk", ignoreCase = true)) {
                                apkCount++
                            }
                        }
                    }
            }
        }
        return totalBytes to apkCount
    }

    private companion object {
        const val DAY_MILLIS = 86_400_000L
        const val THREE_DAYS_MILLIS = 3 * DAY_MILLIS
        const val SEVEN_DAYS_MILLIS = 7 * DAY_MILLIS
    }
}
