package com.phonespace.core.impl.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.phonespace.core.impl.reconcile.StoragePathRules

/**
 * 分类聚合查询投影。
 */
data class CategoryAggregateRow(
    val category: String,
    val totalSizeBytes: Long,
    val fileCount: Int,
)

/**
 * 目录浏览统一行投影（合并了直接子目录与直接子文件，按体积降序分页）。
 */
data class DirectoryChildRow(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val logicalBytes: Long,
    val itemCount: Int,
    val modifiedAtMillis: Long,
    val isTrashed: Boolean,
)

@Dao
interface FileIndexDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFiles(items: List<FileIndexEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDirSummaries(items: List<DirSummaryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScanMeta(meta: ScanMetaEntity)

    @Query("SELECT * FROM scan_meta WHERE id = 1")
    suspend fun getScanMeta(): ScanMetaEntity?

    @Query("DELETE FROM file_index WHERE scanGeneration != :keepGeneration")
    suspend fun deleteOldFiles(keepGeneration: Long)

    @Query("DELETE FROM dir_summary WHERE scanGeneration != :keepGeneration")
    suspend fun deleteOldDirs(keepGeneration: Long)

    @Query("DELETE FROM file_index WHERE scanGeneration = :generation")
    suspend fun deleteFilesForGeneration(generation: Long)

    @Query("DELETE FROM dir_summary WHERE scanGeneration = :generation")
    suspend fun deleteDirsForGeneration(generation: Long)

    /**
     * 取消或中断扫描时清理残余的未提交代数据。
     */
    @Transaction
    suspend fun cleanupGeneration(generation: Long) {
        deleteFilesForGeneration(generation)
        deleteDirsForGeneration(generation)
    }

    /**
     * 原子提交新一代扫描结果：先更新活跃代指向，再清理历史旧代，
     * 确保界面浏览期间不会读到半成品或空白数据。
     */
    @Transaction
    suspend fun commitGeneration(meta: ScanMetaEntity) {
        upsertScanMeta(meta)
        deleteOldFiles(meta.activeGeneration)
        deleteOldDirs(meta.activeGeneration)
    }

    @Query(
        """
        SELECT category, SUM(sizeBytes) AS totalSizeBytes, COUNT(*) AS fileCount
        FROM file_index
        WHERE scanGeneration = :generation
        GROUP BY category
        """
    )
    suspend fun queryCategoryTotals(generation: Long): List<CategoryAggregateRow>

    @Query(
        """
        SELECT
            (SELECT COUNT(*) FROM dir_summary WHERE scanGeneration = :generation AND parentPath = :parentPath) +
            (SELECT COUNT(*) FROM file_index WHERE scanGeneration = :generation AND parentPath = :parentPath)
        """
    )
    suspend fun countDirectChildren(generation: Long, parentPath: String): Int

    /**
     * 合并查询某目录的直接子目录与直接子文件，按占用字节数从大到小分页。
     */
    @Query(
        """
        SELECT path, name, 1 AS isDirectory, totalSizeBytes AS sizeBytes, logicalSizeBytes AS logicalBytes,
               directItemCount AS itemCount, modifiedAtMillis, 0 AS isTrashed
        FROM dir_summary
        WHERE scanGeneration = :generation AND parentPath = :parentPath
        UNION ALL
        SELECT path, name, 0 AS isDirectory, sizeBytes, logicalBytes,
               1 AS itemCount, modifiedAtMillis, isTrashed
        FROM file_index
        WHERE scanGeneration = :generation AND parentPath = :parentPath
        ORDER BY sizeBytes DESC, name ASC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun queryDirectoryChildren(
        generation: Long,
        parentPath: String,
        limit: Int,
        offset: Int,
    ): List<DirectoryChildRow>

    /**
     * 当启用 Top-N 折叠时，计算被折叠掉的“其余 N 项”总占用大小。
     */
    @Query(
        """
        SELECT COALESCE(SUM(sizeBytes), 0) FROM (
            SELECT totalSizeBytes AS sizeBytes, name
            FROM dir_summary
            WHERE scanGeneration = :generation AND parentPath = :parentPath
            UNION ALL
            SELECT sizeBytes, name
            FROM file_index
            WHERE scanGeneration = :generation AND parentPath = :parentPath
            ORDER BY sizeBytes DESC, name ASC
            LIMIT -1 OFFSET :skipCount
        )
        """
    )
    suspend fun sumCollapsedChildrenBytes(
        generation: Long,
        parentPath: String,
        skipCount: Int,
    ): Long

    // --- 阶段 2 新增：按分类检索与已删除记录清理 ---

    @Query(
        """
        SELECT COUNT(*) FROM file_index
        WHERE scanGeneration = :generation
          AND category = :category
          AND isTrashed = 0
          AND (:keyword = '' OR name LIKE '%' || :keyword || '%' OR parentPath LIKE '%' || :keyword || '%')
        """
    )
    suspend fun countFilesByCategory(
        generation: Long,
        category: String,
        keyword: String,
    ): Int

    @Query(
        """
        SELECT * FROM file_index
        WHERE scanGeneration = :generation
          AND category = :category
          AND isTrashed = 0
          AND (:keyword = '' OR name LIKE '%' || :keyword || '%' OR parentPath LIKE '%' || :keyword || '%')
        ORDER BY
          CASE WHEN :sortMode = 'SIZE_DESC' THEN sizeBytes END DESC,
          CASE WHEN :sortMode = 'MODIFIED_DESC' THEN modifiedAtMillis END DESC,
          CASE WHEN :sortMode = 'NAME_ASC' THEN name END ASC,
          sizeBytes DESC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun queryFilesByCategory(
        generation: Long,
        category: String,
        keyword: String,
        sortMode: String,
        limit: Int,
        offset: Int,
    ): List<FileIndexEntity>

    @Query(
        """
        SELECT * FROM file_index
        WHERE scanGeneration = :generation
          AND isTrashed = 0
          AND (parentPath = :dirPrefix OR parentPath LIKE :dirPrefix || '/%')
        """
    )
    suspend fun queryFilesUnderDirectory(
        generation: Long,
        dirPrefix: String,
    ): List<FileIndexEntity>

    @Query("DELETE FROM file_index WHERE scanGeneration = :generation AND path IN (:paths)")
    suspend fun deleteFilesByPaths(generation: Long, paths: List<String>)

    // --- 新增：跨分类检索、MIME 过滤、DocumentsProvider 列表与删文件后目录汇总同步 ---

    @Query("SELECT * FROM file_index WHERE scanGeneration = :generation AND path IN (:paths)")
    suspend fun queryFilesByPaths(generation: Long, paths: List<String>): List<FileIndexEntity>

    @Query(
        """
        SELECT * FROM file_index
        WHERE scanGeneration = :generation
          AND category = :category
          AND isTrashed = 0
          AND (:keyword = '' OR name LIKE '%' || :keyword || '%' OR parentPath LIKE '%' || :keyword || '%')
        ORDER BY
          CASE WHEN :sortMode = 'SIZE_DESC' THEN sizeBytes END DESC,
          CASE WHEN :sortMode = 'MODIFIED_DESC' THEN modifiedAtMillis END DESC,
          CASE WHEN :sortMode = 'NAME_ASC' THEN name END ASC,
          sizeBytes DESC
        """
    )
    suspend fun queryAllFilesByCategory(
        generation: Long,
        category: String,
        keyword: String,
        sortMode: String,
    ): List<FileIndexEntity>

    @Query(
        """
        SELECT COUNT(*) FROM file_index
        WHERE scanGeneration = :generation
          AND isTrashed = 0
          AND (:keyword = '' OR name LIKE '%' || :keyword || '%' OR parentPath LIKE '%' || :keyword || '%')
        """
    )
    suspend fun countNonTrashedFiles(
        generation: Long,
        keyword: String,
    ): Int

    @Query(
        """
        SELECT * FROM file_index
        WHERE scanGeneration = :generation
          AND isTrashed = 0
          AND (:keyword = '' OR name LIKE '%' || :keyword || '%' OR parentPath LIKE '%' || :keyword || '%')
        ORDER BY
          CASE WHEN :sortMode = 'SIZE_DESC' THEN sizeBytes END DESC,
          CASE WHEN :sortMode = 'MODIFIED_DESC' THEN modifiedAtMillis END DESC,
          CASE WHEN :sortMode = 'NAME_ASC' THEN name END ASC,
          modifiedAtMillis DESC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun queryNonTrashedFiles(
        generation: Long,
        keyword: String,
        sortMode: String,
        limit: Int,
        offset: Int,
    ): List<FileIndexEntity>

    @Query(
        """
        SELECT * FROM file_index
        WHERE scanGeneration = :generation
          AND isTrashed = 0
          AND (:keyword = '' OR name LIKE '%' || :keyword || '%' OR parentPath LIKE '%' || :keyword || '%')
        ORDER BY
          CASE WHEN :sortMode = 'SIZE_DESC' THEN sizeBytes END DESC,
          CASE WHEN :sortMode = 'MODIFIED_DESC' THEN modifiedAtMillis END DESC,
          CASE WHEN :sortMode = 'NAME_ASC' THEN name END ASC,
          modifiedAtMillis DESC
        """
    )
    suspend fun queryAllNonTrashedFiles(
        generation: Long,
        keyword: String,
        sortMode: String,
    ): List<FileIndexEntity>

    @Query(
        """
        SELECT * FROM file_index
        WHERE scanGeneration = :generation
          AND category = :category
          AND isTrashed = 0
        ORDER BY modifiedAtMillis DESC, sizeBytes DESC
        LIMIT :limit
        """
    )
    suspend fun queryRecentFilesByCategory(
        generation: Long,
        category: String,
        limit: Int,
    ): List<FileIndexEntity>

    @Query(
        """
        UPDATE dir_summary
        SET totalSizeBytes = MAX(0, totalSizeBytes - :deltaDisk),
            logicalSizeBytes = MAX(0, logicalSizeBytes - :deltaLogical),
            fileCount = MAX(0, fileCount - :deltaFiles),
            directItemCount = MAX(0, directItemCount - :deltaDirectItems),
            trashedSizeBytes = MAX(0, trashedSizeBytes - :deltaTrashed)
        WHERE scanGeneration = :generation AND path = :dirPath
        """
    )
    suspend fun decrementDirSummary(
        generation: Long,
        dirPath: String,
        deltaDisk: Long,
        deltaLogical: Long,
        deltaFiles: Int,
        deltaDirectItems: Int,
        deltaTrashed: Long,
    )

    @Query(
        """
        UPDATE scan_meta
        SET totalScannedFiles = MAX(0, totalScannedFiles - :deltaFiles),
            publicFilesTotalBytes = MAX(0, publicFilesTotalBytes - :deltaPublicBytes),
            trashedTotalBytes = MAX(0, trashedTotalBytes - :deltaTrashedBytes)
        WHERE id = 1 AND activeGeneration = :generation
        """
    )
    suspend fun decrementScanMeta(
        generation: Long,
        deltaFiles: Int,
        deltaPublicBytes: Long,
        deltaTrashedBytes: Long,
    )

    /**
     * 在单个数据库事务内同步清理已删除的文件索引，并逐层扣减祖先目录的体积汇总与扫描元信息，
     * 确保目录透视与宏观总账立即保持一致。
     */
    @Transaction
    suspend fun removeDeletedFilesAndUpdateSummaries(
        generation: Long,
        rootPath: String,
        deletedPaths: List<String>,
    ) {
        if (deletedPaths.isEmpty()) return
        val distinctPaths = deletedPaths.distinct()

        // 1. 先查出即将删除的索引记录，用于精确计算每一级目录需要扣减的字节与文件数
        val removedEntities = mutableListOf<FileIndexEntity>()
        distinctPaths.chunked(200).forEach { chunk ->
            removedEntities += queryFilesByPaths(generation, chunk)
        }

        // 2. 删除 file_index 中的记录
        distinctPaths.chunked(200).forEach { chunk ->
            deleteFilesByPaths(generation, chunk)
        }

        if (removedEntities.isEmpty()) return

        // 3. 聚合每个祖先目录要扣减的汇总量
        class DirDelta(
            var disk: Long = 0L,
            var logical: Long = 0L,
            var files: Int = 0,
            var directItems: Int = 0,
            var trashed: Long = 0L,
        )

        val dirDeltas = LinkedHashMap<String, DirDelta>()
        var totalRemovedFiles = 0
        var totalRemovedPublicBytes = 0L
        var totalRemovedTrashedBytes = 0L

        for (entity in removedEntities) {
            totalRemovedFiles += 1
            val trashedPart = if (entity.isTrashed) entity.sizeBytes else 0L
            val publicPart = if (!entity.isTrashed) entity.sizeBytes else 0L
            totalRemovedPublicBytes += publicPart
            totalRemovedTrashedBytes += trashedPart

            val ancestors = StoragePathRules.collectAncestorDirectories(rootPath, entity.parentPath)
            ancestors.forEachIndexed { index, dirPath ->
                val delta = dirDeltas.getOrPut(dirPath) { DirDelta() }
                delta.disk += entity.sizeBytes
                delta.logical += entity.logicalBytes
                delta.files += 1
                // 只有直接父目录才需要扣减直接子项数量；上层祖先的直接子项是子文件夹，不应扣减
                if (index == 0) {
                    delta.directItems += 1
                }
                delta.trashed += trashedPart
            }
        }

        // 4. 更新目录汇总表与扫描元信息表
        for ((dirPath, delta) in dirDeltas) {
            decrementDirSummary(
                generation = generation,
                dirPath = dirPath,
                deltaDisk = delta.disk,
                deltaLogical = delta.logical,
                deltaFiles = delta.files,
                deltaDirectItems = delta.directItems,
                deltaTrashed = delta.trashed,
            )
        }
        decrementScanMeta(
            generation = generation,
            deltaFiles = totalRemovedFiles,
            deltaPublicBytes = totalRemovedPublicBytes,
            deltaTrashedBytes = totalRemovedTrashedBytes,
        )
    }
}
