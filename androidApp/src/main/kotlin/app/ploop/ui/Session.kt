package app.ploop.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.ploop.core.DayView
import app.ploop.core.WorkoutView
import app.ploop.core.trimLoad

@Composable
internal fun SessionScreen(
    day: DayView,
    session: WorkoutView,
    usingSample: Boolean,
    back: () -> Unit,
) {
    val colors = PloopPalette.colors
    ScreenColumn {
        TextButton(onClick = back, modifier = Modifier.heightIn(min = 48.dp)) { Text("Back") }
        if (usingSample) {
            StateBanner(kind = BannerKind.Sample, title = "Sample data", body = "Not from a Loop.")
            Spacer(Modifier.height(8.dp))
        }
        Text(
            listOfNotNull(prettyDate(day.date), session.time).joinToString(" · "),
            style = MaterialTheme.typography.labelLarge,
            color = colors.muted,
        )
        Text(session.title, style = MaterialTheme.typography.titleMedium)

        // Hero: what this session was.
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(
                session.minutes.toString(),
                style = MaterialTheme.typography.displayLarge,
                color = colors.text,
            )
            Text(
                " min",
                style = MaterialTheme.typography.titleMedium,
                color = colors.muted,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }

        if (!session.hasHeartRate) {
            Spacer(Modifier.height(10.dp))
            StateBanner(
                kind = BannerKind.Incomplete,
                title = "No exercise heart rate for this session",
                body = "The band recorded the session but handed over no heart-rate samples for it, " +
                    "so time in zones and this session's load cannot be measured.",
            )
            if (session.calories > 0) {
                SectionLabel("What the band reported")
                MetricRow("Calories", "${session.calories} kcal", "Device estimate")
            }
            Spacer(Modifier.height(24.dp))
            return@ScreenColumn
        }

        // Interpretation: the one line that explains the hero.
        Text(
            sessionReading(session),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.muted,
            modifier = Modifier.padding(top = 10.dp),
        )

        // Trend: the session's own heart-rate curve.
        SectionLabel("Heart rate")
        SessionHeartChart(session.hrSamples, session.maxHrUsed)
        Text(
            listOfNotNull(
                session.hrCoveredMinutes?.let { "$it min of samples" },
                session.maxHrUsed?.let { "ceiling line at $it bpm max" },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            modifier = Modifier.padding(top = 6.dp),
        )

        // Drivers.
        SectionLabel("This session")
        session.avgBpm?.let { MetricRow("Average heart rate", "$it bpm", "") }
        session.peakBpm?.let { MetricRow("Peak heart rate", "$it bpm", "") }
        session.lowBpm?.let { MetricRow("Lowest heart rate", "$it bpm", "") }
        if (session.calories > 0) MetricRow("Calories", "${session.calories} kcal", "Device estimate")
        session.trimp?.let { trimp ->
            MetricContributorRow(
                name = "Cardiovascular load",
                value = trimLoad(trimp),
                comparison = session.dayLoadSharePct?.let { "$it% of the day's load" } ?: "",
                contribution = null,
                tone = EvidenceTone.Neutral,
            )
        }

        if (session.zones.isNotEmpty()) {
            SectionLabel("Time in zones")
            session.zones.forEach { zone ->
                MetricRow(zone.label, "${zone.minutes} min", "")
            }
        }

        ExpandableEvidence(
            title = "How this is calculated",
            summary = "Samples, assumptions, formula",
        ) {
            Text(
                "Measured from this session's own heart-rate samples, " +
                    "${session.hrSamples.size} points at " +
                    "${session.hrCoveredMinutes ?: session.minutes} minutes of coverage.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(
                "Zones are shares of the max heart rate used here, ${session.maxHrUsed ?: 0} bpm.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(
                "Load is Banister TRIMP over these samples, with resting " +
                    "${session.restHrUsed ?: 0} bpm and the " +
                    (if (session.female) "female" else "male") + " coefficient.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (session.maxHrAssumed) {
                Text(
                    "Max heart rate is a default, not a measurement. Set it in Settings to make zones yours.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.caution,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (session.restHrAssumed) {
                Text(
                    "Resting heart rate is a default until a night or a setting provides one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.caution,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (session.sexAssumed) {
                Text(
                    "TRIMP uses the published male coefficient until you choose otherwise in Settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.caution,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** States what the samples show. It does not prescribe training. */
private fun sessionReading(session: WorkoutView): String {
    val parts = mutableListOf<String>()
    val avg = session.avgBpm
    val peak = session.peakBpm
    if (avg != null && peak != null) {
        parts += "Averaged $avg bpm and peaked at $peak bpm"
    } else if (avg != null) {
        parts += "Averaged $avg bpm"
    }
    val hardest = session.zones.maxByOrNull { it.minutes }
    if (hardest != null) {
        parts += "most of the time in ${hardest.label.substringBefore(" ·").lowercase()}"
    }
    session.dayLoadSharePct?.let { parts += "$it% of the day's cardiovascular load" }
    return parts.joinToString(", ") + "."
}
