package com.yourstudio.netoraanalyzer.ui.history

import android.content.Context
import androidx.annotation.StringRes
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.model.BufferbloatResult
import com.yourstudio.netoraanalyzer.model.HistoryEntry
import com.yourstudio.netoraanalyzer.model.SpeedTestResult
import com.yourstudio.netoraanalyzer.model.SurveyAnalysis
import com.yourstudio.netoraanalyzer.model.SurveyMath
import com.yourstudio.netoraanalyzer.model.SurveyZone
import com.yourstudio.netoraanalyzer.model.UtilityResult
import com.yourstudio.netoraanalyzer.model.UtilityRow
import com.yourstudio.netoraanalyzer.ui.common.Format
import com.yourstudio.netoraanalyzer.ui.common.label
import java.text.DateFormat
import java.util.Date

/** What the detail screen shows and the share button sends, so both always agree. */
class Report(val title: String, val subtitle: String, val sections: List<Section>) {

    class Section(val title: String, val rows: List<UtilityRow>)

    fun asText(context: Context): String = buildString {
        appendLine(title).appendLine(subtitle)
        sections.forEach { section ->
            appendLine().appendLine(section.title)
            section.rows.forEach { (label, value) ->
                val shown = (value ?: context.getString(R.string.no_value)).replace("\n", ", ")
                appendLine(if (label.isEmpty()) shown else context.getString(R.string.detail_line, label, shown))
            }
        }
        appendLine().append(context.getString(R.string.app_name))
    }
}

class ReportFactory(private val context: Context) {

