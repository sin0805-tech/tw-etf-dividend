package com.twetf.dividend.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.twetf.dividend.data.remote.RemoteDividendDto
import com.twetf.dividend.data.remote.RemotePriceDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.Instant

@Database(
    entities = [
        BrokerEntity::class,
        TransactionEntity::class,
        DividendRecordEntity::class,
        CachedPriceEntity::class,
        CachedDividendEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun brokerDao(): BrokerDao
    abstract fun transactionDao(): TransactionDao
    abstract fun dividendRecordDao(): DividendRecordDao
    abstract fun cachedPriceDao(): CachedPriceDao
    abstract fun cachedDividendDao(): CachedDividendDao

    /**
     * Ensures at least 1 default broker exists so first-time users can add transactions in 3 seconds,
     * and seeds offline popular ETF prices & dividends from assets if caches are empty.
     */
    suspend fun seedIfEmpty(context: Context, json: Json) = withContext(Dispatchers.IO) {
        ensureDefaultBroker()
        if (cachedPriceDao().count() == 0) {
            runCatching {
                val raw = context.assets.open(ASSET_SEED_PRICES).bufferedReader().use { it.readText() }
                val dtos = json.decodeFromString<List<RemotePriceDto>>(raw)
                cachedPriceDao().upsertAll(
                    dtos.map {
                        CachedPriceEntity(
                            etfCode = it.code.trim().uppercase(),
                            name = it.name.trim(),
                            market = it.market.trim().uppercase(),
                            closePrice = it.closePrice,
                            priceChange = it.change,
                            tradeDate = it.date.trim()
                        )
                    }
                )
            }
        }
        if (cachedDividendDao().count() == 0) {
            runCatching {
                val raw = context.assets.open(ASSET_SEED_DIVIDENDS).bufferedReader().use { it.readText() }
                val dtos = json.decodeFromString<List<RemoteDividendDto>>(raw)
                cachedDividendDao().upsertAll(
                    dtos.map {
                        CachedDividendEntity(
                            etfCode = it.code.trim().uppercase(),
                            name = it.name.trim(),
                            exDate = it.exDate.trim(),
                            cashDividend = it.cashDividend,
                            stockDividend = it.stockDividend,
                            source = it.source.trim().uppercase()
                        )
                    }
                )
            }
        }
    }

    suspend fun ensureDefaultBroker(): Long = withContext(Dispatchers.IO) {
        val existing = brokerDao().getAll()
        if (existing.isNotEmpty()) {
            existing.first().id
        } else {
            brokerDao().insert(
                BrokerEntity(
                    name = DEFAULT_BROKER_NAME,
                    colorHex = DEFAULT_BROKER_COLOR_HEX,
                    feeDiscount = 0.28,
                    minFee = 1,
                    createdAt = Instant.now().toString()
                )
            )
        }
    }

    companion object {
        const val DB_NAME = "tw_etf_dividend.db"
        const val DEFAULT_BROKER_NAME = "預設券商"
        const val DEFAULT_BROKER_COLOR_HEX = "#2E7D32"
        const val ASSET_SEED_PRICES = "seed_etf_prices.json"
        const val ASSET_SEED_DIVIDENDS = "seed_etf_dividends.json"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
