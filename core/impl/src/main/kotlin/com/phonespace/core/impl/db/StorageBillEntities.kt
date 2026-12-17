package com.phonespace.core.impl.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 轻量空间快照主表：用于空间变化账单，只需收集 App 三笔账 + MediaStore 媒体汇总 + Download 轻扫，开销极小。
 */
@Entity(
    tableName = "storage_snapshot",
    indices = [Index(value = ["capturedAtMillis"])],
)
data class StorageSnapshotEntity(
    @PrimaryKey(autoGenerate = true)
    val snapshotId: Long = 0L,
    val capturedAtMillis: Long,
    val isBaseline: Boolean,
    // 快照类型：CYCLE_ANCHOR（7天周期锚点）、MID_MINI（满3天中期迷你快照）、MANUAL（用户手动快照）
    val snapshotKind: String = SNAPSHOT_KIND_CYCLE_ANCHOR,
    val totalBytes: Long,
    val freeBytes: Long,
    val usedBytes: Long,
    val appTotalBytes: Long,
    val mediaPhotoBytes: Long,
    val mediaVideoBytes: Long,
    val mediaAudioBytes: Long,
    val downloadBytes: Long,
    val apkCountInDownload: Int,
) {
    companion object {
        /** 周期锚点快照（冷启动基线与每次满 7 天周期快照，用于完整 7 天周期起算） */
        const val SNAPSHOT_KIND_CYCLE_ANCHOR = "CYCLE_ANCHOR"

        /** 每个 7 天周期满 3 天时拍下的中期迷你快照，不推进 7 天周期锚点 */
        const val SNAPSHOT_KIND_MID_MINI = "MID_MINI"

        /** 用户手动触发对比时拍下的快照，不干扰自动周期 */
        const val SNAPSHOT_KIND_MANUAL = "MANUAL"
    }
}

/**
 * 单次快照内各应用的体积明细子表，用于账单对比究竟是哪个 App 涨了空间。
 */
@Entity(
    tableName = "snapshot_app_item",
    primaryKeys = ["snapshotId", "packageName"],
    foreignKeys = [
        ForeignKey(
            entity = StorageSnapshotEntity::class,
            parentColumns = ["snapshotId"],
            childColumns = ["snapshotId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index(value = ["snapshotId"])],
)
data class SnapshotAppItemEntity(
    val snapshotId: Long,
    val packageName: String,
    val appName: String,
    val uid: Int,
    val totalBytes: Long,
)

/**
 * 已生成的“人话空间账单”持久化表。
 */
@Entity(
    tableName = "storage_bill",
    indices = [Index(value = ["endTimeMillis"])],
)
data class StorageBillEntity(
    @PrimaryKey(autoGenerate = true)
    val billId: Long = 0L,
    val startSnapshotId: Long,
    val endSnapshotId: Long,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val periodLabel: String,
    val isMiniBill: Boolean,
    // 账单类型名称（对应 StorageBillKind.name：WEEKLY_CYCLE / MID_CYCLE_MINI / MANUAL）
    val billKind: String = "WEEKLY_CYCLE",
    val totalDeltaBytes: Long,
    val mediaPhotoDeltaBytes: Long,
    val mediaVideoDeltaBytes: Long,
    val downloadApkDeltaCount: Int,
    val usedBytesAtEnd: Long,
    val headlineConclusion: String,
    val detailBulletsJson: String,
    val topAppDeltasJson: String,
)