    private val dateFormat = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)

    /** Headline and second line for lists. */
    fun summary(entry: HistoryEntry): Pair<String, String> {
        val date = date(entry.timestamp)
        return when (entry) {
            is HistoryEntry.Speed -> text(
                R.string.history_speed, Format.mbps(entry.result.downloadMbps), Format.mbps(entry.result.uploadMbps)
            ) to row(text(entry.result.connection.label), date)
            is HistoryEntry.Bufferbloat ->
                text(R.string.bloat_row, entry.result.grade.name) to row(text(entry.result.connection.label), date)
            is HistoryEntry.Survey -> row(
                plural(R.plurals.survey_row, entry.summary.deadZones),
                plural(R.plurals.survey_row_weak, entry.summary.weakZones)
            ) to (entry.summary.networkName?.let { row(it, date) } ?: date)
            is HistoryEntry.Heatmap ->
                entry.summary.name to row(plural(R.plurals.heatmap_points, entry.summary.pointCount), date)
            is HistoryEntry.UtilityRun ->
                entry.result.target to row(text(entry.result.utility.title), date)
        }
    }

    fun create(entry: HistoryEntry): Report = when (entry) {
        is HistoryEntry.Speed -> report(entry, text(R.string.tool_speed_test), speedSections(entry.result))
        is HistoryEntry.Bufferbloat ->
            report(entry, text(R.string.bloat_row, entry.result.grade.name), bufferbloatSections(entry.result))
        is HistoryEntry.Survey ->
            report(entry, text(R.string.tool_dead_zone), surveySections(entry, SurveyMath.analyze(entry.samples)))
        is HistoryEntry.UtilityRun ->
            report(entry, text(entry.result.utility.title), utilitySections(entry.result))
        is HistoryEntry.Heatmap -> throw IllegalArgumentException("Opens in its editor")
    }

    private fun report(entry: HistoryEntry, title: String, sections: List<Report.Section>) =
        Report(title, date(entry.timestamp), sections)

    private fun speedSections(result: SpeedTestResult) = listOf(
        section(
            R.string.utility_results,
            text(R.string.metric_download) to text(R.string.value_mbps, Format.mbps(result.downloadMbps)),
            text(R.string.metric_upload) to text(R.string.value_mbps, Format.mbps(result.uploadMbps)),
            text(R.string.metric_ping) to text(R.string.value_ms, Format.ms(result.pingMs)),
            text(R.string.metric_jitter) to text(R.string.value_ms, Format.ms(result.jitterMs)),
            text(R.string.metric_packet_loss) to (result.packetLoss
                ?.let { text(R.string.value_percent, Format.percent(it)) }
                ?: text(R.string.value_not_supported)),
            text(R.string.net_type) to text(result.connection.label)
        )
    )

    fun bufferbloatRows(result: BufferbloatResult): List<UtilityRow> = listOf(
        text(R.string.bloat_grade_label) to result.grade.name,
        text(R.string.bloat_idle_delay) to text(R.string.value_ms, Format.ms(result.idleMs)),
        text(R.string.bloat_download_delay) to
            text(R.string.bloat_with_increase, Format.ms(result.downloadMs), Format.ms(result.downloadIncrease)),
        text(R.string.bloat_upload_delay) to
            text(R.string.bloat_with_increase, Format.ms(result.uploadMs), Format.ms(result.uploadIncrease)),
        text(R.string.metric_download) to text(R.string.value_mbps, Format.mbps(result.downloadMbps)),
        text(R.string.metric_upload) to text(R.string.value_mbps, Format.mbps(result.uploadMbps)),
        text(R.string.net_type) to text(result.connection.label)
    )

    private fun bufferbloatSections(result: BufferbloatResult) =
        listOf(Report.Section(text(R.string.utility_results), bufferbloatRows(result)))

    private fun surveySections(entry: HistoryEntry.Survey, analysis: SurveyAnalysis): List<Report.Section> {
        val overview = listOfNotNull(
            text(R.string.survey_network) to (entry.summary.networkName ?: text(R.string.link_name_hidden)),
            text(R.string.survey_duration) to Format.duration(entry.summary.durationMs),
            text(R.string.metric_average) to analysis.average?.let { text(R.string.value_dbm, it) },
            text(R.string.metric_minimum) to analysis.lowest?.let { text(R.string.value_dbm, it) },
            text(R.string.metric_maximum) to analysis.highest?.let { text(R.string.value_dbm, it) },
            if (entry.summary.isInterrupted) {
                text(R.string.survey_status) to text(R.string.survey_status_interrupted)
            } else null
        )
        val zones = analysis.zones.map(::zoneRow)
            .ifEmpty { listOf(text(R.string.utility_results) to text(R.string.survey_zones_none)) }
        val places = analysis.places.map { place ->
            place.place to listOfNotNull(
                if (place.average != null && place.lowest != null) {
                    text(R.string.survey_place_value, place.average, place.lowest)
                } else null,
                if (place.lostConnection) text(R.string.survey_place_lost) else null
            ).joinToString(", ")
        }
        return listOfNotNull(
            Report.Section(text(R.string.utility_results), overview),
            Report.Section(text(R.string.survey_zones), zones),
            if (places.isEmpty()) null else Report.Section(text(R.string.survey_places), places)
        )
    }

    private fun zoneRow(zone: SurveyZone): UtilityRow {
        val kind = text(if (zone.isDead) R.string.survey_zone_dead else R.string.survey_zone_weak)
        val where = zone.place?.let { text(R.string.survey_zone_place, kind, it) } ?: kind
        return text(R.string.survey_zone, where, Format.duration(zone.startMs), Format.duration(zone.endMs)) to
            (zone.lowest?.let { text(R.string.survey_lowest, it) } ?: text(R.string.survey_disconnected))
    }

    private fun utilitySections(result: UtilityResult) = listOf(
        section(R.string.utility_target, "" to result.target),
        Report.Section(text(R.string.utility_results), result.rows)
    )

    private fun section(@StringRes title: Int, vararg rows: UtilityRow) =
        Report.Section(text(title), rows.toList())

    private fun row(first: String, second: String) = text(R.string.history_row, first, second)

    private fun date(timestamp: Long): String = dateFormat.format(Date(timestamp))

    private fun plural(id: Int, count: Int) = context.resources.getQuantityString(id, count, count)

    private fun text(@StringRes id: Int, vararg arguments: Any) = context.getString(id, *arguments)
}
