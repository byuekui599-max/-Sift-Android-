package com.phonespace.core.contract

/**
 * 空间统计数字的数据来源标注（向用户透明解释“这个数字从哪儿算出来的”）。
 */
enum class DataSourceKind {
    /** 真实遍历公共目录得到 */
    TRAVERSED,

    /** 通过系统 StorageStatsManager + 已安装列表统计合成（如红色私有目录虚拟节点） */
    STATS_SYNTHESIZED,

    /** 由总容量与已知分项做减法推算得到（如“系统与其他”） */
    INFERRED,
}

/**
 * 统计精度标签：让总账对账模型“讲得清、不糊弄”。
 */
enum class AccuracyLevel {
    /** 精确值（如已完成真实目录遍历或按 UID 去重后的系统统计） */
    EXACT,

    /** 估算值（如首屏秒级概览尚未完成后台校准，或未授全权时的分区估算） */
    ESTIMATED,
}

/**
 * 本地媒体大类，用于缩略图加载器决定解码策略。
 */
enum class MediaKind {
    IMAGE,
    VIDEO,
    AUDIO,
    OTHER,
}

/**
 * 纯 Kotlin 缩略图标识键：用来替代 Android Uri / File 穿过契约层。
 *
 * 界面层只需把这个值对象交给 Coil，由 :app 层注册的自定义 Fetcher
 * 在本地安全解析为 MediaStore 缩略图或视频帧，彻底隔离 Android 细节。
 *
 * @property mediaId MediaStore 中的媒体记录 ID（若未知可为 null，回退到 path）
 * @property filePath 本地文件绝对路径
 * @property mediaKind 媒体类型（图片/视频等）
 * @property isTrashed 是否处于回收站中（回收站文件需要特殊的查询参数才能取到缩略图）
 */
data class MediaThumbnailKey(
    val mediaId: Long?,
    val filePath: String,
    val mediaKind: MediaKind,
    val isTrashed: Boolean = false,
)
