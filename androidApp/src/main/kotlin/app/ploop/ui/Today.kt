package app.ploop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ploop.core.AppState
import app.ploop.core.DayView
import app.ploop.core.DeviceSync
import app.ploop.core.trimLoad

@Composable
internal fun TodayScreen(
    state: AppState,
    day: DayView?,
    date: String?,
    latest: Boolean,
    layout: TodayLayout,
    open: (Panel) -> Unit,
    shift: (Int) -> Unit,
    onToday: () -> Unit,
    onSample: () -> Unit,
    onPair: () -> Unit,
    onLog: () -> Unit,
    onOpenSession: (String) -> Unit,
) {
    val colors = PloopPalette.colors
    val dates = state.days.map { it.date }
    val index = dates.indexOf(date)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        TodayHeader(state, date, dates, index, latest, shift, onToday)
        if (!state.usingSample && state.recordCount > 0 && state.nightsOnFile == 0) {
            Spacer(Modifier.height(10.dp))
            StateBanner(
                kind = BannerKind.Incomplete,
                title = "Synced, but no nights on file",
                body = "The band returned ${state.recordCount} records and zero sleep nights. " +
                    "Finish first-time setup, then wear the Loop overnight.",
                actionLabel = "Open setup",
                onAction = onPair,
            )
        }
        when {
            day == null -> EmptyToday(onPair, onSample)
            else -> {
                if (day.recovery.status == "building") {
                    Spacer(Modifier.height(10.dp))
                    StateBanner(
                        kind = BannerKind.Baseline,
                        title = "Baseline still forming",
                        body = "${day.recovery.nightsOnFile} of 3 valid nights on file. Recovery stays blank until then.",
                    )
                }
                when (layout) {
                    TodayLayout.TakeawayFirst -> TakeawayFirstToday(day, latest, open, onLog, onOpenSession)
                    TodayLayout.PillarsFirst -> PillarsFirstToday(day, latest, open, onLog, onOpenSession)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun TodayHeader(
    state: AppState,
    date: String?,
    dates: List<String>,
    index: Int,
    latest: Boolean,
    shift: (Int) -> Unit,
    onToday: () -> Unit,
) {
    val colors = PloopPalette.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
        PloopLockup(height = 24.dp)
        Spacer(Modifier.weight(1f))
        val age = rememberSyncAge(state.lastIngestedAt)
        val healthy = !state.usingSample && state.recordCount > 0 && state.nightsOnFile > 0 && !age.stale
        Text(
            DeviceSync.archiveStatus(
                usingSample = state.usingSample,
                recordCount = state.recordCount,
                nightsOnFile = state.nightsOnFile,
                syncLabel = age.label,
                stale = age.stale,
            ),
            style = MaterialTheme.typography.labelMedium,
            color = if (healthy) colors.muted else colors.caution,
        )
    }
    if (dates.isNotEmpty() && date != null) {
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(prettyDate(date), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = { shift(-1) },
                enabled = index > 0,
                modifier = Modifier.size(44.dp).semantics { contentDescription = "Earlier day" },
            ) { Text("‹", style = MaterialTheme.typography.titleLarge) }
            if (latest) {
                Text(
                    "Today",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.muted,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            } else {
                Text(
                    "Today",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.text,
                    modifier = Modifier
                        .clickable(role = Role.Button, onClick = onToday)
                        .padding(horizontal = 6.dp, vertical = 10.dp)
                        .semantics { contentDescription = "Return to Today" },
                )
            }
            TextButton(
                onClick = { shift(1) },
                enabled = index in 0 until dates.lastIndex,
                modifier = Modifier.size(44.dp).semantics { contentDescription = "Later day" },
            ) { Text("›", style = MaterialTheme.typography.titleLarge) }
        }
    }
}

/**
 * Concept A — takeaway precedes pillars.
 * 3s: headline + action. 30s: evidence chips. Pillars confirm scores without competing.
 */
@Composable
private fun TakeawayFirstToday(
    day: DayView,
    latest: Boolean,
    open: (Panel) -> Unit,
    onLog: () -> Unit,
    onOpenSession: (String) -> Unit,
) {
    val copy = if (latest) day.reading else day.retrospective
    val outlookOpen = outlookPanel(day, copy.action)
    Spacer(Modifier.height(14.dp))
    DailyTakeaway(
        headline = copy.title.ifBlank { "No daily takeaway" },
        action = copy.action,
        evidence = takeawayEvidence(day),
        caveat = if (latest) copy.caveat else null,
        onClick = { open(outlookOpen) },
    )
    Spacer(Modifier.height(18.dp))
    PillarRow(day, open)
    SecondaryDay(day, latest, onLog, onOpenSession)
}

/**
 * Concept B — pillars first, then a compact takeaway.
 * 3s: three scores. 30s: why + next step with the same evidence chips.
 */
@Composable
private fun PillarsFirstToday(
    day: DayView,
    latest: Boolean,
    open: (Panel) -> Unit,
    onLog: () -> Unit,
    onOpenSession: (String) -> Unit,
) {
    val copy = if (latest) day.reading else day.retrospective
    val outlookOpen = outlookPanel(day, copy.action)
    Spacer(Modifier.height(14.dp))
    PillarRow(day, open)
    Spacer(Modifier.height(18.dp))
    DailyTakeaway(
        headline = copy.title.ifBlank { "No daily takeaway" },
        action = copy.action,
        evidence = takeawayEvidence(day),
        caveat = if (latest) copy.caveat else null,
        onClick = { open(outlookOpen) },
    )
    SecondaryDay(day, latest, onLog, onOpenSession)
}

@Composable
private fun PillarRow(day: DayView, open: (Panel) -> Unit) {
    val colors = PloopPalette.colors
    val recoveryStatus = when (day.recovery.status) {
        "score" -> day.recovery.label
        "building" -> "Building"
        else -> "No night"
    }
    val recoveryColor = recoveryStatusColor(
        when (day.recovery.status) {
            "score" -> day.recovery.label
            "building" -> "Building"
            else -> ""
        },
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        CompactPillar(
            value = day.recovery.value?.toString() ?: "—",
            name = "Recovery",
            caption = recoveryStatus,
            ring = recoveryColor,
            fraction = (day.recovery.value ?: 0) / 100f,
            captionColor = recoveryColor,
            onClick = { open(Panel.Recovery) },
        )
        CompactPillar(
            value = day.rest.score?.toString() ?: "—",
            name = "Sleep",
            caption = "Score",
            ring = colors.sleep,
            fraction = (day.rest.score ?: 0) / 100f,
            captionColor = colors.muted,
            onClick = { open(Panel.Sleep) },
        )
        CompactPillar(
            value = day.load.value?.let(::trimLoad) ?: "—",
            name = "Load",
            caption = if (day.load.value != null) day.load.label else "No activity",
            ring = colors.load,
            fraction = ((day.load.value ?: 0.0) / 10.0).toFloat(),
            captionColor = if (day.load.value != null) loadStatusColor(day.load.label) else colors.muted,
            onClick = { open(Panel.Load) },
        )
    }
}

/** Timeline stays secondary — sleep target lives in the takeaway chip + Sleep detail. */
@Composable
private fun SecondaryDay(day: DayView, latest: Boolean, onLog: () -> Unit, onOpenSession: (String) -> Unit) {
    Spacer(Modifier.height(20.dp))
    DayPlan(day, latest, onLog, onOpenSession)
}

@Composable
private fun EmptyToday(onPair: () -> Unit, onSample: () -> Unit) {
    Spacer(Modifier.height(20.dp))
    StateBanner(
        kind = BannerKind.Empty,
        title = "No data yet — set up your Loop",
        body = "Three steps: find the band, write your profile to it, then sync. " +
            "The Loop records nothing until setup is done, and Recovery needs 3 valid nights.",
    )
    Spacer(Modifier.height(12.dp))
    Button(onClick = onPair, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Set up your Loop") }
    TextButton(onClick = onSample, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text("Preview with sample data")
    }
}

@Composable
private fun DayPlan(day: DayView, latest: Boolean, onLog: () -> Unit, onOpenSession: (String) -> Unit) {
    val colors = PloopPalette.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (latest) "My day" else "That day", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(
            if (latest) "+ Log" else "+ Note",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.text,
            modifier = Modifier
                .clickable(role = Role.Button, onClick = onLog)
                .padding(vertical = 8.dp)
                .semantics { contentDescription = if (latest) "Log" else "Add a note" },
        )
    }
    val events = day.timeline
    if (events.isEmpty()) {
        Text(
            if (latest) "Nothing logged yet." else "Nothing was logged.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
    } else {
        events.forEach { item ->
            val line = listOf(item.time, item.title).filter { it.isNotBlank() }.joinToString("  ")
            val open = item.workoutId?.let { id -> { onOpenSession(id) } }
            Text(
                if (open != null) "$line  ›" else line,
                style = MaterialTheme.typography.bodyLarge,
                color = if (open != null) colors.text else colors.muted,
                modifier = Modifier
                    .then(
                        if (open != null) {
                            Modifier
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button, onClick = open)
                                .semantics { contentDescription = "Open session $line" }
                        } else {
                            Modifier.padding(top = 4.dp)
                        },
                    )
                    .wrapContentHeight(Alignment.CenterVertically),
            )
        }
    }
}

private fun outlookPanel(day: DayView, action: String?): Panel = when {
    action?.contains("lighter", ignoreCase = true) == true -> Panel.Load
    day.recovery.status == "score" -> Panel.Recovery
    else -> Panel.Sleep
}
