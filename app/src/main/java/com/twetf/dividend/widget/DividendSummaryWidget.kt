package com.twetf.dividend.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.twetf.dividend.MainActivity
import com.twetf.dividend.data.WidgetSnapshot

/**
 * Widget A: 領息小卡 (2x2 resizable).
 * Displays estimated monthly dividend payout and next ex-dividend ETF countdown.
 */
class DividendSummaryWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val loaded = loadWidgetData(context)
        provideContent {
            DividendSummaryContent(
                snapshot = loaded.snapshot,
                palette = loaded.palette
            )
        }
    }
}

@Composable
private fun DividendSummaryContent(
    snapshot: WidgetSnapshot,
    palette: WidgetPalette
) {
    val compact = palette.isCompact
    val padH = if (compact) 10.dp else 13.dp
    val padV = if (compact) 9.dp else 12.dp
    val cardRadius = if (compact) 14.dp else 20.dp

    val displayAmount = if (snapshot.confirmedMonthlyDividend > 0L) {
        snapshot.totalMonthlyDividend
    } else {
        snapshot.estimatedMonthlyDividend
    }

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(palette.background)
            .cornerRadius(cardRadius)
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = padH, vertical = padV)
    ) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            // Header row + refresh pill
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "${WidgetFormatters.monthLabel(snapshot.yearMonth)}・本月預估領息",
                        style = TextStyle(
                            color = palette.secondaryText,
                            fontSize = if (compact) 10.sp else 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                }
                Spacer(modifier = GlanceModifier.width(4.dp))
                RefreshPillButton(palette = palette)
            }

            Spacer(modifier = GlanceModifier.height(if (compact) 2.dp else 4.dp))

            // Prominent monthly payout amount
            Text(
                text = WidgetFormatters.twd(displayAmount),
                style = TextStyle(
                    color = palette.primaryText,
                    fontSize = if (compact) 19.sp else 22.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )

            if (snapshot.confirmedMonthlyDividend > 0L && !compact) {
                Text(
                    text = "已領 ${WidgetFormatters.twd(snapshot.confirmedMonthlyDividend)} · 待領 ${WidgetFormatters.twd(snapshot.estimatedMonthlyDividend)}",
                    style = TextStyle(
                        color = palette.accent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    maxLines = 1
                )
            }

            Spacer(modifier = GlanceModifier.defaultWeight())

            // Bottom tile: next ex-dividend ETF or friendly prompt
            NextExDividendTile(snapshot = snapshot, palette = palette)
        }
    }
}

@Composable
private fun NextExDividendTile(
    snapshot: WidgetSnapshot,
    palette: WidgetPalette
) {
    val compact = palette.isCompact
    val nextEx = snapshot.nextExDividend

    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(palette.surface)
            .cornerRadius(if (compact) 10.dp else 12.dp)
            .padding(horizontal = if (compact) 7.dp else 9.dp, vertical = if (compact) 5.dp else 7.dp)
    ) {
        if (nextEx != null) {
            val daysText = when (val d = snapshot.daysUntilNextEx) {
                null -> "即將除息"
                0 -> "今日除息"
                else -> "${d}天後"
            }

            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${nextEx.etfCode} ${nextEx.etfName}",
                    style = TextStyle(
                        color = palette.primaryText,
                        fontSize = if (compact) 10.sp else 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                Box(
                    modifier = GlanceModifier
                        .background(palette.gainBadgeBg)
                        .cornerRadius(6.dp)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = daysText,
                        style = TextStyle(
                            color = palette.gain,
                            fontSize = if (compact) 9.sp else 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(2.dp))

            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "除息 ${WidgetFormatters.shortDate(nextEx.exDate)}",
                    style = TextStyle(
                        color = palette.secondaryText,
                        fontSize = if (compact) 9.sp else 10.sp
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )
                Text(
                    text = "約 ${WidgetFormatters.twd(nextEx.netAmount.toLong())}",
                    style = TextStyle(
                        color = palette.accent,
                        fontSize = if (compact) 9.sp else 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
        } else if (snapshot.holdingCount == 0) {
            Text(
                text = "點此新增 ETF 持股",
                style = TextStyle(
                    color = palette.accent,
                    fontSize = if (compact) 10.sp else 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Text(
                text = "追蹤除息倒數與月配息",
                style = TextStyle(
                    color = palette.secondaryText,
                    fontSize = if (compact) 9.sp else 10.sp
                ),
                maxLines = 1
            )
        } else {
            Text(
                text = "近期無待除息項目",
                style = TextStyle(
                    color = palette.primaryText,
                    fontSize = if (compact) 10.sp else 11.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
            Text(
                text = "點此查看完整配息月曆",
                style = TextStyle(
                    color = palette.secondaryText,
                    fontSize = if (compact) 9.sp else 10.sp
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun RefreshPillButton(palette: WidgetPalette) {
    val sizeDp = if (palette.isCompact) 22.dp else 24.dp
    Box(
        modifier = GlanceModifier
            .size(sizeDp)
            .background(palette.pillBg)
            .cornerRadius(sizeDp / 2)
            .semantics { contentDescription = "重新整理小工具" }
            .clickable(actionRunCallback<RefreshWidgetsAction>()),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "↻",
            style = TextStyle(
                color = palette.accent,
                fontSize = if (palette.isCompact) 12.sp else 13.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}
