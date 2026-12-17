package com.phonespace.core.common

/**
 * 通用分页请求参数。
 *
 * 为什么要求全列表默认分页：当手机目录或文件数量达到几万个时，
 * 一次性把全部条目传到界面会导致内存飙升甚至卡死，因此所有列表接口统一走分页。
 *
 * @property offset 起始偏移量（从 0 开始，必须 >= 0）
 * @property limit 本页最多返回多少条（必须在 1..500 之间，避免单次拉取过大）
 */
data class PageRequest(
    val offset: Int = 0,
    val limit: Int = 50,
) {
    init {
        require(offset >= 0) { "分页起始位置 offset 不能为负数，当前值: $offset" }
        require(limit in 1..500) { "单页条数 limit 必须在 1 到 500 之间，当前值: $limit" }
    }
}

/**
 * 通用分页返回结果。
 *
 * @property items 当前页的数据列表
 * @property totalCount 满足条件的总记录数（便于界面显示“共 N 项”）
 * @property offset 本页对应的起始偏移量
 * @property hasMore 是否还有下一页数据
 */
data class PageResult<out T>(
    val items: List<T>,
    val totalCount: Int,
    val offset: Int,
    val hasMore: Boolean,
)
