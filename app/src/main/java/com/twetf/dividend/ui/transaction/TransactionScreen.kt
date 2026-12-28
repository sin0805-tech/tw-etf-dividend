package com.twetf.dividend.ui.transaction

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.twetf.dividend.domain.BrokerModel
import com.twetf.dividend.domain.CachedPriceModel
import com.twetf.dividend.domain.PortfolioCalculator
import com.twetf.dividend.domain.TransactionModel
import com.twetf.dividend.domain.TxType
import com.twetf.dividend.ui.common.Formatters
import com.twetf.dividend.ui.common.parseHexColor
import com.twetf.dividend.ui.theme.TwEtfThemeExtras
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionScreen(
    brokers: List<BrokerModel>,
    existingTx: TransactionModel?,
    prefillEtfCode: String?,
    searchEtfs: (String) -> Flow<List<CachedPriceModel>>,
    onBack: () -> Unit,
    onSave: (
        txId: Long?,
        brokerId: Long,
        etfCode: String,
        txType: TxType,
        txDate: String,
        shares: Int,
        price: Double,
        fee: Int,
        tax: Int,
        note: String?
    ) -> Unit
) {
    val context = LocalContext.current
    val finance = TwEtfThemeExtras.finance
    val isEdit = existingTx != null

    var txType by remember(existingTx) { mutableStateOf(existingTx?.txType ?: TxType.BUY) }
    var etfCodeInput by remember(existingTx, prefillEtfCode) {
        mutableStateOf(existingTx?.etfCode ?: prefillEtfCode ?: "")
    }
    var selectedEtfName by remember(existingTx) { mutableStateOf<String?>(null) }
    var showSuggestions by remember { mutableStateOf(false) }

    var selectedBrokerId by remember(existingTx, brokers) {
        mutableLongStateOf(existingTx?.brokerId ?: brokers.firstOrNull()?.id ?: 1L)
    }
    var txDate by remember(existingTx) {
        mutableStateOf(existingTx?.txDate ?: LocalDate.now().toString())
    }
    var priceText by remember(existingTx) {
        mutableStateOf(existingTx?.price?.let { Formatters.price(it).replace(",", "") } ?: "")
    }
    var sharesText by remember(existingTx) {
        mutableStateOf(existingTx?.shares?.toString() ?: "")
    }
    var feeText by remember(existingTx) {
        mutableStateOf(existingTx?.fee?.toString() ?: "0")
    }
    var taxText by remember(existingTx) {
        mutableStateOf(existingTx?.tax?.toString() ?: "0")
    }
    var feeManuallyEdited by remember(existingTx) { mutableStateOf(existingTx != null) }
    var taxManuallyEdited by remember(existingTx) { mutableStateOf(existingTx != null) }
    var noteText by remember(existingTx) { mutableStateOf(existingTx?.note ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val selectedBroker = remember(brokers, selectedBrokerId) {
        brokers.firstOrNull { it.id == selectedBrokerId } ?: brokers.firstOrNull()
    }

    val suggestionFlow = remember(etfCodeInput) { searchEtfs(etfCodeInput) }
    val suggestions by suggestionFlow.collectAsState(initial = emptyList())

    val priceValue = priceText.toDoubleOrNull() ?: 0.0
    val sharesValue = sharesText.toIntOrNull() ?: 0
    val normalizedCode = etfCodeInput.trim().uppercase()
    val isEtf = remember(normalizedCode) {
        normalizedCode.isEmpty() || PortfolioCalculator.isEtfCode(normalizedCode)
    }

    // Auto-calculate fee & tax whenever price/shares/broker/type change (unless manually overridden)
    LaunchedEffect(priceValue, sharesValue, selectedBroker?.id, txType, normalizedCode, feeManuallyEdited, taxManuallyEdited) {
        if (!feeManuallyEdited) {
            val autoFee = if (priceValue > 0.0 && sharesValue > 0 && selectedBroker != null) {
                PortfolioCalculator.calculateFee(
                    price = priceValue,
                    shares = sharesValue,
                    discount = selectedBroker.feeDiscount,
                    minFee = selectedBroker.minFee
                )
            } else {
                0
            }
            feeText = autoFee.toString()
        }
        if (!taxManuallyEdited) {
            val autoTax = if (txType == TxType.SELL && priceValue > 0.0 && sharesValue > 0) {
                PortfolioCalculator.calculateTax(
                    price = priceValue,
                    shares = sharesValue,
                    isEtf = isEtf
                )
            } else {
                0
            }
            taxText = autoTax.toString()
        }
    }

    // Resolve ETF name if prefilled
    LaunchedEffect(suggestions, normalizedCode) {
        val exact = suggestions.firstOrNull { it.etfCode.equals(normalizedCode, ignoreCase = true) }
        if (exact != null) {
            selectedEtfName = exact.name
            if (!isEdit && priceText.isBlank() && exact.closePrice > 0.0) {
                priceText = Formatters.price(exact.closePrice).replace(",", "")
            }
        }
    }

    val feeValue = (feeText.toIntOrNull() ?: 0).coerceAtLeast(0)
    val taxValue = if (txType == TxType.BUY) 0 else (taxText.toIntOrNull() ?: 0).coerceAtLeast(0)
    val estimatedSettlement = remember(txType, priceValue, sharesValue, feeValue, taxValue) {
        if (txType == TxType.BUY) {
            PortfolioCalculator.calculateBuyCost(priceValue, sharesValue, feeValue)
        } else {
            PortfolioCalculator.calculateSellProceeds(priceValue, sharesValue, feeValue, taxValue)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isEdit) "編輯交易紀錄" else "新增交易紀錄",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .imePadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (txType == TxType.BUY) "預估扣款總成本" else "預估入帳淨金額",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = Formatters.currency(estimatedSettlement.coerceAtLeast(0.0)),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (txType == TxType.BUY) finance.gain else finance.loss
                        )
                    }
                    Button(
                        onClick = {
                            when {
                                normalizedCode.isEmpty() -> validationError = "請輸入或選擇 ETF 代號"
                                priceValue <= 0.0 -> validationError = "成交價格必須大於 0"
                                sharesValue <= 0 -> validationError = "成交股數必須大於 0"
                                else -> {
                                    validationError = null
                                    onSave(
                                        existingTx?.id,
                                        selectedBrokerId,
                                        normalizedCode,
                                        txType,
                                        txDate,
                                        sharesValue,
                                        priceValue,
                                        feeValue,
                                        taxValue,
                                        noteText.trim().ifEmpty { null }
                                    )
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (txType == TxType.BUY) finance.gain else finance.loss
                        )
                    ) {
                        Text(
                            text = if (isEdit) "更新交易" else if (txType == TxType.BUY) "儲存買進紀錄" else "儲存賣出紀錄",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Buy / Sell Segmented Switch (Taiwan Red = Buy, Green = Sell)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TxTypeButton(
                    label = "買進",
                    selected = txType == TxType.BUY,
                    activeColor = finance.gain,
                    onClick = { txType = TxType.BUY },
                    modifier = Modifier.weight(1f)
                )
                TxTypeButton(
                    label = "賣出",
                    selected = txType == TxType.SELL,
                    activeColor = finance.loss,
                    onClick = { txType = TxType.SELL },
                    modifier = Modifier.weight(1f)
                )
            }

            if (validationError != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // ETF Code Autocomplete Search
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = etfCodeInput,
                    onValueChange = { value ->
                        etfCodeInput = value.uppercase()
                        selectedEtfName = null
                        showSuggestions = true
                        validationError = null
                    },
                    label = { Text("ETF 代號（例：00878、0050、00679B）") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                    },
                    trailingIcon = selectedEtfName?.let { name ->
                        {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(end = 12.dp)
                            )
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth()
                )

                // Suggestions list (shown when typing or empty on add)
                if ((showSuggestions || (!isEdit && etfCodeInput.isBlank())) && suggestions.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    ) {
                        Column {
                            val displayList = suggestions.take(6)
                            displayList.forEachIndexed { idx, etf ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            etfCodeInput = etf.etfCode
                                            selectedEtfName = etf.name
                                            if (etf.closePrice > 0.0) {
                                                priceText = Formatters.price(etf.closePrice).replace(",", "")
                                            }
                                            showSuggestions = false
                                            validationError = null
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = etf.etfCode,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = etf.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = Formatters.price(etf.closePrice),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = etf.market,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (idx < displayList.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }
            }

            // Broker Selection Chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "券商帳戶",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(brokers, key = { it.id }) { broker ->
                        val selected = selectedBrokerId == broker.id
                        val dotColor = parseHexColor(broker.colorHex)
                        FilterChip(
                            selected = selected,
                            onClick = { selectedBrokerId = broker.id },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) Color.White else dotColor)
                                )
                            },
                            label = {
                                Text("${broker.name} (${Formatters.feeDiscountLabel(broker.feeDiscount)})")
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = dotColor,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
            }

            // Date & Price row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val base = runCatching { LocalDate.parse(txDate) }.getOrDefault(LocalDate.now())
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    txDate = LocalDate.of(y, m + 1, d).toString()
                                },
                                base.year,
                                base.monthValue - 1,
                                base.dayOfMonth
                            ).show()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "成交日期",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = txDate,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = priceText,
                    onValueChange = { input ->
                        priceText = input.filter { it.isDigit() || it == '.' }
                        validationError = null
                    },
                    label = { Text("成交單價") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }

            // Shares Input + Quick Chips (+1張, +100股, +10股)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = sharesText,
                    onValueChange = { input ->
                        sharesText = input.filter { it.isDigit() }
                        validationError = null
                    },
                    label = { Text("成交股數（1 張 = 1,000 股）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(1000 to "+1張(1000)", 100 to "+100股", 10 to "+10股").forEach { (delta, label) ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    val next = (sharesText.toIntOrNull() ?: 0) + delta
                                    sharesText = next.toString()
                                    validationError = null
                                }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                    if (sharesValue > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { sharesText = "" }
                        ) {
                            Text(
                                text = "清除",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Fee & Tax Row (auto-calculated, editable)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                OutlinedTextField(
                    value = feeText,
                    onValueChange = { input ->
                        feeText = input.filter { it.isDigit() }
                        feeManuallyEdited = true
                    },
                    label = { Text("手續費（元）") },
                    trailingIcon = if (feeManuallyEdited) {
                        {
                            IconButton(onClick = { feeManuallyEdited = false }) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "自動重算手續費",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else null,
                    supportingText = {
                        Text(
                            if (feeManuallyEdited) "已手動微調" else "依券商折數自動試算",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )

                if (txType == TxType.SELL) {
                    OutlinedTextField(
                        value = taxText,
                        onValueChange = { input ->
                            taxText = input.filter { it.isDigit() }
                            taxManuallyEdited = true
                        },
                        label = { Text(if (isEtf) "證交稅 0.1%" else "證交稅 0.3%") },
                        trailingIcon = if (taxManuallyEdited) {
                            {
                                IconButton(onClick = { taxManuallyEdited = false }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "自動重算證交稅",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        } else null,
                        supportingText = {
                            Text(
                                if (taxManuallyEdited) "已手動微調" else if (isEtf) "ETF 優惠稅率 0.1%" else "一般股稅率 0.3%",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Optional Note
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("備註（選填）") },
                placeholder = { Text("例：定期定額、領息再投入") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun TxTypeButton(
    label: String,
    selected: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) activeColor else Color.Transparent
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}
