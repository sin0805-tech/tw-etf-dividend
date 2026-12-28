package com.twetf.dividend.domain

/**
 * Pure Kotlin domain models with zero Android framework dependencies.
 */
enum class TxType(val raw: String) {
    BUY("BUY"),
    SELL("SELL");

    companion object {
        fun fromRaw(value: String): TxType = when (value.uppercase()) {
            "BUY" -> BUY
            "SELL" -> SELL
            else -> throw IllegalArgumentException("Unknown TxType: $value")
        }
    }
}

data class BrokerModel(
    val id: Long = 0L,
    val name: String,
    val colorHex: String = "#2E7D32",
    val feeDiscount: Double = 0.28,
    val minFee: Int = 1,
    val createdAt: String
)

data class TransactionModel(
    val id: Long = 0L,
    val brokerId: Long,
    val etfCode: String,
    val txType: TxType,
    val txDate: String, // ISO 8601: YYYY-MM-DD
    val shares: Int,
    val price: Double,
    val fee: Int = 0,
    val tax: Int = 0,
    val note: String? = null,
    val createdAt: String
)

data class DividendRecordModel(
    val id: Long = 0L,
    val brokerId: Long,
    val etfCode: String,
    val exDate: String, // YYYY-MM-DD
    val payDate: String? = null,
    val sharesHeld: Int,
    val cashPerShare: Double,
    val grossAmount: Int,
    val remittanceFee: Int = PortfolioCalculator.DEFAULT_REMITTANCE_FEE,
    val netAmount: Int,
    val isConfirmed: Boolean = false
)

data class CachedPriceModel(
    val etfCode: String,
    val name: String,
    val market: String, // "TWSE" | "TPEX"
    val closePrice: Double,
    val priceChange: Double = 0.0,
    val tradeDate: String // YYYY-MM-DD
)

data class CachedDividendModel(
    val etfCode: String,
    val name: String,
    val exDate: String, // YYYY-MM-DD
    val cashDividend: Double = 0.0,
    val stockDividend: Double = 0.0,
    val source: String // "TWSE" | "TPEX"
)

data class EtfHoldingSummary(
    val etfCode: String,
    val etfName: String,
    val market: String,
    val shares: Int,
    val totalCost: Double,
    val avgCost: Double,
    val dividendAdjustedAvgCost: Double,
    val isZeroCost: Boolean,
    val latestPrice: Double,
    val priceChange: Double,
    val tradeDate: String,
    val isPriceCached: Boolean,
    val marketValue: Double,
    val unrealizedPnL: Double,
    val unrealizedRoiPercent: Double,
    val cumulativeCashDividends: Double,
    val totalReturn: Double,
    val totalRoiPercent: Double,
    val nextExDate: String? = null,
    val nextCashPerShare: Double? = null,
    val nextEstimatedPayout: Int? = null
)

data class PortfolioSummary(
    val brokerIdFilter: Long?,
    val holdings: List<EtfHoldingSummary>,
    val totalShares: Int,
    val totalCost: Double,
    val totalMarketValue: Double,
    val unrealizedPnL: Double,
    val unrealizedRoiPercent: Double,
    val cumulativeCashDividends: Double,
    val totalReturn: Double,
    val totalRoiPercent: Double,
    val latestTradeDate: String?
)

data class UpcomingDividendItem(
    val etfCode: String,
    val etfName: String,
    val brokerId: Long,
    val exDate: String,
    val payDate: String? = null,
    val sharesHeld: Int,
    val cashPerShare: Double,
    val grossAmount: Int,
    val remittanceFee: Int,
    val netAmount: Int,
    val isConfirmed: Boolean,
    val hasManualRecord: Boolean,
    val recordId: Long? = null,
    val source: String
)

data class MonthlyCashflowPoint(
    val yearMonth: String, // YYYY-MM
    val estimatedTotal: Long,
    val confirmedTotal: Long,
    val total: Long
)

data class MonthDividendSummary(
    val yearMonth: String,
    val estimatedTotal: Long,
    val confirmedTotal: Long,
    val total: Long,
    val items: List<UpcomingDividendItem>
)
