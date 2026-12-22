package com.yourstudio.netoraanalyzer.ui.network

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.TextInputLayout
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BaseActivity
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.HistoryEntry
import com.yourstudio.netoraanalyzer.model.Utility
import com.yourstudio.netoraanalyzer.model.UtilityResult
import com.yourstudio.netoraanalyzer.ui.common.Sharing
import com.yourstudio.netoraanalyzer.ui.common.observe
import com.yourstudio.netoraanalyzer.ui.history.ReportFactory
import com.yourstudio.netoraanalyzer.ui.widget.DetailListView

/** Shared screen of the lookups: an optional target, a start button and rows of findings. */
class UtilityActivity : BaseActivity() {

    private val utility by lazy { Utility.valueOf(intent.getStringExtra(EXTRA_UTILITY)!!) }

    private val viewModel: UtilityViewModel by viewModels {
        viewModelFactory {
            initializer {
                UtilityViewModel(
                    utility,
                    Repositories.utilities(applicationContext),
                    Repositories.network(applicationContext),
                    Repositories.history(applicationContext)
                )
            }
        }
    }

    private lateinit var editTarget: EditText
    private lateinit var btnRun: Button
    private lateinit var progressBar: LinearProgressIndicator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_utility)
        setupToolbar(utility.title)
        findViewById<TextView>(R.id.txtUtilityDescription).setText(utility.description)
        editTarget = findViewById(R.id.editTarget)
        btnRun = findViewById(R.id.btnRunUtility)
        progressBar = findViewById(R.id.barUtility)
        findViewById<TextInputLayout>(R.id.editTargetLayout).apply {
            isVisible = utility != Utility.DEVICE_SCAN
            setHint(
                when (utility) {
                    Utility.IP_INFO -> R.string.utility_ip_hint
                    Utility.PORT_CHECK -> R.string.utility_device_hint
                    else -> R.string.utility_host_hint
                }
            )
        }
        editTarget.setOnEditorActionListener { _, action, _ ->
            // Enter on a hardware keyboard arrives without an action.
            val isSubmit = action == EditorInfo.IME_ACTION_DONE || action == EditorInfo.IME_NULL
            if (isSubmit) start()
            isSubmit
        }
        btnRun.setOnClickListener {
            if (viewModel.state.value is UtilityUiState.Running) viewModel.cancel() else start()
        }
        observe(viewModel.state, ::render)
    }

    override fun onStop() {
        if (!isChangingConfigurations) viewModel.interrupt()
        super.onStop()
    }

    private fun start() {
        WindowCompat.getInsetsController(window, editTarget).hide(WindowInsetsCompat.Type.ime())
        viewModel.start(editTarget.text.toString())
    }

    private fun render(state: UtilityUiState) {
        val isRunning = state is UtilityUiState.Running
        val fraction = (state as? UtilityUiState.Running)?.progress?.fraction
        btnRun.setText(if (isRunning) R.string.action_stop_test else R.string.action_run)
        editTarget.isEnabled = !isRunning
        // The bar only accepts a change of mode while hidden.
        if (progressBar.isIndeterminate != (fraction == null)) {
            progressBar.isInvisible = true
            progressBar.isIndeterminate = fraction == null
        }
        fraction?.let { progressBar.setProgressCompat((it * 100).toInt(), true) }
        progressBar.isInvisible = !isRunning

        val result = when (state) {
            is UtilityUiState.Running -> state.progress?.result
            is UtilityUiState.Finished -> state.result
            else -> null
        }
        findViewById<TextView>(R.id.txtUtilityStatus).apply {
            isVisible = state != UtilityUiState.Idle
            text = when (state) {
                UtilityUiState.Idle -> null
                is UtilityUiState.Running -> getString(R.string.utility_running)
                is UtilityUiState.Finished -> doneText(state.result)
                is UtilityUiState.Failed -> getString(state.message)
            }
        }
        findViewById<View>(R.id.cardUtility).isVisible = !result?.rows.isNullOrEmpty()
        result?.let { findViewById<DetailListView>(R.id.listUtility).submit(it.rows) }
        findViewById<View>(R.id.btnShareUtility).apply {
            isVisible = state is UtilityUiState.Finished
            setOnClickListener { if (state is UtilityUiState.Finished) share(state.result) }
        }
    }

    private fun doneText(result: UtilityResult) = if (utility == Utility.DEVICE_SCAN) {
        resources.getQuantityString(R.plurals.lan_found, result.rows.size, result.rows.size)
    } else {
        getString(R.string.utility_done)
    }

    private fun share(result: UtilityResult) {
        val report = ReportFactory(this).create(HistoryEntry.UtilityRun(0, System.currentTimeMillis(), result))
        openExternal(Sharing.text(report.title, report.asText(this)))
    }

    companion object {
        private const val EXTRA_UTILITY = "utility"

        fun intent(context: Context, utility: Utility): Intent =
            Intent(context, UtilityActivity::class.java).putExtra(EXTRA_UTILITY, utility.name)
    }
}
