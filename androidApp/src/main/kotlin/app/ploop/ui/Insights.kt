package app.ploop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.ploop.core.DayView
import app.ploop.core.hours
import app.ploop.core.trimLoad
import kotlin.math.abs
import kotlin.math.roundToInt

/** Reusable insight components: each answers one question with evidence, not decoration. */

internal data class EvidenceChip(
    val label: String,
    val value: String,
    val comparison: String,
    val tone: EvidenceTone = EvidenceTone.Neutral,
)

internal enum class EvidenceTone { Neutral, Positive, Caution, Concern }

internal enum class TodayLayout { TakeawayFirst, PillarsFirst }

internal enum class BannerKind { Sample, Syncing, Stale, Empty, Baseline, Partial, Incomplete }

@Composable
internal fun DailyTakeaway(
    headline: String,
    action: String?,
    evidence: List<EvidenceChip>,
    caveat: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = PloopPalette.colors
    val base = Modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .background(colors.surface)
        .then(
            if (onClick != null) {
                Modifier
                    .clickable(role = Role.Button, onClick = onClick)
                    .semantics {
                        contentDescription = listOfNotNull(headline, action, evidence.joinToString { "${it.label} ${it.value}" }).joinToString(". ")
                    }
            } else {
                Modifier
            },
        )
        .padding(horizontal = 16.dp, vertical = 14.dp)
    Column(base) {
        Text(headline, style = MaterialTheme.typography.titleLarge, color = colors.text)
        if (evidence.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            evidence.forEachIndexed { index, chip ->
                BaselineComparison(
                    name = chip.label,
                    value = chip.value,
                    comparison = chip.comparison,
                    tone = chip.tone,
                )
                if (index != evidence.lastIndex) Hairline(Modifier.padding(vertical = 2.dp))
            }
        }
        action?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.text,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        caveat?.takeIf { it.isNotBlank() }?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
internal fun ContextualRecommendation(text: String, caveat: String? = null) {
    val colors = PloopPalette.colors
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = colors.text)
        caveat?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
internal fun BaselineComparison(
    name: String,
    value: String,
    comparison: String,
    tone: EvidenceTone = EvidenceTone.Neutral,
) {
    val colors = PloopPalette.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .semantics { contentDescription = "$name $value, $comparison" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, modifier = Modifier.weight(1.1f), style = MaterialTheme.typography.bodyLarge, color = colors.muted)
        Text(value, style = MaterialTheme.typography.titleMedium, color = colors.text)
        Spacer(Modifier.width(12.dp))
        Text(
            comparison,
            style = MaterialTheme.typography.bodyMedium,
            color = toneColor(tone),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun MetricContributorRow(
    name: String,
    value: String,
    comparison: String,
    contribution: String? = null,
    tone: EvidenceTone = EvidenceTone.Neutral,
    onClick: (() -> Unit)? = null,
) {
    MetricRow(
        name = name,
        value = value,
        comparison = comparison,
        comparisonColor = toneColor(tone),
        detail = contribution,
        onClick = onClick,
    )
}

@Composable
internal fun GoalProgress(
    label: String,
    actualLabel: String,
    targetLabel: String,
    fraction: Float,
    detail: String? = null,
    barColor: Color = PloopPalette.colors.sleep,
    onClick: (() -> Unit)? = null,
) {
    val colors = PloopPalette.colors
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics { contentDescription = "$label $actualLabel of $targetLabel" },
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = colors.muted)
        Text(
            "$actualLabel of $targetLabel",
            style = MaterialTheme.typography.titleMedium,
            color = colors.text,
            modifier = Modifier.padding(top = 4.dp),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .height(6.dp)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(colors.divider),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(6.dp)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(barColor),
            )
        }
        detail?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
internal fun ChangeOverTime(
    label: String,
    current: String,
    delta: String,
    tone: EvidenceTone = EvidenceTone.Neutral,
    coverage: String? = null,
) {
    val colors = PloopPalette.colors
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = colors.muted)
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(current, style = MaterialTheme.typography.headlineMedium, color = colors.text)
            Spacer(Modifier.width(10.dp))
            Text(delta, style = MaterialTheme.typography.bodyLarge, color = toneColor(tone), modifier = Modifier.padding(bottom = 4.dp))
        }
        coverage?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
internal fun ExpandableEvidence(
    title: String,
    summary: String? = null,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = PloopPalette.colors
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics { contentDescription = if (expanded) "Hide $title" else "Show $title" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.text)
                summary?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Text(if (expanded) "Hide" else "Show", style = MaterialTheme.typography.labelLarge, color = colors.muted)
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(Modifier.fillMaxWidth().padding(bottom = 4.dp), content = content)
        }
    }
}

