package com.phonespace.core.impl.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 扫描元信息单例表（固定 id = 1）：记录当前最新已原子切换生效的扫描代数与时间。
 */
@Entity(tableName = "scan_meta")
data class ScanMetaEntity(
    @PrimaryKey
    val id: Int = 1,
    val activeGeneration: Long,
    val rootPath: String,
    val calibratedAtMillis: Long,
    val totalScannedFiles: Int,
    val publicFilesTotalBytes: Long,
    val trashedTotalBytes: Long,
)
