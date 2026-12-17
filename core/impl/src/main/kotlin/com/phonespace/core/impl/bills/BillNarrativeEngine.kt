package com.phonespace.core.impl.bills

import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.AppDeltaItem
import com.phonespace.core.contract.StorageBillItem
import com.phonespace.core.contract.StorageBillKind
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * 纯 Kotlin 账单对比输入快照模型（供单元测试直接构造）。
 */
data class BillSnapshotInput(
    val snapshotId: Long,
    val capturedAtMillis: Long,
    val isBaseline: Boolean,
    val usedBytes: Long,
    val mediaPhotoBytes: Long,
    val mediaVideoBytes: Long,
    val downloadBytes: Long,
    val apkCountInDownload: Int,
    val apps: List<BillSnapshotAppInput>,
)

data class BillSnapshotAppInput(
    val packageName: String,
    val appName: String,
    val totalBytes: Long,
)

/**
 * “人话空间账单”翻译引擎（纯 Kotlin，可做完备单元测试）。
 *
 * 原则：
 * 1. 按相邻两次快照的真实日期起止出账，不硬凑“整 7 天”；
 * 2. 把枯燥的字节数变化翻译成“拍了多少新视频 / 哪个软件涨了多少 / 下载目录多了几个安装包”等直白结论。
 */
object BillNarrativeEngine {

    private const val DAY_MILLIS = 86_400_000L

    // 账单防空判定与正文拆解共用同一组阈值，确保“有变化才出账”与“账单正文不空洞”严格一致
    private const val MEANINGFUL_TOTAL_DELTA_BYTES = 10_000_000L
    private const val MEANINGFUL_PHOTO_DELTA_BYTES = 10_000_000L
    private const val MEANINGFUL_VIDEO_DELTA_BYTES = 20_000_000L
    private const val MEANINGFUL_APP_DELTA_BYTES = 5_000_000L

    /**
     * 判断两次快照之间是否存在值得生成账单的显著空间变化。
     * 如果总空间、照片、视频、安装包数量和所有 App 体积都没有跨过阈值，则返回 false 拦截空账单。
     */
    fun hasMeaningfulChange(start: BillSnapshotInput, end: BillSnapshotInput): Boolean {
        if (abs(end.usedBytes - start.usedBytes) >= MEANINGFUL_TOTAL_DELTA_BYTES) return true
        if (abs(end.mediaPhotoBytes - start.mediaPhotoBytes) >= MEANINGFUL_PHOTO_DELTA_BYTES) return true
        if (abs(end.mediaVideoBytes - start.mediaVideoBytes) >= MEANINGFUL_VIDEO_DELTA_BYTES) return true
        if (end.apkCountInDownload != start.apkCountInDownload) return true

        val startAppMap = start.apps.associateBy { it.packageName }
        val endAppMap = end.apps.associateBy { it.packageName }
        // 同时遍历起止两个快照出现的全部应用包名，既能发现新安装/涨大的软件，也能发现卸载/清理缩小的软件
        val allPackages = startAppMap.keys + endAppMap.keys
        for (pkg in allPackages) {
            val prevBytes = startAppMap[pkg]?.totalBytes ?: 0L
            val currBytes = endAppMap[pkg]?.totalBytes ?: 0L
            if (abs(currBytes - prevBytes) >= MEANINGFUL_APP_DELTA_BYTES) {
                return true
            }
        }
        return false
    }

