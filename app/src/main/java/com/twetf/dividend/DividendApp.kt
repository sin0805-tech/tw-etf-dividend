package com.twetf.dividend

import android.app.Application
import com.twetf.dividend.widget.WidgetUpdater
import kotlinx.coroutines.launch

class DividendApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        // Seed default broker + offline ETF data immediately, then attempt throttled background sync.
        container.appScope.launch {
            container.database.seedIfEmpty(this@DividendApp, container.json)
            container.etfSyncRepository.syncIfNeeded(force = false)
            WidgetUpdater.requestUpdateAll(this@DividendApp)
        }

        // Connect Play Billing lazily to restore cached/existing Pro unlock status.
        container.billingManager.startConnection()
    }
}
