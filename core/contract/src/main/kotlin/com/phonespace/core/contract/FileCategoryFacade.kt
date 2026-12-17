package com.phonespace.core.contract

import com.phonespace.core.common.PageRequest
import com.phonespace.core.common.PageResult

/**
 * 按文件类型快速找文件 & 公共下载残留清理门面接口。
 */
interface FileCategoryFacade {
    /**
     * 获取公共目录各文件大类的数量与体积聚合。
     *
     * @param mimeTypes 可选 MIME 过滤列表（为空或包含通配所有类型时统计全部文件，供第三方选文件场景使用）
     */
    suspend fun getCategorySummaries(
        mimeTypes: List<String> = emptyList(),
    ): TaskState<List<CategorySummaryItem>>

    /**
     * 按大类分页检索文件（支持体积/时间/名称排序、关键词搜索和可选 MIME 过滤）。
     */
    suspend fun listFilesByCategory(
        category: StorageFileCategory,
        page: PageRequest = PageRequest(0, 40),
        sortBy: FileSortBy = FileSortBy.SIZE_DESC,
        query: String = "",
        mimeTypes: List<String> = emptyList(),
    ): TaskState<PageResult<IndexedFileItem>>

    /**
     * 跨大类检索公共存储文件（可用于全局“找文件”或第三方软件拉起选文件时直接搜索）。
     *
     * @param categories 限定检索的分类集合，为空表示不限分类（不含回收站 TRASHED）
     * @param mimeTypes 可选 MIME 类型过滤条件
     */
    suspend fun searchPublicFiles(
        page: PageRequest = PageRequest(0, 40),
        sortBy: FileSortBy = FileSortBy.MODIFIED_DESC,
        query: String = "",
        categories: Set<StorageFileCategory> = emptySet(),
        mimeTypes: List<String> = emptyList(),
    ): TaskState<PageResult<IndexedFileItem>>

    /** 扫描公共 Download 目录中的废弃安装包、大压缩包、临时残留与重复下载文件 */
    suspend fun scanDownloadResiduals(forceRescan: Boolean = false): TaskState<DownloadCleanupSnapshot>

    /** 安全删除用户勾选的无害公共文件（严禁操作私有目录与系统受保护路径） */
    suspend fun deletePublicFiles(paths: List<String>): TaskState<DeleteFilesResult>

    /** 生成“用系统应用打开单个公共文件”的交互凭证（由 UI 层交给 SystemActionLauncher 执行） */
    suspend fun createOpenFileAction(path: String): TaskState<PendingSystemAction>

    /** 生成“批量转发/分享公共文件”的交互凭证（单次最多 [PublicFileActionLimits.MAX_SHARE_BATCH_COUNT] 个） */
    suspend fun createShareFilesAction(paths: List<String>): TaskState<PendingSystemAction>

    /** 校验第三方软件选文件模式下用户勾选的公共文件路径是否合法且符合 MIME 要求 */
    suspend fun validateExternalPickSelection(
        paths: List<String>,
        request: ExternalFilePickRequest,
    ): TaskState<ExternalPickValidationResult>
}
