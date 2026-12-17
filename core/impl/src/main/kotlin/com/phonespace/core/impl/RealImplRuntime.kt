package com.phonespace.core.impl

import android.content.Context
import com.phonespace.core.contract.AppSpaceFacade
import com.phonespace.core.contract.FileCategoryFacade
import com.phonespace.core.contract.PhotoSwipeFacade
import com.phonespace.core.contract.StorageBillFacade
import com.phonespace.core.contract.StorageOverviewFacade
import com.phonespace.core.contract.SystemStatusFacade
import com.phonespace.core.impl.db.SpaceDatabase
import com.phonespace.core.impl.knowledge.KnowledgeAssetRepository
import com.phonespace.core.impl.scanner.MediaStoreQuickScanner
import com.phonespace.core.impl.scanner.PublicStorageScanner

/**
 * 封装 :core:impl 内部的全部真实底层组件装配（把 Room 数据库、知识库与扫描器完全隐藏在 :core:impl 内部，
 * 不让 :app 壳工程直接依赖 Room 类型）。
 */
class RealImplRuntime(
    appContext: Context,
) {
    val logStore: LocalLogStore = LocalLogStore(appContext)
    val actionRegistry: AndroidSystemActionRegistry = AndroidSystemActionRegistry()

    private val database: SpaceDatabase = SpaceDatabase.getInstance(appContext)
    private val knowledgeRepo = KnowledgeAssetRepository()

    private val realSystemStatusFacade = RealSystemStatusFacade(
        context = appContext,
        actionRegistry = actionRegistry,
        logStore = logStore,
    )
    val systemStatusFacade: SystemStatusFacade = realSystemStatusFacade

    private val realAppSpaceFacade = RealAppSpaceFacade(
        context = appContext,
        actionRegistry = actionRegistry,
        knowledgeRepo = knowledgeRepo,
        logStore = logStore,
    )
    val appSpaceFacade: AppSpaceFacade = realAppSpaceFacade

    private val quickScanner = MediaStoreQuickScanner(
        context = appContext,
        logStore = logStore,
    )
    private val fullScanner = PublicStorageScanner(
        fileIndexDao = database.fileIndexDao(),
        logStore = logStore,
    )

    /** 供“目录透视”与“找文件”共用的公共文件删除/打开/转发/选文件校验引擎 */
    private val fileOperationsEngine = PublicFileOperationsEngine(
        context = appContext,
        fileIndexDao = database.fileIndexDao(),
        actionRegistry = actionRegistry,
        logStore = logStore,
    )

    val storageOverviewFacade: StorageOverviewFacade = RealStorageOverviewFacade(
        fileIndexDao = database.fileIndexDao(),
        quickScanner = quickScanner,
        fullScanner = fullScanner,
        appSpaceFacade = realAppSpaceFacade,
        systemStatusFacade = realSystemStatusFacade,
        knowledgeRepo = knowledgeRepo,
        fileOperationsEngine = fileOperationsEngine,
        logStore = logStore,
    )

    val fileCategoryFacade: FileCategoryFacade = RealFileCategoryFacade(
        context = appContext,
        fileIndexDao = database.fileIndexDao(),
        fileOperationsEngine = fileOperationsEngine,
        logStore = logStore,
    )

    val storageBillFacade: StorageBillFacade = RealStorageBillFacade(
        context = appContext,
        billDao = database.storageBillDao(),
        appSpaceFacade = realAppSpaceFacade,
        logStore = logStore,
    )

    val photoSwipeFacade: PhotoSwipeFacade = RealPhotoSwipeFacade(
        context = appContext,
        photoAnalysisDao = database.photoAnalysisDao(),
        actionRegistry = actionRegistry,
        logStore = logStore,
    )
}
