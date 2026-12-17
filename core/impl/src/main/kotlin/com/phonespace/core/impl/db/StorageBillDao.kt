package com.phonespace.core.impl.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update

@Dao
interface StorageBillDao {

    @Insert
    suspend fun insertSnapshot(snapshot: StorageSnapshotEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshotApps(items: List<SnapshotAppItemEntity>)

    @Transaction
    suspend fun insertSnapshotWithApps(
        snapshot: StorageSnapshotEntity,
        apps: List<SnapshotAppItemEntity>,
    ): Long {
        val id = insertSnapshot(snapshot)
        if (apps.isNotEmpty()) {
            insertSnapshotApps(apps.map { it.copy(snapshotId = id) })
        }
        return id
    }

    @Query("SELECT * FROM storage_snapshot WHERE isBaseline = 1 ORDER BY capturedAtMillis ASC LIMIT 1")
    suspend fun getBaselineSnapshot(): StorageSnapshotEntity?

    @Query("SELECT * FROM storage_snapshot ORDER BY capturedAtMillis DESC LIMIT 1")
    suspend fun getLatestSnapshot(): StorageSnapshotEntity?

    // 读取最近一次 7 天周期锚点快照（冷启动基线或上一个 7 天周期终点），防止中期迷你或手动快照截断完整 7 天周期
    @Query("SELECT * FROM storage_snapshot WHERE snapshotKind = 'CYCLE_ANCHOR' OR isBaseline = 1 ORDER BY capturedAtMillis DESC LIMIT 1")
    suspend fun getLatestCycleAnchorSnapshot(): StorageSnapshotEntity?

    // 统计某个时间点之后指定类型快照的数量（例如判断本 7 天周期内是否已经出过中期迷你快照）
    @Query("SELECT COUNT(*) FROM storage_snapshot WHERE snapshotKind = :kind AND capturedAtMillis > :afterMillis")
    suspend fun countSnapshotsByKindAfter(kind: String, afterMillis: Long): Int

    @Query("SELECT * FROM snapshot_app_item WHERE snapshotId = :snapshotId")
    suspend fun getAppsForSnapshot(snapshotId: Long): List<SnapshotAppItemEntity>

    @Query("SELECT * FROM storage_snapshot WHERE snapshotId = :snapshotId LIMIT 1")
    suspend fun getSnapshotById(snapshotId: Long): StorageSnapshotEntity?

    @Query("DELETE FROM storage_snapshot WHERE snapshotId = :snapshotId")
    suspend fun deleteSnapshotById(snapshotId: Long)

    @Insert
    suspend fun insertBill(bill: StorageBillEntity): Long

    @Update
    suspend fun updateBill(bill: StorageBillEntity)

    @Query("SELECT * FROM storage_bill WHERE billId = :billId LIMIT 1")
    suspend fun getBillById(billId: Long): StorageBillEntity?

    // 查找指定时间之后最新一条某类型的账单（用于判断是否在今天已经生成过手动对比账单）
    @Query("SELECT * FROM storage_bill WHERE billKind = :billKind AND endTimeMillis >= :sinceMillis ORDER BY endTimeMillis DESC LIMIT 1")
    suspend fun getLatestBillByKindSince(billKind: String, sinceMillis: Long): StorageBillEntity?

    @Query("DELETE FROM storage_bill WHERE billId = :billId")
    suspend fun deleteBillById(billId: Long)

    // 统计仍有多少账单引用着某张快照，只有归零且不是周期锚点时才允许清理孤立手动快照
    @Query("SELECT COUNT(*) FROM storage_bill WHERE startSnapshotId = :snapshotId OR endSnapshotId = :snapshotId")
    suspend fun countBillsReferencingSnapshot(snapshotId: Long): Int

    @Query("SELECT * FROM storage_bill ORDER BY endTimeMillis DESC")
    suspend fun getAllBillsDesc(): List<StorageBillEntity>

    @Query("SELECT COUNT(*) FROM storage_bill")
    suspend fun countBills(): Int
}
