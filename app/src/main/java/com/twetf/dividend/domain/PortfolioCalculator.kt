package com.twetf.dividend.domain

import kotlin.math.floor
import kotlin.math.min

/**
 * Core financial calculation engine following MVP_SPEC.md Section 2.
 * Uses Moving Weighted Average Cost (移動加權平均成本法) for Taiwan ETFs.
 *
 * Pure Kotlin: zero Android dependencies so it runs cleanly in JVM unit tests.
 */
object PortfolioCalculator {

    const val DEFAULT_FEE_RATE = 0.001425
    const val ETF_TAX_RATE = 0.001
    const val STOCK_TAX_RATE = 0.003
    const val DEFAULT_REMITTANCE_FEE = 10

    /**
     * Default brokerage commission fee:
     * max(minFee, floor(price * shares * 0.001425 * discount))
     */
    fun calculateFee(
        price: Double,
        shares: Int,
        discount: Double,
        minFee: Int = 1
    ): Int {
        if (price <= 0.0 || shares <= 0) return 0
        val raw = floor(price * shares * DEFAULT_FEE_RATE * discount).toInt()
        return maxOf(minFee.coerceAtLeast(0), raw)
    }

    /**
     * Securities transaction tax (證交稅): 0.1% for ETFs, 0.3% for regular stocks.
     */
    fun calculateTax(
        price: Double,
        shares: Int,
        isEtf: Boolean = true
    ): Int {
        if (price <= 0.0 || shares <= 0) return 0
        val rate = if (isEtf) ETF_TAX_RATE else STOCK_TAX_RATE
        return floor(price * shares * rate).toInt()
    }

    /**
     * Total cost of a single buy transaction: floor(price * shares) + fee
     */
    fun calculateBuyCost(price: Double, shares: Int, fee: Int): Double {
        if (price <= 0.0 || shares <= 0) return 0.0
        return floor(price * shares) + fee
    }

    /**
     * Net proceeds of a single sell transaction: floor(price * shares) - fee - tax
     */
    fun calculateSellProceeds(price: Double, shares: Int, fee: Int, tax: Int): Double {
        if (price <= 0.0 || shares <= 0) return 0.0
        return floor(price * shares) - fee - tax
    }

    /**
     * Single estimated cash dividend payout: floor(sharesHeldBeforeExDate * cashDividendPerShare)
     */
    fun calculateEstimatedPayout(sharesHeldBeforeExDate: Int, cashDividendPerShare: Double): Int {
        if (sharesHeldBeforeExDate <= 0 || cashDividendPerShare <= 0.0) return 0
        return floor(sharesHeldBeforeExDate * cashDividendPerShare).toInt()
    }

    /**
     * Whether a symbol is treated as a Taiwan ETF (starts with "00").
     */
    fun isEtfCode(code: String): Boolean = code.trim().startsWith("00")

    /**
     * Computes shares held strictly BEFORE [exDateIso] (YYYY-MM-DD).
     * Under Taiwan market rules, buying ON the ex-dividend date does NOT entitle the buyer to that dividend.
     */
    fun sharesHeldBeforeDate(
        transactions: List<TransactionModel>,
        etfCode: String,
        exDateIso: String,
        brokerIdFilter: Long? = null
    ): Int {
        val normalizedCode = etfCode.trim().uppercase()
        val relevant = transactions
            .asSequence()
            .filter { it.etfCode.trim().uppercase() == normalizedCode }
            .filter { brokerIdFilter == null || it.brokerId == brokerIdFilter }
            .filter { it.txDate < exDateIso }
            .sortedWith(txComparator)
            .toList()

        var shares = 0
        for (tx in relevant) {
            when (tx.txType) {
                TxType.BUY -> shares += tx.shares
                TxType.SELL -> shares = (shares - tx.shares).coerceAtLeast(0)
            }
        }
        return shares
    }

