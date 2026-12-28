package com.twetf.dividend.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.twetf.dividend.DividendApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Central coordinator for refreshing both Glance widgets and maintaining
 * the 6-hour periodic background sync worker.
 */
object WidgetUpdater {
    private const val PERIODIC_WORK_NAME = "tw_etf_widget_periodic_update"
    private const val UPDATE_INTERVAL_HOURS = 6L

    private val fallbackScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Preserved public entry point called by DividendApp, UI screens, and theme changes.
     * Triggers an immediate Glance redraw of both widgets and ensures the 6-hour
     * [WidgetUpdateWorker] is scheduled with [ExistingPeriodicWorkPolicy.KEEP].
     */
    fun requestUpdateAll(context: Context) {
        val appContext = context.applicationContext
        ensurePeriodicWork(appContext)

        val scope = (appContext as? DividendApp)?.container?.appScope ?: fallbackScope
        scope.launch {
            updateAllNow(appContext)
        }
    }

    /**
     * Suspends until both Glance widgets have finished updating their RemoteViews.
     */
    suspend fun updateAllNow(context: Context) {
        val appContext = context.applicationContext
        runCatching {
            DividendSummaryWidget().updateAll(appContext)
        }
        runCatching {
            PortfolioSummaryWidget().updateAll(appContext)
        }
    }

    /**
     * Enqueues the 6-hour periodic background sync & widget refresh job if not already scheduled.
     */
    fun ensurePeriodicWork(context: Context) {
        val appContext = context.applicationContext
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(
                UPDATE_INTERVAL_HOURS,
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
