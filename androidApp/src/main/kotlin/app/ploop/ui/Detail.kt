package app.ploop.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.ploop.PloopViewModel
import app.ploop.core.Algorithms
import app.ploop.core.DayView
import app.ploop.core.Profile
import app.ploop.core.hours
import app.ploop.core.trimLoad
import kotlin.math.roundToInt

@Composable
internal fun DetailScreen(
    panel: Panel,
    day: DayView,
    days: List<DayView>,
    latest: Boolean,
    usingSample: Boolean,
    profile: Profile,
    model: PloopViewModel,
    back: () -> Unit,
    onSelectDate: (String) -> Unit,
    onOpenSession: (String) -> Unit,
) {
    var showMethod by rememberSaveable { mutableStateOf(false) }
    var range by rememberSaveable { mutableStateOf(7) }
    ScreenColumn {
        TextButton(onClick = back, modifier = Modifier.heightIn(min = 48.dp)) { Text("Back") }
        if (usingSample) {
            StateBanner(kind = BannerKind.Sample, title = "Sample data", body = "Not from a Loop.")
            Spacer(Modifier.height(8.dp))
        }
        Text(if (latest) "Today" else "That day", style = MaterialTheme.typography.labelLarge, color = PloopPalette.colors.muted)
        Text(prettyDate(day.date), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        when (panel) {
            Panel.Recovery -> RecoveryDetail(day, days, latest, range, { range = it }, onSelectDate)
            Panel.Sleep -> SleepDetail(day, days, profile, model, range, { range = it }, onSelectDate)
            Panel.Load -> LoadDetail(day, days, latest, range, { range = it }, onSelectDate, onOpenSession)
        }
        Spacer(Modifier.height(12.dp))
        ExpandableEvidence(
            title = "How this is calculated",
            summary = "Inputs, assumptions, formula, version",
        ) {
            val sheet = methodSheet(panel, day)
            Text(sheet.title, style = MaterialTheme.typography.titleMedium)
            sheet.inputs.forEach {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = PloopPalette.colors.muted, modifier = Modifier.padding(top = 6.dp))
            }
            OutlinedButton(onClick = { showMethod = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 12.dp)) {
                Text("Open full method sheet")
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    if (showMethod) {
        val sheet = methodSheet(panel, day)
        MethodDialog(
            title = sheet.title,
            inputs = sheet.inputs,
            assumptions = sheet.assumptions,
            formula = sheet.formula,
            source = sheet.source,
            version = sheet.version,
            onDismiss = { showMethod = false },
        )
    }
}

@Composable
private fun RecoveryDetail(
    day: DayView,
    days: List<DayView>,
    latest: Boolean,
    range: Int,
    setRange: (Int) -> Unit,
    onSelectDate: (String) -> Unit,
) {
    val colors = PloopPalette.colors
    val statusLabel = when (day.recovery.status) {
        "score" -> day.recovery.label
        "building" -> "Building"
        else -> ""
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(
            day.recovery.value?.toString() ?: "—",
            style = MaterialTheme.typography.displayLarge,
            color = colors.text,
        )
        if (day.recovery.value != null) {
            Text(
                " /100",
                style = MaterialTheme.typography.titleMedium,
                color = colors.muted,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
    }
    Text(
        when (day.recovery.status) {
            "score" -> "${day.recovery.label} recovery"
            "building" -> "Baseline still forming"
            else -> "No recovery score"
        },
        style = MaterialTheme.typography.titleLarge,
        color = recoveryStatusColor(statusLabel),
        modifier = Modifier.padding(top = 4.dp),
    )
    val lead = recoveryLead(day, latest)
    if (lead.isNotBlank()) {
        Text(lead, style = MaterialTheme.typography.bodyLarge, color = colors.muted, modifier = Modifier.padding(top = 10.dp))
    }
    if (day.recovery.status == "building") {
        Spacer(Modifier.height(10.dp))
        StateBanner(
            kind = BannerKind.Baseline,
            title = "Baseline still forming",
            body = "${day.recovery.nightsOnFile} of 3 valid nights · score withheld until then",
        )
    } else {
        Text(
            if (day.baseline.comparedNights >= 3) {
                "Baseline from ${day.baseline.comparedNights} earlier nights · ${day.recovery.nightsOnFile} nights on file"
            } else {
                "${day.recovery.nightsOnFile} of 3 valid nights · score withheld until then"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    SectionLabel("Drivers")
    day.recovery.components.forEachIndexed { index, part ->
        val context = listOf(part.range, part.lookback).filter { it.isNotBlank() }.joinToString(" · ")
        MetricContributorRow(
            name = part.label,
            value = part.display,
            comparison = if (part.effect == "Missing") "Missing" else part.effect,
            contribution = context.ifBlank { null },
            tone = toneFromEffect(part.effect),
        )
        if (index != day.recovery.components.lastIndex) Hairline()
    }
    day.recovery.respirationNote?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = 12.dp))
    }
    DetailTrend(
        title = "Recovery",
        points = window(days, day.date, range).map { TrendPoint(it.date, it.recovery.value?.toFloat()) },
        domain = 0f..100f,
        line = colors.text,
        range = range,
        setRange = setRange,
        format = { it.roundToInt().toString() },
        onSelectDate = onSelectDate,
    )
}

@Composable
private fun SleepDetail(
    day: DayView,
    days: List<DayView>,
    profile: Profile,
    model: PloopViewModel,
    range: Int,
    setRange: (Int) -> Unit,
    onSelectDate: (String) -> Unit,
) {
    val colors = PloopPalette.colors
    val asleep = day.rest.asleepMinutes
    val goal = day.rest.goalMinutes
    Text(asleep?.let(::hours) ?: "—", style = MaterialTheme.typography.displayLarge)
    Text(
        day.rest.summary.ifBlank { "No sleep recorded for this day." },
        style = MaterialTheme.typography.bodyLarge,
        color = colors.muted,
        modifier = Modifier.padding(top = 6.dp),
    )
    if (asleep != null && goal != null) {
        val fraction = (asleep / goal).toFloat().coerceIn(0f, 1f)
        val diff = (goal - asleep).roundToInt()
        val detail = when {
            diff > 0 -> "$diff min below target · Sleep score ${day.rest.score ?: "—"}/100 is separate"
            diff < 0 -> "${kotlin.math.abs(diff)} min above target · Sleep score ${day.rest.score ?: "—"}/100 is separate"
            else -> "On target · Sleep score ${day.rest.score ?: "—"}/100 is separate"
        }
        Spacer(Modifier.height(14.dp))
        GoalProgress(
            label = "Sleep target",
            actualLabel = hours(asleep),
            targetLabel = if ((goal.roundToInt() % 60) == 0) "${goal.roundToInt() / 60}h" else hours(goal),
            fraction = fraction,
            detail = detail,
        )
    } else {
        Spacer(Modifier.height(12.dp))
        Text("Sleep score", style = MaterialTheme.typography.labelLarge, color = colors.sleep)
        Text(
            day.rest.score?.let { "$it / 100" } ?: "—",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            "Weighted score, separate from target completion",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
    day.rest.efficiency?.let {
        Text("Efficiency ${it.roundToInt()}%", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 10.dp))
    }
    day.rest.regularityNote?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = 4.dp))
    }
    day.rest.stageNote?.let {
        Spacer(Modifier.height(10.dp))
        StateBanner(kind = BannerKind.Partial, title = "Stage data needs review", body = it)
    }
    if (day.phases.isNotEmpty() && day.inBedSeconds > 0) {
        SectionLabel("Stages")
        QuietCard {
            HypnogramChart(day)
            day.rest.stages.forEach { stage ->
                Text(
                    "${stage.label} ${stage.minutes.roundToInt()} min",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Text(
                "Stages are the Polar device algorithm.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
    SectionLabel("Target")
    SleepTargetEditor(day, profile, model)
    val efficiency = day.rest.efficiency
    if (asleep != null && goal != null && efficiency != null && efficiency >= 50.0) {
        val inBed = goal / (efficiency / 100.0)
        Text(
            "At this night's ${efficiency.roundToInt()}% efficiency, about ${hours(inBed)} in bed would cover ${hours(goal)}. That is arithmetic from this night, not a bedtime.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    DetailTrend(
        title = "Sleep score",
        points = window(days, day.date, range).map { TrendPoint(it.date, it.rest.score?.toFloat()) },
        domain = 0f..100f,
        line = colors.sleep,
        range = range,
        setRange = setRange,
        format = { it.roundToInt().toString() },
        onSelectDate = onSelectDate,
    )
}

@Composable
private fun SleepTargetEditor(day: DayView, profile: Profile, model: PloopViewModel) {
    var text by remember(day.date, profile.sleepGoalMinutes) {
        mutableStateOf(profile.sleepGoalMinutes?.let { (it / 60.0).toString() }.orEmpty())
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text("Sleep target, hours") },
        placeholder = { Text("8") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
    Text(
        if (day.rest.goalAssumed) {
            "8h is a stand-in until you save a target. It is not a measured sleep need."
        } else {
            "Saved on this phone."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = PloopPalette.colors.muted,
        modifier = Modifier.padding(top = 8.dp),
    )
    Button(
        onClick = {
            val hours = text.toDoubleOrNull() ?: return@Button
            model.saveProfile(profile.copy(sleepGoalMinutes = (hours * 60.0).roundToInt().coerceIn(300, 660)))
        },
        modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp),
    ) { Text("Save target") }
}

@Composable
private fun LoadDetail(
    day: DayView,
    days: List<DayView>,
    latest: Boolean,
    range: Int,
    setRange: (Int) -> Unit,
    onSelectDate: (String) -> Unit,
    onOpenSession: (String) -> Unit,
) {
    val colors = PloopPalette.colors
    val load = day.load
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(load.value?.let(::trimLoad) ?: "—", style = MaterialTheme.typography.displayLarge, color = colors.text)
        if (load.value != null) {
            Text(
                " /10",
                style = MaterialTheme.typography.titleMedium,
                color = colors.muted,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
    }
    Text(
        if (load.value != null) "${load.label} cardiovascular load" else load.label,
        style = MaterialTheme.typography.titleLarge,
        color = if (load.value != null) loadStatusColor(load.label) else colors.muted,
        modifier = Modifier.padding(top = 4.dp),
    )
    Text(
        if (latest) "So far today" else "Completed that day",
        style = MaterialTheme.typography.bodyMedium,
        color = colors.muted,
        modifier = Modifier.padding(top = 4.dp),
    )
    Text(
        "Cardiovascular load · not readiness or muscular effort",
        style = MaterialTheme.typography.bodyMedium,
        color = colors.muted,
        modifier = Modifier.padding(top = 8.dp),
    )
    if (load.method == "activity_proxy") {
        Spacer(Modifier.height(10.dp))
        StateBanner(
            kind = BannerKind.Partial,
            title = "Estimated load",
            body = "Heart-rate samples were missing, so this uses steps and device calories. It is not TRIMP.",
        )
    }
    if (load.maxHrAssumed || load.restHrAssumed || load.sexAssumed) {
        Text(
            buildString {
                append("Load based on estimated settings. ")
                val parts = mutableListOf<String>()
                if (load.maxHrAssumed) parts += "max HR ${load.maxHrUsed}"
                if (load.restHrAssumed) parts += "resting HR ${load.restHrUsed}"
                if (load.sexAssumed) parts += "male TRIMP coefficient"
                append(parts.joinToString(", "))
                append(".")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
    SectionLabel("Evidence")
    if (load.method == "activity_proxy") {
        EvidenceRow("TRIMP", "Not used")
        Hairline()
    } else {
        load.trimp?.let {
            EvidenceRow("TRIMP", it.roundToInt().toString())
            Hairline()
        }
    }
    load.activeMinutes?.let {
        EvidenceRow("Active time", hours(it))
        Hairline()
    }
    load.steps?.let {
        EvidenceRow("Steps", it.toString())
        Hairline()
    }
    load.activeCalories?.let {
        EvidenceRow("Active calories", "$it · device estimate")
        Hairline()
    }
    load.bmrCalories?.let {
        EvidenceRow("BMR calories", "$it · device estimate")
    }
    if (load.trimp == null && load.steps == null && load.activeCalories == null && load.method != "activity_proxy") {
        Text(load.methodNote, color = colors.muted)
    }
    if (load.hrSamples.isNotEmpty()) {
        SectionLabel("Heart rate")
        QuietCard {
            HeartChart(load.hrSamples, load.hrCoveredMinutes, load.maxHrUsed)
            load.hrCoveredMinutes?.let {
                Text(
                    "Samples cover $it min. Breaks in the line are gaps longer than 10 min.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
    if (load.zones.isNotEmpty()) {
        SectionLabel("Zones")
        QuietCard {
            Text(
                if (load.maxHrAssumed) {
                    "Estimated zones. Max heart rate ${load.maxHrUsed} is a stand-in, so these bands are estimates."
                } else {
                    "Zones are a percent of max heart rate ${load.maxHrUsed}."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            load.zones.forEach { zone ->
                Text("${zone.label} · ${zone.minutes} min", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
    if (load.workouts.isNotEmpty()) {
        SectionLabel("Sessions")
        load.workouts.forEach { workout ->
            MetricRow(
                name = listOfNotNull(workout.time, workout.title).joinToString(" · "),
                value = "${workout.minutes} min",
                comparison = workout.dayLoadSharePct?.let { "$it% of today's load" }
                    ?: if (workout.hasHeartRate) "" else "No heart rate",
                onClick = { onOpenSession(workout.id) },
            )
        }
    }
    DetailTrend(
        title = "Load",
        points = window(days, day.date, range).map { TrendPoint(it.date, it.load.value?.toFloat()) },
        domain = 0f..10f,
        line = colors.load,
        range = range,
        setRange = setRange,
        format = { trimLoad(it.toDouble()) },
        onSelectDate = onSelectDate,
    )
}

@Composable
private fun EvidenceRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(vertical = 6.dp)) {
        Text(label, modifier = Modifier.weight(1f), color = PloopPalette.colors.muted)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun DetailTrend(
    title: String,
    points: List<TrendPoint>,
    domain: ClosedFloatingPointRange<Float>,
    line: androidx.compose.ui.graphics.Color,
    range: Int,
    setRange: (Int) -> Unit,
    format: (Float) -> String,
    onSelectDate: (String) -> Unit,
) {
    SectionLabel("Trend")
    Row {
        listOf(7, 30).forEach { days ->
            SegmentChoice(
                label = "$days days",
                selected = range == days,
                onClick = { setRange(days) },
            )
        }
    }
    val nums = points.mapNotNull { it.value }
    val latestValue = points.lastOrNull { it.value != null }?.value
    val average = nums.takeIf { it.isNotEmpty() }?.average()?.toFloat()
    TrendBlock(
        summary = "Latest ${latestValue?.let(format) ?: "—"} · $range-day avg ${average?.let(format) ?: "—"}",
        note = if (hasPersonalBand(points)) {
            "Band = middle half of this range · ${nums.size}/${points.size} days"
        } else {
            "Need more days for a personal range · ${nums.size}/${points.size} days"
        },
        points = points,
        domain = domain,
        line = line,
        description = "$title from ${points.firstOrNull()?.date ?: ""} to ${points.lastOrNull()?.date ?: ""}. Latest ${latestValue?.let(format) ?: "missing"}.",
        onSelect = onSelectDate,
    )
}

private fun window(days: List<DayView>, date: String, range: Int): List<DayView> {
    val index = days.indexOfFirst { it.date == date }
    if (index < 0) return days.takeLast(range)
    return days.take(index + 1).takeLast(range)
}

private fun recoveryLead(day: DayView, latest: Boolean): String {
    val hrv = day.baseline.hrvDeltaPct
    val rhr = day.baseline.rhrDeltaPct
    val verb = if (latest) "is" else "was"
    val parts = mutableListOf<String>()
    if (hrv != null) {
        parts += if (hrv == 0) "HRV $verb in line with your recent baseline." else "HRV $verb ${kotlin.math.abs(hrv)}% ${if (hrv > 0) "above" else "below"} your recent baseline."
    }
    if (rhr != null) {
        val where = if (parts.isEmpty()) "your recent baseline" else "it"
        parts += if (rhr == 0) "Resting HR $verb in line with $where." else "Resting HR $verb ${kotlin.math.abs(rhr)}% ${if (rhr > 0) "above" else "below"} $where."
    }
    return parts.joinToString(" ")
}

private data class MethodSheet(
    val title: String,
    val inputs: List<String>,
    val assumptions: List<String>,
    val formula: String,
    val source: String,
    val version: String,
)

private fun methodSheet(panel: Panel, day: DayView): MethodSheet = when (panel) {
    Panel.Recovery -> MethodSheet(
        title = "Recovery",
        inputs = buildList {
            add("${day.recovery.nightsOnFile} valid nights on file.")
            add(day.baseline.note)
            day.recovery.confidenceLabel?.let { add("Confidence band: ${confidenceBand(it)}. This describes how long the baseline is, not how you should train.") }
            day.recovery.components.forEach { part ->
                add(listOf(part.label, part.display, part.effect, part.lookback, part.range).filter { it.isNotBlank() }.joinToString(" · "))
            }
            day.recovery.respirationNote?.let { add(it) }
        },
        assumptions = Algorithms.RECOVERY_ASSUMPTIONS,
        formula = buildString {
            append(day.recovery.formula)
            if (day.recovery.expression.isNotBlank()) {
                append("\n\nThis night:\n")
                append(day.recovery.expression)
            }
        },
        source = Algorithms.RECOVERY_SOURCE,
        version = "${Algorithms.RECOVERY_ID} ${Algorithms.RECOVERY_VERSION}",
    )
    Panel.Sleep -> MethodSheet(
        title = "Sleep score",
        inputs = buildList {
            day.rest.asleepMinutes?.let { add("Asleep ${hours(it)}") }
            day.rest.inBedMinutes?.let { add("In bed ${hours(it)}") }
            day.rest.efficiency?.let { add("Efficiency ${it.roundToInt()}%") }
            day.rest.goalMinutes?.let { add("Target ${hours(it)}${if (day.rest.goalAssumed) ", stand-in" else ""}") }
            add(day.rest.regularityNote ?: "Bedtime regularity needs 3 earlier nights.")
            add("Sleep score ${day.rest.score ?: "—"} / 100. Weighted score, not a percent of sleep need.")
        },
        assumptions = Algorithms.REST_ASSUMPTIONS + if (day.rest.goalAssumed) {
            "This night uses an 8h stand-in target."
        } else {
            "This night uses your saved sleep target."
        },
        formula = day.rest.formula,
        source = Algorithms.REST_SOURCE,
        version = "${Algorithms.REST_ID} ${Algorithms.REST_VERSION}, shown as Sleep score",
    )
    Panel.Load -> MethodSheet(
        title = "Load",
        inputs = buildList {
            add(day.load.methodNote)
            if (day.load.method == "activity_proxy") add("TRIMP was not used.")
            day.load.trimp?.let { add("TRIMP ${it.roundToInt()}") }
            day.load.steps?.let { add("${it} steps") }
            day.load.activeCalories?.let { add("$it active calories, device estimate") }
            day.load.hrCoveredMinutes?.let { add("Heart-rate coverage $it min") }
            day.load.maxHrUsed?.let { add("Max heart rate $it${if (day.load.maxHrAssumed) ", estimate" else ""}") }
            day.load.restHrUsed?.let { add("Resting heart rate $it${if (day.load.restHrAssumed) ", estimate" else ""}") }
        },
        assumptions = day.load.assumptions.ifEmpty { Algorithms.LOAD_ASSUMPTIONS },
        formula = day.load.formula,
        source = Algorithms.LOAD_SOURCE,
        version = "${Algorithms.LOAD_ID} ${Algorithms.LOAD_VERSION}",
    )
}

private fun confidenceBand(label: String): String = when (label) {
    "Low confidence" -> "low"
    "Medium confidence" -> "medium"
    "Usable baseline" -> "usable"
    "Mature baseline" -> "mature"
    else -> label
}
