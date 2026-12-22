package com.yourstudio.netoraanalyzer.base

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

enum class BillingError {
    /** Google Play could not be reached; worth trying again. */
    OFFLINE,

    /** This device or account has no Google Play purchases. */
    UNAVAILABLE,

    /** Google Play refused this request. */
    FAILED;

    companion object {
        fun of(responseCode: Int): BillingError = when (responseCode) {
            BillingResponseCode.SERVICE_UNAVAILABLE,
            BillingResponseCode.SERVICE_DISCONNECTED,
            BillingResponseCode.NETWORK_ERROR -> OFFLINE
            BillingResponseCode.BILLING_UNAVAILABLE,
            BillingResponseCode.FEATURE_NOT_SUPPORTED,
            BillingResponseCode.ITEM_UNAVAILABLE -> UNAVAILABLE
            else -> FAILED
        }
    }
}

/**
 * Google Play Billing for the one-time premium products.
 * All callbacks are delivered on the main thread, and never after [end].
 */
class BillingManager(
    context: Context,
    private val listener: Listener,
    newClient: (Context, PurchasesUpdatedListener) -> BillingClient = ::createClient
) {
    interface Listener {
        /** Play answered; [prices] maps product id to its localized price and may be empty. */
        fun onProductsLoaded(prices: Map<String, String>) {}

        /** The account's purchases were read from Play. */
        fun onPurchasesSynced(isPremium: Boolean, isPending: Boolean) {}

        /** Products or purchases could not be read. */
        fun onBillingError(error: BillingError) {}

        /** A purchase just completed. */
        fun onPurchased() {}

        /** Payment is still being processed, so premium is not unlocked yet. */
        fun onPurchasePending() {}

        /** The purchase did not go through. Not called when the user backs out. */
        fun onPurchaseFailed(error: BillingError) {}
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val productIds = PremiumPlans.ALL.map { it.id }

    @Volatile
    private var products = emptyMap<String, ProductDetails>()

    @Volatile
    private var ended = false

    private val billingClient = newClient(appContext) { result, purchases ->
        when (result.responseCode) {
            BillingResponseCode.OK -> handleNewPurchases(purchases.orEmpty())
            BillingResponseCode.ITEM_ALREADY_OWNED -> queryPurchases()
            BillingResponseCode.USER_CANCELED -> Unit
            else -> notify { onPurchaseFailed(BillingError.of(result.responseCode)) }
        }
    }

    private val waiting = mutableListOf<() -> Unit>()

    /** Asks Play what it sells and at which price. */
    fun loadProducts() = whenConnected(::queryProducts)

    /** Brings the saved premium status in step with the Play account. */
    fun syncPurchases() = whenConnected(::queryPurchases)

    /** Main thread only. Actions asked for while connecting run once it succeeds. */
    private fun whenConnected(action: () -> Unit) {
        if (ended) return
        if (billingClient.isReady) return action()
        waiting += action
        if (waiting.size > 1) return
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                mainHandler.post {
                    if (ended) return@post
                    val actions = waiting.toList()
                    waiting.clear()
                    if (result.isOk()) actions.forEach { it() }
                    else listener.onBillingError(BillingError.of(result.responseCode))
                }
            }

            // The library reconnects by itself on the next request.
            override fun onBillingServiceDisconnected() {}
        })
    }

    fun end() {
        ended = true
        billingClient.endConnection()
    }

    /** Opens Play's purchase sheet. Returns false when Play cannot sell this product right now. */
    fun buy(activity: Activity, productId: String): Boolean {
        val details = products[productId] ?: return false
        val product = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .apply { details.oneTimePurchaseOfferDetails?.offerToken?.let(::setOfferToken) }
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(product))
            .build()
        val result = billingClient.launchBillingFlow(activity, flowParams)
        if (result.responseCode == BillingResponseCode.ITEM_ALREADY_OWNED) {
            syncPurchases()
            return true
        }
        return result.isOk()
    }

    private fun queryProducts() {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                productIds.map {
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(it)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                }
            ).build()

        billingClient.queryProductDetailsAsync(params) { result, found ->
            if (result.isOk()) {
                val details = found.productDetailsList
                products = details.associateBy { it.productId }
                val prices = details.mapNotNull { item ->
                    item.oneTimePurchaseOfferDetails?.let { item.productId to it.formattedPrice }
                }.toMap()
                notify { onProductsLoaded(prices) }
            } else {
                notify { onBillingError(BillingError.of(result.responseCode)) }
            }
        }
    }

    private fun queryPurchases() {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.isOk()) {
                val owned = purchases.filter { it.isPremium() && it.isPaid() }
                owned.forEach(::acknowledge)
                // Also takes premium away again after a refund.
                savePremium(owned.isNotEmpty())
                val isPending = purchases.any { it.isPremium() && it.isPending() }
                notify { onPurchasesSynced(owned.isNotEmpty(), isPending) }
            } else {
                notify { onBillingError(BillingError.of(result.responseCode)) }
            }
        }
    }

    private fun handleNewPurchases(purchases: List<Purchase>) {
        val premium = purchases.filter { it.isPremium() }
        val owned = premium.filter { it.isPaid() }
        if (owned.isNotEmpty()) {
            owned.forEach(::acknowledge)
            savePremium(true)
            notify { onPurchased() }
        } else if (premium.any { it.isPending() }) {
            notify { onPurchasePending() }
        }
    }

    /** Play refunds purchases that are not acknowledged within three days. */
    private fun acknowledge(purchase: Purchase) {
        if (purchase.isAcknowledged) return
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        // A failed attempt is retried by the next syncPurchases().
        billingClient.acknowledgePurchase(params) {}
    }

    private fun Purchase.isPremium() = products.any { it in productIds }
    private fun Purchase.isPaid() = purchaseState == Purchase.PurchaseState.PURCHASED
    private fun Purchase.isPending() = purchaseState == Purchase.PurchaseState.PENDING

    private fun BillingResult.isOk() = responseCode == BillingResponseCode.OK

    private fun notify(event: Listener.() -> Unit) {
        mainHandler.post { if (!ended) listener.event() }
    }

    private fun savePremium(isPremium: Boolean) {
        appContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_PREMIUM, isPremium).apply()
    }

    companion object {
        private const val PREF = "app"
        private const val KEY_PREMIUM = "premium"

        /** Last status read from Play, so premium also works offline. */
        fun isPremium(context: Context): Boolean =
            context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getBoolean(KEY_PREMIUM, false)

        private fun createClient(context: Context, listener: PurchasesUpdatedListener): BillingClient =
            BillingClient.newBuilder(context)
                .setListener(listener)
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                .enableAutoServiceReconnection()
                .build()
    }
}
