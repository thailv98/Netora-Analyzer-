package com.yourstudio.netoraanalyzer

import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.yourstudio.netoraanalyzer.base.BillingError
import com.yourstudio.netoraanalyzer.base.PremiumPlans
import com.yourstudio.netoraanalyzer.ui.premium.PremiumGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumTest {

    @Test
    fun freeVersionIncludesOneHeatmap() {
        assertTrue(PremiumGate.canCreateHeatmap(existing = 0, isPremium = false))
        assertFalse(PremiumGate.canCreateHeatmap(existing = 1, isPremium = false))
        assertTrue(PremiumGate.canCreateHeatmap(existing = 50, isPremium = true))
    }

    @Test
    fun plansMatchTheProductsInGooglePlay() {
        assertEquals(
            listOf("premium_basic", "premium_standard", "premium_plus", "premium_pro", "premium_lifetime"),
            PremiumPlans.ALL.map { it.id }
        )
        assertEquals(1, PremiumPlans.ALL.count { it.highlight })
    }

    @Test
    fun billingErrorsSayWhetherRetryingHelps() {
        assertEquals(BillingError.OFFLINE, BillingError.of(BillingResponseCode.SERVICE_UNAVAILABLE))
        assertEquals(BillingError.OFFLINE, BillingError.of(BillingResponseCode.NETWORK_ERROR))
        assertEquals(BillingError.UNAVAILABLE, BillingError.of(BillingResponseCode.BILLING_UNAVAILABLE))
        assertEquals(BillingError.FAILED, BillingError.of(BillingResponseCode.DEVELOPER_ERROR))
    }
}
