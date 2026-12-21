package app.ploop.core

/**
 * Wording for "how long ago", read once when a screen is surfaced rather than ticking.
 * Seconds and minutes matter right after a sync, so "just now" is never good enough.
 */
object Elapsed {
    const val STALE_HOURS = 36

    fun label(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0)
        val minutes = safe / 60
        val hours = minutes / 60
        return when {
            safe < 60 -> "${safe}s ago"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> {
                val rest = minutes % 60
                if (rest == 0L) "${hours}h ago" else "${hours}h ${rest}m ago"
            }
            else -> {
                val days = hours / 24
                val rest = hours % 24
                if (rest == 0L) "${days}d ago" else "${days}d ${rest}h ago"
            }
        }
    }

    fun stale(seconds: Long): Boolean = seconds >= STALE_HOURS * 3600L
}
