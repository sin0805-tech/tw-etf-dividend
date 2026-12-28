package com.twetf.dividend.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortfolioCalculatorTest {

    @Test
    fun `calculateFee applies discount and respects minimum fee`() {
        // 1000 shares * 22.00 * 0.001425 * 0.28 = 8.778 -> floor = 8, minFee = 1 -> 8
        assertEquals(8, PortfolioCalculator.calculateFee(price = 22.0, shares = 1000, discount = 0.28, minFee = 1))
        // Odd lot tiny trade -> hits minFee of 1
        assertEquals(1, PortfolioCalculator.calculateFee(price = 10.0, shares = 10, discount = 0.28, minFee = 1))
        // Broker with minFee = 20
        assertEquals(20, PortfolioCalculator.calculateFee(price = 22.0, shares = 1000, discount = 0.28, minFee = 20))
        // Zero shares -> 0 fee
        assertEquals(0, PortfolioCalculator.calculateFee(price = 22.0, shares = 0, discount = 0.28, minFee = 20))
    }

    @Test
    fun `calculateTax applies 0_1 percent for ETF and 0_3 percent for stock`() {
        // ETF: 1000 * 100 * 0.001 = 100
        assertEquals(100, PortfolioCalculator.calculateTax(price = 100.0, shares = 1000, isEtf = true))
        // Regular stock: 1000 * 100 * 0.003 = 300
        assertEquals(300, PortfolioCalculator.calculateTax(price = 100.0, shares = 1000, isEtf = false))
        // Floor behavior: 333 shares * 15.5 * 0.001 = 5.1615 -> 5
        assertEquals(5, PortfolioCalculator.calculateTax(price = 15.5, shares = 333, isEtf = true))
    }

    @Test
    fun `buyCost and sellProceeds match spec formulas`() {
        // floor(22.45 * 1000) + 9 = 22459
        assertEquals(22459.0, PortfolioCalculator.calculateBuyCost(22.45, 1000, 9), 0.0001)
        // floor(23.50 * 1000) - 9 - 23 = 23468
        assertEquals(23468.0, PortfolioCalculator.calculateSellProceeds(23.50, 1000, 9, 23), 0.0001)
    }

    @Test
    fun `multiple buys and partial sell use moving weighted average cost`() {
        val txs = listOf(
            tx(id = 1, brokerId = 1, code = "00878", type = TxType.BUY, date = "2026-01-10", shares = 1000, price = 20.0, fee = 8),
            tx(id = 2, brokerId = 1, code = "00878", type = TxType.BUY, date = "2026-02-10", shares = 1000, price = 24.0, fee = 10),
            // After two buys: 2000 shares, totalCost = 20008 + 24010 = 44018, avgCost = 22.009
            // Sell 500 shares -> remaining 1500/2000 = 0.75 * 44018 = 33013.5
            tx(id = 3, brokerId = 1, code = "00878", type = TxType.SELL, date = "2026-03-10", shares = 500, price = 25.0, fee = 5, tax = 12)
        )
        val price = CachedPriceModel("00878", "國泰永續高股息", "TWSE", closePrice = 26.0, priceChange = 0.5, tradeDate = "2026-04-01")
        val pos = PortfolioCalculator.calculateEtfPosition("00878", txs, emptyList(), price)

        assertNotNull(pos)
        assertEquals(1500, pos!!.shares)
        assertEquals(33013.5, pos.totalCost, 0.001)
        assertEquals(22.009, pos.avgCost, 0.001)
        assertEquals(22.009, pos.dividendAdjustedAvgCost, 0.001)
        assertFalse(pos.isZeroCost)
        assertEquals(39000.0, pos.marketValue, 0.001)
        assertEquals(5986.5, pos.unrealizedPnL, 0.001)
        assertEquals(5986.5, pos.totalReturn, 0.001)
        assertEquals((5986.5 / 33013.5) * 100.0, pos.totalRoiPercent, 0.001)
    }

    @Test
    fun `full sell resets position and re-buy starts fresh cost basis`() {
        val txs = listOf(
            tx(id = 1, brokerId = 1, code = "0056", type = TxType.BUY, date = "2026-01-05", shares = 1000, price = 35.0, fee = 14),
            tx(id = 2, brokerId = 1, code = "0056", type = TxType.SELL, date = "2026-02-05", shares = 1000, price = 38.0, fee = 15, tax = 38),
            tx(id = 3, brokerId = 1, code = "0056", type = TxType.BUY, date = "2026-03-05", shares = 500, price = 36.0, fee = 7)
        )
        val pos = PortfolioCalculator.calculateEtfPosition("0056", txs, emptyList(), null)
        assertNotNull(pos)
        assertEquals(500, pos!!.shares)
        assertEquals(18007.0, pos.totalCost, 0.001)
        assertEquals(36.014, pos.avgCost, 0.001)
        assertFalse(pos.isPriceCached)
    }

    @Test
    fun `fully sold position returns null`() {
        val txs = listOf(
            tx(id = 1, brokerId = 1, code = "0050", type = TxType.BUY, date = "2026-01-05", shares = 100, price = 190.0, fee = 8),
            tx(id = 2, brokerId = 1, code = "0050", type = TxType.SELL, date = "2026-02-05", shares = 100, price = 200.0, fee = 8, tax = 20)
        )
        assertNull(PortfolioCalculator.calculateEtfPosition("0050", txs, emptyList(), null))
    }

    @Test
    fun `cross broker merge vs single broker filter`() {
        val txs = listOf(
            tx(id = 1, brokerId = 1, code = "00878", type = TxType.BUY, date = "2026-01-10", shares = 1000, price = 20.0, fee = 8),
            tx(id = 2, brokerId = 2, code = "00878", type = TxType.BUY, date = "2026-01-20", shares = 2000, price = 23.0, fee = 18)
        )
        val recs = listOf(
            divRec(id = 1, brokerId = 1, code = "00878", exDate = "2026-02-20", shares = 1000, cash = 0.5, fee = 10, confirmed = true),
            divRec(id = 2, brokerId = 2, code = "00878", exDate = "2026-02-20", shares = 2000, cash = 0.5, fee = 0, confirmed = true),
            // Unconfirmed dividend should NOT reduce adjusted avg cost yet
            divRec(id = 3, brokerId = 1, code = "00878", exDate = "2026-05-19", shares = 1000, cash = 0.5, fee = 10, confirmed = false)
        )
        val prices = mapOf(
            "00878" to CachedPriceModel("00878", "國泰永續高股息", "TWSE", 24.0, 0.2, "2026-06-01")
        )

        val merged = PortfolioCalculator.calculatePortfolio(txs, recs, prices, brokerIdFilter = null)
        assertEquals(3000, merged.totalShares)
        assertEquals(66026.0, merged.totalCost, 0.001)
        assertEquals(1490.0, merged.cumulativeCashDividends, 0.001) // (500-10) + 1000
        assertEquals(72000.0, merged.totalMarketValue, 0.001)
        assertEquals(7464.0, merged.totalReturn, 0.001) // 72000 + 1490 - 66026
        assertEquals((66026.0 - 1490.0) / 3000.0, merged.holdings.first().dividendAdjustedAvgCost, 0.001)

        val broker1Only = PortfolioCalculator.calculatePortfolio(txs, recs, prices, brokerIdFilter = 1L)
        assertEquals(1000, broker1Only.totalShares)
        assertEquals(20008.0, broker1Only.totalCost, 0.001)
        assertEquals(490.0, broker1Only.cumulativeCashDividends, 0.001)
        assertEquals(19.518, broker1Only.holdings.first().dividendAdjustedAvgCost, 0.001)
    }

    @Test
    fun `odd lots and zero cost threshold flagged properly`() {
        val txs = listOf(
            tx(id = 1, brokerId = 1, code = "0056", type = TxType.BUY, date = "2020-01-01", shares = 333, price = 20.0, fee = 1)
        )
        // Cost = 6661; confirmed dividend exceeds cost -> adjusted cost negative & isZeroCost == true
        val recs = listOf(
            divRec(id = 1, brokerId = 1, code = "0056", exDate = "2025-10-22", shares = 333, cash = 22.0, fee = 0, confirmed = true)
        )
        val price = CachedPriceModel("0056", "元大高股息", "TWSE", 36.0, 0.0, "2026-12-24")
        val pos = PortfolioCalculator.calculateEtfPosition("0056", txs, recs, price)

        assertNotNull(pos)
        assertEquals(333, pos!!.shares)
        assertEquals(6661.0, pos.totalCost, 0.001)
        assertEquals(7326.0, pos.cumulativeCashDividends, 0.001)
        assertTrue(pos.dividendAdjustedAvgCost < 0.0)
        assertTrue(pos.isZeroCost)
    }

    @Test
    fun `sharesHeldBeforeDate excludes buys on or after ex-dividend date`() {
        val txs = listOf(
            tx(id = 1, brokerId = 1, code = "00919", type = TxType.BUY, date = "2026-12-15", shares = 2000, price = 23.0, fee = 18),
            // Bought ON ex-date 2026-12-16 -> must NOT qualify for 2026-12-16 dividend!
            tx(id = 2, brokerId = 1, code = "00919", type = TxType.BUY, date = "2026-12-16", shares = 1000, price = 22.5, fee = 9),
            tx(id = 3, brokerId = 1, code = "00919", type = TxType.BUY, date = "2026-12-17", shares = 500, price = 22.7, fee = 5)
        )
        assertEquals(2000, PortfolioCalculator.sharesHeldBeforeDate(txs, "00919", "2026-12-16"))
        assertEquals(3000, PortfolioCalculator.sharesHeldBeforeDate(txs, "00919", "2026-12-17"))
        assertEquals(0, PortfolioCalculator.sharesHeldBeforeDate(txs, "00919", "2026-12-15"))
    }

    @Test
    fun `buildDividendSchedule merges cached announcements and manual overrides`() {
        val txs = listOf(
            tx(id = 1, brokerId = 1, code = "00878", type = TxType.BUY, date = "2026-01-10", shares = 2000, price = 21.0, fee = 16),
            tx(id = 2, brokerId = 1, code = "00878", type = TxType.BUY, date = "2026-02-20", shares = 1000, price = 21.5, fee = 8)
        )
        val cached = listOf(
            CachedDividendModel("00878", "國泰永續高股息", "2026-02-20", cashDividend = 0.50, source = "TWSE"),
            CachedDividendModel("00878", "國泰永續高股息", "2026-05-19", cashDividend = 0.47, source = "TWSE")
        )
        val manual = listOf(
            // User confirmed Feb dividend with waived remittance fee (0)
            divRec(id = 10, brokerId = 1, code = "00878", exDate = "2026-02-20", shares = 2000, cash = 0.50, fee = 0, confirmed = true)
        )
        val prices = mapOf(
            "00878" to CachedPriceModel("00878", "國泰永續高股息", "TWSE", 22.0, 0.0, "2026-05-01")
        )

        val schedule = PortfolioCalculator.buildDividendSchedule(txs, manual, cached, prices)
        assertEquals(2, schedule.size)

        val feb = schedule[0]
        assertEquals("2026-02-20", feb.exDate)
        assertTrue(feb.isConfirmed)
        assertEquals(0, feb.remittanceFee)
        assertEquals(1000, feb.netAmount)
        assertEquals(10L, feb.recordId)

        val may = schedule[1]
        assertEquals("2026-05-19", may.exDate)
        assertFalse(may.isConfirmed)
        assertEquals(3000, may.sharesHeld) // 2000 + 1000 held before May 19
        assertEquals(1410, may.grossAmount)
        assertEquals(10, may.remittanceFee)
        assertEquals(1400, may.netAmount)

        val cashflow = PortfolioCalculator.aggregateMonthlyCashflow(schedule, 2026)
        assertEquals(12, cashflow.size)
        assertEquals(1000L, cashflow[1].confirmedTotal) // Feb
        assertEquals(1400L, cashflow[4].estimatedTotal) // May
        assertEquals(1000L, PortfolioCalculator.sumConfirmedDividendsForYear(schedule, 2026))
    }

    private fun tx(
        id: Long,
        brokerId: Long,
        code: String,
        type: TxType,
        date: String,
        shares: Int,
        price: Double,
        fee: Int,
        tax: Int = 0
    ) = TransactionModel(
        id = id,
        brokerId = brokerId,
        etfCode = code,
        txType = type,
        txDate = date,
        shares = shares,
        price = price,
        fee = fee,
        tax = tax,
        note = null,
        createdAt = "2026-01-01T00:00:00Z"
    )

    private fun divRec(
        id: Long,
        brokerId: Long,
        code: String,
        exDate: String,
        shares: Int,
        cash: Double,
        fee: Int,
        confirmed: Boolean
    ): DividendRecordModel {
        val gross = PortfolioCalculator.calculateEstimatedPayout(shares, cash)
        return DividendRecordModel(
            id = id,
            brokerId = brokerId,
            etfCode = code,
            exDate = exDate,
            payDate = null,
            sharesHeld = shares,
            cashPerShare = cash,
            grossAmount = gross,
            remittanceFee = fee,
            netAmount = (gross - fee).coerceAtLeast(0),
            isConfirmed = confirmed
        )
    }
}
