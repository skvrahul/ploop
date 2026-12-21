package app.ploop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.ploop.core.Elapsed
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal fun prettyDate(iso: String): String = runCatching {
    LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("EEE, d MMM"))
}.getOrDefault(iso)

internal fun shortDate(iso: String): String = runCatching {
    LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMM"))
}.getOrDefault(iso)

internal data class SyncAge(val label: String, val stale: Boolean)

internal fun syncAge(iso: String?, now: Instant = Instant.now()): SyncAge {
    val instant = iso?.let { runCatching { Instant.parse(it) }.getOrNull() }
        ?: return SyncAge("time unknown", stale = false)
    val seconds = Duration.between(instant, now).seconds
    return SyncAge(Elapsed.label(seconds), stale = Elapsed.stale(seconds))
}

/**
 * Reads the clock when the screen is surfaced and on resume, never on a timer:
 * a figure that creeps upward while you read it is worse than one that is honest on arrival.
 */
@Composable
internal fun rememberSyncAge(iso: String?): SyncAge {
    var now by remember { mutableStateOf(Instant.now()) }
    LifecycleResumeEffect(Unit) {
        now = Instant.now()
        onPauseOrDispose {}
    }
    return remember(iso, now) { syncAge(iso, now) }
}
