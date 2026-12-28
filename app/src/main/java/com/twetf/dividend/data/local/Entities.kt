package com.twetf.dividend.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.twetf.dividend.domain.BrokerModel
import com.twetf.dividend.domain.CachedDividendModel
import com.twetf.dividend.domain.CachedPriceModel
import com.twetf.dividend.domain.DividendRecordModel
import com.twetf.dividend.domain.TransactionModel
import com.twetf.dividend.domain.TxType
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "brokers")
data class BrokerEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "color_hex")
    val colorHex: String = "#2E7D32",
    @ColumnInfo(name = "fee_discount")
    val feeDiscount: Double = 0.28,
    @ColumnInfo(name = "min_fee")
    val minFee: Int = 1,
    @ColumnInfo(name = "created_at")
    val createdAt: String
)

@Serializable
@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = BrokerEntity::class,
            parentColumns = ["id"],
            childColumns = ["broker_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["broker_id"]),
        Index(value = ["etf_code", "tx_date"], name = "idx_tx_code_date")
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "broker_id")
    val brokerId: Long,
    @ColumnInfo(name = "etf_code")
    val etfCode: String,
    @ColumnInfo(name = "tx_type")
    val txType: String, // "BUY" | "SELL"
    @ColumnInfo(name = "tx_date")
    val txDate: String, // YYYY-MM-DD
    val shares: Int,
    val price: Double,
    val fee: Int = 0,
    val tax: Int = 0,
    val note: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: String
)

@Serializable
@Entity(
    tableName = "dividend_records",
    foreignKeys = [
        ForeignKey(
            entity = BrokerEntity::class,
            parentColumns = ["id"],
            childColumns = ["broker_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["broker_id", "etf_code", "ex_date"], unique = true)
    ]
)
data class DividendRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "broker_id")
    val brokerId: Long,
    @ColumnInfo(name = "etf_code")
    val etfCode: String,
    @ColumnInfo(name = "ex_date")
    val exDate: String, // YYYY-MM-DD
    @ColumnInfo(name = "pay_date")
    val payDate: String? = null,
    @ColumnInfo(name = "shares_held")
    val sharesHeld: Int,
    @ColumnInfo(name = "cash_per_share")
    val cashPerShare: Double,
    @ColumnInfo(name = "gross_amount")
    val grossAmount: Int,
    @ColumnInfo(name = "remittance_fee")
    val remittanceFee: Int = 10,
    @ColumnInfo(name = "net_amount")
    val netAmount: Int,
    @ColumnInfo(name = "is_confirmed")
    val isConfirmed: Int = 0 // 0=預估, 1=已確認入帳
)

@Entity(tableName = "cached_prices")
data class CachedPriceEntity(
    @PrimaryKey
    @ColumnInfo(name = "etf_code")
    val etfCode: String,
    val name: String,
    val market: String, // "TWSE" | "TPEX"
    @ColumnInfo(name = "close_price")
    val closePrice: Double,
    @ColumnInfo(name = "price_change")
    val priceChange: Double = 0.0,
    @ColumnInfo(name = "trade_date")
    val tradeDate: String // YYYY-MM-DD
)

@Entity(
    tableName = "cached_dividends",
    primaryKeys = ["etf_code", "ex_date"],
    indices = [Index(value = ["ex_date"], name = "idx_div_ex_date")]
)
data class CachedDividendEntity(
    @ColumnInfo(name = "etf_code")
    val etfCode: String,
    val name: String,
    @ColumnInfo(name = "ex_date")
    val exDate: String, // YYYY-MM-DD
    @ColumnInfo(name = "cash_dividend")
    val cashDividend: Double = 0.0,
    @ColumnInfo(name = "stock_dividend")
    val stockDividend: Double = 0.0,
    val source: String // "TWSE" | "TPEX"
)

// Domain <-> Entity mappers

fun BrokerEntity.toDomain() = BrokerModel(
    id = id,
    name = name,
    colorHex = colorHex,
    feeDiscount = feeDiscount,
    minFee = minFee,
    createdAt = createdAt
)

fun BrokerModel.toEntity() = BrokerEntity(
    id = id,
    name = name,
    colorHex = colorHex,
    feeDiscount = feeDiscount,
    minFee = minFee,
    createdAt = createdAt
)

fun TransactionEntity.toDomain() = TransactionModel(
    id = id,
    brokerId = brokerId,
    etfCode = etfCode,
    txType = TxType.fromRaw(txType),
    txDate = txDate,
    shares = shares,
    price = price,
    fee = fee,
    tax = tax,
    note = note,
    createdAt = createdAt
)

fun TransactionModel.toEntity() = TransactionEntity(
    id = id,
    brokerId = brokerId,
    etfCode = etfCode.trim().uppercase(),
    txType = txType.raw,
    txDate = txDate,
    shares = shares,
    price = price,
    fee = fee,
    tax = tax,
    note = note,
    createdAt = createdAt
)

fun DividendRecordEntity.toDomain() = DividendRecordModel(
    id = id,
    brokerId = brokerId,
    etfCode = etfCode,
    exDate = exDate,
    payDate = payDate,
    sharesHeld = sharesHeld,
    cashPerShare = cashPerShare,
    grossAmount = grossAmount,
    remittanceFee = remittanceFee,
    netAmount = netAmount,
    isConfirmed = isConfirmed != 0
)

fun DividendRecordModel.toEntity() = DividendRecordEntity(
    id = id,
    brokerId = brokerId,
    etfCode = etfCode.trim().uppercase(),
    exDate = exDate,
    payDate = payDate,
    sharesHeld = sharesHeld,
    cashPerShare = cashPerShare,
    grossAmount = grossAmount,
    remittanceFee = remittanceFee,
    netAmount = netAmount,
    isConfirmed = if (isConfirmed) 1 else 0
)

fun CachedPriceEntity.toDomain() = CachedPriceModel(
    etfCode = etfCode,
    name = name,
    market = market,
    closePrice = closePrice,
    priceChange = priceChange,
    tradeDate = tradeDate
)

fun CachedDividendEntity.toDomain() = CachedDividendModel(
    etfCode = etfCode,
    name = name,
    exDate = exDate,
    cashDividend = cashDividend,
    stockDividend = stockDividend,
    source = source
)
