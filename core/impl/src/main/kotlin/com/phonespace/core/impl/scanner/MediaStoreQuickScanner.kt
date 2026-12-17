package com.phonespace.core.impl.scanner

import android.content.ContentResolver
import android.content.Context
import android.os.Bundle
import android.provider.MediaStore
import com.phonespace.core.contract.StorageFileCategory
import com.phonespace.core.impl.LocalLogStore
import com.phonespace.core.impl.reconcile.CategoryTotal
import com.phonespace.core.impl.reconcile.StoragePathRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 阶段 A 快速扫描输出：基于 MediaStore 数据库秒级聚合得到，用于先亮出首屏概览。
 */
data class QuickScanResult(
    val categoryTotals: List<CategoryTotal>,
    val totalItemCount: Int,
    val elapsedMillis: Long,
)

/**
 * 阶段 A 秒级首屏扫描器：直接查询系统 MediaStore 索引表，避免冷启动白屏等待几十秒全盘遍历。
 */
class MediaStoreQuickScanner(
    private val context: Context,
    private val logStore: LocalLogStore,
) {

    suspend fun scan(rootPath: String): QuickScanResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val totalsByCategory = mutableMapOf<StorageFileCategory, Pair<Long, Int>>()
        var totalCount = 0

        val projection = arrayOf(
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.IS_TRASHED,
        )

        // 传入 MATCH_INCLUDE 以便同时把回收站条目分流统计，防止遗漏或混进普通媒体体积
        val queryArgs = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
        }

        val uri = MediaStore.Files.getContentUri("external")
        runCatching {
            context.contentResolver.query(uri, projection, queryArgs, null)?.use { cursor ->
                val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                val nameCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                val trashedCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.IS_TRASHED)

                while (cursor.moveToNext()) {
                    val path = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    if (path.isNotEmpty() && StoragePathRules.shouldSkipPublicPath(rootPath, path)) {
                        continue
                    }

                    val name = when {
                        nameCol >= 0 -> cursor.getString(nameCol).orEmpty()
                        path.isNotEmpty() -> path.substringAfterLast('/')
                        else -> ""
                    }
                    val size = if (sizeCol >= 0) maxOf(0L, cursor.getLong(sizeCol)) else 0L
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    val isTrashedFlag = trashedCol >= 0 && cursor.getInt(trashedCol) == 1
                    val isTrashed = isTrashedFlag || StoragePathRules.isTrashedName(name)

                    val ext = StoragePathRules.extractExtension(name)
                    val category = StoragePathRules.classifyExtension(
                        extension = ext,
                        mimeType = mime,
                        isTrashed = isTrashed,
                    )

                    val prev = totalsByCategory[category] ?: (0L to 0)
                    totalsByCategory[category] = (prev.first + size) to (prev.second + 1)
                    totalCount++
                }
            }
        }.onFailure { err ->
            logStore.log("QuickScan", "MediaStore 快速查询降级/失败: ${err.message}")
        }

        val elapsed = System.currentTimeMillis() - startMs
        logStore.log("QuickScan", "阶段 A 完成: 项数=$totalCount, 耗时=${elapsed}ms")

        val categoryList = totalsByCategory.entries.map { (cat, pair) ->
            CategoryTotal(
                category = cat,
                sizeBytes = pair.first,
                fileCount = pair.second,
            )
        }
        QuickScanResult(
            categoryTotals = categoryList,
            totalItemCount = totalCount,
            elapsedMillis = elapsed,
        )
    }
}
