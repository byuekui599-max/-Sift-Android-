package com.phonespace.app

import android.content.Context
import com.phonespace.core.contract.AppSpaceFacade
import com.phonespace.core.contract.FileCategoryFacade
import com.phonespace.core.contract.PhotoSwipeFacade
import com.phonespace.core.contract.SpaceAppContainer
import com.phonespace.core.contract.StorageBillFacade
import com.phonespace.core.contract.StorageOverviewFacade
import com.phonespace.core.contract.SystemStatusFacade
import com.phonespace.core.impl.AndroidSystemActionRegistry
import com.phonespace.core.impl.LocalLogStore
import com.phonespace.core.impl.RealImplRuntime

/**
 * 真实环境的手工 DI 容器：把底层全部 6 大业务门面暴露给界面层，同时彻底隐藏 Room 等内部库细节。
 */
class RealAppContainer(
    appContext: Context,
) : SpaceAppContainer {

    override val isFakeMode: Boolean = false

    private val runtime = RealImplRuntime(appContext)

    val logStore: LocalLogStore = runtime.logStore
    val actionRegistry: AndroidSystemActionRegistry = runtime.actionRegistry

    override val systemStatusFacade: SystemStatusFacade = runtime.systemStatusFacade
    override val appSpaceFacade: AppSpaceFacade = runtime.appSpaceFacade
    override val storageOverviewFacade: StorageOverviewFacade = runtime.storageOverviewFacade
    override val fileCategoryFacade: FileCategoryFacade = runtime.fileCategoryFacade
    override val storageBillFacade: StorageBillFacade = runtime.storageBillFacade
    override val photoSwipeFacade: PhotoSwipeFacade = runtime.photoSwipeFacade
}
