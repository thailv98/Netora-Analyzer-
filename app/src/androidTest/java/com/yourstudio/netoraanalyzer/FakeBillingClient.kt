package com.yourstudio.netoraanalyzer

import android.app.Activity
import com.android.billingclient.api.*
import com.android.billingclient.api.BillingClient.BillingResponseCode
import org.json.JSONObject

/** Stands in for Google Play, with the library's real result and purchase objects. */
class FakeBillingClient(private val listener: PurchasesUpdatedListener) : BillingClient() {

    var setupCode = BillingResponseCode.OK
    var queryCode = BillingResponseCode.OK
    var launchCode = BillingResponseCode.OK
    var prices = mapOf("premium_basic" to "$1.00", "premium_standard" to "$2.00")
    var purchases = emptyList<Purchase>()
    val acknowledged = mutableListOf<String>()
    var launched = 0
    private var ready = false

    /** What Play reports once its purchase sheet closes. */
    fun finishPurchase(code: Int, vararg made: Purchase) {
        if (code == BillingResponseCode.OK) purchases = made.toList()
        listener.onPurchasesUpdated(result(code), made.toList())
    }

    override fun startConnection(listener: BillingClientStateListener) {
        ready = setupCode == BillingResponseCode.OK
        listener.onBillingSetupFinished(result(setupCode))
    }

    override fun isReady() = ready
    override fun endConnection() { ready = false }
    override fun getConnectionState() = if (ready) ConnectionState.CONNECTED else ConnectionState.DISCONNECTED

    override fun queryProductDetailsAsync(params: QueryProductDetailsParams, listener: ProductDetailsResponseListener) =
        listener.onProductDetailsResponse(
            result(queryCode), QueryProductDetailsResult.create(prices.map { (id, price) -> product(id, price) }, emptyList())
        )

    override fun queryPurchasesAsync(params: QueryPurchasesParams, listener: PurchasesResponseListener) =
        listener.onQueryPurchasesResponse(result(queryCode), purchases)

    override fun acknowledgePurchase(params: AcknowledgePurchaseParams, listener: AcknowledgePurchaseResponseListener) {
        acknowledged += params.purchaseToken
        listener.onAcknowledgePurchaseResponse(result(BillingResponseCode.OK))
    }

    override fun launchBillingFlow(activity: Activity, params: BillingFlowParams): BillingResult {
        launched++
        return result(launchCode)
    }

    override fun isFeatureSupported(feature: String) = result(BillingResponseCode.OK)

    // Not used by the app.
    override fun showAlternativeBillingOnlyInformationDialog(a: Activity, l: AlternativeBillingOnlyInformationDialogListener) = unused()
    override fun showExternalOfferInformationDialog(a: Activity, l: ExternalOfferInformationDialogListener) = unused()
    override fun showInAppMessages(a: Activity, p: InAppMessageParams, l: InAppMessageResponseListener) = unused()
    override fun consumeAsync(p: ConsumeParams, l: ConsumeResponseListener) = unused()
    override fun createAlternativeBillingOnlyReportingDetailsAsync(l: AlternativeBillingOnlyReportingDetailsListener) = unused()
    override fun createBillingProgramReportingDetailsAsync(p: BillingProgramReportingDetailsParams, l: BillingProgramReportingDetailsListener) = unused()
    override fun createExternalOfferReportingDetailsAsync(l: ExternalOfferReportingDetailsListener) = unused()
    override fun getBillingConfigAsync(p: GetBillingConfigParams, l: BillingConfigResponseListener) = unused()
    override fun isAlternativeBillingOnlyAvailableAsync(l: AlternativeBillingOnlyAvailabilityListener) = unused()
    override fun isBillingProgramAvailableAsync(program: Int, l: BillingProgramAvailabilityListener) = unused()
    override fun isExternalOfferAvailableAsync(l: ExternalOfferAvailabilityListener) = unused()
    override fun launchExternalLink(a: Activity, p: LaunchExternalLinkParams, l: LaunchExternalLinkResponseListener) = unused()

    private fun unused(): Nothing = throw UnsupportedOperationException()

    companion object {
        private const val PENDING = 4 // As in Play's purchase data.

        fun result(code: Int): BillingResult = BillingResult.newBuilder().setResponseCode(code).build()

        fun purchase(id: String, isPending: Boolean = false, isAcknowledged: Boolean = false) = Purchase(
            JSONObject()
                .put("orderId", "GPA.1").put("packageName", "com.yourstudio.netoraanalyzer")
                .put("productId", id).put("purchaseTime", 1L)
                .put("purchaseState", if (isPending) PENDING else 0)
                .put("purchaseToken", "token-$id").put("acknowledged", isAcknowledged)
                .toString(),
            "signature"
        )

        /** Play's own format; the class offers no public way to create one. */
        private fun product(id: String, price: String): ProductDetails {
            val offer = JSONObject().put("formattedPrice", price).put("priceAmountMicros", 1_000_000L)
                .put("priceCurrencyCode", "USD").put("offerIdToken", "offer-$id")
            val json = JSONObject().put("productId", id).put("type", "inapp").put("title", id).put("name", id)
                .put("description", id).put("skuDetailsToken", "details-$id")
                .put("oneTimePurchaseOfferDetails", offer)
            return ProductDetails::class.java.getDeclaredConstructor(String::class.java)
                .apply { isAccessible = true }.newInstance(json.toString())
        }
    }
}