    /**
     * Calculates position metrics for a single ETF using Moving Weighted Average Cost.
     * Returns null when current held shares == 0.
     */
    fun calculateEtfPosition(
        etfCode: String,
        transactions: List<TransactionModel>,
        dividendRecords: List<DividendRecordModel>,
        cachedPrice: CachedPriceModel?,
        upcomingDividends: List<CachedDividendModel> = emptyList(),
        brokerIdFilter: Long? = null,
        todayIso: String? = null
    ): EtfHoldingSummary? {
        val normalizedCode = etfCode.trim().uppercase()
        val relevantTx = transactions
            .asSequence()
            .filter { it.etfCode.trim().uppercase() == normalizedCode }
            .filter { brokerIdFilter == null || it.brokerId == brokerIdFilter }
            .sortedWith(txComparator)
            .toList()

        if (relevantTx.isEmpty()) return null

        var totalShares = 0
        var totalCost = 0.0
        var lastTxPrice = 0.0

        for (tx in relevantTx) {
            lastTxPrice = tx.price
            when (tx.txType) {
                TxType.BUY -> {
                    totalCost += calculateBuyCost(tx.price, tx.shares, tx.fee)
                    totalShares += tx.shares
                }

                TxType.SELL -> {
                    if (totalShares > 0) {
                        val sellShares = min(tx.shares, totalShares)
                        val remainingShares = totalShares - sellShares
                        totalCost = if (remainingShares == 0) {
                            0.0
                        } else {
                            totalCost * (remainingShares.toDouble() / totalShares.toDouble())
                        }
                        totalShares = remainingShares
                    }
                }
            }
        }

        if (totalShares <= 0) return null

        // Only confirmed (已入帳) dividend records reduce dividend-adjusted cost & count in cumulative dividends.
        val cumulativeDividends = dividendRecords
            .asSequence()
            .filter { it.etfCode.trim().uppercase() == normalizedCode }
            .filter { brokerIdFilter == null || it.brokerId == brokerIdFilter }
            .filter { it.isConfirmed }
            .sumOf { it.netAmount.toDouble() }

        val avgCost = totalCost / totalShares.toDouble()
        val dividendAdjustedAvgCost = (totalCost - cumulativeDividends) / totalShares.toDouble()
        val isZeroCost = dividendAdjustedAvgCost <= 0.0

        val isPriceCached = cachedPrice != null && cachedPrice.closePrice > 0.0
        val latestPrice = if (isPriceCached) cachedPrice!!.closePrice else lastTxPrice
        val marketValue = latestPrice * totalShares.toDouble()

        val unrealizedPnL = marketValue - totalCost
        val unrealizedRoiPercent = if (totalCost > 0.0) (unrealizedPnL / totalCost) * 100.0 else 0.0

        val totalReturn = marketValue + cumulativeDividends - totalCost
        val totalRoiPercent = if (totalCost > 0.0) (totalReturn / totalCost) * 100.0 else 0.0

        // Optional next upcoming ex-dividend preview
        val nextDiv = upcomingDividends
            .asSequence()
            .filter { it.etfCode.trim().uppercase() == normalizedCode }
            .filter { it.cashDividend > 0.0 }
            .filter { todayIso == null || it.exDate >= todayIso }
            .minByOrNull { it.exDate }

        val nextEstPayout = nextDiv?.let { div ->
            val heldBefore = sharesHeldBeforeDate(transactions, normalizedCode, div.exDate, brokerIdFilter)
            calculateEstimatedPayout(if (heldBefore > 0) heldBefore else totalShares, div.cashDividend)
        }

        val name = cachedPrice?.name?.takeIf { it.isNotBlank() }
            ?: upcomingDividends.firstOrNull { it.etfCode.trim().uppercase() == normalizedCode }?.name
            ?: normalizedCode

        return EtfHoldingSummary(
            etfCode = normalizedCode,
            etfName = name,
            market = cachedPrice?.market ?: "",
            shares = totalShares,
            totalCost = totalCost,
            avgCost = avgCost,
            dividendAdjustedAvgCost = dividendAdjustedAvgCost,
            isZeroCost = isZeroCost,
            latestPrice = latestPrice,
            priceChange = cachedPrice?.priceChange ?: 0.0,
            tradeDate = cachedPrice?.tradeDate ?: "",
            isPriceCached = isPriceCached,
            marketValue = marketValue,
            unrealizedPnL = unrealizedPnL,
            unrealizedRoiPercent = unrealizedRoiPercent,
            cumulativeCashDividends = cumulativeDividends,
            totalReturn = totalReturn,
            totalRoiPercent = totalRoiPercent,
            nextExDate = nextDiv?.exDate,
            nextCashPerShare = nextDiv?.cashDividend,
            nextEstimatedPayout = nextEstPayout
        )
    }

