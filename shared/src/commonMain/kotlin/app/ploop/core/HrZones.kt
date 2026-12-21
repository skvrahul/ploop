package app.ploop.core

/**
 * Heart-rate zones as shares of the max heart rate in use.
 * The same boundaries feed time-in-zone totals and the session chart, so the colour
 * of a point and the minutes listed under it describe one measurement.
 */
object HrZones {
    val labels = listOf(
        "Below zone 1 · under 50% max",
        "Zone 1 · 50–60% max",
        "Zone 2 · 60–70% max",
        "Zone 3 · 70–80% max",
        "Zone 4 · 80–90% max",
        "Zone 5 · 90%+ max",
    )

    /** Short name for a chart readout. Index matches [labels]. */
    val names = listOf(
        "Below zone 1",
        "Zone 1",
        "Zone 2",
        "Zone 3",
        "Zone 4",
        "Zone 5",
    )

    /** Lower edge of each zone, as a fraction of max. The last zone runs to the top of the scale. */
    val lowerFraction = doubleArrayOf(0.0, 0.50, 0.60, 0.70, 0.80, 0.90)

    fun index(bpm: Double, maxHr: Double): Int {
        if (maxHr <= 0.0) return 0
        val pct = bpm / maxHr
        return when {
            pct < 0.50 -> 0
            pct < 0.60 -> 1
            pct < 0.70 -> 2
            pct < 0.80 -> 3
            pct < 0.90 -> 4
            else -> 5
        }
    }

    fun name(bpm: Double, maxHr: Double): String = names[index(bpm, maxHr)]
}
