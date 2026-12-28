package com.twetf.dividend.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import androidx.glance.unit.ColorProvider
import com.twetf.dividend.DividendApp
import com.twetf.dividend.data.WidgetSnapshot
import com.twetf.dividend.data.remote.SyncResult
import kotlinx.coroutines.withTimeoutOrNull
import java.text.NumberFormat
import java.time.YearMonth
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class WidgetThemeMode(val prefValue: String) {
    DEFAULT("DEFAULT"),
    DARK("DARK"),
    TRANSPARENT("TRANSPARENT"),
    COMPACT("COMPACT");

    companion object {
        fun fromPref(raw: String?): WidgetThemeMode {
            return entries.firstOrNull { it.prefValue.equals(raw, ignoreCase = true) } ?: DEFAULT
        }
    }
}

data class WidgetPalette(
    val mode: WidgetThemeMode,
    val background: ColorProvider,
    val surface: ColorProvider,
    val pillBg: ColorProvider,
    val primaryText: ColorProvider,
    val secondaryText: ColorProvider,
    val accent: ColorProvider,
    /** 台股紅漲：正報酬／上漲 */
    val gain: ColorProvider,
    val gainBadgeBg: ColorProvider,
    /** 台股綠跌：負報酬／下跌 */
    val loss: ColorProvider,
    val lossBadgeBg: ColorProvider,
    val neutral: ColorProvider,
    val neutralBadgeBg: ColorProvider,
    val isCompact: Boolean = false
) {
    fun returnColor(value: Double): ColorProvider {
        val rounded = (value * 100.0).roundToLong()
        return when {
            rounded > 0L -> gain
            rounded < 0L -> loss
            else -> neutral
        }
    }

    fun returnBadgeBg(value: Double): ColorProvider {
        val rounded = (value * 100.0).roundToLong()
        return when {
            rounded > 0L -> gainBadgeBg
            rounded < 0L -> lossBadgeBg
            else -> neutralBadgeBg
        }
    }
}

object WidgetThemeResolver {
    const val PREFS_NAME = "tw_etf_widget_prefs"
    const val KEY_WIDGET_THEME = "widget_theme"

    fun readThemeMode(context: Context, isPro: Boolean): WidgetThemeMode {
        if (!isPro) return WidgetThemeMode.DEFAULT
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_WIDGET_THEME, WidgetThemeMode.DEFAULT.prefValue)
        return WidgetThemeMode.fromPref(raw)
    }

    fun resolve(context: Context, isPro: Boolean): WidgetPalette {
        return paletteFor(readThemeMode(context, isPro))
    }

    fun paletteFor(mode: WidgetThemeMode): WidgetPalette = when (mode) {
        WidgetThemeMode.DEFAULT -> WidgetPalette(
            mode = WidgetThemeMode.DEFAULT,
            background = ColorProvider(Color(0xFFF8FAF8)),
            surface = ColorProvider(Color(0xFFEDF2EE)),
            pillBg = ColorProvider(Color(0xFFE0E8E2)),
            primaryText = ColorProvider(Color(0xFF17221B)),
            secondaryText = ColorProvider(Color(0xFF526358)),
            accent = ColorProvider(Color(0xFF1B5E20)),
            gain = ColorProvider(Color(0xFFC62828)),
            gainBadgeBg = ColorProvider(Color(0xFFFDECEA)),
            loss = ColorProvider(Color(0xFF2E7D32)),
            lossBadgeBg = ColorProvider(Color(0xFFE8F5E9)),
            neutral = ColorProvider(Color(0xFF526358)),
            neutralBadgeBg = ColorProvider(Color(0xFFE4EAE6))
        )

        WidgetThemeMode.DARK -> WidgetPalette(
            mode = WidgetThemeMode.DARK,
            background = ColorProvider(Color(0xFF11161A)),
            surface = ColorProvider(Color(0xFF1C242B)),
            pillBg = ColorProvider(Color(0xFF27333D)),
            primaryText = ColorProvider(Color(0xFFF1F5F9)),
            secondaryText = ColorProvider(Color(0xFF9AAAB6)),
            accent = ColorProvider(Color(0xFF69D09B)),
            gain = ColorProvider(Color(0xFFFF6B6B)),
            gainBadgeBg = ColorProvider(Color(0xFF3D2024)),
            loss = ColorProvider(Color(0xFF4ADE80)),
            lossBadgeBg = ColorProvider(Color(0xFF183626)),
            neutral = ColorProvider(Color(0xFF9AAAB6)),
            neutralBadgeBg = ColorProvider(Color(0xFF27333D))
        )

        WidgetThemeMode.TRANSPARENT -> WidgetPalette(
            mode = WidgetThemeMode.TRANSPARENT,
            background = ColorProvider(Color(0xB818222B)),
            surface = ColorProvider(Color(0x38FFFFFF)),
            pillBg = ColorProvider(Color(0x33FFFFFF)),
            primaryText = ColorProvider(Color(0xFFFFFFFF)),
            secondaryText = ColorProvider(Color(0xFFDCE6E0)),
            accent = ColorProvider(Color(0xFF8CE0B5)),
            gain = ColorProvider(Color(0xFFFF8282)),
            gainBadgeBg = ColorProvider(Color(0x52FF5252)),
            loss = ColorProvider(Color(0xFF72F2A8)),
            lossBadgeBg = ColorProvider(Color(0x4D2E7D32)),
            neutral = ColorProvider(Color(0xFFDCE6E0)),
            neutralBadgeBg = ColorProvider(Color(0x33FFFFFF))
        )

        WidgetThemeMode.COMPACT -> WidgetPalette(
            mode = WidgetThemeMode.COMPACT,
            background = ColorProvider(Color(0xFFFFFFFF)),
            surface = ColorProvider(Color(0xFFF2F4F7)),
            pillBg = ColorProvider(Color(0xFFE5E9F0)),
            primaryText = ColorProvider(Color(0xFF111827)),
            secondaryText = ColorProvider(Color(0xFF4B5563)),
            accent = ColorProvider(Color(0xFF1B5E20)),
            gain = ColorProvider(Color(0xFFC62828)),
            gainBadgeBg = ColorProvider(Color(0xFFFEE2E2)),
            loss = ColorProvider(Color(0xFF15803D)),
            lossBadgeBg = ColorProvider(Color(0xFFDCFCE7)),
            neutral = ColorProvider(Color(0xFF4B5563)),
            neutralBadgeBg = ColorProvider(Color(0xFFE5E9F0)),
            isCompact = true
        )
    }
}

