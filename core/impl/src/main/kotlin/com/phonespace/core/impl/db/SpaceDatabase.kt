package com.phonespace.core.impl.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * 应用本地 Room 数据库（阶段 2 升级至 v3：为空间快照与账单增加类型字段以区分周期/中期迷你/手动对比）。
 */
@Database(
    entities = [
        FileIndexEntity::class,
        DirSummaryEntity::class,
        ScanMetaEntity::class,
        PhotoAnalysisEntity::class,
        StorageSnapshotEntity::class,
        SnapshotAppItemEntity::class,
        StorageBillEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class SpaceDatabase : RoomDatabase() {

    abstract fun fileIndexDao(): FileIndexDao
    abstract fun photoAnalysisDao(): PhotoAnalysisDao
    abstract fun storageBillDao(): StorageBillDao

    companion object {
        @Volatile
        private var instance: SpaceDatabase? = null

        fun getInstance(context: Context): SpaceDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SpaceDatabase::class.java,
                    "phonespace.db",
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
