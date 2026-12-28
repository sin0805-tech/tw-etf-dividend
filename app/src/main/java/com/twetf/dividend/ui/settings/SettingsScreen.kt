package com.twetf.dividend.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twetf.dividend.billing.PurchaseUiState
import com.twetf.dividend.data.local.BackupImportResult
import com.twetf.dividend.data.remote.SyncStatus
import com.twetf.dividend.domain.BrokerModel
import com.twetf.dividend.ui.common.Formatters
import com.twetf.dividend.ui.common.parseHexColor
import com.twetf.dividend.ui.theme.TwEtfThemeExtras
import com.twetf.dividend.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private const val WIDGET_PREFS_NAME = "tw_etf_widget_prefs"
private const val WIDGET_THEME_KEY = "widget_theme"

private data class WidgetThemeOption(
    val key: String,
    val label: String,
    val subtitle: String,
    val isProOnly: Boolean,
    val previewBg: Color,
    val previewFg: Color
)

private val WidgetThemeOptions = listOf(
    WidgetThemeOption(
        key = "DEFAULT",
        label = "經典淺色",
        subtitle = "清爽白底",
        isProOnly = false,
        previewBg = Color(0xFFF6F8F7),
        previewFg = Color(0xFF146C53)
    ),
    WidgetThemeOption(
        key = "DARK",
        label = "深邃暗黑",
        subtitle = "夜間護眼",
        isProOnly = true,
        previewBg = Color(0xFF16201D),
        previewFg = Color(0xFF6DD5B3)
    ),
    WidgetThemeOption(
        key = "TRANSPARENT",
        label = "透明玻璃",
        subtitle = "融合桌布",
        isProOnly = true,
        previewBg = Color(0x55154360),
        previewFg = Color.White
    ),
    WidgetThemeOption(
        key = "COMPACT",
        label = "極簡精簡",
        subtitle = "資訊緊湊",
        isProOnly = true,
        previewBg = Color(0xFF154360),
        previewFg = Color(0xFFFFE082)
    )
)

