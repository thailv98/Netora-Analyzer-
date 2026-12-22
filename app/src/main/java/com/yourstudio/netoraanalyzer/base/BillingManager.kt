package com.yourstudio.netoraanalyzer.base

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.android.billingclient.api.*

/**
 * Google Play Billing for the one-time premium products.
 * All callbacks are delivered on the main thread, and never after [end].
 */
class BillingManager(
    context: Context,
    private val listener: Listener
) {
    interface Listener {
        /** Play answered; [prices] maps product id to its localized price and may be empty. */
        fun onProductsLoaded(prices: Map<String, String>) {}

        /** Play Billing could not be reached or refused the request. */
        fun onBillingUnavailable() {}

        /** The account's owned purchases were read from Play. */
        fun onPurchasesSynced(isPremium: Boolean) {}

        /** A purchase just completed. */
        fun onPurchased() {}

        /** Payment is still being processed, so premium is not unlocked yet. */
        fun onPurchasePending() {}
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val productIds = PremiumPlans.ALL.map { it.id }

    @Volatile
    private var products = emptyMap<String, ProductDetails>()

    @Volatile
    private var ended = false

    private val billingClient = BillingClient.newBuilder(appContext)
        .setListener { result, purchases ->
            when (result.responseCode) {
                BillingClient.BillingResponseCode.OK -> handleNewPurchases(purchases.orEmpty())
                BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> syncPurchases()
                BillingClient.BillingResponseCode.USER_CANCELED -> Unit
                else -> notify { onBillingUnavailable() }
            }
        }
        .enablePendingPurchases()
        .build()

    /** Connects to Play, loads prices and restores owned purchases. */
    fun start() {
        if (billingClient.isReady) {
            loadProducts()
            syncPurchases()
            return
        }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.isOk()) {
                    loadProducts()
                    syncPurchases()
                } else {
                    notify { onBillingUnavailable() }
                }
            }

            // start() reconnects the next time the user buys or restores.
            override fun onBillingServiceDisconnected() {}
        })
    }

    fun end() {
        ended = true
        billingClient.endConnection()
    }

    /** Returns false when Play cannot sell this product right now. */
    fun buy(activity: Activity, productId: String): Boolean {
        val details = products[productId]
        if (details == null || !billingClient.isReady) return false
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .build()
                )
            ).build()
        return billingClient.launchBillingFlow(activity, flowParams).isOk()
    }

    private fun loadProducts() {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                productIds.map {
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(it)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                }
            ).build()

        billingClient.queryProductDetailsAsync(params) { result, details ->
            if (result.isOk()) {
                products = details.associateBy { it.productId }
                val prices = details.mapNotNull { item ->
                    item.oneTimePurchaseOfferDetails?.let { item.productId to it.formattedPrice }
                }.toMap()
                notify { onProductsLoaded(prices) }
            } else {
                notify { onBillingUnavailable() }
            }
        }
    }

    private fun syncPurchases() {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.isOk()) {
                val owned = purchases.filter { it.isOwnedPremium() }
                owned.forEach(::acknowledge)
                savePremium(owned.isNotEmpty())
                notify { onPurchasesSynced(owned.isNotEmpty()) }
            } else {
                notify { onBillingUnavailable() }
            }
        }
    }

    private fun handleNewPurchases(purchases: List<Purchase>) {
        val owned = purchases.filter { it.isOwnedPremium() }
        if (owned.isNotEmpty()) {
            owned.forEach(::acknowledge)
            savePremium(true)
            notify { onPurchased() }
        } else if (purchases.any { it.purchaseState == Purchase.PurchaseState.PENDING }) {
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

    private fun Purchase.isOwnedPremium() =
        purchaseState == Purchase.PurchaseState.PURCHASED && products.any { it in productIds }

    private fun BillingResult.isOk() = responseCode == BillingClient.BillingResponseCode.OK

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

        fun isPremium(context: Context): Boolean =
            context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getBoolean(KEY_PREMIUM, false)
    }
}
