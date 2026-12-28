package com.twetf.dividend

import android.content.Context
import com.twetf.dividend.billing.BillingManager
import com.twetf.dividend.data.PortfolioRepository
import com.twetf.dividend.data.local.AppDatabase
import com.twetf.dividend.data.local.BackupManager
import com.twetf.dividend.data.remote.EtfSyncRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json

/**
 * Lightweight manual dependency injection container accessible via `(application as DividendApp).container`.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        prettyPrint = true
    }

    val database: AppDatabase = AppDatabase.getInstance(appContext)

    val backupManager: BackupManager = BackupManager(database, json)

    val etfSyncRepository: EtfSyncRepository = EtfSyncRepository(
        context = appContext,
        database = database,
        json = json
    )

    val portfolioRepository: PortfolioRepository = PortfolioRepository(
        database = database,
        backupManager = backupManager
    )

    val billingManager: BillingManager = BillingManager(appContext)
}
