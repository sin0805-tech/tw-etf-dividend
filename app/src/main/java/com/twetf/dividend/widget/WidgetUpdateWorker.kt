package com.twetf.dividend.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.twetf.dividend.DividendApp

/**
 * Periodic WorkManager task (every 6 hours when connected) that syncs after-hours ETF quotes
 * and dividends via [com.twetf.dividend.data.remote.EtfSyncRepository] and refreshes both
 * home-screen Glance widgets.
 */
class WidgetUpdateWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? DividendApp ?: return Result.success()
        val container = app.container

        runCatching {
            container.database.seedIfEmpty(app, container.json)
        }
        runCatching {
            container.etfSyncRepository.syncIfNeeded(force = false)
        }
        runCatching {
            WidgetUpdater.updateAllNow(app)
        }

        return Result.success()
    }
}
