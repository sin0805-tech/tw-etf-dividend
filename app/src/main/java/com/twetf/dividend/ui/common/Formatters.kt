package com.twetf.dividend.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.graphics.Color
import java.text.DecimalFormat
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object Formatters {
    private val intFormat: NumberFormat = NumberFormat.getIntegerInstance(Locale.US)
    private val priceFormat = DecimalFormat("#,##0.00")
    private val divPerShareFormat = DecimalFormat("0.####")
    private val pctFormat = DecimalFormat("0.00")
    private val discountFormat = DecimalFormat("0.##")
    private val syncTimeFormat = DateTimeFormatter.ofPattern("MM/dd HH:mm")
        .withZone(ZoneId.systemDefault())

    fun currency(amount: Double): String {
        val rounded = amount.roundToLong()
        return "NT$${intFormat.format(rounded)}"
    }

    fun currency(amount: Long): String = "NT$${intFormat.format(amount)}"

    fun currency(amount: Int): String = "NT$${intFormat.format(amount)}"

    fun signedCurrency(amount: Double): String {
        val rounded = amount.roundToLong()
        return when {
            rounded > 0L -> "+NT$${intFormat.format(rounded)}"
            rounded < 0L -> "-NT$${intFormat.format(abs(rounded))}"
            else -> "NT$0"
        }
    }

    fun signedShortAmount(amount: Double): String {
        val rounded = amount.roundToLong()
        return when {
            rounded > 0L -> "+${intFormat.format(rounded)}"
            rounded < 0L -> "-${intFormat.format(abs(rounded))}"
            else -> "0"
        }
    }

    fun signedPercent(percent: Double): String {
        val formatted = pctFormat.format(abs(percent))
        return when {
            percent > 0.004 -> "+$formatted%"
            percent < -0.004 -> "-$formatted%"
            else -> "0.00%"
        }
    }

    fun price(value: Double): String = priceFormat.format(value)

    fun signedPriceChange(change: Double): String {
        val formatted = priceFormat.format(abs(change))
        return when {
            change > 0.0001 -> "+$formatted"
            change < -0.0001 -> "-$formatted"
            else -> "0.00"
        }
    }

    fun dividendPerShare(value: Double): String = divPerShareFormat.format(value)

    fun shares(count: Int): String = "${intFormat.format(count)} 股"

    fun sharesWithLots(count: Int): String {
        return if (count >= 1000 && count % 1000 == 0) {
            "${intFormat.format(count / 1000)} 張（${intFormat.format(count)} 股）"
        } else {
            "${intFormat.format(count)} 股"
        }
    }

    fun number(count: Int): String = intFormat.format(count)

    fun feeDiscountLabel(discount: Double): String {
        return if (discount >= 0.999) {
            "無折扣"
        } else {
            val zhe = discount * 10.0
            "${discountFormat.format(zhe)} 折"
        }
    }

    fun shortDate(isoDate: String): String {
        return runCatching {
            val d = LocalDate.parse(isoDate)
            "%02d/%02d".format(d.monthValue, d.dayOfMonth)
        }.getOrDefault(isoDate)
    }

    fun yearMonthLabel(yearMonth: String): String {
        return runCatching {
            val ym = YearMonth.parse(yearMonth)
            "${ym.year} 年 ${ym.monthValue} 月"
        }.getOrDefault(yearMonth)
    }

    fun daysUntilLabel(isoDate: String): String? {
        return runCatching {
            val target = LocalDate.parse(isoDate)
            val diff = ChronoUnit.DAYS.between(LocalDate.now(), target).toInt()
            when {
                diff < 0 -> null
                diff == 0 -> "今天除息"
                else -> "${diff} 天後"
            }
        }.getOrNull()
    }

    fun syncTimestamp(epochMs: Long): String {
        if (epochMs <= 0L) return "尚未同步"
        return runCatching { syncTimeFormat.format(Instant.ofEpochMilli(epochMs)) }
            .getOrDefault("已同步")
    }
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFF146C53)): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex.trim()))
    }.getOrDefault(fallback)
}

fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
