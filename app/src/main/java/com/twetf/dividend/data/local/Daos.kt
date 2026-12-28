package com.twetf.dividend.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BrokerDao {
    @Query("SELECT * FROM brokers ORDER BY id ASC")
    fun observeAll(): Flow<List<BrokerEntity>>

    @Query("SELECT * FROM brokers ORDER BY id ASC")
    suspend fun getAll(): List<BrokerEntity>

    @Query("SELECT COUNT(*) FROM brokers")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM brokers")
    suspend fun count(): Int

    @Query("SELECT * FROM brokers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): BrokerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(broker: BrokerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(brokers: List<BrokerEntity>)

    @Update
    suspend fun update(broker: BrokerEntity)

    @Query("DELETE FROM brokers WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM brokers")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY tx_date DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY tx_date ASC, id ASC")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM transactions")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun count(): Int

    @Query("SELECT DISTINCT UPPER(etf_code) FROM transactions")
    suspend fun getDistinctEtfCodes(): List<String>

    @Query("SELECT COUNT(DISTINCT UPPER(etf_code)) FROM transactions")
    fun observeDistinctEtfCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tx: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(txs: List<TransactionEntity>)

    @Update
    suspend fun update(tx: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface DividendRecordDao {
    @Query("SELECT * FROM dividend_records ORDER BY ex_date DESC, etf_code ASC")
    fun observeAll(): Flow<List<DividendRecordEntity>>

    @Query("SELECT * FROM dividend_records ORDER BY ex_date ASC, id ASC")
    suspend fun getAll(): List<DividendRecordEntity>

    @Query(
        "SELECT * FROM dividend_records " +
            "WHERE broker_id = :brokerId AND UPPER(etf_code) = UPPER(:etfCode) AND ex_date = :exDate " +
            "LIMIT 1"
    )
    suspend fun findByKey(brokerId: Long, etfCode: String, exDate: String): DividendRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: DividendRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<DividendRecordEntity>)

    @Query("DELETE FROM dividend_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM dividend_records")
    suspend fun deleteAll()
}

@Dao
interface CachedPriceDao {
    @Query("SELECT * FROM cached_prices ORDER BY etf_code ASC")
    fun observeAll(): Flow<List<CachedPriceEntity>>

    @Query("SELECT * FROM cached_prices ORDER BY etf_code ASC")
    suspend fun getAll(): List<CachedPriceEntity>

    @Query("SELECT COUNT(*) FROM cached_prices")
    suspend fun count(): Int

    @Query(
        "SELECT * FROM cached_prices " +
            "WHERE etf_code LIKE '%' || :query || '%' OR name LIKE '%' || :query || '%' " +
            "ORDER BY CASE WHEN etf_code LIKE :query || '%' THEN 0 ELSE 1 END, etf_code ASC " +
            "LIMIT 50"
    )
    fun search(query: String): Flow<List<CachedPriceEntity>>

    @Query("SELECT * FROM cached_prices WHERE UPPER(etf_code) = UPPER(:code) LIMIT 1")
    suspend fun getByCode(code: String): CachedPriceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(prices: List<CachedPriceEntity>)
}

@Dao
interface CachedDividendDao {
    @Query("SELECT * FROM cached_dividends ORDER BY ex_date DESC, etf_code ASC")
    fun observeAll(): Flow<List<CachedDividendEntity>>

    @Query("SELECT * FROM cached_dividends ORDER BY ex_date ASC, etf_code ASC")
    suspend fun getAll(): List<CachedDividendEntity>

    @Query("SELECT COUNT(*) FROM cached_dividends")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(dividends: List<CachedDividendEntity>)
}
