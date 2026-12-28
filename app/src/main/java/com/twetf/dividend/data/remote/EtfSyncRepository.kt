package com.twetf.dividend.data.remote

import android.content.Context
import com.twetf.dividend.data.local.AppDatabase
import com.twetf.dividend.data.local.CachedDividendEntity
import com.twetf.dividend.data.local.CachedPriceEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class RemoteMetaDto(
    val version: String,
    @SerialName("prices_date")
    val pricesDate: String = "",
    @SerialName("prices_count")
    val pricesCount: Int = 0,
    @SerialName("dividends_count")
    val dividendsCount: Int = 0,
    @SerialName("updated_at")
    val updatedAt: String = ""
)

@Serializable
data class RemotePriceDto(
    @SerialName("c")
    val code: String,
    @SerialName("n")
    val name: String,
    @SerialName("m")
    val market: String,
    @SerialName("p")
    val closePrice: Double,
    @SerialName("chg")
    val change: Double = 0.0,
    @SerialName("d")
    val date: String
)

@Serializable
data class RemoteDividendDto(
    @SerialName("c")
    val code: String,
    @SerialName("n")
    val name: String,
    @SerialName("ex")
    val exDate: String,
    @SerialName("cash")
    val cashDividend: Double = 0.0,
    @SerialName("stock")
    val stockDividend: Double = 0.0,
    @SerialName("src")
    val source: String
)

sealed interface SyncResult {
    data class Updated(
        val version: String,
        val pricesDate: String,
        val pricesCount: Int,
        val dividendsCount: Int
    ) : SyncResult

    data class UpToDate(val version: String) : SyncResult
    data object Throttled : SyncResult
    data class OfflineError(val message: String) : SyncResult
}

data class SyncStatus(
    val isSyncing: Boolean = false,
    val lastVersion: String? = null,
    val lastPricesDate: String? = null,
    val lastSyncEpochMs: Long = 0L,
    val lastError: String? = null
)

/**
 * Fetches static JSON files served from GitHub Pages (`meta.json`, `etf_prices.json`,
 * `etf_dividends.json`) with 4-hour throttling and graceful offline degradation.
 */
class EtfSyncRepository(
    context: Context,
    private val database: AppDatabase,
    private val json: Json,
    baseUrl: String = DEFAULT_BASE_URL
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val normalizedBaseUrl = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"

    private val _syncStatus = MutableStateFlow(
        SyncStatus(
            isSyncing = false,
            lastVersion = prefs.getString(KEY_LAST_VERSION, null),
            lastPricesDate = prefs.getString(KEY_LAST_PRICES_DATE, null),
            lastSyncEpochMs = prefs.getLong(KEY_LAST_SYNC_MS, 0L),
            lastError = null
        )
    )
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    suspend fun syncIfNeeded(force: Boolean = false): SyncResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val lastSyncMs = prefs.getLong(KEY_LAST_SYNC_MS, 0L)
        val lastVersion = prefs.getString(KEY_LAST_VERSION, null)

        if (!force && lastSyncMs > 0L && (now - lastSyncMs) < SYNC_INTERVAL_MS) {
            return@withContext SyncResult.Throttled
        }

        _syncStatus.value = _syncStatus.value.copy(isSyncing = true, lastError = null)

        try {
            val metaRaw = httpGet("${normalizedBaseUrl}meta.json")
            val meta = json.decodeFromString<RemoteMetaDto>(metaRaw)

            if (!force && meta.version.isNotBlank() && meta.version == lastVersion) {
                prefs.edit().putLong(KEY_LAST_SYNC_MS, now).apply()
                _syncStatus.value = _syncStatus.value.copy(
                    isSyncing = false,
                    lastSyncEpochMs = now,
                    lastError = null
                )
                return@withContext SyncResult.UpToDate(meta.version)
            }

            val pricesRaw = httpGet("${normalizedBaseUrl}etf_prices.json")
            val dividendsRaw = httpGet("${normalizedBaseUrl}etf_dividends.json")

            val prices = json.decodeFromString<List<RemotePriceDto>>(pricesRaw)
                .filter { it.code.isNotBlank() && it.closePrice > 0.0 }
                .map {
                    CachedPriceEntity(
                        etfCode = it.code.trim().uppercase(),
                        name = it.name.trim(),
                        market = it.market.trim().uppercase(),
                        closePrice = it.closePrice,
                        priceChange = it.change,
                        tradeDate = it.date.trim()
                    )
                }

            val dividends = json.decodeFromString<List<RemoteDividendDto>>(dividendsRaw)
                .filter { it.code.isNotBlank() && it.exDate.isNotBlank() }
                .map {
                    CachedDividendEntity(
                        etfCode = it.code.trim().uppercase(),
                        name = it.name.trim(),
                        exDate = it.exDate.trim(),
                        cashDividend = it.cashDividend,
                        stockDividend = it.stockDividend,
                        source = it.source.trim().uppercase()
                    )
                }

            if (prices.isNotEmpty()) {
                database.cachedPriceDao().upsertAll(prices)
            }
            if (dividends.isNotEmpty()) {
                database.cachedDividendDao().upsertAll(dividends)
            }

            val pricesDate = meta.pricesDate.ifBlank { prices.maxOfOrNull { it.tradeDate } ?: "" }
            prefs.edit()
                .putString(KEY_LAST_VERSION, meta.version)
                .putString(KEY_LAST_PRICES_DATE, pricesDate)
                .putLong(KEY_LAST_SYNC_MS, now)
                .apply()

            _syncStatus.value = SyncStatus(
                isSyncing = false,
                lastVersion = meta.version,
                lastPricesDate = pricesDate,
                lastSyncEpochMs = now,
                lastError = null
            )

            SyncResult.Updated(
                version = meta.version,
                pricesDate = pricesDate,
                pricesCount = prices.size,
                dividendsCount = dividends.size
            )
        } catch (e: Exception) {
            val message = e.message ?: "無法連線至資料來源，目前使用本機快取"
            _syncStatus.value = _syncStatus.value.copy(
                isSyncing = false,
                lastError = message
            )
            SyncResult.OfflineError(message)
        }
    }

    private fun httpGet(urlString: String): String {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            useCaches = false
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        /**
         * Replace with the deployed GitHub Pages URL once `data-pipeline/` repository is published.
         * Example: "https://<username>.github.io/tw-etf-data/"
         */
        const val DEFAULT_BASE_URL = "https://sin0805-tech.github.io/tw-etf-dividend/data/"
        const val SYNC_INTERVAL_MS = 4L * 60L * 60L * 1000L // 4 hours throttle

        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val PREFS_NAME = "etf_sync_prefs"
        private const val KEY_LAST_VERSION = "last_meta_version"
        private const val KEY_LAST_PRICES_DATE = "last_prices_date"
        private const val KEY_LAST_SYNC_MS = "last_sync_epoch_ms"
    }
}