    /**
     * Computes portfolio-level summary across all held ETFs (merged or filtered by single broker).
     */
    fun calculatePortfolio(
        transactions: List<TransactionModel>,
        dividendRecords: List<DividendRecordModel>,
        cachedPrices: Map<String, CachedPriceModel>,
        cachedDividends: List<CachedDividendModel> = emptyList(),
        brokerIdFilter: Long? = null,
        todayIso: String? = null
    ): PortfolioSummary {
        val codes = transactions
            .asSequence()
            .filter { brokerIdFilter == null || it.brokerId == brokerIdFilter }
            .map { it.etfCode.trim().uppercase() }
            .distinct()
            .sorted()
            .toList()

        val holdings = codes.mapNotNull { code ->
            calculateEtfPosition(
                etfCode = code,
                transactions = transactions,
                dividendRecords = dividendRecords,
                cachedPrice = cachedPrices[code],
                upcomingDividends = cachedDividends,
                brokerIdFilter = brokerIdFilter,
                todayIso = todayIso
            )
        }.sortedByDescending { it.marketValue }

        val totalShares = holdings.sumOf { it.shares }
        val totalCost = holdings.sumOf { it.totalCost }
        val totalMarketValue = holdings.sumOf { it.marketValue }

        // Include confirmed dividends across ALL ETFs in scope (even if a position was later sold out)
        // when aggregating total realized+unrealized cash dividend income.
        // Wait: for consistency with spec ("顯示每檔 ETF 及總投資組合的...累積已領現金股利"),
        // we sum held ETFs' confirmed dividends plus any confirmed dividends for sold-out ETFs?
        // Using held ETFs' sums ensures portfolio totals match the sum of visible cards exactly.
        val cumulativeCashDividends = holdings.sumOf { it.cumulativeCashDividends }
        val unrealizedPnL = totalMarketValue - totalCost
        val unrealizedRoiPercent = if (totalCost > 0.0) (unrealizedPnL / totalCost) * 100.0 else 0.0
        val totalReturn = totalMarketValue + cumulativeCashDividends - totalCost
        val totalRoiPercent = if (totalCost > 0.0) (totalReturn / totalCost) * 100.0 else 0.0
        val latestTradeDate = holdings
            .mapNotNull { it.tradeDate.takeIf(String::isNotBlank) }
            .maxOrNull()

        return PortfolioSummary(
            brokerIdFilter = brokerIdFilter,
            holdings = holdings,
            totalShares = totalShares,
            totalCost = totalCost,
            totalMarketValue = totalMarketValue,
            unrealizedPnL = unrealizedPnL,
            unrealizedRoiPercent = unrealizedRoiPercent,
            cumulativeCashDividends = cumulativeCashDividends,
            totalReturn = totalReturn,
            totalRoiPercent = totalRoiPercent,
            latestTradeDate = latestTradeDate
        )
    }

