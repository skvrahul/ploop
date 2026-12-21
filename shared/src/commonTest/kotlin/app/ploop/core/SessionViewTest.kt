package app.ploop.core

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionViewTest {
    private val zone = TimeZone.UTC
    private val profile = Profile(sex = "male", maxHr = 190, restingHr = 50)

    /** A steady 30-minute effort at 1 Hz, starting 10:00 UTC. */
    private fun workout(
        id: String = "w1",
        bpm: List<Int> = List(30 * 60) { 150 },
        minutes: Int = 30,
        startHour: Int = 10,
    ) = WorkoutInput(
        id = id,
        title = "Running",
        minutes = minutes,
        calories = 320,
        start = "2026-12-02T${startHour.toString().padStart(2, '0')}:00:00Z",
        heartRate = bpm,
        heartRateIntervalMs = 1000,
    )

    private fun dayWith(vararg workouts: WorkoutInput): DayView {
        val day = DayInput(
            date = "2026-12-02",
            asleepMinutes = 420.0,
            rmssd = 60.0,
            rhr = 50.0,
            workouts = workouts.toList(),
            hrChunks = workouts.flatMap { workout ->
                val startMinute = workout.start!!.substring(11, 13).toInt() * 60.0
                WorkoutHr.toHrChunks(startMinute, 1000, workout.heartRate)
            },
        )
        return Scoring.build(listOf(day), profile, emptyList(), zone).single()
    }

    @Test
    fun sessionKeepsItsOwnHeartRateSeries() {
        val session = dayWith(workout()).load.workouts.single()
        assertTrue(session.hasHeartRate)
        assertEquals(150, session.avgBpm)
        assertEquals(150, session.peakBpm)
        assertEquals(150, session.lowBpm)
        assertEquals("w1", session.id)
        assertEquals(1800, session.hrSamples.size)
    }

    @Test
    fun sessionMinutesAreRelativeToItsOwnStart() {
        val session = dayWith(workout()).load.workouts.single()
        assertEquals(0.0, session.hrSamples.first().minute, 1e-6)
        assertEquals(1799.0 / 60.0, session.hrSamples.last().minute, 1e-4)
    }

    @Test
    fun zonesUseTheMaxHeartRateInUse() {
        val session = dayWith(workout()).load.workouts.single()
        // 150 of 190 is 78.9% of max, so every minute lands in zone 3.
        val zones = session.zones
        assertEquals(1, zones.size)
        assertTrue(zones.single().label.startsWith("Zone 3"))
        assertEquals(190, session.maxHrUsed)
        assertEquals(50, session.restHrUsed)
    }

    @Test
    fun theOnlySessionOfTheDayCarriesAllOfTheDaysLoad() {
        val session = dayWith(workout()).load.workouts.single()
        assertNotNull(session.trimp)
        assertEquals(100, session.dayLoadSharePct)
    }

    @Test
    fun twoSessionsSplitTheDaysLoadByEffort() {
        val day = dayWith(
            workout(id = "easy", bpm = List(30 * 60) { 110 }, startHour = 10),
            workout(id = "hard", bpm = List(30 * 60) { 170 }, startHour = 14),
        )
        val easy = day.load.workouts.first { it.id == "easy" }
        val hard = day.load.workouts.first { it.id == "hard" }
        assertTrue(hard.trimp!! > easy.trimp!!)
        assertTrue(hard.dayLoadSharePct!! > easy.dayLoadSharePct!!)
        assertTrue(easy.dayLoadSharePct!! + hard.dayLoadSharePct!! in 99..101)
    }

    @Test
    fun sessionWithoutHeartRateClaimsNothingBeyondWhatTheBandSent() {
        val session = dayWith(workout(bpm = emptyList())).load.workouts.single()
        assertEquals(false, session.hasHeartRate)
        assertNull(session.avgBpm)
        assertNull(session.trimp)
        assertNull(session.dayLoadSharePct)
        assertTrue(session.zones.isEmpty())
        assertEquals(30, session.minutes)
        assertEquals(320, session.calories)
    }

    @Test
    fun implausibleSamplesAreIgnoredRatherThanAveragedIn() {
        val session = dayWith(workout(bpm = List(600) { 150 } + List(10) { 0 } + List(10) { 400 })).load.workouts.single()
        assertEquals(150, session.avgBpm)
        assertEquals(150, session.peakBpm)
    }

    @Test
    fun timelineRowPointsAtTheSession() {
        val day = dayWith(workout())
        val row = day.timeline.first { it.workoutId != null }
        assertEquals("w1", row.workoutId)
        assertTrue(row.title.contains("Running"))
    }
}
