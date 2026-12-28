package com.twetf.dividend.data

import com.twetf.dividend.data.local.AppDatabase
import com.twetf.dividend.data.local.BackupImportResult
import com.twetf.dividend.data.local.BackupManager
import com.twetf.dividend.data.local.BrokerEntity
import com.twetf.dividend.data.local.DividendRecordEntity
import com.twetf.dividend.data.local.TransactionEntity
import com.twetf.dividend.data.local.toDomain
import com.twetf.dividend.data.local.toEntity
import com.twetf.dividend.domain.BrokerModel
import com.twetf.dividend.domain.CachedDividendModel
import com.twetf.dividend.domain.CachedPriceModel
import com.twetf.dividend.domain.DividendRecordModel
import com.twetf.dividend.domain.PortfolioCalculator
import com.twetf.dividend.domain.PortfolioSummary
import com.twetf.dividend.domain.TransactionModel
import com.twetf.dividend.domain.TxType
import com.twetf.dividend.domain.UpcomingDividendItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

sealed interface RepositoryResult<out T> {
    data class Success<T>(val data: T) : RepositoryResult<T>
    data class LimitReached(val limitType: FreeLimitType, val maxAllowed: Int) : RepositoryResult<Nothing>
    data class Error(val message: String) : RepositoryResult<Nothing>
}

enum class FreeLimitType {
    MAX_ETFS,
    MAX_BROKERS
}

data class WidgetSnapshot(
    val yearMonth: String,
    val estimatedMonthlyDividend: Long,
    val confirmedMonthlyDividend: Long,
    val totalMonthlyDividend: Long,
    val nextExDividend: UpcomingDividendItem?,
    val daysUntilNextEx: Int?,
    val totalMarketValue: Double,
    val totalCost: Double,
    val totalReturn: Double,
    val totalRoiPercent: Double,
    val cumulativeCashDividends: Double,
    val latestTradeDate: String?,
    val holdingCount: Int
)

/**
 * Single source of truth for UI and Glance Widgets.
 * Combines Room reactive Flows with [PortfolioCalculator] and enforces Free vs Pro limits.
 */
