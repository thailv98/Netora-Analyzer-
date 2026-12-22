package com.yourstudio.netoraanalyzer

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.yourstudio.netoraanalyzer.FakeBillingClient.Companion.purchase
import com.yourstudio.netoraanalyzer.base.BillingError
import com.yourstudio.netoraanalyzer.base.BillingManager
import com.yourstudio.netoraanalyzer.ui.settings.AboutActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BillingManagerTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val events = mutableListOf<String>()
    private lateinit var play: FakeBillingClient
    private lateinit var billing: BillingManager

    @Before
    fun setUp() {
        clearStatus()
        billing = BillingManager(context, object : BillingManager.Listener {
            override fun onProductsLoaded(prices: Map<String, String>) { events += "products $prices" }
            override fun onPurchasesSynced(isPremium: Boolean, isPending: Boolean) { events += "synced $isPremium $isPending" }
            override fun onBillingError(error: BillingError) { events += "error $error" }
            override fun onPurchased() { events += "purchased" }
            override fun onPurchasePending() { events += "pending" }
            override fun onPurchaseFailed(error: BillingError) { events += "failed $error" }
        }) { _, listener -> FakeBillingClient(listener).also { play = it } }
    }

    @After
    fun clearStatus() {
        context.getSharedPreferences("app", Context.MODE_PRIVATE).edit().clear().commit()
    }

    /** Runs [action] on the main thread and returns the callbacks it led to. */
    private fun after(action: () -> Unit): List<String> {
        events.clear()
        instrumentation.runOnMainSync(action)
        repeat(3) { instrumentation.waitForIdleSync() }
        return events.toList()
    }

    private val isPremium get() = BillingManager.isPremium(context)

    @Test
    fun loadsPricesFromPlay() {
        assertEquals(listOf("products {premium_basic=$1.00, premium_standard=$2.00}"), after(billing::loadProducts))
        play.prices = emptyMap()
        assertEquals(listOf("products {}"), after(billing::loadProducts))
    }

    @Test
    fun purchaseUnlocksAndIsAcknowledged() {
        after(billing::loadProducts)
        ActivityScenario.launch(AboutActivity::class.java).use { scenario ->
            scenario.onActivity {
                assertTrue(billing.buy(it, "premium_basic"))
                assertFalse("not sold by Play", billing.buy(it, "premium_pro"))
            }
        }
        assertEquals(1, play.launched)
        assertFalse("nothing is unlocked before Play confirms", isPremium)
        assertEquals(
            listOf("purchased"), after { play.finishPurchase(BillingResponseCode.OK, purchase("premium_basic")) }
        )
        assertTrue(isPremium)
        assertEquals(listOf("token-premium_basic"), play.acknowledged)
    }

    @Test
    fun pendingPaymentUnlocksOnlyOnceItCompletes() {
        assertEquals(
            listOf("pending"),
            after { play.finishPurchase(BillingResponseCode.OK, purchase("premium_plus", isPending = true)) }
        )
        assertEquals(listOf("synced false true"), after(billing::syncPurchases))
        assertFalse(isPremium)
        assertTrue("pending purchases must not be acknowledged", play.acknowledged.isEmpty())

        play.purchases = listOf(purchase("premium_plus"))
        assertEquals(listOf("synced true false"), after(billing::syncPurchases))
        assertTrue(isPremium)
        assertEquals(1, play.acknowledged.size)
    }

    @Test
    fun restoreFindsOwnedPurchaseAndRefundRemovesIt() {
        play.purchases = listOf(purchase("premium_lifetime", isAcknowledged = true))
        assertEquals(listOf("synced true false"), after(billing::syncPurchases))
        assertTrue(isPremium)
        assertTrue(play.acknowledged.isEmpty())

        play.purchases = emptyList()
        assertEquals(listOf("synced false false"), after(billing::syncPurchases))
        assertFalse(isPremium)
    }

    @Test
    fun unknownProductsDoNotUnlock() {
        play.purchases = listOf(purchase("something_else"))
        assertEquals(listOf("synced false false"), after(billing::syncPurchases))
        assertFalse(isPremium)
    }

    @Test
    fun errorsAreReportedAndKeepTheLastStatus() {
        play.purchases = listOf(purchase("premium_basic"))
        after(billing::syncPurchases)
        play.queryCode = BillingResponseCode.NETWORK_ERROR
        assertEquals(listOf("error OFFLINE"), after(billing::syncPurchases))
        assertTrue("premium keeps working offline", isPremium)

        assertTrue(after { play.finishPurchase(BillingResponseCode.USER_CANCELED) }.isEmpty())
        assertEquals(listOf("failed FAILED"), after { play.finishPurchase(BillingResponseCode.ERROR) })
    }

    @Test
    fun alreadyOwnedRestores() {
        play.purchases = listOf(purchase("premium_basic", isAcknowledged = true))
        after(billing::loadProducts)
        assertEquals(
            listOf("synced true false"), after { play.finishPurchase(BillingResponseCode.ITEM_ALREADY_OWNED) }
        )
        assertTrue(isPremium)
    }

    @Test
    fun missingPlayStoreIsReportedOnceAndCanBeRetried() {
        play.setupCode = BillingResponseCode.BILLING_UNAVAILABLE
        assertEquals(listOf("error UNAVAILABLE"), after { billing.loadProducts() })
        play.setupCode = BillingResponseCode.OK
        assertEquals(listOf("synced false false"), after(billing::syncPurchases))
    }

    @Test
    fun nothingIsReportedAfterTheScreenCloses() {
        assertTrue(after { billing.syncPurchases(); billing.end() }.isEmpty())
        assertTrue(after(billing::loadProducts).isEmpty())
    }
}
