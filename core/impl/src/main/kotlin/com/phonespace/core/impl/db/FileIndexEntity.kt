package com.phonespace.core.impl.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 公共存储单文件索引表：避免把几万个文件对象全量塞进内存导致 OOM。
 *
 * 通过 scanGeneration 做代数隔离：后台阶段 B 扫入新代，全部完成再切换活跃代并清理旧代。
 */
@Entity(
    tableName = "file_index",
    indices = [
        Index(value = ["scanGeneration", "parentPath"]),
        Index(value = ["scanGeneration", "category", "sizeBytes"]),
        Index(value = ["scanGeneration", "category", "modifiedAtMillis"]),
        Index(value = ["scanGeneration", "isTrashed"]),
    ],
)
data class FileIndexEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val scanGeneration: Long,
    val path: String,
    val parentPath: String,
    val name: String,
    val extension: String,
    val category: String,
    val sizeBytes: Long,
    val logicalBytes: Long,
    val modifiedAtMillis: Long,
    val isTrashed: Boolean,
    val mediaStoreId: Long?,
)
