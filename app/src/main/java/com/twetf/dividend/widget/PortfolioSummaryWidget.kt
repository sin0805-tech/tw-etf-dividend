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
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.twetf.dividend.MainActivity
import com.twetf.dividend.data.WidgetSnapshot

/**
 * Widget B: 資產含息摘要 (4x2 resizable).
 * Displays total market value, total dividend-adjusted return (Taiwan red-up/green-down),
 * cumulative cash dividends, and latest after-hours update date.
 */
class PortfolioSummaryWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val loaded = loadWidgetData(context)
        provideContent {
            PortfolioSummaryContent(
                snapshot = loaded.snapshot,
                palette = loaded.palette
            )
        }
    }
}

@Composable
private fun PortfolioSummaryContent(
    snapshot: WidgetSnapshot,
    palette: WidgetPalette
) {
    val compact = palette.isCompact
    val padH = if (compact) 11.dp else 14.dp
    val padV = if (compact) 9.dp else 12.dp
    val cardRadius = if (compact) 14.dp else 20.dp
    val dateLabel = snapshot.latestTradeDate?.takeIf { it.isNotBlank() }?.let {
        "盤後 ${WidgetFormatters.shortDate(it)}"
    } ?: "離線基準"

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(palette.background)
            .cornerRadius(cardRadius)
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = padH, vertical = padV)
    ) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            // Header row + trade date + refresh button
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier.defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "存息資產總覽",
                        style = TextStyle(
                            color = palette.primaryText,
                            fontSize = if (compact) 12.sp else 13.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Text(
                        text = dateLabel,
                        style = TextStyle(
                            color = palette.secondaryText,
                            fontSize = if (compact) 9.sp else 10.sp
                        ),
                        maxLines = 1
                    )
                }
                RefreshPillButton(palette = palette)
            }

            Spacer(modifier = GlanceModifier.height(if (compact) 4.dp else 6.dp))

            if (snapshot.holdingCount == 0) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                        .background(palette.surface)
                        .cornerRadius(12.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "尚未建立持股紀錄",
                        style = TextStyle(
                            color = palette.accent,
                            fontSize = if (compact) 12.sp else 13.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    Text(
                        text = "點此新增第一筆交易，自動計算含息均價與總報酬",
                        style = TextStyle(
                            color = palette.secondaryText,
                            fontSize = if (compact) 10.sp else 11.sp
                        ),
                        maxLines = 1
                    )
                }
            } else {
                // Hero market value + ROI badge
                val roiColor = palette.returnColor(snapshot.totalReturn)
                val roiBadgeBg = palette.returnBadgeBg(snapshot.totalReturn)

                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = "總市值",
                            style = TextStyle(
                                color = palette.secondaryText,
                                fontSize = if (compact) 9.sp else 10.sp
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = WidgetFormatters.twd(snapshot.totalMarketValue),
                            style = TextStyle(
                                color = palette.primaryText,
                                fontSize = if (compact) 19.sp else 22.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = GlanceModifier
                            .background(roiBadgeBg)
                            .cornerRadius(8.dp)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = WidgetFormatters.signedPercent(snapshot.totalRoiPercent),
                            style = TextStyle(
                                color = roiColor,
                                fontSize = if (compact) 12.sp else 13.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End
                            ),
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = GlanceModifier.defaultWeight())

                // Bottom metrics strip: Total Return (with dividends) + Cumulative Dividends
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(palette.surface)
                        .cornerRadius(if (compact) 10.dp else 12.dp)
                        .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 5.dp else 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = "含息總損益",
                            style = TextStyle(
                                color = palette.secondaryText,
                                fontSize = if (compact) 9.sp else 10.sp
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = WidgetFormatters.signedTwd(snapshot.totalReturn),
                            style = TextStyle(
                                color = roiColor,
                                fontSize = if (compact) 12.sp else 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }

                    Box(
                        modifier = GlanceModifier
                            .width(1.dp)
                            .height(if (compact) 22.dp else 26.dp)
                            .background(palette.pillBg)
                    ) {}

                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .padding(start = if (compact) 8.dp else 10.dp)
                    ) {
                        Text(
                            text = "累積已領股利",
                            style = TextStyle(
                                color = palette.secondaryText,
                                fontSize = if (compact) 9.sp else 10.sp
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = WidgetFormatters.twd(snapshot.cumulativeCashDividends),
                            style = TextStyle(
                                color = palette.accent,
                                fontSize = if (compact) 12.sp else 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
