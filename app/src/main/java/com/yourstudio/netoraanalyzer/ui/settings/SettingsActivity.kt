package com.yourstudio.netoraanalyzer.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BaseActivity
import com.yourstudio.netoraanalyzer.base.BillingError
import com.yourstudio.netoraanalyzer.base.BillingManager
import com.yourstudio.netoraanalyzer.base.LocationPermission
import com.yourstudio.netoraanalyzer.ui.common.MenuRow
import com.yourstudio.netoraanalyzer.ui.common.MenuRowAdapter
import com.yourstudio.netoraanalyzer.ui.common.label
import com.yourstudio.netoraanalyzer.ui.premium.PremiumActivity

class SettingsActivity : BaseActivity() {

    private var billing: BillingManager? = null
    private val adapter = MenuRowAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        setupToolbar(R.string.title_settings)
        findViewById<RecyclerView>(R.id.rvSettings).let {
            it.layoutManager = LinearLayoutManager(this)
            it.adapter = adapter
        }
    }

    // Permission and premium status can change while another screen is in front.
    override fun onResume() {
        super.onResume()
        renderRows()
    }

    override fun onDestroy() {
        billing?.end()
        super.onDestroy()
    }

    private fun renderRows() {
        val location = if (LocationPermission.isGranted(this)) {
            R.string.settings_location_granted
        } else {
            R.string.settings_location_missing
        }
        val premium =
            if (BillingManager.isPremium(this)) R.string.more_premium_active else R.string.more_premium
        adapter.submit(
            listOf(
                row(R.drawable.ic_location, R.string.settings_location, location) {
                    openExternal(LocationPermission.appSettingsIntent(this))
                },
                row(R.drawable.ic_wifi, R.string.action_wifi_settings, R.string.settings_wifi_summary) {
                    openExternal(Intent(Settings.ACTION_WIFI_SETTINGS))
                },
                row(R.drawable.ic_crown, R.string.title_premium, premium) {
                    startActivity(Intent(this, PremiumActivity::class.java))
                },
                row(R.drawable.ic_restore, R.string.settings_restore, R.string.settings_restore_summary, ::restorePurchases),
                row(R.drawable.ic_shield, R.string.settings_privacy, R.string.settings_privacy_summary, ::showPrivacy),
                row(R.drawable.ic_mail, R.string.settings_contact, R.string.settings_contact_summary, ::contactSupport),
                row(R.drawable.ic_info, R.string.title_about, R.string.more_about) {
                    startActivity(Intent(this, AboutActivity::class.java))
                }
            )
        )
    }

    private fun row(icon: Int, title: Int, subtitle: Int, onClick: () -> Unit) =
        MenuRow(icon, getString(title), getString(subtitle), onClick = onClick)

    private fun restorePurchases() {
        showMessage(R.string.restore_checking)
        billing?.end()
        billing = BillingManager(this, object : BillingManager.Listener {
            override fun onPurchasesSynced(isPremium: Boolean, isPending: Boolean) {
                renderRows()
                showMessage(
                    when {
                        isPremium -> R.string.restore_done
                        isPending -> R.string.premium_pending
                        else -> R.string.restore_none
                    }
                )
            }

            override fun onBillingError(error: BillingError) = showMessage(error.label)
        }).also { it.syncPurchases() }
    }

    private fun showPrivacy() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.settings_privacy)
            .setMessage(R.string.privacy_message)
            .setPositiveButton(R.string.action_close, null)
            .show()
    }

    private fun contactSupport() {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + getString(R.string.support_email)))
            .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.support_subject))
        openExternal(intent)
    }
}
