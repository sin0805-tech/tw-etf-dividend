package com.twetf.dividend.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.twetf.dividend.AppContainer
import com.twetf.dividend.billing.PurchaseUiState
import com.twetf.dividend.data.FreeLimitType
import com.twetf.dividend.data.PortfolioRepository
import com.twetf.dividend.data.RepositoryResult
import com.twetf.dividend.data.remote.SyncResult
import com.twetf.dividend.domain.BrokerModel
import com.twetf.dividend.domain.PortfolioSummary
import com.twetf.dividend.ui.calendar.CalendarScreen
import com.twetf.dividend.ui.common.BrokerEditDialog
import com.twetf.dividend.ui.common.InAppReviewHelper
import com.twetf.dividend.ui.common.ProPaywallDialog
import com.twetf.dividend.ui.common.findActivity
import com.twetf.dividend.ui.portfolio.PortfolioScreen
import com.twetf.dividend.ui.settings.SettingsScreen
import com.twetf.dividend.ui.transaction.TransactionScreen
import com.twetf.dividend.widget.WidgetUpdater
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private enum class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    PORTFOLIO("portfolio", "資產總覽", Icons.Rounded.AccountBalanceWallet),
    CALENDAR("calendar", "配息日曆", Icons.Rounded.CalendarMonth),
    SETTINGS("settings", "設定與Pro", Icons.Rounded.Settings)
}

private const val ROUTE_TRANSACTION = "transaction"