    fun generateBill(
        billId: Long,
        start: BillSnapshotInput,
        end: BillSnapshotInput,
        billKind: StorageBillKind,
    ): StorageBillItem {
        val periodLabel = formatPeriodLabel(start.capturedAtMillis, end.capturedAtMillis)
        val totalDelta = end.usedBytes - start.usedBytes
        val photoDelta = end.mediaPhotoBytes - start.mediaPhotoBytes
        val videoDelta = end.mediaVideoBytes - start.mediaVideoBytes
        val downloadApkDelta = end.apkCountInDownload - start.apkCountInDownload

        // 统计各 App 增减，挑选涨幅最明显的 Top 3（优先保留变化 >= 5MB 的软件）
        val startAppMap = start.apps.associateBy { it.packageName }
        val appDeltas = end.apps.map { endApp ->
            val prevBytes = startAppMap[endApp.packageName]?.totalBytes ?: 0L
            AppDeltaItem(
                packageName = endApp.packageName,
                appName = endApp.appName,
                deltaBytes = endApp.totalBytes - prevBytes,
                currentTotalBytes = endApp.totalBytes,
            )
        }
            .filter { abs(it.deltaBytes) >= MEANINGFUL_APP_DELTA_BYTES }
            .sortedByDescending { it.deltaBytes }

        val topGrowingApps = appDeltas.filter { it.deltaBytes > 0L }.take(3)
        val bullets = mutableListOf<String>()
        val headlineParts = mutableListOf<String>()

        if (videoDelta >= MEANINGFUL_VIDEO_DELTA_BYTES) {
            val formatted = StorageSizeFormatter.format(videoDelta)
            headlineParts += "新增了 $formatted 视频"
            bullets += "视频体积增加 $formatted（拍摄或保存的新视频）"
        } else if (videoDelta <= -MEANINGFUL_VIDEO_DELTA_BYTES) {
            bullets += "清理或移除了 ${StorageSizeFormatter.format(-videoDelta)} 视频"
        }

        if (photoDelta >= MEANINGFUL_PHOTO_DELTA_BYTES) {
            val formatted = StorageSizeFormatter.format(photoDelta)
            headlineParts += "新增了 $formatted 照片"
            bullets += "照片图库增加 $formatted"
        } else if (photoDelta <= -MEANINGFUL_PHOTO_DELTA_BYTES) {
            bullets += "精简照片释放了 ${StorageSizeFormatter.format(-photoDelta)}"
        }

        topGrowingApps.take(2).forEach { app ->
            val formatted = StorageSizeFormatter.format(app.deltaBytes)
            headlineParts += "${app.appName}多占了 $formatted"
            bullets += "${app.appName}空间增长 $formatted（当前共占 ${StorageSizeFormatter.format(app.currentTotalBytes)}）"
        }

        if (downloadApkDelta > 0) {
            headlineParts += "下载目录多出 $downloadApkDelta 个安装包"
            bullets += "Download 目录新增了 $downloadApkDelta 个 .apk 安装包"
        } else if (downloadApkDelta < 0) {
            bullets += "从下载目录清掉了 ${-downloadApkDelta} 个安装包"
        }

        // 根据账单类型生成明显区分的前缀描述，让人一眼看清是周期自动出账还是手动对比
        val prefixLabel = when (billKind) {
            StorageBillKind.WEEKLY_CYCLE -> "7 天周期账单（$periodLabel）"
            StorageBillKind.MID_CYCLE_MINI -> "周期中期迷你账单（$periodLabel）"
            StorageBillKind.MANUAL -> "手动对比账单（$periodLabel）"
        }
        val headlineConclusion = when {
            totalDelta > MEANINGFUL_TOTAL_DELTA_BYTES -> {
                val totalStr = StorageSizeFormatter.format(totalDelta)
                if (headlineParts.isNotEmpty()) {
                    "$prefixLabel 共多占 $totalStr：${headlineParts.joinToString("、")}。"
                } else {
                    "$prefixLabel 手机空间共多占了 $totalStr（主要由零散文件与系统缓存叠加产生）。"
                }
            }

            totalDelta < -MEANINGFUL_TOTAL_DELTA_BYTES -> {
                "$prefixLabel 净腾出了 ${StorageSizeFormatter.format(-totalDelta)} 宝贵空间！"
            }

            else -> {
                "$prefixLabel 整体空间基本持平（变化 ${StorageSizeFormatter.formatSignedDelta(totalDelta)}）。"
            }
        }

        if (bullets.isEmpty()) {
            bullets += "期间总空间净变化 ${StorageSizeFormatter.formatSignedDelta(totalDelta)}"
        }

        return StorageBillItem(
            billId = billId,
            startTimeMillis = start.capturedAtMillis,
            endTimeMillis = end.capturedAtMillis,
            periodLabel = periodLabel,
            isMiniBill = (billKind == StorageBillKind.MID_CYCLE_MINI),
            totalDeltaBytes = totalDelta,
            mediaPhotoDeltaBytes = photoDelta,
            mediaVideoDeltaBytes = videoDelta,
            downloadApkDeltaCount = downloadApkDelta,
            headlineConclusion = headlineConclusion,
            detailBullets = bullets,
            topAppDeltas = appDeltas.take(5),
            kind = billKind,
        )
    }

    fun formatPeriodLabel(startMillis: Long, endMillis: Long): String {
        val fmt = SimpleDateFormat("M 月 d 日", Locale.CHINA)
        val startText = fmt.format(Date(startMillis))
        val endText = fmt.format(Date(endMillis))
        return if (startText == endText) "$startText（同日对比）" else "$startText – $endText"
    }

    fun elapsedWholeDays(fromMillis: Long, toMillis: Long): Int {
        if (toMillis <= fromMillis) return 0
        return ((toMillis - fromMillis) / DAY_MILLIS).toInt()
    }
}
