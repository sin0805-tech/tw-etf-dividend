package com.twetf.dividend.data.local

import androidx.room.withTransaction
import com.twetf.dividend.domain.TxType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant

@Serializable
data class BackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: String,
    val brokers: List<BrokerEntity>,
    val transactions: List<TransactionEntity>,
    val dividendRecords: List<DividendRecordEntity>
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

sealed interface BackupImportResult {
    data class Success(
        val brokersCount: Int,
        val transactionsCount: Int,
        val dividendRecordsCount: Int
    ) : BackupImportResult

    data class Failure(val reason: String) : BackupImportResult
}

/**
 * Local JSON export/import backup manager (Pro feature).
 * Restores all brokers, transactions, and dividend_records atomically inside a Room transaction.
 */
class BackupManager(
    private val database: AppDatabase,
    private val json: Json
) {
    suspend fun exportToJson(): String = withContext(Dispatchers.IO) {
        val payload = BackupPayload(
            schemaVersion = BackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAt = Instant.now().toString(),
            brokers = database.brokerDao().getAll(),
            transactions = database.transactionDao().getAll(),
            dividendRecords = database.dividendRecordDao().getAll()
        )
        json.encodeToString(payload)
    }

    suspend fun importFromJson(rawJson: String): BackupImportResult = withContext(Dispatchers.IO) {
        val payload = try {
            json.decodeFromString<BackupPayload>(rawJson)
        } catch (e: Exception) {
            return@withContext BackupImportResult.Failure("備份檔案格式無效：${e.message ?: "JSON 解析失敗"}")
        }

        val validationError = validatePayload(payload)
        if (validationError != null) {
            return@withContext BackupImportResult.Failure(validationError)
        }

        try {
            database.withTransaction {
                database.dividendRecordDao().deleteAll()
                database.transactionDao().deleteAll()
                database.brokerDao().deleteAll()

                database.brokerDao().insertAll(payload.brokers)
                if (payload.transactions.isNotEmpty()) {
                    database.transactionDao().insertAll(
                        payload.transactions.map { it.copy(etfCode = it.etfCode.trim().uppercase()) }
                    )
                }
                if (payload.dividendRecords.isNotEmpty()) {
                    database.dividendRecordDao().insertAll(
                        payload.dividendRecords.map { it.copy(etfCode = it.etfCode.trim().uppercase()) }
                    )
                }
            }
            BackupImportResult.Success(
                brokersCount = payload.brokers.size,
                transactionsCount = payload.transactions.size,
                dividendRecordsCount = payload.dividendRecords.size
            )
        } catch (e: Exception) {
            BackupImportResult.Failure("還原資料時發生錯誤：${e.message ?: "未知錯誤"}")
        }
    }

    private fun validatePayload(payload: BackupPayload): String? {
        if (payload.schemaVersion !in 1..BackupPayload.CURRENT_SCHEMA_VERSION) {
            return "不支援的備份版本（v${payload.schemaVersion}）"
        }
        if (payload.brokers.isEmpty()) {
            return "備份檔案缺少券商資料，已取消匯入"
        }
        val brokerIds = payload.brokers.map { it.id }.toSet()
        if (brokerIds.size != payload.brokers.size) {
            return "備份檔案包含重複的券商 ID"
        }
        for (broker in payload.brokers) {
            if (broker.name.isBlank()) return "備份檔案中券商名稱不可為空"
            if (broker.feeDiscount < 0.0 || broker.feeDiscount > 2.0) {
                return "券商「${broker.name}」手續費折數不合理"
            }
        }
        for (tx in payload.transactions) {
            if (tx.brokerId !in brokerIds) {
                return "交易紀錄參照到不存在的券商 ID (${tx.brokerId})"
            }
            if (tx.etfCode.isBlank()) return "交易紀錄 ETF 代號不可為空"
            if (runCatching { TxType.fromRaw(tx.txType) }.isFailure) {
                return "交易紀錄類型無效：${tx.txType}"
            }
            if (tx.shares <= 0) return "交易股數必須大於 0"
            if (tx.price <= 0.0) return "交易價格必須大於 0"
        }
        for (rec in payload.dividendRecords) {
            if (rec.brokerId !in brokerIds) {
                return "領息紀錄參照到不存在的券商 ID (${rec.brokerId})"
            }
            if (rec.etfCode.isBlank()) return "領息紀錄 ETF 代號不可為空"
            if (rec.sharesHeld < 0 || rec.cashPerShare < 0.0) {
                return "領息紀錄數值無效"
            }
        }
        return null
    }
}