@Composable
fun MainApp(container: AppContainer) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val repo = container.portfolioRepository
    val syncRepo = container.etfSyncRepository
    val billing = container.billingManager

    // Global reactive states
    val brokers by repo.brokers.collectAsState(initial = emptyList())
    val transactions by repo.transactions.collectAsState(initial = emptyList())
    val syncStatus by syncRepo.syncStatus.collectAsState()
    val isPro by billing.isPro.collectAsState()
    val productPriceText by billing.productPriceText.collectAsState()
    val purchaseState by billing.purchaseState.collectAsState()
    val isDebugOverrideEnabled by billing.isDebugOverrideEnabled.collectAsState()

    var selectedBrokerId by remember { mutableStateOf<Long?>(null) }

    // Ensure selectedBrokerId resets if that broker was deleted
    LaunchedEffect(brokers) {
        if (selectedBrokerId != null && brokers.none { it.id == selectedBrokerId }) {
            selectedBrokerId = null
        }
    }

    val portfolioFlow = remember(selectedBrokerId) { repo.observePortfolio(selectedBrokerId) }
    val portfolio by portfolioFlow.collectAsState(
        initial = PortfolioSummary(
            brokerIdFilter = selectedBrokerId,
            holdings = emptyList(),
            totalShares = 0,
            totalCost = 0.0,
            totalMarketValue = 0.0,
            unrealizedPnL = 0.0,
            unrealizedRoiPercent = 0.0,
            cumulativeCashDividends = 0.0,
            totalReturn = 0.0,
            totalRoiPercent = 0.0,
            latestTradeDate = null
        )
    )

    val scheduleFlow = remember(selectedBrokerId) { repo.observeDividendSchedule(selectedBrokerId) }
    val dividendSchedule by scheduleFlow.collectAsState(initial = emptyList())

    // Global modals
    var paywallReason by remember { mutableStateOf<String?>(null) }
    var showPaywall by remember { mutableStateOf(false) }
    var showBrokerDialog by remember { mutableStateOf(false) }
    var editingBroker by remember { mutableStateOf<BrokerModel?>(null) }

    fun openPaywall(reason: String? = null) {
        paywallReason = reason
        showPaywall = true
    }

    fun showMessage(msg: String) {
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun triggerSync() {
        scope.launch {
            when (val result = syncRepo.syncIfNeeded(force = true)) {
                is SyncResult.Updated -> {
                    WidgetUpdater.requestUpdateAll(context)
                    showMessage("已更新 ${result.pricesCount} 檔收盤價與 ${result.dividendsCount} 筆配息（${result.pricesDate}）")
                }
                is SyncResult.UpToDate -> showMessage("目前已是最新盤後資料")
                is SyncResult.Throttled -> showMessage("資料近期剛同步過")
                is SyncResult.OfflineError -> showMessage("無法連線至資料來源，目前使用本機快取")
            }
        }
    }

    // Observe Play Billing purchase outcomes
    LaunchedEffect(purchaseState) {
        when (val state = purchaseState) {
            PurchaseUiState.Purchased -> {
                showPaywall = false
                showMessage("感謝支持！已永久解鎖存息日曆 Pro")
                billing.clearPurchaseState()
            }
            PurchaseUiState.AlreadyOwned -> {
                showPaywall = false
                showMessage("已恢復 Pro 永久版授權")
                billing.clearPurchaseState()
            }
            PurchaseUiState.Pending -> {
                showMessage("付款確認中，完成後將自動解鎖 Pro")
                billing.clearPurchaseState()
            }
            PurchaseUiState.Cancelled -> {
                billing.clearPurchaseState()
            }
            is PurchaseUiState.Error -> {
                if (!showPaywall) {
                    showMessage(state.message)
                    billing.clearPurchaseState()
                }
            }
            else -> Unit
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isOnMainTab = MainTab.entries.any { it.route == currentRoute }
    val showFab = currentRoute == MainTab.PORTFOLIO.route || currentRoute == MainTab.CALENDAR.route

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (isOnMainTab) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    MainTab.entries.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (showFab) {
                ExtendedFloatingActionButton(
                    onClick = { navController.navigate(ROUTE_TRANSACTION) },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("記一筆") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = MainTab.PORTFOLIO.route
            ) {
                composable(MainTab.PORTFOLIO.route) {
                    PortfolioScreen(
                        brokers = brokers,
                        selectedBrokerId = selectedBrokerId,
                        portfolio = portfolio,
                        transactions = transactions,
                        syncStatus = syncStatus,
                        isPro = isPro,
                        onSelectBroker = { selectedBrokerId = it },
                        onAddBrokerClick = {
                            if (!isPro && brokers.size >= PortfolioRepository.FREE_MAX_BROKERS) {
                                openPaywall("免費版最多支援 ${PortfolioRepository.FREE_MAX_BROKERS} 個券商帳戶，升級 Pro 解鎖無限券商管理")
                            } else {
                                editingBroker = null
                                showBrokerDialog = true
                            }
                        },
                        onSyncClick = { triggerSync() },
                        onAddFirstTransactionClick = { navController.navigate(ROUTE_TRANSACTION) },
                        onAddTransactionForEtf = { code ->
                            navController.navigate("$ROUTE_TRANSACTION?etfCode=$code")
                        },
                        onEditTransaction = { tx ->
                            navController.navigate("$ROUTE_TRANSACTION?txId=${tx.id}")
                        },
                        onDeleteTransaction = { txId ->
                            scope.launch {
                                repo.deleteTransaction(txId)
                                WidgetUpdater.requestUpdateAll(context)
                                showMessage("已刪除交易紀錄")
                            }
                        }
                    )
                }

                composable(MainTab.CALENDAR.route) {
                    CalendarScreen(
                        schedule = dividendSchedule,
                        brokers = brokers,
                        isPro = isPro,
                        onRequestProPaywall = { reason -> openPaywall(reason) },
                        onConfirmDividend = { item, fee, net, payDate, confirmed ->
                            scope.launch {
                                repo.confirmDividendRecord(
                                    item = item,
                                    remittanceFee = fee,
                                    actualNetAmount = net,
                                    payDate = payDate,
                                    isConfirmed = confirmed
                                )
                                WidgetUpdater.requestUpdateAll(context)
                                showMessage(if (confirmed) "已標記 ${item.etfCode} 配息入帳" else "已更新配息紀錄")
                            }
                        },
                        onResetDividendRecord = { recordId ->
                            scope.launch {
                                repo.deleteDividendRecord(recordId)
                                WidgetUpdater.requestUpdateAll(context)
                                showMessage("已還原為公告預估")
                            }
                        }
                    )
                }

                composable(MainTab.SETTINGS.route) {
                    SettingsScreen(
                        brokers = brokers,
                        isPro = isPro,
                        priceText = productPriceText,
                        purchaseState = purchaseState,
                        isDebugOverrideAvailable = billing.isDebugOverrideAvailable,
                        isDebugOverrideEnabled = isDebugOverrideEnabled,
                        syncStatus = syncStatus,
                        onPurchaseClick = {
                            if (activity != null) {
                                billing.launchPurchase(activity)
                            } else {
                                showMessage("無法啟動 Google Play 付款畫面")
                            }
                        },
                        onRestoreClick = { billing.restorePurchases() },
                        onDebugOverrideToggle = { enabled ->
                            billing.setDebugProOverride(enabled)
                            showMessage(if (enabled) "Debug：已切換為 Pro 模式" else "Debug：已切換為免費版模式")
                        },
                        onAddBrokerClick = {
                            if (!isPro && brokers.size >= PortfolioRepository.FREE_MAX_BROKERS) {
                                openPaywall("免費版最多支援 ${PortfolioRepository.FREE_MAX_BROKERS} 個券商帳戶，升級 Pro 解鎖無限券商")
                            } else {
                                editingBroker = null
                                showBrokerDialog = true
                            }
                        },
                        onEditBrokerClick = { broker ->
                            editingBroker = broker
                            showBrokerDialog = true
                        },
                        onDeleteBroker = { brokerId ->
                            scope.launch {
                                when (val result = repo.deleteBroker(brokerId)) {
                                    is RepositoryResult.Success -> {
                                        WidgetUpdater.requestUpdateAll(context)
                                        showMessage("已刪除券商帳戶")
                                    }
                                    is RepositoryResult.Error -> showMessage(result.message)
                                    is RepositoryResult.LimitReached -> Unit
                                }
                            }
                        },
                        onSyncClick = { triggerSync() },
                        onExportJson = { repo.exportBackupJson() },
                        onImportJson = { raw -> repo.importBackupJson(raw) },
                        onRequestProPaywall = { reason -> openPaywall(reason) },
                        onShowMessage = { msg -> showMessage(msg) }
                    )
                }

                composable(
                    route = "$ROUTE_TRANSACTION?txId={txId}&etfCode={etfCode}",
                    arguments = listOf(
                        navArgument("txId") {
                            type = NavType.LongType
                            defaultValue = -1L
                        },
                        navArgument("etfCode") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { backStackEntry ->
                    val txIdArg = backStackEntry.arguments?.getLong("txId") ?: -1L
                    val etfCodeArg = backStackEntry.arguments?.getString("etfCode")
                    val existingTx = remember(txIdArg, transactions) {
                        if (txIdArg > 0L) transactions.firstOrNull { it.id == txIdArg } else null
                    }

                    TransactionScreen(
                        brokers = brokers,
                        existingTx = existingTx,
                        prefillEtfCode = etfCodeArg,
                        searchEtfs = { query -> repo.searchEtfs(query) },
                        onBack = { navController.popBackStack() },
                        onSave = { id, brokerId, code, type, date, shares, price, fee, tax, note ->
                            scope.launch {
                                if (id != null && existingTx != null) {
                                    val result = repo.updateTransaction(
                                        existingTx.copy(
                                            brokerId = brokerId,
                                            etfCode = code,
                                            txType = type,
                                            txDate = date,
                                            shares = shares,
                                            price = price,
                                            fee = fee,
                                            tax = tax,
                                            note = note
                                        )
                                    )
                                    when (result) {
                                        is RepositoryResult.Success -> {
                                            WidgetUpdater.requestUpdateAll(context)
                                            navController.popBackStack()
                                            showMessage("已更新 $code 交易紀錄")
                                        }
                                        is RepositoryResult.Error -> showMessage(result.message)
                                        is RepositoryResult.LimitReached -> Unit
                                    }
                                } else {
                                    val result = repo.addTransaction(
                                        brokerId = brokerId,
                                        etfCode = code,
                                        txType = type,
                                        txDate = date,
                                        shares = shares,
                                        price = price,
                                        fee = fee,
                                        tax = tax,
                                        note = note,
                                        isPro = isPro
                                    )
                                    when (result) {
                                        is RepositoryResult.Success -> {
                                            WidgetUpdater.requestUpdateAll(context)
                                            val totalCount = repo.observeTransactionCount().first()
                                            InAppReviewHelper.maybeRequestReview(activity, totalCount)
                                            navController.popBackStack()
                                            showMessage("已新增 $code 交易紀錄")
                                        }
                                        is RepositoryResult.LimitReached -> {
                                            val msg = when (result.limitType) {
                                                FreeLimitType.MAX_ETFS ->
                                                    "免費版最多追蹤 ${result.maxAllowed} 檔 ETF，升級 Pro 解鎖無限檔 ETF 與完整配息月曆"
                                                FreeLimitType.MAX_BROKERS ->
                                                    "免費版最多支援 ${result.maxAllowed} 個券商帳戶，升級 Pro 解鎖無限券商管理"
                                            }
                                            openPaywall(msg)
                                        }
                                        is RepositoryResult.Error -> showMessage(result.message)
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    // Add / Edit Broker Dialog
    if (showBrokerDialog) {
        BrokerEditDialog(
            existing = editingBroker,
            onDismiss = {
                showBrokerDialog = false
                editingBroker = null
            },
            onSave = { name, colorHex, feeDiscount, minFee ->
                scope.launch {
                    val current = editingBroker
                    if (current != null) {
                        when (val result = repo.updateBroker(
                            current.copy(
                                name = name,
                                colorHex = colorHex,
                                feeDiscount = feeDiscount,
                                minFee = minFee
                            )
                        )) {
                            is RepositoryResult.Success -> {
                                showBrokerDialog = false
                                editingBroker = null
                                showMessage("已更新券商「$name」")
                            }
                            is RepositoryResult.Error -> showMessage(result.message)
                            is RepositoryResult.LimitReached -> Unit
                        }
                    } else {
                        when (val result = repo.addBroker(
                            name = name,
                            colorHex = colorHex,
                            feeDiscount = feeDiscount,
                            minFee = minFee,
                            isPro = isPro
                        )) {
                            is RepositoryResult.Success -> {
                                showBrokerDialog = false
                                showMessage("已新增券商「$name」")
                            }
                            is RepositoryResult.LimitReached -> {
                                showBrokerDialog = false
                                openPaywall("免費版最多支援 ${result.maxAllowed} 個券商帳戶，升級 Pro 解鎖無限券商")
                            }
                            is RepositoryResult.Error -> showMessage(result.message)
                        }
                    }
                }
            }
        )
    }

    // Pro Paywall Dialog
    if (showPaywall) {
        ProPaywallDialog(
            reason = paywallReason,
            priceText = productPriceText,
            purchaseState = purchaseState,
            onPurchaseClick = {
                if (activity != null) {
                    billing.launchPurchase(activity)
                } else {
                    showMessage("無法啟動 Google Play 付款畫面")
                }
            },
            onRestoreClick = { billing.restorePurchases() },
            onDismiss = {
                showPaywall = false
                if (purchaseState is PurchaseUiState.Error) {
                    billing.clearPurchaseState()
                }
            }
        )
    }
}
