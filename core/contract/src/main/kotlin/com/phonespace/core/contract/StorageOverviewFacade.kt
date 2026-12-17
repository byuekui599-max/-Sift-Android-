package com.phonespace.core.contract

import com.phonespace.core.common.PageRequest
import kotlinx.coroutines.flow.StateFlow

/**
 * 全盘空间可视化、两阶段扫描与真实目录浏览门面接口。
 */
interface StorageOverviewFacade {
    /** 持续观察全盘扫描进展、总账对账结果与概念层归属关系树 */
    val overviewState: StateFlow<TaskState<StorageOverviewSnapshot>>

    /**
     * 启动或刷新两阶段扫描：
     * - 阶段 A 先通过 MediaStore 秒级出首屏；
     * - 阶段 B（若具备所有文件权限）在后台限流并发遍历公共目录并更新 Room 索引。
     *
     * @param forceFullRecalibration 为 true 时忽略本地已有快照，强制重新运行完整后台校准
     */
    suspend fun startOrRefreshScan(forceFullRecalibration: Boolean = false)

    /**
     * 分页查询真实公共目录的子项列表（按体积从大到小排序）。
     *
     * @param path 目标目录绝对路径
     * @param page 分页参数
     * @param topNCollapseLimit 可选 Top-N 折叠上限（传入后超出前 N 项的条目会聚合进 collapsedOtherCount/Bytes）
     */
    suspend fun listDirectory(
        path: String,
        page: PageRequest = PageRequest(0, 30),
        topNCollapseLimit: Int? = null,
    ): TaskState<DirectoryListing>

    /**
     * 查询目录的“说人话”大白话百科解释（支持传完整路径或目录名）。
     */
    suspend fun explainFolder(folderNameOrPath: String): FolderExplanation

    /**
     * 在目录透视中安全批量删除公共文件（严禁操作私有目录、系统受保护路径及回收站条目）。
     */
    suspend fun deletePublicFiles(paths: List<String>): TaskState<DeleteFilesResult>

    /**
     * 生成“用系统应用打开单个公共文件”的交互凭证（由 UI 层交给 SystemActionLauncher 执行）。
     */
    suspend fun createOpenFileAction(path: String): TaskState<PendingSystemAction>

    /**
     * 生成“批量转发/分享公共文件”的交互凭证（单次最多 [PublicFileActionLimits.MAX_SHARE_BATCH_COUNT] 个）。
     */
    suspend fun createShareFilesAction(paths: List<String>): TaskState<PendingSystemAction>
}
