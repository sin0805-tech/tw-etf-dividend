package com.twetf.dividend.ui.portfolio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twetf.dividend.data.remote.SyncStatus
import com.twetf.dividend.domain.BrokerModel
import com.twetf.dividend.domain.EtfHoldingSummary
import com.twetf.dividend.domain.PortfolioSummary
import com.twetf.dividend.domain.TransactionModel
import com.twetf.dividend.domain.TxType
import com.twetf.dividend.ui.common.Formatters
import com.twetf.dividend.ui.common.parseHexColor
import com.twetf.dividend.ui.theme.TwEtfThemeExtras

@Composable
fun PortfolioScreen(
    brokers: List<BrokerModel>,
    selectedBrokerId: Long?,
    portfolio: PortfolioSummary,
    transactions: List<TransactionModel>,
    syncStatus: SyncStatus,
    isPro: Boolean,
    onSelectBroker: (Long?) -> Unit,
    onAddBrokerClick: () -> Unit,
    onSyncClick: () -> Unit,
    onAddFirstTransactionClick: () -> Unit,
    onAddTransactionForEtf: (String) -> Unit,
    onEditTransaction: (TransactionModel) -> Unit,
    onDeleteTransaction: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val finance = TwEtfThemeExtras.finance
    var expandedEtfCode by remember { mutableStateOf<String?>(null) }
    var txPendingDelete by remember { mutableStateOf<TransactionModel?>(null) }
    val brokerMap = remember(brokers) { brokers.associateBy { it.id } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header row
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "存息日曆",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (selectedBrokerId == null) {
                            "跨券商合併視角 · ${portfolio.holdings.size} 檔持股"
                        } else {
                            "${brokerMap[selectedBrokerId]?.name ?: "券商"} · ${portfolio.holdings.size} 檔持股"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Compact Sync Button
                SyncStatusPill(
                    syncStatus = syncStatus,
                    onClick = onSyncClick
                )
            }
        }

        // Broker Filter Chip Row
        item(key = "broker_chips") {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item(key = "all_brokers") {
                    FilterChip(
                        selected = selectedBrokerId == null,
                        onClick = { onSelectBroker(null) },
                        label = { Text("全部券商") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
                items(brokers, key = { it.id }) { broker ->
                    val dotColor = parseHexColor(broker.colorHex)
                    val selected = selectedBrokerId == broker.id
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectBroker(if (selected) null else broker.id) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) Color.White else dotColor)
                            )
                        },
                        label = { Text(broker.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = dotColor,
                            selectedLabelColor = Color.White
                        )
                    )
                }
                item(key = "add_broker") {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onAddBrokerClick)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "新增券商",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (isPro) "新增" else "券商",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Overview Hero KPI Card
        item(key = "hero_kpi") {
            PortfolioHeroCard(
                portfolio = portfolio,
                syncStatus = syncStatus,
                onSyncClick = onSyncClick,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        // Holdings Header
        if (portfolio.holdings.isNotEmpty()) {
            item(key = "holdings_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "持股明細（點擊展開紀錄）",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "紅漲 · 綠跌",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(portfolio.holdings, key = { it.etfCode }) { holding ->
                val etfTxs = remember(transactions, holding.etfCode, selectedBrokerId) {
                    transactions
                        .filter { it.etfCode.equals(holding.etfCode, ignoreCase = true) }
                        .filter { selectedBrokerId == null || it.brokerId == selectedBrokerId }
                        .sortedWith(compareByDescending<TransactionModel> { it.txDate }.thenByDescending { it.id })
                }
                val isExpanded = expandedEtfCode == holding.etfCode
                EtfHoldingCard(
                    holding = holding,
                    isExpanded = isExpanded,
                    transactions = etfTxs,
                    brokerMap = brokerMap,
                    onToggleExpand = {
                        expandedEtfCode = if (isExpanded) null else holding.etfCode
                    },
                    onQuickAddClick = { onAddTransactionForEtf(holding.etfCode) },
                    onEditTx = onEditTransaction,
                    onDeleteTx = { txPendingDelete = it },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        } else {
            item(key = "empty_state") {
                EmptyPortfolioCard(
                    onAddClick = onAddFirstTransactionClick,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    }

    // Confirm Delete Transaction Dialog
    txPendingDelete?.let { tx ->
        AlertDialog(
            onDismissRequest = { txPendingDelete = null },
            title = { Text("刪除這筆交易？") },
            text = {
                Text(
                    "確定要刪除 ${tx.txDate} ${if (tx.txType == TxType.BUY) "買進" else "賣出"} " +
                        "${tx.etfCode} ${Formatters.shares(tx.shares)}（單價 ${Formatters.price(tx.price)}）？"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTransaction(tx.id)
                        txPendingDelete = null
                    }
                ) {
                    Text("刪除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { txPendingDelete = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun SyncStatusPill(
    syncStatus: SyncStatus,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (syncStatus.lastError != null) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(enabled = !syncStatus.isSyncing, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            when {
                syncStatus.isSyncing -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "同步中",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                syncStatus.lastError != null -> {
                    Icon(
                        imageVector = Icons.Rounded.SyncProblem,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "離線快取",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "立即同步",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "立即同步",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun PortfolioHeroCard(
    portfolio: PortfolioSummary,
    syncStatus: SyncStatus,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finance = TwEtfThemeExtras.finance
    val returnColor = when {
        portfolio.totalReturn > 0.5 -> Color(0xFFFFB4B4) // Warm light Taiwan-red readable on dark gradient
        portfolio.totalReturn < -0.5 -> Color(0xFFA5F0B0) // Soft light Taiwan-green on dark gradient
        else -> Color.White.copy(alpha = 0.9f)
    }
    val returnBadgeBg = when {
        portfolio.totalReturn > 0.5 -> Color(0xFFD32F2F).copy(alpha = 0.38f)
        portfolio.totalReturn < -0.5 -> Color(0xFF2E7D32).copy(alpha = 0.42f)
        else -> Color.White.copy(alpha = 0.14f)
    }
    val dateLabel = portfolio.latestTradeDate?.takeIf { it.isNotBlank() }
        ?: syncStatus.lastPricesDate?.takeIf { it.isNotBlank() }
        ?: "本機離線快取"

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(finance.heroStart, finance.heroEnd)
                )
            )
            .padding(20.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "最新盤後總市值",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.82f)
                )
                Text(
                    text = "收盤日 $dateLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.clickable(onClick = onSyncClick)
                )
            }

            Spacer(Modifier.height(6.dp))

            Text(
                text = Formatters.currency(portfolio.totalMarketValue),
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(10.dp))

            // Dividend-Adjusted Total Return Pill
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = returnBadgeBg
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "含息總損益",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                    Text(
                        text = "${Formatters.signedCurrency(portfolio.totalReturn)} (${Formatters.signedPercent(portfolio.totalRoiPercent)})",
                        style = MaterialTheme.typography.titleSmall,
                        color = returnColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.16f))
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                HeroMiniStat(
                    label = "累積已領股利",
                    value = Formatters.currency(portfolio.cumulativeCashDividends),
                    valueColor = Color(0xFFFFE082),
                    modifier = Modifier.weight(1f)
                )
                HeroMiniStat(
                    label = "帳面損益",
                    value = Formatters.signedCurrency(portfolio.unrealizedPnL),
                    valueColor = when {
                        portfolio.unrealizedPnL > 0.5 -> Color(0xFFFFB4B4)
                        portfolio.unrealizedPnL < -0.5 -> Color(0xFFA5F0B0)
                        else -> Color.White
                    },
                    modifier = Modifier.weight(1f)
                )
                HeroMiniStat(
                    label = "投入本金",
                    value = Formatters.currency(portfolio.totalCost),
                    valueColor = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HeroMiniStat(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f),
            maxLines = 1
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EtfHoldingCard(
    holding: EtfHoldingSummary,
    isExpanded: Boolean,
    transactions: List<TransactionModel>,
    brokerMap: Map<Long, BrokerModel>,
    onToggleExpand: () -> Unit,
    onQuickAddClick: () -> Unit,
    onEditTx: (TransactionModel) -> Unit,
    onDeleteTx: (TransactionModel) -> Unit,
    modifier: Modifier = Modifier
) {
    val finance = TwEtfThemeExtras.finance
    val returnColor = when {
        holding.totalReturn > 0.5 -> finance.gain
        holding.totalReturn < -0.5 -> finance.loss
        else -> finance.neutral
    }
    val changeColor = when {
        holding.priceChange > 0.0001 -> finance.gain
        holding.priceChange < -0.0001 -> finance.loss
        else -> finance.neutral
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onToggleExpand),
        shape = RoundedCornerShape(18.dp),
        color = finance.cardSurface,
        tonalElevation = 1.dp,
        shadowElevation = 0.5.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Top Row: Code, Name, Zero-Cost badge, Price
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = holding.etfCode,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (holding.market.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = holding.market,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (holding.isZeroCost) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = finance.goldContainer,
                                modifier = Modifier.border(
                                    width = 0.8.dp,
                                    color = finance.gold.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(6.dp)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp),
                                        tint = finance.gold
                                    )
                                    Text(
                                        text = "已零成本",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = finance.onGoldContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${holding.etfName} · ${Formatters.shares(holding.shares)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.price(holding.latestPrice),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (holding.isPriceCached) {
                            Formatters.signedPriceChange(holding.priceChange)
                        } else {
                            "成本價暫代"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = changeColor
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Metrics Grid: Avg Cost vs Dividend-Adjusted Avg Cost | Market Value & Total Return
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "帳面均價",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.price(holding.avgCost),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "含息均價",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (holding.isZeroCost) finance.gold else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (holding.isZeroCost) {
                            "${Formatters.price(holding.dividendAdjustedAvgCost)}"
                        } else {
                            Formatters.price(holding.dividendAdjustedAvgCost)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (holding.isZeroCost) finance.gold else MaterialTheme.colorScheme.primary
                    )
                }
                Column(
                    modifier = Modifier.weight(1.25f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "市值 ${Formatters.currency(holding.marketValue)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = "${Formatters.signedShortAmount(holding.totalReturn)} (${Formatters.signedPercent(holding.totalRoiPercent)})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = returnColor,
                        maxLines = 1
                    )
                }
            }

            // Bottom hint row: next ex-dividend preview +已領股利 + expand chevron
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (holding.nextExDate != null) {
                        val daysLabel = Formatters.daysUntilLabel(holding.nextExDate)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f))
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = buildString {
                                    append("除息 ${Formatters.shortDate(holding.nextExDate)}")
                                    if (daysLabel != null) append("($daysLabel)")
                                    if (holding.nextEstimatedPayout != null && holding.nextEstimatedPayout > 0) {
                                        append(" · 估 ${Formatters.currency(holding.nextEstimatedPayout)}")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (holding.cumulativeCashDividends > 0.0) {
                        Text(
                            text = "已領股利 ${Formatters.currency(holding.cumulativeCashDividends)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "共 ${transactions.size} 筆交易紀錄",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (isExpanded) "收合明細" else "展開明細",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Expandable Transaction History
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "交易明細（${transactions.size} 筆）· 已領 ${Formatters.currency(holding.cumulativeCashDividends)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onQuickAddClick,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                            Text("記一筆", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    transactions.forEachIndexed { idx, tx ->
                        val broker = brokerMap[tx.brokerId]
                        TransactionDetailRow(
                            tx = tx,
                            broker = broker,
                            onEdit = { onEditTx(tx) },
                            onDelete = { onDeleteTx(tx) }
                        )
                        if (idx < transactions.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionDetailRow(
    tx: TransactionModel,
    broker: BrokerModel?,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val finance = TwEtfThemeExtras.finance
    val isBuy = tx.txType == TxType.BUY
    val pillColor = if (isBuy) finance.gainContainer else finance.lossContainer
    val pillText = if (isBuy) finance.gain else finance.loss

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = pillColor
        ) {
            Text(
                text = if (isBuy) "買" else "賣",
                style = MaterialTheme.typography.labelSmall,
                color = pillText,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${Formatters.shares(tx.shares)} @ ${Formatters.price(tx.price)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = buildString {
                    append(tx.txDate)
                    append(" · 費 ${tx.fee}")
                    if (!isBuy && tx.tax > 0) append(" / 稅 ${tx.tax}")
                    if (!tx.note.isNullOrBlank()) append(" · ${tx.note}")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "編輯交易",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "刪除交易",
                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun EmptyPortfolioCard(
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finance = TwEtfThemeExtras.finance
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = finance.cardSurface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Savings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "開始記錄你的存股現金流",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "免登入、零廣告，自動計算含息均價與每月預估領息。支援 0050、00878、00919、00679B 等熱門台股 ETF。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onAddClick,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("新增第一筆 ETF 交易")
            }
        }
    }
}
