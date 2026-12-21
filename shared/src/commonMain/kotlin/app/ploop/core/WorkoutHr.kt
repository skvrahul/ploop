package app.ploop.core

/**
 * Pure helpers for exercise HR sample decode/merge.
 * Prefer absolute SAMPLES.BPB values; fall back to SAMPLES2.GZB deltas + sync points.
 */
object WorkoutHr {
    fun sanitizeAbsolute(samples: List<Int>): List<Int> =
        samples.map { v -> if (v in 0 until 250) v else 0 }

    /** SAMPLES2 stores HR as deltas with absolute sync points. */
    fun decodeDeltaHeartRate(deltas: List<Int>, syncIndexToAbsolute: Map<Int, Int>): List<Int> {
        if (deltas.isEmpty()) return emptyList()
        var hr = 0
        val out = ArrayList<Int>(deltas.size)
        for (i in deltas.indices) {
            syncIndexToAbsolute[i]?.let { absolute ->
                if (absolute > 0) hr = absolute
            }
            hr += deltas[i]
            out += if (hr in 1 until 250) hr else 0
        }
        return out
    }

    fun durationToMs(hours: Int, minutes: Int, seconds: Int, millis: Int): Int =
        hours * 3_600_000 + minutes * 60_000 + seconds * 1_000 + millis

    fun primarySamples(exercises: List<WorkoutExerciseJson>): WorkoutExerciseSamplesJson? =
        exercises.firstOrNull { it.samples?.heartRate?.any { bpm -> bpm > 0 } == true }?.samples

    /**
     * Expand a workout series into minute-of-day chunks for load scoring.
     * Zeros (sensor offline) are skipped so they do not invent effort.
     */
    fun toHrChunks(startMinuteOfDay: Double, intervalMs: Int, heartRate: List<Int>): List<HrChunk> {
        if (heartRate.isEmpty()) return emptyList()
        val step = (intervalMs.coerceAtLeast(1)) / 60_000.0
        val out = ArrayList<HrChunk>(heartRate.size / 4)
        heartRate.forEachIndexed { index, bpm ->
            if (bpm in 30..220) {
                out += HrChunk(startMinuteOfDay + index * step, bpm.toDouble())
            }
        }
        return out
    }

    /**
     * Prefer continuous exercise HR inside each workout window; keep 24/7 samples elsewhere.
     * Avoids double-counting TRIMP when both streams cover the same minutes.
     */
    fun mergeDayAndWorkoutHr(dayChunks: List<HrChunk>, workoutChunks: List<HrChunk>): List<HrChunk> {
        if (workoutChunks.isEmpty()) return dayChunks
        if (dayChunks.isEmpty()) return workoutChunks.sortedBy { it.minute }
        val windows = workoutWindows(workoutChunks)
        val kept = dayChunks.filter { chunk -> windows.none { chunk.minute in it } }
        return (kept + workoutChunks).sortedBy { it.minute }
    }

    private fun workoutWindows(chunks: List<HrChunk>): List<ClosedFloatingPointRange<Double>> {
        if (chunks.isEmpty()) return emptyList()
        val sorted = chunks.sortedBy { it.minute }
        val windows = mutableListOf<ClosedFloatingPointRange<Double>>()
        var start = sorted.first().minute
        var prev = sorted.first().minute
        for (i in 1 until sorted.size) {
            val minute = sorted[i].minute
            if (minute - prev > 2.0) {
                windows += start..(prev + 1.0 / 60.0)
                start = minute
            }
            prev = minute
        }
        windows += start..(prev + 1.0 / 60.0)
        return windows
    }
}
