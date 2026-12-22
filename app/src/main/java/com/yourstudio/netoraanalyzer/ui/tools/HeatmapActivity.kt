package com.yourstudio.netoraanalyzer.ui.tools

import android.os.Bundle
import android.view.View
import android.widget.Button
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BillingManager
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.HistoryEntry
import com.yourstudio.netoraanalyzer.model.HeatmapSummary
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.ui.common.MenuRow
import com.yourstudio.netoraanalyzer.ui.common.MenuRowAdapter
import com.yourstudio.netoraanalyzer.ui.common.observe
import com.yourstudio.netoraanalyzer.ui.history.ReportFactory
import com.yourstudio.netoraanalyzer.ui.premium.PremiumGate
import java.text.DateFormat
import java.util.Date

/** Lists saved heatmaps and starts new ones from a floor plan image. */
class HeatmapActivity : BaseToolActivity(ToolType.HEATMAP, R.layout.content_heatmap) {

    private val viewModel: HeatmapListViewModel by viewModels {
        viewModelFactory {
            initializer { HeatmapListViewModel(Repositories.heatmaps(applicationContext)) }
        }
    }

    private val adapter = MenuRowAdapter()

    /** The system picker hands over one image, so no storage permission is needed. */
    private val pickPlan = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { image ->
        val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date())
        image?.let { viewModel.create(getString(R.string.heatmap_default_name, date), it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        findViewById<RecyclerView>(R.id.rvHeatmaps).also {
            it.layoutManager = LinearLayoutManager(this)
            it.adapter = adapter
        }
        val btnNew = findViewById<Button>(R.id.btnNewHeatmap)
        btnNew.setOnClickListener {
            val existing = viewModel.projects.value?.size ?: return@setOnClickListener
            if (PremiumGate.canCreateHeatmap(existing, BillingManager.isPremium(this))) pick()
            else PremiumGate.run(this, ::pick)
        }
        observe(viewModel.isImporting) { importing ->
            btnNew.isEnabled = !importing
            btnNew.setText(if (importing) R.string.heatmap_importing else R.string.heatmap_new)
        }
        observe(viewModel.projects) { it?.let(::render) }
        observe(viewModel.created) { id ->
            if (id == null) showMessage(R.string.heatmap_import_failed)
            else startActivity(HeatmapEditorActivity.intent(this, id))
        }
    }

    private fun pick() =
        pickPlan.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    private fun render(projects: List<HeatmapSummary>) {
        findViewById<View>(R.id.txtHeatmapEmpty).isVisible = projects.isEmpty()
        findViewById<View>(R.id.txtHeatmapSection).isVisible = projects.isNotEmpty()
        val reports = ReportFactory(this)
        adapter.submit(projects.map { project ->
            val (title, subtitle) = reports.summary(HistoryEntry.Heatmap(project))
            MenuRow(R.drawable.ic_heatmap, title, subtitle) {
                startActivity(HeatmapEditorActivity.intent(this, project.id))
            }
        })
    }
}
