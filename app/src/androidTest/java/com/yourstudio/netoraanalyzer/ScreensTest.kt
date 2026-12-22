package com.yourstudio.netoraanalyzer

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yourstudio.netoraanalyzer.model.Utility
import com.yourstudio.netoraanalyzer.ui.dashboard.MainActivity
import com.yourstudio.netoraanalyzer.ui.history.HistoryActivity
import com.yourstudio.netoraanalyzer.ui.network.NetworkInfoActivity
import com.yourstudio.netoraanalyzer.ui.network.UtilityActivity
import com.yourstudio.netoraanalyzer.ui.premium.PremiumActivity
import com.yourstudio.netoraanalyzer.ui.settings.AboutActivity
import com.yourstudio.netoraanalyzer.ui.settings.SettingsActivity
import com.yourstudio.netoraanalyzer.ui.tools.BufferbloatActivity
import com.yourstudio.netoraanalyzer.ui.tools.DeadZoneActivity
import com.yourstudio.netoraanalyzer.ui.tools.HeatmapActivity
import com.yourstudio.netoraanalyzer.ui.tools.NetworkToolsActivity
import com.yourstudio.netoraanalyzer.ui.tools.SignalMeterActivity
import com.yourstudio.netoraanalyzer.ui.tools.SpeedTestActivity
import com.yourstudio.netoraanalyzer.ui.tools.WifiAnalyzerActivity
import com.yourstudio.netoraanalyzer.ui.tools.WifiQrActivity
import org.junit.Test
import org.junit.runner.RunWith

/** Every screen opens, survives rotation and the background, and closes, in whatever state the device is. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun check(intent: Intent) {
        ActivityScenario.launch<Activity>(intent).use {
            it.recreate()
            it.moveToState(Lifecycle.State.CREATED)
            it.moveToState(Lifecycle.State.RESUMED)
        }
    }

    private fun check(vararg screens: Class<out Activity>) = screens.forEach { check(Intent(context, it)) }

    @Test
    fun mainScreens() = check(
        MainActivity::class.java, HistoryActivity::class.java, PremiumActivity::class.java,
        SettingsActivity::class.java, AboutActivity::class.java
    )

    @Test
    fun wifiScreens() = check(
        WifiAnalyzerActivity::class.java, SignalMeterActivity::class.java, HeatmapActivity::class.java,
        DeadZoneActivity::class.java, WifiQrActivity::class.java
    )

    @Test
    fun networkScreens() = check(
        SpeedTestActivity::class.java, BufferbloatActivity::class.java, NetworkToolsActivity::class.java,
        NetworkInfoActivity::class.java
    )

    @Test
    fun utilities() = Utility.entries.filter { it != Utility.WIFI_QR }
        .forEach { check(UtilityActivity.intent(context, it)) }
}