    /**
     * Builds the dividend schedule combining cached official announcements (matched against
     * historical shares held strictly before ex-date per broker) and any user-confirmed / edited
     * `dividend_records`.
     *
     * Keyed per `(brokerId, etfCode, exDate)` so the UI can directly confirm/override a single record.
     */
    fun buildDividendSchedule(
        transactions: List<TransactionModel>,
        dividendRecords: List<DividendRecordModel>,
        cachedDividends: List<CachedDividendModel>,
        cachedPrices: Map<String, CachedPriceModel>,
        brokerIdFilter: Long? = null
    ): List<UpcomingDividendItem> {
        val resultMap = LinkedHashMap<Triple<Long, String, String>, UpcomingDividendItem>()
        val filteredTx = transactions.filter { brokerIdFilter == null || it.brokerId == brokerIdFilter }
        val brokerIdsByCode = filteredTx.groupBy({ it.etfCode.trim().uppercase() }, { it.brokerId })
            .mapValues { it.value.distinct().sorted() }

        // 1. Seed items from cached announcements where the user held shares before ex-date.
        for (div in cachedDividends) {
            if (div.cashDividend <= 0.0) continue
            val code = div.etfCode.trim().uppercase()
            val brokers = brokerIdsByCode[code].orEmpty()
            for (brokerId in brokers) {
                val sharesHeld = sharesHeldBeforeDate(filteredTx, code, div.exDate, brokerId)
                if (sharesHeld <= 0) continue
                val gross = calculateEstimatedPayout(sharesHeld, div.cashDividend)
                val remittanceFee = if (gross > DEFAULT_REMITTANCE_FEE) DEFAULT_REMITTANCE_FEE else 0
                val net = (gross - remittanceFee).coerceAtLeast(0)
                val key = Triple(brokerId, code, div.exDate)
                resultMap[key] = UpcomingDividendItem(
                    etfCode = code,
                    etfName = div.name.ifBlank { cachedPrices[code]?.name ?: code },
                    brokerId = brokerId,
                    exDate = div.exDate,
                    payDate = null,
                    sharesHeld = sharesHeld,
                    cashPerShare = div.cashDividend,
                    grossAmount = gross,
                    remittanceFee = remittanceFee,
                    netAmount = net,
                    isConfirmed = false,
                    hasManualRecord = false,
                    recordId = null,
                    source = div.source
                )
            }
        }

        // 2. Overlay manual/confirmed records (always included even if not in cachedDividends).
        val filteredRecords = dividendRecords.filter { brokerIdFilter == null || it.brokerId == brokerIdFilter }
        for (rec in filteredRecords) {
            val code = rec.etfCode.trim().uppercase()
            val key = Triple(rec.brokerId, code, rec.exDate)
            val existing = resultMap[key]
            val name = existing?.etfName
                ?: cachedPrices[code]?.name
                ?: cachedDividends.firstOrNull { it.etfCode.trim().uppercase() == code }?.name
                ?: code
            resultMap[key] = UpcomingDividendItem(
                etfCode = code,
                etfName = name,
                brokerId = rec.brokerId,
                exDate = rec.exDate,
                payDate = rec.payDate,
                sharesHeld = rec.sharesHeld,
                cashPerShare = rec.cashPerShare,
                grossAmount = rec.grossAmount,
                remittanceFee = rec.remittanceFee,
                netAmount = rec.netAmount,
                isConfirmed = rec.isConfirmed,
                hasManualRecord = true,
                recordId = rec.id,
                source = existing?.source ?: "MANUAL"
            )
        }

        return resultMap.values.sortedWith(
            compareBy<UpcomingDividendItem>({ it.exDate }, { it.etfCode }, { it.brokerId })
        )
    }

    /**
     * Aggregates monthly dividend cashflows for all 12 months of [year].
     */
    fun aggregateMonthlyCashflow(
        items: List<UpcomingDividendItem>,
        year: Int
    ): List<MonthlyCashflowPoint> {
        val prefix = "%04d-".format(year)
        val byMonth = items
            .filter { it.exDate.startsWith(prefix) && it.exDate.length >= 7 }
            .groupBy { it.exDate.substring(0, 7) }

        return (1..12).map { month ->
            val ym = "%04d-%02d".format(year, month)
            val monthItems = byMonth[ym].orEmpty()
            val confirmed = monthItems.filter { it.isConfirmed }.sumOf { it.netAmount.toLong() }
            val estimated = monthItems.filterNot { it.isConfirmed }.sumOf { it.netAmount.toLong() }
            MonthlyCashflowPoint(
                yearMonth = ym,
                estimatedTotal = estimated,
                confirmedTotal = confirmed,
                total = confirmed + estimated
            )
        }
    }

    /**
     * Summarizes a single month (`YYYY-MM`).
     */
    fun summarizeMonth(
        items: List<UpcomingDividendItem>,
        yearMonth: String
    ): MonthDividendSummary {
        val monthItems = items
            .filter { it.exDate.startsWith(yearMonth) }
            .sortedWith(compareBy({ it.exDate }, { it.etfCode }))
        val confirmed = monthItems.filter { it.isConfirmed }.sumOf { it.netAmount.toLong() }
        val estimated = monthItems.filterNot { it.isConfirmed }.sumOf { it.netAmount.toLong() }
        return MonthDividendSummary(
            yearMonth = yearMonth,
            estimatedTotal = estimated,
            confirmedTotal = confirmed,
            total = confirmed + estimated,
            items = monthItems
        )
    }

    /**
     * Computes year-to-date confirmed cash dividends.
     */
    fun sumConfirmedDividendsForYear(
        items: List<UpcomingDividendItem>,
        year: Int
    ): Long {
        val prefix = "%04d-".format(year)
        return items
            .filter { it.isConfirmed && it.exDate.startsWith(prefix) }
            .sumOf { it.netAmount.toLong() }
    }

    private val txComparator = compareBy<TransactionModel>(
        { it.txDate },
        { if (it.txType == TxType.BUY) 0 else 1 },
        { it.id }
    )
}
