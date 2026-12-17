package com.phonespace.core.contract

/**
 * 手工依赖注入根容器契约（取代 Hilt）：
 *
 * 1. :app 负责按环境装配 RealAppContainer（真机核心实现）或 FakeAppContainer（假数据工厂）；
 * 2. :feature:* 界面模块只面向这个纯 Kotlin 接口编程，绝对看不到任何底层实现细节；
 * 3. 阶段 2 已定型并挂载全部 6 大业务门面，阶段 3 将冻结此契约专心精雕 UI。
 */
interface SpaceAppContainer {
    /** 当前是否处于假数据模式（便于界面在调试期显示明显标识） */
    val isFakeMode: Boolean

    /** 1. 系统权限、零联网自检与离线日志导出门面 */
    val systemStatusFacade: SystemStatusFacade

    /** 2. 全盘空间可视化、两阶段扫描与真实目录浏览门面 */
    val storageOverviewFacade: StorageOverviewFacade

    /** 3. App 私有空间三笔账透视与清理指路门面 */
    val appSpaceFacade: AppSpaceFacade

    /** 4. 按文件类型找文件与公共下载残留清理门面 */
    val fileCategoryFacade: FileCategoryFacade

    /** 5. 每周空间变化账单与轻量快照门面 */
    val storageBillFacade: StorageBillFacade

    /** 6. 左右滑卡废片清理与 App 内回收站门面 */
    val photoSwipeFacade: PhotoSwipeFacade
}
