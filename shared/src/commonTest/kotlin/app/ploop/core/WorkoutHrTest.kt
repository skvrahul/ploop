package app.ploop.core

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WorkoutHrTest {
    @Test
    fun sanitizeKeepsZerosAndDropsOutOfRange() {
        assertEquals(listOf(0, 120, 0, 0), WorkoutHr.sanitizeAbsolute(listOf(0, 120, -3, 300)))
    }

    @Test
    fun decodeDeltaHeartRateUsesSyncPoints() {
        // Deltas of +1 after absolute sync at index 0 → 100, then 101, 102
        val deltas = listOf(0, 1, 1)
        val sync = mapOf(0 to 100)
        assertEquals(listOf(100, 101, 102), WorkoutHr.decodeDeltaHeartRate(deltas, sync))
    }

    @Test
    fun primarySamplesPicksFirstExerciseWithHr() {
        val empty = WorkoutExerciseJson(index = 0, path = "a", samples = WorkoutExerciseSamplesJson(heartRate = listOf(0, 0)))
        val filled = WorkoutExerciseJson(
            index = 1,
            path = "b",
            samples = WorkoutExerciseSamplesJson(recordingIntervalMs = 1000, heartRate = listOf(90, 95), format = "SAMPLES"),
        )
        val primary = WorkoutHr.primarySamples(listOf(empty, filled))
        assertEquals(listOf(90, 95), primary?.heartRate)
        assertEquals(1000, primary?.recordingIntervalMs)
    }

    @Test
    fun toHrChunksExpandsOneHzSeriesFromStart() {
        val chunks = WorkoutHr.toHrChunks(startMinuteOfDay = 10.0, intervalMs = 1000, heartRate = listOf(100, 0, 110))
        assertEquals(2, chunks.size)
        assertEquals(10.0, chunks[0].minute, 1e-9)
        assertEquals(100.0, chunks[0].bpm, 1e-9)
        assertEquals(10.0 + 2.0 / 60.0, chunks[1].minute, 1e-9)
        assertEquals(110.0, chunks[1].bpm, 1e-9)
    }

    @Test
    fun mergePrefersWorkoutHrInsideSessionWindow() {
        val day = listOf(HrChunk(10.0, 70.0), HrChunk(10.5, 72.0), HrChunk(20.0, 68.0))
        // Continuous 1 Hz series spanning a minute so the 10.5 day sample is inside the window.
        val workout = (0 until 60).map { HrChunk(10.0 + it / 60.0, 140.0 + (it % 3)) }
        val merged = WorkoutHr.mergeDayAndWorkoutHr(day, workout)
        assertTrue(merged.any { it.bpm >= 140.0 })
        assertTrue(merged.none { it.minute == 10.5 && it.bpm == 72.0 })
        assertTrue(merged.any { it.minute == 20.0 && it.bpm == 68.0 })
    }

    @Test
    fun archiveDecodesWorkoutHrIntoDayChunks() {
        val start = "2026-12-02T17:39:17+05:30"
        // 3 samples @ 1 Hz starting 17:39 local → minute 17*60+39 = 1059
        val payload = ArchiveJson.encode(
            WorkoutJson(
                id = "/U/0/20261202/E/173917/TSESS.BPB",
                date = "2026-12-02",
                start = start,
                durationSeconds = 2616,
                calories = 200,
                sport = "Sport 1",
                heartRate = listOf(120, 121, 122),
                heartRateIntervalMs = 1000,
            ),
        )
        val records = listOf(
            RawRecord(SOURCE_POLAR, "workout", "sess", "2026-12-02", payload),
        )
        val day = Archive.days(records, TimeZone.of("Asia/Kolkata")).single()
        assertEquals(3, day.hrChunks.size)
        assertEquals(1059.0, day.hrChunks.first().minute, 1e-6)
        assertEquals(120.0, day.hrChunks.first().bpm, 1e-6)
    }

    @Test
    fun workoutJsonRoundTripKeepsHrSeries() {
        val original = WorkoutJson(
            id = "id",
            date = "2026-12-02",
            start = "2026-12-02T17:39:17+05:30",
            durationSeconds = 2616,
            calories = 1,
            sport = "Walk",
            exercises = listOf(
                WorkoutExerciseJson(
                    index = 0,
                    path = "ex",
                    dataTypes = listOf("SAMPLES.BPB"),
                    samples = WorkoutExerciseSamplesJson(1000, listOf(90, 91), "SAMPLES"),
                ),
            ),
            heartRate = listOf(90, 91),
            heartRateIntervalMs = 1000,
        )
        val decoded = ArchiveJson.decode<WorkoutJson>(ArchiveJson.encode(original))
        assertEquals(original.heartRate, decoded.heartRate)
        assertEquals(1000, decoded.heartRateIntervalMs)
        assertEquals("SAMPLES", decoded.exercises.single().samples?.format)
        assertEquals(2616, decoded.durationSeconds)
    }
}