data class LoadedWidgetData(
    val snapshot: WidgetSnapshot,
    val palette: WidgetPalette
)

internal suspend fun loadWidgetData(context: Context): LoadedWidgetData {
    val app = context.applicationContext as? DividendApp
        ?: return LoadedWidgetData(
            snapshot = emptyWidgetSnapshot(),
            palette = WidgetThemeResolver.paletteFor(WidgetThemeMode.DEFAULT)
        )

    val container = app.container
    runCatching {
        container.database.seedIfEmpty(app, container.json)
    }

    val isPro = runCatching { container.billingManager.isPro.value }.getOrDefault(false)
    val palette = WidgetThemeResolver.resolve(app, isPro = isPro)
    val snapshot = runCatching {
        container.portfolioRepository.getWidgetSnapshot()
    }.getOrElse {
        emptyWidgetSnapshot()
    }

    return LoadedWidgetData(snapshot = snapshot, palette = palette)
}

private fun emptyWidgetSnapshot(): WidgetSnapshot = WidgetSnapshot(
    yearMonth = YearMonth.now().toString(),
    estimatedMonthlyDividend = 0L,
    confirmedMonthlyDividend = 0L,
    totalMonthlyDividend = 0L,
    nextExDividend = null,
    daysUntilNextEx = null,
    totalMarketValue = 0.0,
    totalCost = 0.0,
    totalReturn = 0.0,
    totalRoiPercent = 0.0,
    cumulativeCashDividends = 0.0,
    latestTradeDate = null,
    holdingCount = 0
)

internal object WidgetFormatters {
    private fun intFormatter(): NumberFormat = NumberFormat.getIntegerInstance(Locale.TAIWAN)

    fun twd(amount: Double): String = twd(amount.roundToLong())

    fun twd(amount: Long): String {
        val sign = if (amount < 0L) "-" else ""
        return "${sign}NT$ ${intFormatter().format(abs(amount))}"
    }

    fun signedTwd(amount: Double): String {
        val rounded = amount.roundToLong()
        val prefix = when {
            rounded > 0L -> "+"
            rounded < 0L -> "-"
            else -> ""
        }
        return "${prefix}NT$ ${intFormatter().format(abs(rounded))}"
    }

    fun signedPercent(percent: Double): String {
        val rounded = (percent * 100.0).roundToLong() / 100.0
        val prefix = when {
            rounded > 0.0 -> "+"
            rounded < 0.0 -> "-"
            else -> ""
        }
        return String.format(Locale.US, "%s%.2f%%", prefix, abs(rounded))
    }

    fun shortDate(isoDate: String): String {
        val parts = isoDate.split("-")
        return if (parts.size == 3) {
            val month = parts[1].toIntOrNull() ?: return isoDate
            val day = parts[2].toIntOrNull() ?: return isoDate
            "$month/$day"
        } else {
            isoDate
        }
    }

    fun monthLabel(yearMonth: String): String {
        val month = yearMonth.substringAfter("-", missingDelimiterValue = "").toIntOrNull()
        return if (month != null) "${month}月" else yearMonth
    }
}

/**
 * Lightweight Glance ActionCallback bound to the top-right refresh button on both widgets.
 * Redraws immediately from local Room/preferences, then attempts a short throttled sync if online.
 */
class RefreshWidgetsAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val appContext = context.applicationContext
        WidgetUpdater.ensurePeriodicWork(appContext)
        WidgetUpdater.updateAllNow(appContext)

        val app = appContext as? DividendApp ?: return
        val syncResult = withTimeoutOrNull(4_000L) {
            runCatching { app.container.etfSyncRepository.syncIfNeeded(force = false) }.getOrNull()
        }
        if (syncResult is SyncResult.Updated) {
            WidgetUpdater.updateAllNow(appContext)
        }
    }
}