@Composable
internal fun StateBanner(
    kind: BannerKind,
    title: String,
    body: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = PloopPalette.colors
    val accent = when (kind) {
        BannerKind.Sample, BannerKind.Stale, BannerKind.Baseline, BannerKind.Partial, BannerKind.Incomplete -> colors.caution
        BannerKind.Syncing, BannerKind.Empty -> colors.muted
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(colors.surface)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { contentDescription = listOfNotNull(title, body).joinToString(". ") },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(MaterialTheme.shapes.extraSmall).background(accent))
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.text)
        }
        body?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = 6.dp))
        }
        if (actionLabel != null && onAction != null) {
            Text(
                actionLabel,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.text,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
internal fun CompactPillar(
    value: String,
    name: String,
    caption: String,
    ring: Color,
    fraction: Float,
    captionColor: Color = PloopPalette.colors.muted,
    onClick: () -> Unit,
) {
    val colors = PloopPalette.colors
    val sweep = fraction.coerceIn(0f, 1f) * 360f
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(104.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$name $value, $caption" },
    ) {
        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(72.dp)) {
                val stroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                val inset = 3.dp.toPx()
                val arc = Size(size.width - inset * 2, size.height - inset * 2)
                drawArc(colors.divider, 0f, 360f, false, Offset(inset, inset), arc, style = stroke)
                if (sweep > 0f) {
                    drawArc(ring, -90f, sweep, false, Offset(inset, inset), arc, style = stroke)
                }
            }
            Text(value, style = MaterialTheme.typography.titleLarge, color = colors.text)
        }
        Text(name, style = MaterialTheme.typography.labelLarge, color = colors.muted, modifier = Modifier.padding(top = 6.dp))
        Text(caption, style = MaterialTheme.typography.bodyMedium, color = captionColor)
    }
}

@Composable
private fun toneColor(tone: EvidenceTone): Color = when (tone) {
    EvidenceTone.Positive -> PloopPalette.colors.positive
    EvidenceTone.Caution -> PloopPalette.colors.caution
    EvidenceTone.Concern -> PloopPalette.colors.concern
    EvidenceTone.Neutral -> PloopPalette.colors.muted
}

internal fun toneFromEffect(effect: String): EvidenceTone = when (effect) {
    "Helping" -> EvidenceTone.Positive
    "Lower" -> EvidenceTone.Concern
    else -> EvidenceTone.Neutral
}

internal fun toneFromLoad(label: String): EvidenceTone = when (label) {
    "Light" -> EvidenceTone.Positive
    "High" -> EvidenceTone.Caution
    "Very high" -> EvidenceTone.Concern
    else -> EvidenceTone.Neutral
}

