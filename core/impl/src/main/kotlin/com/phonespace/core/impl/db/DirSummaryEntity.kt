package com.phonespace.core.impl.db

import androidx.room.Entity
import androidx.room.Index

/**
 * 目录体积汇总表：提前汇总好每个目录的递归大小和内部项数，
 * 让用户在目录浏览和矩形树图中秒级下钻排序、不用现场递归计算。
 */
@Entity(
    tableName = "dir_summary",
    primaryKeys = ["scanGeneration", "path"],
    indices = [
        Index(value = ["scanGeneration", "parentPath", "totalSizeBytes"]),
    ],
)
data class DirSummaryEntity(
    val scanGeneration: Long,
    val path: String,
    val parentPath: String,
    val name: String,
    val totalSizeBytes: Long,
    val logicalSizeBytes: Long,
    val fileCount: Int,
    val directItemCount: Int,
    val trashedSizeBytes: Long,
    val modifiedAtMillis: Long,
)
