package com.twetf.dividend.ui.calendar

import android.app.DatePickerDialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twetf.dividend.domain.BrokerModel
import com.twetf.dividend.domain.MonthlyCashflowPoint
import com.twetf.dividend.domain.PortfolioCalculator
import com.twetf.dividend.domain.UpcomingDividendItem
import com.twetf.dividend.ui.common.Formatters
import com.twetf.dividend.ui.common.parseHexColor
import com.twetf.dividend.ui.theme.TwEtfThemeExtras
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    schedule: List<UpcomingDividendItem>,
    brokers: List<BrokerModel>,
    isPro: Boolean,
    onRequestProPaywall: (String) -> Unit,
    onConfirmDividend: (
        item: UpcomingDividendItem,
        remittanceFee: Int,
        actualNetAmount: Int,
        payDate: String?,
        isConfirmed: Boolean
    ) -> Unit,
    onResetDividendRecord: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val finance = TwEtfThemeExtras.finance
    val today = remember { LocalDate.now() }
    val currentYm = remember { YearMonth.from(today) }

    var selectedYear by remember { mutableIntStateOf(currentYm.year) }
    var selectedMonth by remember { mutableIntStateOf(currentYm.monthValue) }
    var showFullYear by remember { mutableStateOf(false) }
    var activeItem by remember { mutableStateOf<UpcomingDividendItem?>(null) }

    val selectedYmString = remember(selectedYear, selectedMonth) {
        "%04d-%02d".format(selectedYear, selectedMonth)
    }
    val brokerMap = remember(brokers) { brokers.associateBy { it.id } }

    val monthlyPoints = remember(schedule, selectedYear) {
        PortfolioCalculator.aggregateMonthlyCashflow(schedule, selectedYear)
    }
    val monthSummary = remember(schedule, selectedYmString) {
        PortfolioCalculator.summarizeMonth(schedule, selectedYmString)
    }
    val ytdConfirmed = remember(schedule, selectedYear) {
        PortfolioCalculator.sumConfirmedDividendsForYear(schedule, selectedYear)
    }
    val currentMonthSummary = remember(schedule, currentYm) {
        PortfolioCalculator.summarizeMonth(schedule, currentYm.toString())
    }

    val displayedItems = remember(schedule, showFullYear, selectedYear, selectedYmString) {
        if (showFullYear && isPro) {
            val prefix = "%04d-".format(selectedYear)
            schedule.filter { it.exDate.startsWith(prefix) }
        } else {
            monthSummary.items
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "配息日曆",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "點擊任一配息項目可標記已入帳或調整匯費",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Top Summary Card: 本月預估領息總額 + 今年累計已領
        item(key = "summary_card") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(finance.heroStart, finance.heroEnd)
                        )
                    )
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1.2f)) {
                        Text(
                            text = if (selectedYmString == currentYm.toString()) {
                                "本月預估領息總額"
                            } else {
                                "${selectedMonth} 月配息總額"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Spacer(Modifier.height(4.dp))
                        val displayTotal = if (selectedYmString == currentYm.toString()) {
                            currentMonthSummary.total
                        } else {
                            monthSummary.total
                        }
                        Text(
                            text = Formatters.currency(displayTotal),
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        val est = if (selectedYmString == currentYm.toString()) {
                            currentMonthSummary.estimatedTotal
                        } else {
                            monthSummary.estimatedTotal
                        }
                        val conf = if (selectedYmString == currentYm.toString()) {
                            currentMonthSummary.confirmedTotal
                        } else {
                            monthSummary.confirmedTotal
                        }
                        Text(
                            text = "已入帳 ${Formatters.currency(conf)} · 預估 ${Formatters.currency(est)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(60.dp)
                            .background(Color.White.copy(alpha = 0.2f))
                    )
                    Spacer(Modifier.width(16.dp))

                    Column(
                        modifier = Modifier.weight(0.9f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "${selectedYear} 累計已領",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = Formatters.currency(ytdConfirmed),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color(0xFFFFE082),
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "已入帳淨額",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                }
            }
        }

        // 12-Month Cashflow Bar Chart Card (Canvas)
        item(key = "cashflow_chart") {
            MonthlyCashflowChartCard(
                year = selectedYear,
                points = monthlyPoints,
                selectedMonth = selectedMonth,
                currentMonth = currentYm.monthValue,
                currentYear = currentYm.year,
                isPro = isPro,
                onYearChange = { delta ->
                    if (!isPro) {
                        onRequestProPaywall("升級 Pro 解鎖跨年度配息月曆與完整 12 個月現金流圖")
                    } else {
                        selectedYear += delta
                    }
                },
                onMonthSelect = { month ->
                    if (!isPro && month != currentYm.monthValue) {
                        onRequestProPaywall("免費版提供當月配息明細，升級 Pro 解鎖完整年度現金流")
                    } else {
                        selectedMonth = month
                        showFullYear = false
                    }
                },
                onUpgradeClick = {
                    onRequestProPaywall("升級 Pro 解鎖完整 12 個月現金流長條圖與跨月份切換")
                },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        // Month switcher & scope toggle
        item(key = "month_controls") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (!isPro) {
                                onRequestProPaywall("升級 Pro 可切換查看其他月份配息預估")
                            } else {
                                val prev = YearMonth.of(selectedYear, selectedMonth).minusMonths(1)
                                selectedYear = prev.year
                                selectedMonth = prev.monthValue
                                showFullYear = false
                            }
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "上個月")
                    }
                    Text(
                        text = if (showFullYear && isPro) {
                            "${selectedYear} 全年度除息"
                        } else {
                            "${selectedYear} 年 ${selectedMonth} 月"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = {
                            if (!isPro) {
                                onRequestProPaywall("升級 Pro 可切換查看其他月份配息預估")
                            } else {
                                val next = YearMonth.of(selectedYear, selectedMonth).plusMonths(1)
                                selectedYear = next.year
                                selectedMonth = next.monthValue
                                showFullYear = false
                            }
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "下個月")
                    }
                }

                FilterChip(
                    selected = showFullYear && isPro,
                    onClick = {
                        if (!isPro) {
                            onRequestProPaywall("升級 Pro 解鎖全年度除息清單瀏覽")
                        } else {
                            showFullYear = !showFullYear
                        }
                    },
                    leadingIcon = if (!isPro) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    } else null,
                    label = { Text(if (showFullYear && isPro) "切回當月" else "看全年度") }
                )
            }
        }

        // Dividend Items List
        if (displayedItems.isEmpty()) {
            item(key = "empty_div") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = finance.cardSurface,
                    tonalElevation = 1.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EventAvailable,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (showFullYear && isPro) {
                                "${selectedYear} 年暫無符合條件的除息紀錄"
                            } else {
                                "${selectedMonth} 月暫無除息項目"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "新增除息日前持有的 ETF 交易，系統會自動套用官方公告計算預估領息。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(
                items = displayedItems,
                key = { "${it.brokerId}_${it.etfCode}_${it.exDate}" }
            ) { item ->
                DividendItemCard(
                    item = item,
                    broker = brokerMap[item.brokerId],
                    onClick = { activeItem = item },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    }

    // Confirm / Edit Dividend BottomSheet
    activeItem?.let { item ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeItem = null },
            sheetState = sheetState
        ) {
            ConfirmDividendSheetContent(
                item = item,
                brokerName = brokerMap[item.brokerId]?.name ?: "預設券商",
                onSave = { fee, net, payDate, confirmed ->
                    onConfirmDividend(item, fee, net, payDate, confirmed)
                    activeItem = null
                },
                onReset = {
                    val recId = item.recordId
                    if (recId != null) {
                        onResetDividendRecord(recId)
                    }
                    activeItem = null
                },
                onCancel = { activeItem = null }
            )
        }
    }
}

