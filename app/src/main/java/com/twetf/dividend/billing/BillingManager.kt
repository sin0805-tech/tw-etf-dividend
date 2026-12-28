package com.twetf.dividend.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.twetf.dividend.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PurchaseUiState {
    data object Idle : PurchaseUiState
    data object Loading : PurchaseUiState
    data object Purchased : PurchaseUiState
    data object AlreadyOwned : PurchaseUiState
    data object Pending : PurchaseUiState
    data object Cancelled : PurchaseUiState
    data class Error(val message: String) : PurchaseUiState
}

/**
 * Google Play Billing v7 wrapper for the one-time lifetime Pro unlock (`pro_lifetime_unlock`, NT$190).
 *
 * Features:
 * - Caches verified Pro entitlement in SharedPreferences for offline launches.
 * - Acknowledges unacknowledged purchases automatically.
 * - Exposes a debug-only override (`BuildConfig.DEBUG`) so developers can test Pro UI without a sandbox account.
 *   In Release builds the debug override is completely locked off.
 */
class BillingManager(
    context: Context
) : PurchasesUpdatedListener {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private var cachedPlayOwned: Boolean = prefs.getBoolean(KEY_IS_PRO_CACHED, false)
    private var debugOverride: Boolean = if (BuildConfig.DEBUG) {
        prefs.getBoolean(KEY_DEBUG_PRO_OVERRIDE, false)
    } else {
        false
    }

    private val _isPro = MutableStateFlow(computeEffectivePro())
    val isPro: StateFlow<Boolean> = _isPro.asStateFlow()

    private val _productPriceText = MutableStateFlow(DEFAULT_PRICE_TEXT)
    val productPriceText: StateFlow<String> = _productPriceText.asStateFlow()

    private val _purchaseState = MutableStateFlow<PurchaseUiState>(PurchaseUiState.Idle)
    val purchaseState: StateFlow<PurchaseUiState> = _purchaseState.asStateFlow()

    val isDebugOverrideAvailable: Boolean = BuildConfig.DEBUG

    private val _isDebugOverrideEnabled = MutableStateFlow(debugOverride)
    val isDebugOverrideEnabled: StateFlow<Boolean> = _isDebugOverrideEnabled.asStateFlow()

    private var productDetails: ProductDetails? = null

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .build()

    fun startConnection(onConnected: (() -> Unit)? = null) {
        if (billingClient.isReady) {
            queryProductDetails()
            queryExistingPurchases(showResultFeedback = false)
            onConnected?.invoke()
            return
        }

        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    queryProductDetails()
                    queryExistingPurchases(showResultFeedback = false)
                    onConnected?.invoke()
                }
            }

            override fun onBillingServiceDisconnected() {
                // Retry lazily on next purchase/restore action.
            }
        })
    }

    fun launchPurchase(activity: Activity) {
        if (_isPro.value) {
            _purchaseState.value = PurchaseUiState.AlreadyOwned
            return
        }
        _purchaseState.value = PurchaseUiState.Loading

        if (!billingClient.isReady) {
            startConnection {
                val details = productDetails
                if (details != null) {
                    launchBillingFlowInternal(activity, details)
                } else {
                    queryProductDetails { loaded ->
                        if (loaded != null) {
                            launchBillingFlowInternal(activity, loaded)
                        } else {
                            _purchaseState.value = PurchaseUiState.Error("目前無法取得商品資訊，請稍後再試")
                        }
                    }
                }
            }
            return
        }

        val details = productDetails
        if (details != null) {
            launchBillingFlowInternal(activity, details)
        } else {
            queryProductDetails { loaded ->
                if (loaded != null) {
                    launchBillingFlowInternal(activity, loaded)
                } else {
                    _purchaseState.value = PurchaseUiState.Error("目前無法取得商品資訊，請確認網路連線或 Play 商店狀態")
                }
            }
        }
    }

    fun restorePurchases() {
        _purchaseState.value = PurchaseUiState.Loading
        if (!billingClient.isReady) {
            startConnection {
                queryExistingPurchases(showResultFeedback = true)
            }
            return
        }
        queryExistingPurchases(showResultFeedback = true)
    }

    /**
     * Toggles Pro entitlement strictly for local DEBUG builds. No-op in Release.
     */
    fun setDebugProOverride(enabled: Boolean) {
        if (!BuildConfig.DEBUG) return
        debugOverride = enabled
        _isDebugOverrideEnabled.value = enabled
        prefs.edit().putBoolean(KEY_DEBUG_PRO_OVERRIDE, enabled).apply()
        _isPro.value = computeEffectivePro()
    }

    fun clearPurchaseState() {
        _purchaseState.value = PurchaseUiState.Idle
    }

    fun endConnection() {
        if (billingClient.isReady) {
            billingClient.endConnection()
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (purchases.isNullOrEmpty()) {
                    _purchaseState.value = PurchaseUiState.Idle
                    return
                }
                handlePurchases(purchases, showRestoreFeedback = false)
            }

            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _purchaseState.value = PurchaseUiState.Cancelled
            }

            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                setPlayOwned(true)
                _purchaseState.value = PurchaseUiState.AlreadyOwned
            }

            else -> {
                _purchaseState.value = PurchaseUiState.Error(
                    result.debugMessage.ifBlank { "購買未完成（錯誤碼 ${result.responseCode}）" }
                )
            }
        }
    }

    private fun launchBillingFlowInternal(activity: Activity, details: ProductDetails) {
        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .build()

        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
            .build()

        val billingResult = billingClient.launchBillingFlow(activity, params)
        if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
            _purchaseState.value = PurchaseUiState.Error(
                billingResult.debugMessage.ifBlank { "無法啟動付款流程（錯誤碼 ${billingResult.responseCode}）" }
            )
        }
    }

    private fun queryProductDetails(onLoaded: ((ProductDetails?) -> Unit)? = null) {
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_ID_PRO)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { result, detailsList ->
            val details = if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                detailsList.firstOrNull { it.productId == PRODUCT_ID_PRO }
            } else {
                null
            }
            if (details != null) {
                productDetails = details
                details.oneTimePurchaseOfferDetails?.formattedPrice?.takeIf { it.isNotBlank() }?.let {
                    _productPriceText.value = it
                }
            }
            onLoaded?.invoke(details)
        }
    }

    private fun queryExistingPurchases(showResultFeedback: Boolean) {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        billingClient.queryPurchasesAsync(params) { result, purchasesList ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                handlePurchases(purchasesList, showRestoreFeedback = showResultFeedback)
            } else if (showResultFeedback) {
                _purchaseState.value = PurchaseUiState.Error(
                    result.debugMessage.ifBlank { "恢復購買失敗，請稍後再試" }
                )
            }
        }
    }

    private fun handlePurchases(purchases: List<Purchase>, showRestoreFeedback: Boolean) {
        val proPurchase = purchases.firstOrNull { PRODUCT_ID_PRO in it.products }
        if (proPurchase == null) {
            if (showRestoreFeedback) {
                // Only clear cachedPlayOwned on explicit restore query success.
                setPlayOwned(false)
                _purchaseState.value = if (_isPro.value) {
                    PurchaseUiState.Purchased
                } else {
                    PurchaseUiState.Error("未在此 Google 帳號找到購買紀錄")
                }
            }
            return
        }

        when (proPurchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                setPlayOwned(true)
                if (!proPurchase.isAcknowledged) {
                    acknowledge(proPurchase)
                }
                _purchaseState.value = PurchaseUiState.Purchased
            }

            Purchase.PurchaseState.PENDING -> {
                _purchaseState.value = PurchaseUiState.Pending
            }

            else -> {
                if (showRestoreFeedback) {
                    _purchaseState.value = PurchaseUiState.Error("訂單尚未完成")
                }
            }
        }
    }

    private fun acknowledge(purchase: Purchase) {
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        billingClient.acknowledgePurchase(params) { /* Idempotent retry on next launch if transient error */ }
    }

    private fun setPlayOwned(owned: Boolean) {
        cachedPlayOwned = owned
        prefs.edit().putBoolean(KEY_IS_PRO_CACHED, owned).apply()
        _isPro.value = computeEffectivePro()
    }

    private fun computeEffectivePro(): Boolean {
        return cachedPlayOwned || (BuildConfig.DEBUG && debugOverride)
    }

    companion object {
        const val PRODUCT_ID_PRO = "pro_lifetime_unlock"
        const val DEFAULT_PRICE_TEXT = "NT$190"

        private const val PREFS_NAME = "billing_prefs"
        private const val KEY_IS_PRO_CACHED = "is_pro_cached"
        private const val KEY_DEBUG_PRO_OVERRIDE = "debug_pro_override"
    }
}