@Composable
fun SettingsScreen(
    brokers: List<BrokerModel>,
    isPro: Boolean,
    priceText: String,
    purchaseState: PurchaseUiState,
    isDebugOverrideAvailable: Boolean,
    isDebugOverrideEnabled: Boolean,
    syncStatus: SyncStatus,
    onPurchaseClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onDebugOverrideToggle: (Boolean) -> Unit,
    onAddBrokerClick: () -> Unit,
    onEditBrokerClick: (BrokerModel) -> Unit,
    onDeleteBroker: (Long) -> Unit,
    onSyncClick: () -> Unit,
    onExportJson: suspend () -> String,
    onImportJson: suspend (String) -> BackupImportResult,
    onRequestProPaywall: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val finance = TwEtfThemeExtras.finance

    val widgetPrefs = remember(context) {
        context.getSharedPreferences(WIDGET_PREFS_NAME, Context.MODE_PRIVATE)
    }
    var selectedWidgetTheme by remember {
        mutableStateOf(widgetPrefs.getString(WIDGET_THEME_KEY, "DEFAULT") ?: "DEFAULT")
    }
    var brokerPendingDelete by remember { mutableStateOf<BrokerModel?>(null) }

    // SAF JSON Export Launcher
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val jsonContent = onExportJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(jsonContent.toByteArray(Charsets.UTF_8))
                    } ?: error("無法開啟寫入檔案")
                }
                onShowMessage("已成功匯出本地 JSON 備份")
            } catch (e: Exception) {
                onShowMessage("匯出失敗：${e.message ?: "未知錯誤"}")
            }
        }
    }

    // SAF JSON Import Launcher
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("無法讀取所選檔案")
                }
                when (val result = onImportJson(raw)) {
                    is BackupImportResult.Success -> {
                        WidgetUpdater.requestUpdateAll(context)
                        onShowMessage(
                            "還原成功：${result.brokersCount} 券商 / ${result.transactionsCount} 筆交易 / ${result.dividendRecordsCount} 筆領息"
                        )
                    }
                    is BackupImportResult.Failure -> {
                        onShowMessage(result.reason)
                    }
                }
            } catch (e: Exception) {
                onShowMessage("匯入失敗：${e.message ?: "未知錯誤"}")
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp, start = 16.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            Text(
                text = "設定與 Pro",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Pro Lifetime Card
        item(key = "pro_card") {
            if (isPro) {
                ProUnlockedCard(
                    onRestoreClick = onRestoreClick,
                    purchaseState = purchaseState
                )
            } else {
                ProUpgradeCard(
                    priceText = priceText,
                    purchaseState = purchaseState,
                    onPurchaseClick = onPurchaseClick,
                    onRestoreClick = onRestoreClick
                )
            }
        }

        // Broker Management Section
        item(key = "brokers") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalance,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "券商帳戶管理（${brokers.size}）",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        TextButton(onClick = onAddBrokerClick) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("新增")
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    brokers.forEachIndexed { idx, broker ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(broker.colorHex))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = broker.name,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${Formatters.feeDiscountLabel(broker.feeDiscount)} · 低消 NT$${broker.minFee}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onEditBrokerClick(broker) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "編輯券商",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { brokerPendingDelete = broker },
                                enabled = brokers.size > 1,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "刪除券商",
                                    modifier = Modifier.size(18.dp),
                                    tint = if (brokers.size > 1) {
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                    }
                                )
                            }
                        }
                        if (idx < brokers.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }

        // Widget Theme Selector
        item(key = "widget_theme") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = finance.cardSurface,
                tonalElevation = 1.dp
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "桌面 Widget 主題",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "切換後將立即更新桌面「領息小卡」與「資產含息摘要」小工具",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))

                    // 2x2 Theme Grid
                    WidgetThemeOptions.chunked(2).forEachIndexed { rowIdx, rowOptions ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowOptions.forEach { option ->
                                val isLocked = option.isProOnly && !isPro
                                val isSelected = selectedWidgetTheme == option.key
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable {
                                            if (isLocked) {
                                                onRequestProPaywall("升級 Pro 解鎖「${option.label}」桌面 Widget 主題")
                                            } else {
                                                selectedWidgetTheme = option.key
                                                widgetPrefs.edit()
                                                    .putString(WIDGET_THEME_KEY, option.key)
                                                    .apply()
                                                WidgetUpdater.requestUpdateAll(context)
                                                onShowMessage("已套用「${option.label}」Widget 主題")
                                            }
                                        },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(option.previewBg)
                                                .border(
                                                    0.5.dp,
                                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                                    RoundedCornerShape(8.dp)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "$",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = option.previewFg
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = option.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                                if (isLocked) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Lock,
                                                        contentDescription = "Pro 限定",
                                                        tint = finance.gold,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                } else if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.CheckCircle,
                                                        contentDescription = "使用中",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = if (isLocked) "Pro 限定" else option.subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (rowIdx == 0) Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }

        // Local JSON Backup & Restore (Pro)
        item(key = "backup") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "本地 JSON 備份／還原",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        if (!isPro) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = finance.goldContainer
                            ) {
                                Text(
                                    text = "PRO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = finance.onGoldContainer,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "透過系統檔案選擇器匯出與匯入，不要求任何儲存權限，換機零痛點。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (!isPro) {
                                    onRequestProPaywall("升級 Pro 解鎖本地 JSON 匯出備份功能")
                                } else {
                                    exportLauncher.launch("tw_etf_backup_${LocalDate.now()}.json")
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("匯出備份")
                        }
                        OutlinedButton(
                            onClick = {
                                if (!isPro) {
                                    onRequestProPaywall("升級 Pro 解鎖本地 JSON 還原功能")
                                } else {
                                    importLauncher.launch(arrayOf("application/json", "*/*"))
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("匯入還原")
                        }
                    }
                }
            }
        }

        // Data Sync Status Card
        item(key = "sync_info") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = finance.cardSurface,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "盤後資料快取狀態",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "收盤日：${syncStatus.lastPricesDate?.ifBlank { "種子資料" } ?: "種子資料"} · " +
                                "同步：${Formatters.syncTimestamp(syncStatus.lastSyncEpochMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (syncStatus.lastError != null) {
                            Text(
                                text = "目前離線，已自動使用本機快取",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    TextButton(
                        onClick = onSyncClick,
                        enabled = !syncStatus.isSyncing
                    ) {
                        if (syncStatus.isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("立即同步")
                        }
                    }
                }
            }
        }

        // Data Source & Legal Disclaimer (MVP_SPEC Section 5.4 — NO official logos)
        item(key = "disclaimer") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = finance.cardSurface,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "資料來源與投資免責聲明",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Text(
                        text = "【資料來源聲明】",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "本應用程式之盤後收盤行情與除權息公告資料，取自「臺灣證券交易所（TWSE）」與「證券櫃檯買賣中心（TPEx）」所提供之政府開放資料（OpenAPI）。" +
                            "本開放資料依「政府資料開放授權條款－第 1 版（Open Government Data License, version 1.0）」進行公眾釋出，使用者於遵守本條款各項規定之前提下，得利用之。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                    Text(
                        text = "授權條款網址：https://data.gov.tw/license",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://data.gov.tw/license"))
                                )
                            }
                        }
                    )
                    Text(
                        text = "本應用程式為獨立開發之個人記帳與試算工具，與臺灣證券交易所及證券櫃檯買賣中心無任何隸屬、合作或背書關係。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "【投資免責聲明】",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "本應用程式僅提供盤後公開資料整理、個人記帳及試算參考，不提供盤中即時報價，亦不構成任何形式之投資建議或買賣邀約。" +
                            "實際配息金額、除息日、入帳日及交易成本請以各投信公司、證券商及公開資訊觀測站之正式公告為準，使用者應自行評估投資風險。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        // Debug-only Pro Override Switch
        if (isDebugOverrideAvailable) {
            item(key = "debug_override") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "開發測試：模擬 Pro 狀態",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "僅 Debug 版顯示，正式版自動鎖死關閉",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                        Switch(
                            checked = isDebugOverrideEnabled,
                            onCheckedChange = onDebugOverrideToggle
                        )
                    }
                }
            }
        }
    }

    // Confirm Delete Broker Dialog
    brokerPendingDelete?.let { broker ->
        AlertDialog(
            onDismissRequest = { brokerPendingDelete = null },
            title = { Text("刪除「${broker.name}」？") },
            text = { Text("刪除券商會一併移除此帳戶下的所有交易與領息紀錄，請確認已備份。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteBroker(broker.id)
                        brokerPendingDelete = null
                    }
                ) {
                    Text("刪除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { brokerPendingDelete = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun ProUpgradeCard(
    priceText: String,
    purchaseState: PurchaseUiState,
    onPurchaseClick: () -> Unit,
    onRestoreClick: () -> Unit
) {
    val finance = TwEtfThemeExtras.finance
    val isLoading = purchaseState is PurchaseUiState.Loading

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(finance.heroStart, finance.heroEnd)
                )
            )
            .padding(18.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WorkspacePremium,
                    contentDescription = null,
                    tint = Color(0xFFFFD54F),
                    modifier = Modifier.size(26.dp)
                )
                Column {
                    Text(
                        text = "存息日曆 Pro 永久買斷",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$priceText 一次付費 · 無月費 · 無廣告",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "✓ 無限檔 ETF 與無限個券商帳戶\n" +
                    "✓ 完整年度配息月曆與 12 個月現金流圖\n" +
                    "✓ 進階桌面 Widget 主題（深色／透明／精簡）\n" +
                    "✓ 本地 JSON 備份與還原（換機零痛點）",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.92f),
                lineHeight = 20.sp
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPurchaseClick,
                    enabled = !isLoading,
                    modifier = Modifier.weight(1.3f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFFCA28),
                        contentColor = Color(0xFF231B00)
                    )
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF231B00)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = "立即買斷 $priceText",
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onRestoreClick,
                    enabled = !isLoading,
                    modifier = Modifier.weight(0.9f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.45f))
                ) {
                    Text("恢復購買")
                }
            }
        }
    }
}

@Composable
private fun ProUnlockedCard(
    onRestoreClick: () -> Unit,
    purchaseState: PurchaseUiState
) {
    val finance = TwEtfThemeExtras.finance
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = finance.gold.copy(alpha = 0.5f),
                shape = RoundedCornerShape(22.dp)
            ),
        shape = RoundedCornerShape(22.dp),
        color = finance.goldContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Verified,
                    contentDescription = null,
                    tint = finance.gold,
                    modifier = Modifier.size(30.dp)
                )
                Column {
                    Text(
                        text = "已解鎖 Pro 永久版",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = finance.onGoldContainer
                    )
                    Text(
                        text = "感謝支持獨立開發！所有進階功能已開啟",
                        style = MaterialTheme.typography.bodySmall,
                        color = finance.onGoldContainer.copy(alpha = 0.85f)
                    )
                }
            }
            TextButton(
                onClick = onRestoreClick,
                enabled = purchaseState !is PurchaseUiState.Loading
            ) {
                Text("檢查授權", color = finance.onGoldContainer)
            }
        }
    }
}
