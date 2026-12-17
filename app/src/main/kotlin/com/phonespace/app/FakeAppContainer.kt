package com.phonespace.app

import com.phonespace.core.contract.AppSpaceFacade
import com.phonespace.core.contract.FileCategoryFacade
import com.phonespace.core.contract.PhotoSwipeFacade
import com.phonespace.core.contract.SpaceAppContainer
import com.phonespace.core.contract.StorageBillFacade
import com.phonespace.core.contract.StorageOverviewFacade
import com.phonespace.core.contract.SystemStatusFacade
import com.phonespace.core.fake.FakeAppSpaceFacade
import com.phonespace.core.fake.FakeFileCategoryFacade
import com.phonespace.core.fake.FakePhotoSwipeFacade
import com.phonespace.core.fake.FakePreset
import com.phonespace.core.fake.FakePublicFileState
import com.phonespace.core.fake.FakeStorageBillFacade
import com.phonespace.core.fake.FakeStorageOverviewFacade
import com.phonespace.core.fake.FakeSystemStatusFacade

/**
 * 假数据环境的手工 DI 容器：用于在阶段 2/3 脱离真机调试 7 种极端空间状态与交互。
 */
class FakeAppContainer(
    initialPreset: FakePreset = FakePreset.NORMAL,
) : SpaceAppContainer {

    override val isFakeMode: Boolean = true

    var currentPreset: FakePreset = initialPreset
        private set

    // 共享模拟文件删除状态，确保“目录透视”与“找文件”在假数据模式下也联动一致
    private val sharedPublicFileState = FakePublicFileState()

    val fakeSystemStatusFacade: FakeSystemStatusFacade = FakeSystemStatusFacade(initialPreset)
    val fakeStorageOverviewFacade: FakeStorageOverviewFacade =
        FakeStorageOverviewFacade(initialPreset, sharedPublicFileState)
    val fakeAppSpaceFacade: FakeAppSpaceFacade = FakeAppSpaceFacade(initialPreset)
    val fakeFileCategoryFacade: FakeFileCategoryFacade =
        FakeFileCategoryFacade(initialPreset, sharedPublicFileState)
    val fakeStorageBillFacade: FakeStorageBillFacade = FakeStorageBillFacade(initialPreset)
    val fakePhotoSwipeFacade: FakePhotoSwipeFacade = FakePhotoSwipeFacade(initialPreset)

    override val systemStatusFacade: SystemStatusFacade
        get() = fakeSystemStatusFacade

    override val storageOverviewFacade: StorageOverviewFacade
        get() = fakeStorageOverviewFacade

    override val appSpaceFacade: AppSpaceFacade
        get() = fakeAppSpaceFacade

    override val fileCategoryFacade: FileCategoryFacade
        get() = fakeFileCategoryFacade

    override val storageBillFacade: StorageBillFacade
        get() = fakeStorageBillFacade

    override val photoSwipeFacade: PhotoSwipeFacade
        get() = fakePhotoSwipeFacade

    /** 一键同步切换全部 6 个假数据门面的测试预设 */
    fun switchPreset(preset: FakePreset) {
        currentPreset = preset
        fakeSystemStatusFacade.switchPreset(preset)
        fakeStorageOverviewFacade.switchPreset(preset)
        fakeAppSpaceFacade.switchPreset(preset)
        fakeFileCategoryFacade.switchPreset(preset)
        fakeStorageBillFacade.switchPreset(preset)
        fakePhotoSwipeFacade.switchPreset(preset)
    }
}