/** Strongest same-day measurements that support the daily takeaway — no invented links. */
internal fun takeawayEvidence(day: DayView): List<EvidenceChip> {
    val chips = mutableListOf<EvidenceChip>()
    val hrv = day.baseline.hrv
    val hrvDelta = day.baseline.hrvDelta
    if (hrv != null && hrvDelta != null) {
        val effect = day.recovery.components.firstOrNull { it.key == "hrv" }?.effect ?: "Usual"
        chips += EvidenceChip(
            label = "HRV",
            value = hrv,
            comparison = baselinePhrase(hrvDelta, day.baseline.hrvDeltaPct),
            tone = toneFromEffect(effect),
        )
    }
    val rhr = day.baseline.rhr
    val rhrDelta = day.baseline.rhrDelta
    if (rhr != null && rhrDelta != null) {
        val effect = day.recovery.components.firstOrNull { it.key == "rhr" }?.effect ?: "Usual"
        chips += EvidenceChip(
            label = "Resting HR",
            value = rhr,
            comparison = baselinePhrase(rhrDelta, day.baseline.rhrDeltaPct),
            tone = toneFromEffect(effect),
        )
    }
    val asleep = day.rest.asleepMinutes
    val goal = day.rest.goalMinutes
    if (asleep != null && goal != null) {
        val diff = (goal - asleep).roundToInt()
        val comparison = when {
            diff > 0 -> "$diff min below target"
            diff < 0 -> "${abs(diff)} min above target"
            else -> "On target"
        }
        chips += EvidenceChip(
            label = "Sleep",
            value = hours(asleep),
            comparison = comparison,
            tone = when {
                diff > 30 -> EvidenceTone.Caution
                diff < -30 -> EvidenceTone.Positive
                else -> EvidenceTone.Neutral
            },
        )
    }
    day.load.value?.let { load ->
        chips += EvidenceChip(
            label = "Load",
            value = "${trimLoad(load)}/10",
            comparison = day.load.label,
            tone = toneFromLoad(day.load.label),
        )
    }
    return chips.take(4)
}

private fun baselinePhrase(deltaLabel: String, pct: Int?): String {
    if (pct == null) return deltaLabel
    return when {
        pct > 0 -> "$deltaLabel vs baseline"
        pct < 0 -> "$deltaLabel vs baseline"
        else -> "In line with baseline"
    }
}

internal data class TrendInsight(
    val latestLabel: String,
    val changeLabel: String,
    val changeTone: EvidenceTone,
    val coverageLabel: String,
    val observation: String,
)

internal fun buildTrendInsight(
    metricName: String,
    points: List<TrendPoint>,
    range: Int,
    format: (Float) -> String,
    unitHint: String,
): TrendInsight {
    val values = points.mapNotNull { it.value }
    val covered = values.size
    val total = points.size
    val latest = points.lastOrNull { it.value != null }?.value
    val half = (total / 2).coerceAtLeast(1)
    val recent = points.takeLast(half).mapNotNull { it.value }
    val prior = points.dropLast(half).mapNotNull { it.value }
    val recentAvg = recent.takeIf { it.isNotEmpty() }?.average()?.toFloat()
    val priorAvg = prior.takeIf { it.isNotEmpty() }?.average()?.toFloat()
    val risingIsLoad = metricName.equals("Load", ignoreCase = true)
    val (changeLabel, tone) = when {
        recentAvg == null || priorAvg == null -> "Need more days to compare periods" to EvidenceTone.Neutral
        abs(recentAvg - priorAvg) < 0.05f * ((priorAvg.takeIf { abs(it) > 0.01f }) ?: 1f) ->
            "Similar to earlier in this window" to EvidenceTone.Neutral
        recentAvg > priorAvg -> {
            val delta = recentAvg - priorAvg
            "Up ${format(delta)} vs earlier half" to if (risingIsLoad) EvidenceTone.Caution else EvidenceTone.Positive
        }
        else -> {
            val delta = priorAvg - recentAvg
            "Down ${format(delta)} vs earlier half" to if (risingIsLoad) EvidenceTone.Positive else EvidenceTone.Neutral
        }
    }
    val coverage = when {
        total == 0 -> "No days in this range"
        covered == total -> "$covered of $covered days have $metricName"
        else -> "$covered of $total days have $metricName · ${total - covered} missing"
    }
    // Honest average: only over days with values, never claim a full N-day average when sparse.
    val avgNote = if (covered == 0) {
        "No $metricName values in this window."
    } else if (covered < total) {
        "Average ${format(values.average().toFloat())} across $covered days with data (not a full $range-day average)."
    } else {
        "Average ${format(values.average().toFloat())} over $covered days."
    }
    val latestNote = latest?.let { "Latest ${format(it)}$unitHint." } ?: "Latest value missing."
    return TrendInsight(
        latestLabel = latest?.let(format) ?: "—",
        changeLabel = changeLabel,
        changeTone = tone,
        coverageLabel = coverage,
        observation = "$latestNote $avgNote",
    )
}
