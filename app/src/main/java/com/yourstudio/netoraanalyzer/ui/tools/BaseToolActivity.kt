package com.yourstudio.netoraanalyzer.ui.tools

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.LayoutRes
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BaseActivity
import com.yourstudio.netoraanalyzer.base.LocationPermission
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.model.ToolUiState
import com.yourstudio.netoraanalyzer.ui.common.StatePanel
import com.yourstudio.netoraanalyzer.ui.common.observe

/** Hosts a tool's own layout below the shared toolbar, description and state panel. */
abstract class BaseToolActivity(
    private val tool: ToolType,
    @LayoutRes private val contentLayout: Int
) : BaseActivity() {

    private val viewModel: ToolViewModel by viewModels {
        viewModelFactory {
            initializer {
                ToolViewModel(tool, Repositories.network(applicationContext))
            }
        }
    }

    private val permissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val granted = LocationPermission.isGranted(this)
        viewModel.onLocationPermissionChecked(granted)
        // No rationale after a refusal means Android will not show the prompt again.
        if (!granted && LocationPermission.PERMISSIONS.none(::shouldShowRequestPermissionRationale)) {
            showPermissionBlockedDialog()
        }
    }

    private lateinit var statePanel: StatePanel

    protected val isReady: Boolean get() = viewModel.state.value == ToolUiState.READY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tool)
        setupToolbar(tool.title)
        findViewById<TextView>(R.id.txtToolDescription).setText(tool.description)
        layoutInflater.inflate(contentLayout, findViewById<ViewGroup>(R.id.toolContent), true)
        statePanel = StatePanel(findViewById(R.id.statePanel))
        observe(viewModel.state, ::render)
    }

    override fun onResume() {
        super.onResume()
        viewModel.onLocationPermissionChecked(LocationPermission.isGranted(this))
    }

    /** Called whenever the tool may start or has to stop measuring, and each time it is shown again. */
    protected open fun onReadyChanged(ready: Boolean) {}

    protected fun requestLocationPermission() =
        permissionRequest.launch(LocationPermission.PERMISSIONS)

    private fun render(state: ToolUiState) {
        when (state) {
            ToolUiState.LOADING -> statePanel.showLoading()
            ToolUiState.PERMISSION_REQUIRED -> statePanel.show(
                R.drawable.ic_location,
                getString(R.string.state_permission_title),
                getString(R.string.state_permission_message),
                R.string.action_grant_permission,
                ::requestLocationPermission
            )
            ToolUiState.WIFI_DISABLED -> statePanel.show(
                R.drawable.ic_wifi_off,
                getString(R.string.state_wifi_off_title),
                getString(R.string.state_wifi_off_message, getString(tool.title)),
                R.string.action_wifi_settings,
                ::openWifiSettings
            )
            ToolUiState.LOCATION_DISABLED -> statePanel.show(
                R.drawable.ic_location,
                getString(R.string.state_location_off_title),
                getString(R.string.state_location_off_message),
                R.string.action_location_settings
            ) { openExternal(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
            ToolUiState.WIFI_REQUIRED -> statePanel.show(
                R.drawable.ic_wifi_off,
                getString(R.string.state_wifi_title),
                getString(R.string.state_wifi_message, getString(tool.title)),
                R.string.action_wifi_settings,
                ::openWifiSettings
            )
            ToolUiState.OFFLINE -> statePanel.show(
                R.drawable.ic_cloud_off,
                getString(R.string.state_offline_title),
                getString(R.string.state_offline_message),
                R.string.action_wifi_settings,
                ::openWifiSettings
            )
            ToolUiState.NOT_AVAILABLE -> statePanel.show(
                R.drawable.ic_pending,
                getString(R.string.state_unavailable_title),
                getString(R.string.state_unavailable_message, getString(tool.title))
            )
            ToolUiState.READY -> statePanel.hide()
        }
        onReadyChanged(state == ToolUiState.READY)
    }

    private fun openWifiSettings() = openExternal(Intent(Settings.ACTION_WIFI_SETTINGS))

    private fun showPermissionBlockedDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.permission_blocked_title)
            .setMessage(R.string.permission_blocked_message)
            .setNegativeButton(R.string.action_not_now, null)
            .setPositiveButton(R.string.action_open_settings) { _, _ ->
                openExternal(LocationPermission.appSettingsIntent(this))
            }
            .show()
    }
}
