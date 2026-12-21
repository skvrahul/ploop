package app.ploop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ploop.core.AppState
import app.ploop.core.trimLoad
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class TrendMetric { Recovery, Sleep, Load }

@Composable
internal fun TrendsScreen(state: AppState, open: (String) -> Unit) {
    var metricName by rememberSaveable { mutableStateOf(TrendMetric.Recovery.name) }
    val metric = TrendMetric.entries.firstOrNull { it.name == metricName } ?: TrendMetric.Recovery
    var range by rememberSaveable { mutableStateOf(30) }
    val colors = PloopPalette.colors
    val shown = state.days.takeLast(range)
    ScreenColumn {
        PloopLockup(height = 22.dp)
        Text("Trends", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
        if (state.usingSample) {
            Spacer(Modifier.height(8.dp))
            StateBanner(kind = BannerKind.Sample, title = "Sample data", body = "Synthetic nights for preview — not from a Loop.")
        }
        if (state.days.isEmpty()) {
            Spacer(Modifier.height(12.dp))
            StateBanner(
                kind = BannerKind.Empty,
                title = "No history yet",
                body = "Trends appear after a night is on file.",
            )
            return@ScreenColumn
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            TrendMetric.entries.forEach { item ->
                SegmentChoice(
                    label = item.name,
                    selected = metric == item,
                    color = when (item) {
                        TrendMetric.Recovery -> colors.text
                        TrendMetric.Sleep -> colors.sleep
                        TrendMetric.Load -> colors.load
                    },
                    onClick = { metricName = item.name },
                )
            }
        }
        Row {
            listOf(7, 30, 90).forEach { days ->
                SegmentChoice(
                    label = "$days days",
                    selected = range == days,
                    onClick = { range = days },
                )
            }
        }
        val points = shown.map { day ->
            TrendPoint(
                day.date,
                when (metric) {
                    TrendMetric.Recovery -> day.recovery.value?.toFloat()
                    TrendMetric.Sleep -> day.rest.score?.toFloat()
                    TrendMetric.Load -> day.load.value?.toFloat()
                },
            )
        }
        val format: (Float) -> String = if (metric == TrendMetric.Load) {
            { trimLoad(it.toDouble()) }
        } else {
            { it.roundToInt().toString() }
        }
        val unitHint = when (metric) {
            TrendMetric.Recovery -> "/100"
            TrendMetric.Sleep -> "/100 sleep score"
            TrendMetric.Load -> "/10"
        }
        val insight = buildTrendInsight(metric.name, points, range, format, unitHint)
        val line = when (metric) {
            TrendMetric.Recovery -> colors.text
            TrendMetric.Sleep -> colors.sleep
            TrendMetric.Load -> colors.load
        }
        val domain = if (metric == TrendMetric.Load) 0f..10f else 0f..100f

        Spacer(Modifier.height(8.dp))
        ChangeOverTime(
            label = when (metric) {
                TrendMetric.Recovery -> "Recovery"
                TrendMetric.Sleep -> "Sleep score"
                TrendMetric.Load -> "Load"
            },
            current = insight.latestLabel,
            delta = insight.changeLabel,
            tone = insight.changeTone,
            coverage = insight.coverageLabel,
        )
        Text(
            insight.observation,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            modifier = Modifier.padding(top = 10.dp),
        )
        Spacer(Modifier.height(12.dp))
        TrendBlock(
            summary = "",
            note = if (hasPersonalBand(points)) {
                "Shaded band = middle half of plotted values · tap a point for that day"
            } else {
                "Need more days for a personal range · tap a point for that day"
            },
            points = points,
            domain = domain,
            line = line,
            description = "${metric.name} chart. ${insight.observation}",
            onSelect = open,
        )
        val scaleNote = when (metric) {
            TrendMetric.Recovery -> "Recovery 0–100"
            TrendMetric.Sleep -> "Sleep score 0–100 · not % of need"
            TrendMetric.Load -> "Load 0–10 · high is effort, not danger"
        }
        Text(scaleNote, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = 4.dp))

        ExpandableEvidence(
            title = "Daily breakdown",
            summary = "${shown.size} days · expand for Recovery, Sleep, Load",
            initiallyExpanded = false,
        ) {
            Hairline(Modifier.padding(bottom = 4.dp))
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                Text("Day", modifier = Modifier.weight(1.1f), style = MaterialTheme.typography.labelMedium, color = colors.muted)
                Text("Rec", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = colors.text)
                Text("Sleep", modifier = Modifier.weight(0.8f), style = MaterialTheme.typography.labelMedium, color = colors.sleep)
                Text("Load", modifier = Modifier.weight(0.7f), style = MaterialTheme.typography.labelMedium, color = colors.load)
            }
            shown.reversed().forEach { day ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { open(day.date) }
                        .semantics {
                            contentDescription = "${prettyDate(day.date)}, recovery ${day.recovery.value ?: "missing"}, sleep score ${day.rest.score ?: "missing"}, load ${day.load.value?.let(::trimLoad) ?: "missing"}"
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(shortDate(day.date), modifier = Modifier.weight(1.1f), style = MaterialTheme.typography.bodyLarge)
                    Text(day.recovery.value?.toString() ?: "—", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(day.rest.score?.toString() ?: "—", modifier = Modifier.weight(0.8f), style = MaterialTheme.typography.bodyLarge)
                    Text(day.load.value?.let(::trimLoad) ?: "—", modifier = Modifier.weight(0.7f), style = MaterialTheme.typography.titleMedium)
                }
                Hairline()
            }
        }

        if (state.correlations.isNotEmpty()) {
            ExpandableEvidence(
                title = "Journal associations",
                summary = "Tagged nights vs other nights — association, not cause",
            ) {
                state.correlations.forEach { link ->
                    val direction = if (link.deltaMinutes < 0) "shorter" else "longer"
                    Text(
                        "On ${link.taggedN} nights tagged ${link.label}, sleep averaged ${abs(link.deltaMinutes)} min $direction than other nights.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