class PortfolioRepository(
    private val database: AppDatabase,
    private val backupManager: BackupManager
) {
    private val brokerDao = database.brokerDao()
    private val transactionDao = database.transactionDao()
    private val dividendRecordDao = database.dividendRecordDao()
    private val cachedPriceDao = database.cachedPriceDao()
    private val cachedDividendDao = database.cachedDividendDao()

    val brokers: Flow<List<BrokerModel>> = brokerDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val transactions: Flow<List<TransactionModel>> = transactionDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val dividendRecords: Flow<List<DividendRecordModel>> = dividendRecordDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val cachedPrices: Flow<List<CachedPriceModel>> = cachedPriceDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val cachedDividends: Flow<List<CachedDividendModel>> = cachedDividendDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    fun observeBrokerCount(): Flow<Int> = brokerDao.observeCount()

    fun observeDistinctEtfCount(): Flow<Int> = transactionDao.observeDistinctEtfCount()

    fun observeTransactionCount(): Flow<Int> = transactionDao.observeCount()

    fun searchEtfs(query: String): Flow<List<CachedPriceModel>> {
        val trimmed = query.trim().uppercase()
        return if (trimmed.isEmpty()) {
            cachedPriceDao.observeAll().map { list -> list.take(30).map { it.toDomain() } }
        } else {
            cachedPriceDao.search(trimmed).map { list -> list.map { it.toDomain() } }
        }
    }

    fun observePortfolio(brokerIdFilter: Long? = null): Flow<PortfolioSummary> {
        return combine(
            transactions,
            dividendRecords,
            cachedPrices,
            cachedDividends
        ) { txs, records, prices, dividends ->
            val priceMap = prices.associateBy { it.etfCode.uppercase() }
            PortfolioCalculator.calculatePortfolio(
                transactions = txs,
                dividendRecords = records,
                cachedPrices = priceMap,
                cachedDividends = dividends,
                brokerIdFilter = brokerIdFilter,
                todayIso = LocalDate.now().toString()
            )
        }
    }

    fun observeDividendSchedule(brokerIdFilter: Long? = null): Flow<List<UpcomingDividendItem>> {
        return combine(
            transactions,
            dividendRecords,
            cachedDividends,
            cachedPrices
        ) { txs, records, dividends, prices ->
            val priceMap = prices.associateBy { it.etfCode.uppercase() }
            PortfolioCalculator.buildDividendSchedule(
                transactions = txs,
                dividendRecords = records,
                cachedDividends = dividends,
                cachedPrices = priceMap,
                brokerIdFilter = brokerIdFilter
            )
        }
    }

    // --- Broker mutations ---

    suspend fun addBroker(
        name: String,
        colorHex: String = "#2E7D32",
        feeDiscount: Double = 0.28,
        minFee: Int = 1,
        isPro: Boolean
    ): RepositoryResult<Long> = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return@withContext RepositoryResult.Error("券商名稱不可為空")
        if (!isPro && brokerDao.count() >= FREE_MAX_BROKERS) {
            return@withContext RepositoryResult.LimitReached(FreeLimitType.MAX_BROKERS, FREE_MAX_BROKERS)
        }
        val id = brokerDao.insert(
            BrokerEntity(
                name = trimmed,
                colorHex = colorHex,
                feeDiscount = feeDiscount.coerceIn(0.0, 1.0),
                minFee = minFee.coerceAtLeast(0),
                createdAt = Instant.now().toString()
            )
        )
        RepositoryResult.Success(id)
    }

    suspend fun updateBroker(broker: BrokerModel): RepositoryResult<Unit> = withContext(Dispatchers.IO) {
        if (broker.name.isBlank()) return@withContext RepositoryResult.Error("券商名稱不可為空")
        brokerDao.update(broker.copy(name = broker.name.trim()).toEntity())
        RepositoryResult.Success(Unit)
    }

    suspend fun deleteBroker(brokerId: Long): RepositoryResult<Unit> = withContext(Dispatchers.IO) {
        if (brokerDao.count() <= 1) {
            return@withContext RepositoryResult.Error("至少需保留一個券商帳戶")
        }
        brokerDao.deleteById(brokerId)
        RepositoryResult.Success(Unit)
    }

    // --- Transaction mutations ---

    suspend fun addTransaction(
        brokerId: Long,
        etfCode: String,
        txType: TxType,
        txDate: String,
        shares: Int,
        price: Double,
        fee: Int,
        tax: Int = 0,
        note: String? = null,
        isPro: Boolean
    ): RepositoryResult<Long> = withContext(Dispatchers.IO) {
        val code = etfCode.trim().uppercase()
        if (code.isEmpty()) return@withContext RepositoryResult.Error("請輸入 ETF 代號")
        if (shares <= 0) return@withContext RepositoryResult.Error("股數必須大於 0")
        if (price <= 0.0) return@withContext RepositoryResult.Error("成交價格必須大於 0")

        val existingCodes = transactionDao.getDistinctEtfCodes().map { it.uppercase() }.toSet()
        if (!isPro && code !in existingCodes && existingCodes.size >= FREE_MAX_ETFS) {
            return@withContext RepositoryResult.LimitReached(FreeLimitType.MAX_ETFS, FREE_MAX_ETFS)
        }

        val resolvedBrokerId = brokerDao.getById(brokerId)?.id ?: database.ensureDefaultBroker()
        val id = transactionDao.insert(
            TransactionEntity(
                brokerId = resolvedBrokerId,
                etfCode = code,
                txType = txType.raw,
                txDate = txDate.trim(),
                shares = shares,
                price = price,
                fee = fee.coerceAtLeast(0),
                tax = if (txType == TxType.BUY) 0 else tax.coerceAtLeast(0),
                note = note?.trim()?.ifEmpty { null },
                createdAt = Instant.now().toString()
            )
        )
        RepositoryResult.Success(id)
    }

    suspend fun updateTransaction(tx: TransactionModel): RepositoryResult<Unit> = withContext(Dispatchers.IO) {
        if (tx.etfCode.isBlank()) return@withContext RepositoryResult.Error("ETF 代號不可為空")
        if (tx.shares <= 0) return@withContext RepositoryResult.Error("股數必須大於 0")
        if (tx.price <= 0.0) return@withContext RepositoryResult.Error("成交價格必須大於 0")
        transactionDao.update(tx.toEntity())
        RepositoryResult.Success(Unit)
    }

    suspend fun deleteTransaction(txId: Long): RepositoryResult<Unit> = withContext(Dispatchers.IO) {
        transactionDao.deleteById(txId)
        RepositoryResult.Success(Unit)
    }

    // --- Dividend record mutations ---

    suspend fun upsertDividendRecord(record: DividendRecordModel): RepositoryResult<Long> =
        withContext(Dispatchers.IO) {
            val existing = dividendRecordDao.findByKey(record.brokerId, record.etfCode, record.exDate)
            val entity = record.toEntity().copy(id = existing?.id ?: record.id)
            val id = dividendRecordDao.upsert(entity)
            RepositoryResult.Success(id)
        }

    suspend fun confirmDividendRecord(
        item: UpcomingDividendItem,
        remittanceFee: Int = item.remittanceFee,
        actualNetAmount: Int? = null,
        payDate: String? = item.payDate,
        isConfirmed: Boolean = true
    ): RepositoryResult<Long> = withContext(Dispatchers.IO) {
        val gross = item.grossAmount.coerceAtLeast(0)
        val fee = remittanceFee.coerceAtLeast(0)
        val net = (actualNetAmount ?: (gross - fee)).coerceAtLeast(0)
        val existing = dividendRecordDao.findByKey(item.brokerId, item.etfCode, item.exDate)
        val id = dividendRecordDao.upsert(
            DividendRecordEntity(
                id = existing?.id ?: item.recordId ?: 0L,
                brokerId = item.brokerId,
                etfCode = item.etfCode.trim().uppercase(),
                exDate = item.exDate,
                payDate = payDate,
                sharesHeld = item.sharesHeld,
                cashPerShare = item.cashPerShare,
                grossAmount = gross,
                remittanceFee = fee,
                netAmount = net,
                isConfirmed = if (isConfirmed) 1 else 0
            )
        )
        RepositoryResult.Success(id)
    }

    suspend fun deleteDividendRecord(recordId: Long): RepositoryResult<Unit> = withContext(Dispatchers.IO) {
        dividendRecordDao.deleteById(recordId)
        RepositoryResult.Success(Unit)
    }

    // --- Backup (Pro feature) ---

    suspend fun exportBackupJson(): String = backupManager.exportToJson()

    suspend fun importBackupJson(rawJson: String): BackupImportResult = backupManager.importFromJson(rawJson)

    // --- One-shot snapshot for Glance Widgets ---

    suspend fun getWidgetSnapshot(): WidgetSnapshot = withContext(Dispatchers.IO) {
        val txs = transactionDao.getAll().map { it.toDomain() }
        val records = dividendRecordDao.getAll().map { it.toDomain() }
        val prices = cachedPriceDao.getAll().map { it.toDomain() }
        val dividends = cachedDividendDao.getAll().map { it.toDomain() }
        val priceMap = prices.associateBy { it.etfCode.uppercase() }

        val today = LocalDate.now()
        val todayIso = today.toString()
        val currentYm = YearMonth.from(today).toString()

        val portfolio = PortfolioCalculator.calculatePortfolio(
            transactions = txs,
            dividendRecords = records,
            cachedPrices = priceMap,
            cachedDividends = dividends,
            brokerIdFilter = null,
            todayIso = todayIso
        )

        val schedule = PortfolioCalculator.buildDividendSchedule(
            transactions = txs,
            dividendRecords = records,
            cachedDividends = dividends,
            cachedPrices = priceMap,
            brokerIdFilter = null
        )

        val monthSummary = PortfolioCalculator.summarizeMonth(schedule, currentYm)
        val nextEx = schedule.firstOrNull { it.exDate >= todayIso && !it.isConfirmed }
        val daysUntil = nextEx?.let { item ->
            runCatching {
                ChronoUnit.DAYS.between(today, LocalDate.parse(item.exDate)).toInt().coerceAtLeast(0)
            }.getOrNull()
        }

        WidgetSnapshot(
            yearMonth = currentYm,
            estimatedMonthlyDividend = monthSummary.estimatedTotal,
            confirmedMonthlyDividend = monthSummary.confirmedTotal,
            totalMonthlyDividend = monthSummary.total,
            nextExDividend = nextEx,
            daysUntilNextEx = daysUntil,
            totalMarketValue = portfolio.totalMarketValue,
            totalCost = portfolio.totalCost,
            totalReturn = portfolio.totalReturn,
            totalRoiPercent = portfolio.totalRoiPercent,
            cumulativeCashDividends = portfolio.cumulativeCashDividends,
            latestTradeDate = portfolio.latestTradeDate,
            holdingCount = portfolio.holdings.size
        )
    }

    companion object {
        const val FREE_MAX_ETFS = 3
        const val FREE_MAX_BROKERS = 1
    }
}