@Composable
private fun MonthlyCashflowChartCard(
    year: Int,
    points: List<MonthlyCashflowPoint>,
    selectedMonth: Int,
    currentMonth: Int,
    currentYear: Int,
    isPro: Boolean,
    onYearChange: (Int) -> Unit,
    onMonthSelect: (Int) -> Unit,
    onUpgradeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finance = TwEtfThemeExtras.finance
    val maxVal = remember(points) { max(100L, points.maxOfOrNull { it.total } ?: 0L) }
    val yearTotal = remember(points) { points.sumOf { it.total } }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = finance.cardSurface,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "$year 年度月現金流",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isPro) {
                            "全年合計 ${Formatters.currency(yearTotal)}（點長條切換月份）"
                        } else {
                            "升級 Pro 解鎖 12 個月完整視角"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onYearChange(-1) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "前一年", modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = "$year",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = { onYearChange(1) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "下一年", modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Legend
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot(color = finance.confirmedBar, label = "已入帳")
                LegendDot(color = finance.estimatedBar, label = "預估")
            }

            Spacer(Modifier.height(12.dp))

            val gridColor = MaterialTheme.colorScheme.outlineVariant
            val selectedBgColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            val confirmedColor = finance.confirmedBar
            val estimatedColor = finance.estimatedBar
            val mutedBarColor = MaterialTheme.colorScheme.surfaceVariant

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(138.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(isPro, currentMonth) {
                            detectTapGestures { offset ->
                                if (size.width <= 0) return@detectTapGestures
                                val slotWidth = size.width / 12f
                                val index = (offset.x / slotWidth).toInt().coerceIn(0, 11)
                                onMonthSelect(index + 1)
                            }
                        }
                ) {
                    val slotWidth = size.width / 12f
                    val barWidth = (slotWidth * 0.54f).coerceAtMost(24.dp.toPx())
                    val topPad = 8.dp.toPx()
                    val bottomPad = 4.dp.toPx()
                    val chartHeight = size.height - topPad - bottomPad

                    // Subtle horizontal grid lines
                    for (step in 0..2) {
                        val y = topPad + chartHeight * (step / 2f)
                        drawLine(
                            color = gridColor.copy(alpha = 0.6f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    points.forEachIndexed { idx, point ->
                        val month = idx + 1
                        val centerX = slotWidth * idx + slotWidth / 2f
                        val isSelected = month == selectedMonth && (isPro || (year == currentYear && month == currentMonth))
                        val isLockedMonth = !isPro && !(year == currentYear && month == currentMonth)

                        if (isSelected) {
                            drawRoundRect(
                                color = selectedBgColor,
                                topLeft = Offset(slotWidth * idx + 2.dp.toPx(), 0f),
                                size = Size(slotWidth - 4.dp.toPx(), size.height),
                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                            )
                        }

                        val totalRatio = (point.total.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                        val totalBarHeight = if (point.total > 0L) {
                            max(6.dp.toPx(), chartHeight * totalRatio)
                        } else {
                            3.dp.toPx()
                        }

                        val barLeft = centerX - barWidth / 2f
                        val barBottom = size.height - bottomPad

                        if (point.total == 0L) {
                            drawRoundRect(
                                color = mutedBarColor,
                                topLeft = Offset(barLeft, barBottom - totalBarHeight),
                                size = Size(barWidth, totalBarHeight),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        } else {
                            val alpha = if (isLockedMonth) 0.25f else 1f
                            val confRatio = point.confirmedTotal.toFloat() / point.total.toFloat()
                            val confH = totalBarHeight * confRatio
                            val estH = totalBarHeight - confH

                            if (estH > 0f) {
                                drawRoundRect(
                                    color = estimatedColor.copy(alpha = alpha),
                                    topLeft = Offset(barLeft, barBottom - totalBarHeight),
                                    size = Size(barWidth, totalBarHeight),
                                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                                )
                            }
                            if (confH > 0f) {
                                drawRoundRect(
                                    color = confirmedColor.copy(alpha = alpha),
                                    topLeft = Offset(barLeft, barBottom - confH),
                                    size = Size(barWidth, confH),
                                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                                )
                            }
                        }
                    }
                }

                // Translucent Free-tier Lock Overlay
                if (!isPro) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.58f))
                            .clickable(onClick = onUpgradeClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shadowElevation = 3.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = finance.gold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "升級 Pro 解鎖年度現金流圖",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Month axis labels 1..12
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                for (month in 1..12) {
                    val isSelected = month == selectedMonth
                    Text(
                        text = "$month",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onMonthSelect(month) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DividendItemCard(
    item: UpcomingDividendItem,
    broker: BrokerModel?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finance = TwEtfThemeExtras.finance
    val statusBg = if (item.isConfirmed) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
    }
    val statusFg = if (item.isConfirmed) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    val daysLabel = if (!item.isConfirmed) Formatters.daysUntilLabel(item.exDate) else null

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = finance.cardSurface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Ex-date calendar badge
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.width(56.dp)
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val parsed = runCatching { LocalDate.parse(item.exDate) }.getOrNull()
                    Text(
                        text = if (parsed != null) "${parsed.monthValue}月" else "除息",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (parsed != null) "%02d".format(parsed.dayOfMonth) else "--",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.etfCode,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = item.etfName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (broker != null) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(broker.colorHex))
                        )
                        Text(
                            text = broker.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${Formatters.shares(item.sharesHeld)} × $${Formatters.dividendPerShare(item.cashPerShare)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (daysLabel != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "除息倒數：$daysLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                } else if (!item.payDate.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "入帳日：${item.payDate}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.currency(item.netAmount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (item.isConfirmed) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                if (item.remittanceFee > 0) {
                    Text(
                        text = "含匯費 -${item.remittanceFee}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (item.isConfirmed) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.Schedule
                            },
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = statusFg
                        )
                        Text(
                            text = if (item.isConfirmed) "已入帳" else "預估",
                            style = MaterialTheme.typography.labelSmall,
                            color = statusFg,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfirmDividendSheetContent(
    item: UpcomingDividendItem,
    brokerName: String,
    onSave: (remittanceFee: Int, actualNetAmount: Int, payDate: String?, isConfirmed: Boolean) -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    var isConfirmed by remember(item) { mutableStateOf(item.isConfirmed || true) }
    var feeText by remember(item) { mutableStateOf(item.remittanceFee.toString()) }
    var netText by remember(item) { mutableStateOf(item.netAmount.toString()) }
    var payDate by remember(item) { mutableStateOf(item.payDate ?: LocalDate.now().toString()) }

    fun updateFee(newFee: Int) {
        val safeFee = newFee.coerceAtLeast(0)
        feeText = safeFee.toString()
        netText = (item.grossAmount - safeFee).coerceAtLeast(0).toString()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text(
                text = "確認配息入帳",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${item.etfCode} ${item.etfName} · $brokerName · 除息日 ${item.exDate}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Breakdown box
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("除息前股數", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Formatters.shares(item.sharesHeld), style = MaterialTheme.typography.titleSmall)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("每股配息", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$${Formatters.dividendPerShare(item.cashPerShare)}", style = MaterialTheme.typography.titleSmall)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("稅前股利", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Formatters.currency(item.grossAmount), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Confirmed toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("標記為「已入帳」", style = MaterialTheme.typography.titleSmall)
                Text(
                    "已入帳股利會計入含息均價與累積股利",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = isConfirmed,
                onCheckedChange = { isConfirmed = it }
            )
        }

        // Remittance fee with quick 0 / 10 chips
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = feeText,
                onValueChange = { input ->
                    val clean = input.filter { it.isDigit() }
                    feeText = clean
                    val feeVal = clean.toIntOrNull() ?: 0
                    netText = (item.grossAmount - feeVal).coerceAtLeast(0).toString()
                },
                label = { Text("跨行匯費（元）") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = feeText == "0",
                    onClick = { updateFee(0) },
                    label = { Text("免匯費 NT$0") }
                )
                FilterChip(
                    selected = feeText == "10",
                    onClick = { updateFee(10) },
                    label = { Text("預設 NT$10") }
                )
            }
        }

        // Net received amount (editable for 二代健保補充保費 or bank rounding)
        OutlinedTextField(
            value = netText,
            onValueChange = { input -> netText = input.filter { it.isDigit() } },
            label = { Text("實領淨額（NT$，可微調補充保費等）") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )

        // Pay date picker
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    val base = runCatching { LocalDate.parse(payDate) }.getOrDefault(LocalDate.now())
                    DatePickerDialog(
                        context,
                        { _, y, m, d ->
                            payDate = LocalDate.of(y, m + 1, d).toString()
                        },
                        base.year,
                        base.monthValue - 1,
                        base.dayOfMonth
                    ).show()
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("入帳日期", style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    text = payDate,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Button(
            onClick = {
                val fee = (feeText.toIntOrNull() ?: 0).coerceAtLeast(0)
                val net = (netText.toIntOrNull() ?: (item.grossAmount - fee)).coerceAtLeast(0)
                onSave(fee, net, if (isConfirmed) payDate else null, isConfirmed)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("儲存配息紀錄", style = MaterialTheme.typography.labelLarge)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (item.hasManualRecord && item.recordId != null) {
                Arrangement.SpaceBetween
            } else {
                Arrangement.End
            }
        ) {
            if (item.hasManualRecord && item.recordId != null) {
                TextButton(onClick = onReset) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("還原為公告預估")
                }
            }
            TextButton(onClick = onCancel) {
                Text("取消")
            }
        }
    }
}
