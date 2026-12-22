package com.yourstudio.netoraanalyzer.ui.tools

import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.LocationPermission
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.model.Utility
import com.yourstudio.netoraanalyzer.model.UtilityResult
import com.yourstudio.netoraanalyzer.model.WifiCredentials
import com.yourstudio.netoraanalyzer.model.WifiCredentials.Security
import com.yourstudio.netoraanalyzer.ui.common.Sharing
import com.yourstudio.netoraanalyzer.ui.common.observe
import com.yourstudio.netoraanalyzer.ui.widget.DetailListView
import kotlinx.coroutines.launch
import java.io.IOException

/** Creates QR codes that let guests join a network, and reads such codes. */
class WifiQrActivity : BaseToolActivity(ToolType.WIFI_QR, R.layout.content_wifi_qr) {

    private val viewModel: WifiQrViewModel by viewModels {
        viewModelFactory {
            initializer { WifiQrViewModel(Repositories.history(applicationContext), applicationContext::describe) }
        }
    }

    private val scanCode = registerForActivityResult(QrScanActivity.Contract()) { text ->
        text?.let(viewModel::onText)
    }

    private val requestCamera = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        when {
            granted -> scanCode.launch(Unit)
            // No rationale after a refusal means Android will not show the prompt again.
            !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) -> showCameraBlocked()
        }
    }

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { image ->
        image?.let { viewModel.onImage(contentResolver, it) }
    }

    private lateinit var editSsid: EditText
    private lateinit var editPassword: EditText
    private lateinit var switchHidden: MaterialSwitch
    private lateinit var chipsSecurity: ChipGroup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        editSsid = findViewById(R.id.editSsid)
        editPassword = findViewById(R.id.editPassword)
        switchHidden = findViewById(R.id.switchHidden)
        chipsSecurity = findViewById(R.id.chipsQrSecurity)
        SECURITY_CHIPS.forEach { (id, security) -> findViewById<Chip>(id).text = security.label }

        if (savedInstanceState == null) {
            Repositories.wifi(applicationContext).currentLink()?.ssid?.let(editSsid::setText)
        }
        findViewById<ChipGroup>(R.id.chipsQrMode).setOnCheckedStateChangeListener { _, _ -> renderMode() }
        editSsid.doAfterTextChanged { renderCode() }
        editPassword.doAfterTextChanged { renderCode() }
        switchHidden.setOnCheckedChangeListener { _, _ -> renderCode() }
        chipsSecurity.setOnCheckedStateChangeListener { _, _ -> renderCode() }
        findViewById<View>(R.id.btnShareQr).setOnClickListener { shareCode() }

        findViewById<View>(R.id.btnScanCamera).setOnClickListener {
            // The request returns at once when access was already given.
            requestCamera.launch(Manifest.permission.CAMERA)
        }
        findViewById<View>(R.id.btnScanImage).setOnClickListener {
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        observe(viewModel.scanned, ::renderScanned)
        observe(viewModel.problems) {
            showMessage(
                when (it) {
                    WifiQrViewModel.Problem.NO_CODE -> R.string.qr_not_found
                    WifiQrViewModel.Problem.NOT_WIFI -> R.string.qr_not_wifi
                }
            )
        }
    }

    override fun onStart() {
        super.onStart()
        // After the system has restored the form.
        renderMode()
        renderCode()
    }

    private fun renderMode() {
        val isCreate = findViewById<Chip>(R.id.chipQrCreate).isChecked
        findViewById<View>(R.id.groupQrCreate).isVisible = isCreate
        findViewById<View>(R.id.groupQrScan).isVisible = !isCreate
    }

    // ---- Create

    private fun formCredentials() = WifiCredentials(
        ssid = editSsid.text.toString(),
        password = editPassword.text.toString(),
        security = SECURITY_CHIPS[chipsSecurity.checkedChipId] ?: Security.WPA,
        isHidden = switchHidden.isChecked
    )

    private fun renderCode() {
        val credentials = formCredentials()
        findViewById<View>(R.id.editPasswordLayout).isVisible = credentials.security != Security.NONE
        val problem = credentials.problem()
        val code = if (problem == null) QrCodes.encode(credentials.encode(), QR_SIZE) else null
        findViewById<ImageView>(R.id.imgQr).apply {
            isVisible = code != null
            setImageBitmap(code)
            contentDescription = getString(R.string.qr_image, credentials.ssid)
        }
        findViewById<Button>(R.id.btnShareQr).isEnabled = code != null
        findViewById<TextView>(R.id.txtQrHint).setText(
            when (problem) {
                null -> R.string.qr_share_warning
                WifiCredentials.Problem.SSID_MISSING -> R.string.qr_fill
                WifiCredentials.Problem.SSID_TOO_LONG -> R.string.qr_problem_ssid_long
                WifiCredentials.Problem.PASSWORD_MISSING -> R.string.qr_problem_password
                WifiCredentials.Problem.PASSWORD_LENGTH -> R.string.qr_problem_password_length
            }
        )
    }

    private fun shareCode() {
        val credentials = formCredentials()
        val code = QrCodes.encode(credentials.encode(), QR_SIZE) ?: return
        lifecycleScope.launch {
            try {
                openExternal(Sharing.image(this@WifiQrActivity, "wifi-${credentials.ssid}", code))
                viewModel.onShared(credentials)
            } catch (_: IOException) {
                showMessage(R.string.error_share)
            }
        }
    }

    // ---- Scan

    private fun renderScanned(credentials: WifiCredentials?) {
        findViewById<View>(R.id.cardQrResult).isVisible = credentials != null
        if (credentials == null) return
        val hasPassword = credentials.password.isNotEmpty()
        val rows = describe(credentials, true).rows.toMutableList()
        if (hasPassword) rows += getString(R.string.qr_password) to getString(R.string.qr_masked)
        findViewById<DetailListView>(R.id.listQr).submit(rows)
        findViewById<View>(R.id.btnQrCopy).apply {
            isVisible = hasPassword
            setOnClickListener { copyPassword(credentials.password) }
        }
        findViewById<View>(R.id.btnQrConnect).setOnClickListener { connect(credentials) }
    }

    private fun copyPassword(password: String) {
        val clip = ClipData.newPlainText(getString(R.string.qr_password), password)
        // Keeps newer Android versions from showing the password in the clipboard preview.
        clip.description.extras = PersistableBundle().apply {
            putBoolean(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ClipDescription.EXTRA_IS_SENSITIVE
                else "android.content.extra.IS_SENSITIVE",
                true
            )
        }
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
        showMessage(R.string.qr_copied)
    }

    /** Apps may not join networks themselves; the system asks the user where it can. */
    private fun connect(credentials: WifiCredentials) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            suggestionFor(credentials)?.let { suggestion ->
                openExternal(
                    Intent(Settings.ACTION_WIFI_ADD_NETWORKS)
                        .putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, arrayListOf(suggestion))
                )
                return
            }
        }
        if (credentials.password.isNotEmpty()) copyPassword(credentials.password)
        MaterialAlertDialogBuilder(this)
            .setTitle(credentials.ssid)
            .setMessage(R.string.qr_connect_manual)
            .setNegativeButton(R.string.action_not_now, null)
            .setPositiveButton(R.string.action_wifi_settings) { _, _ ->
                openExternal(Intent(Settings.ACTION_WIFI_SETTINGS))
            }
            .show()
    }

    /** Null for WEP, and for details the system would reject. */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun suggestionFor(credentials: WifiCredentials): WifiNetworkSuggestion? = try {
        WifiNetworkSuggestion.Builder()
            .setSsid(credentials.ssid)
            .setIsHiddenSsid(credentials.isHidden)
            .apply {
                when (credentials.security) {
                    Security.WPA -> setWpa2Passphrase(credentials.password)
                    Security.WPA3 -> setWpa3Passphrase(credentials.password)
                    Security.WEP -> return null
                    Security.NONE -> Unit
                }
            }
            .build()
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun showCameraBlocked() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.qr_camera_title)
            .setMessage(R.string.qr_camera_message)
            .setNegativeButton(R.string.action_not_now, null)
            .setPositiveButton(R.string.action_open_settings) { _, _ ->
                openExternal(LocationPermission.appSettingsIntent(this))
            }
            .show()
    }

    private companion object {
        const val QR_SIZE = 720
        val SECURITY_CHIPS = mapOf(
            R.id.chipWpa to Security.WPA,
            R.id.chipWep to Security.WEP,
            R.id.chipOpen to Security.NONE
        )
    }
}

/** Findings for the history, deliberately without the password. */
private fun Context.describe(credentials: WifiCredentials, isScanned: Boolean) = UtilityResult(
    Utility.WIFI_QR,
    credentials.ssid,
    listOf(
        getString(R.string.link_name) to credentials.ssid,
        getString(R.string.qr_security) to credentials.security.label,
        getString(R.string.qr_hidden) to getString(if (credentials.isHidden) R.string.yes else R.string.no),
        getString(R.string.qr_source) to getString(if (isScanned) R.string.qr_source_scanned else R.string.qr_source_created)
    )
)
