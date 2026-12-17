package com.phonespace.core.impl.bills

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.phonespace.core.impl.LocalLogStore
import com.phonespace.core.impl.RealAppSpaceFacade
import com.phonespace.core.impl.AndroidSystemActionRegistry
import com.phonespace.core.impl.RealStorageBillFacade
import com.phonespace.core.impl.db.SpaceDatabase
import com.phonespace.core.impl.knowledge.KnowledgeAssetRepository
import java.util.concurrent.TimeUnit

/**
 * 尽力而为的每周空间轻量快照 WorkManager 后台任务。
 *
 * 注意：国产定制 ROM 常会限制后台定时唤醒，因此每次打开 App 回到前台时
 * 也会同步调 checkAndCaptureSnapshotIfNeeded() 自动补拍，双保险保证账单不丢。
 */
class WeeklySnapshotWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val logStore = LocalLogStore(applicationContext)
            val db = SpaceDatabase.getInstance(applicationContext)
            val registry = AndroidSystemActionRegistry()
            val appFacade = RealAppSpaceFacade(
                context = applicationContext,
                actionRegistry = registry,
                knowledgeRepo = KnowledgeAssetRepository(),
                logStore = logStore,
            )
            val billFacade = RealStorageBillFacade(
                context = applicationContext,
                billDao = db.storageBillDao(),
                appSpaceFacade = appFacade,
                logStore = logStore,
            )
            billFacade.checkAndCaptureSnapshotIfNeeded()
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "phonespace_weekly_light_snapshot"

        /**
         * 注册 7 天周期的轻量快照后台任务（无网络约束，完全纯本地执行）。
         */
        fun scheduleWeekly(context: Context) {
            val request = PeriodicWorkRequestBuilder<WeeklySnapshotWorker>(7, TimeUnit.DAYS)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
