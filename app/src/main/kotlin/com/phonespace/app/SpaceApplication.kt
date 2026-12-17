package com.phonespace.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.phonespace.core.contract.SpaceAppContainer
import com.phonespace.core.impl.AndroidSystemActionRegistry
import com.phonespace.core.impl.bills.WeeklySnapshotWorker

/**
 * 应用入口：初始化手工 DI 容器、调度每周轻量快照任务并装配纯本地版 Coil ImageLoader。
 */
class SpaceApplication : Application(), SingletonImageLoader.Factory {

    lateinit var realContainer: RealAppContainer
        private set

    lateinit var fakeContainer: FakeAppContainer
        private set

    /** 当前激活的容器（阶段 3 可切换为 fakeContainer 精雕界面） */
    var activeContainer: SpaceAppContainer
        get() = _activeContainer
        private set(value) {
            _activeContainer = value
        }

    private lateinit var _activeContainer: SpaceAppContainer

    override fun onCreate() {
        super.onCreate()
        realContainer = RealAppContainer(applicationContext)
        fakeContainer = FakeAppContainer()
        // 正式版 (Release) 默认绑定真实手机存储容器；Debug 调试版默认假数据并可通过调试栏切换对照
        _activeContainer = if (BuildConfig.DEBUG) fakeContainer else realContainer
        realContainer.logStore.log(
            "App",
            "应用启动，当前模式=${if (BuildConfig.DEBUG) "Fake(Debug开发调试)" else "Real(正式版)"}",
        )

        // 注册每周轻量空间快照定时任务（不带任何联网约束）
        runCatching { WeeklySnapshotWorker.scheduleWeekly(applicationContext) }
    }

    /**
     * 仅在 Debug 开发调试期允许切换假数据实现；正式版强制锁定真实存储容器以防误切演示数据。
     */
    fun switchContainerMode(useFake: Boolean) {
        val effectiveFake = BuildConfig.DEBUG && useFake
        activeContainer = if (effectiveFake) fakeContainer else realContainer
        realContainer.logStore.log("App", "切换数据源容器: useFake=$effectiveFake")
    }

    fun realActionRegistry(): AndroidSystemActionRegistry = realContainer.actionRegistry

    /**
     * 构建纯本地版 Coil ImageLoader：不装配任何网络组件，挂载 MediaThumbnailKey 自定义本地 Fetcher。
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(MediaThumbnailFetcher.Factory(applicationContext))
            }
            .build()
    }
}
