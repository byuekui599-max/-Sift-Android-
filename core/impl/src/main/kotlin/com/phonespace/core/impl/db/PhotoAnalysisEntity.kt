package com.phonespace.core.impl.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 废片分析本地增量缓存表：避免每次打开滑卡整理都重新解码计算整本相册，省电不发热。
 *
 * 增量命中规则：只要同一 mediaId 的 modifiedAtMillis 与 sizeBytes 没变，就直接复用这里的结果。
 */
@Entity(tableName = "photo_analysis_cache")
data class PhotoAnalysisEntity(
    @PrimaryKey
    val mediaId: Long,
    val modifiedAtMillis: Long,
    val sizeBytes: Long,
    val dHash: Long,
    val blurScore: Float,
    val lumaStdDev: Float,
    val isScreenshot: Boolean,
    val analyzedAtMillis: Long,
)
