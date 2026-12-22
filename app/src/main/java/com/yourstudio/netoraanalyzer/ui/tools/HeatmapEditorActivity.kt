package com.yourstudio.netoraanalyzer.ui.tools

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.TextView
import androidx.activity.viewModels
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BaseActivity
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.HeatmapPoint
import com.yourstudio.netoraanalyzer.model.WifiBand
import com.yourstudio.netoraanalyzer.model.WifiLink
import com.yourstudio.netoraanalyzer.ui.common.Sharing
import com.yourstudio.netoraanalyzer.ui.common.observe
import com.yourstudio.netoraanalyzer.ui.common.promptText
import com.yourstudio.netoraanalyzer.ui.premium.PremiumGate
import com.yourstudio.netoraanalyzer.ui.widget.FloorPlanView
import com.yourstudio.netoraanalyzer.ui.widget.HeatmapPainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat
import java.util.Date

/** One floor plan: tap where you stand to measure the signal there. */
class HeatmapEditorActivity : BaseActivity() {

    private val viewModel: HeatmapEditorViewModel by viewModels {
        viewModelFactory {
            initializer {
                HeatmapEditorViewModel(
                    intent.getLongExtra(EXTRA_ID, 0),
                    Repositories.heatmaps(applicationContext),
                    Repositories.wifi(applicationContext),
                    Repositories.network(applicationContext),
                    HeatmapPainter(applicationContext)::renderHeat
                )
            }
        }
    }

    private lateinit var floorPlan: FloorPlanView
    private lateinit var txtHint: TextView
    private lateinit var barMeasure: LinearProgressIndicator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_heatmap_editor)
        setupToolbar(R.string.tool_heatmap)
        floorPlan = findViewById(R.id.floorPlan)
        txtHint = findViewById(R.id.txtHeatmapHint)
        barMeasure = findViewById(R.id.barMeasure)
        barMeasure.max = HeatmapEditorViewModel.READINGS

        floorPlan.onSpotTap = viewModel::measure
        floorPlan.onPointTap = ::showPoint
        findViewById<View>(R.id.btnCancelMeasure).setOnClickListener { viewModel.cancel() }
        findViewById<ImageButton>(R.id.btnToolbarAction).apply {
            setImageResource(R.drawable.ic_more)
            contentDescription = getString(R.string.action_more)
            setOnClickListener(::showMenu)
        }
        observe(viewModel.state, ::render)
        observe(viewModel.link, ::renderLink)
        observe(viewModel.measurement, ::renderMeasurement)
        observe(viewModel.problems) {
            showMessage(
                when (it) {
                    HeatmapEditorViewModel.Problem.NOT_CONNECTED -> R.string.heatmap_connect_first
                    HeatmapEditorViewModel.Problem.WIFI_OFF -> R.string.heatmap_wifi_off
                    HeatmapEditorViewModel.Problem.INTERRUPTED -> R.string.heatmap_interrupted
                }
            )
        }
    }

    override fun onStop() {
        if (!isChangingConfigurations) viewModel.interrupt()
        super.onStop()
    }

    private fun render(state: HeatmapEditorState) {
        findViewById<View>(R.id.btnToolbarAction).isVisible = state is HeatmapEditorState.Loaded
        when (state) {
            HeatmapEditorState.Loading -> Unit
            HeatmapEditorState.Deleted -> finish()
            is HeatmapEditorState.Loaded -> {
                findViewById<TextView>(R.id.txtToolbarTitle).text = state.project.name
                floorPlan.show(state.project, state.plan, state.heat)
                renderMeasurement(viewModel.measurement.value)
            }
        }
    }

    private fun renderLink(link: WifiLink?) {
        findViewById<TextView>(R.id.txtLiveSignal).text = link?.let {
            getString(R.string.heatmap_live, it.ssid ?: getString(R.string.heatmap_current_wifi), it.rssi)
        } ?: getString(R.string.heatmap_no_wifi)
    }

    private fun renderMeasurement(measurement: SpotMeasurement?) {
        val loaded = viewModel.state.value as? HeatmapEditorState.Loaded
        floorPlan.setMarker(measurement?.x, measurement?.y)
        barMeasure.isInvisible = measurement == null
        findViewById<View>(R.id.btnCancelMeasure).isVisible = measurement != null
        barMeasure.setProgressCompat(measurement?.readings ?: 0, measurement != null)
        txtHint.text = when {
            measurement != null ->
                getString(R.string.heatmap_measuring, HeatmapEditorViewModel.READINGS - measurement.readings)
            loaded != null && loaded.plan == null -> getString(R.string.heatmap_plan_missing)
            loaded?.project?.points.isNullOrEmpty() -> getString(R.string.heatmap_hint)
            else -> getString(R.string.heatmap_hint_points)
        }
        if (measurement != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun showPoint(point: HeatmapPoint) {
        val band = point.frequency?.let(WifiBand::of)
        val details = listOfNotNull(
            point.bssid?.let { getString(R.string.detail_line, getString(R.string.link_bssid), it) },
            band?.let { getString(R.string.detail_line, getString(R.string.link_band), getString(it.label)) },
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(point.timestamp))
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(point.rssi?.let { getString(R.string.value_dbm, it) } ?: getString(R.string.heatmap_point_none))
            .setMessage(details.joinToString("\n"))
            .setNegativeButton(R.string.action_delete) { _, _ -> viewModel.deletePoint(point) }
            .setPositiveButton(R.string.action_close, null)
            .show()
    }

    private fun showMenu(anchor: View) {
        val loaded = viewModel.state.value as? HeatmapEditorState.Loaded ?: return
        val actions = listOf(
            PremiumGate.label(this, R.string.heatmap_share_image) to { PremiumGate.run(this) { shareImage(loaded) } },
            PremiumGate.label(this, R.string.action_export_csv) to { PremiumGate.run(this) { exportCsv(loaded) } },
            getString(R.string.heatmap_rename) to {
                promptText(R.string.heatmap_rename, R.string.heatmap_name, loaded.project.name, viewModel::rename)
            },
            getString(R.string.heatmap_delete) to { confirmDelete() }
        )
        PopupMenu(this, anchor).apply {
            actions.forEachIndexed { i, (title, _) -> menu.add(0, i, i, title) }
            setOnMenuItemClickListener {
                actions[it.itemId].second()
                true
            }
            show()
        }
    }

    private fun shareImage(state: HeatmapEditorState.Loaded) = share {
        val image = withContext(Dispatchers.Default) {
            HeatmapPainter(this@HeatmapEditorActivity).export(state.project, state.plan, state.heat)
        }
        Sharing.image(this, state.project.name, image)
    }

    private fun exportCsv(state: HeatmapEditorState.Loaded) = share {
        val header = listOf("x", "y", "rssi_dbm", "bssid", "frequency_mhz", "timestamp_ms")
        Sharing.csv(this, state.project.name, listOf(header) + state.project.points.map {
            listOf(it.x, it.y, it.rssi, it.bssid, it.frequency, it.timestamp)
        })
    }

    private fun share(create: suspend () -> Intent) {
        lifecycleScope.launch {
            try {
                openExternal(create())
            } catch (_: IOException) {
                showMessage(R.string.error_share)
            }
        }
    }

    private fun confirmDelete() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.heatmap_delete)
            .setMessage(R.string.heatmap_delete_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ -> viewModel.delete() }
            .show()
    }

    companion object {
        private const val EXTRA_ID = "id"

        fun intent(context: Context, projectId: Long): Intent =
            Intent(context, HeatmapEditorActivity::class.java).putExtra(EXTRA_ID, projectId)
    }
}
