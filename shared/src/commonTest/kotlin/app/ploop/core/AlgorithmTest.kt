package app.ploop.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.math.exp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AlgorithmTest {
    @Test
    fun recoveryIs70OnAFullNightAtBaseline() {
        val nights = List(4) { index ->
            night(date = "2026-12-0${index + 1}", rmssd = 80.0, rhr = 52.0, asleep = 480.0, efficiency = 100.0)
        }
        val days = Scoring.build(nights, Profile(), emptyList(), TimeZone.UTC)
        val today = days.last()
        assertEquals("score", today.recovery.status)
        assertEquals(70, today.recovery.value)
        assertEquals("Steady", today.recovery.label)
        assertEquals("low", confidenceBand(today))
    }

    @Test
    fun fewerThanThreeNightsHasNoScore() {
        val nights = listOf(
            night("2026-12-01", 80.0, 52.0, 450.0, 90.0),
            night("2026-12-02", 74.0, 55.0, 400.0, 88.0),
        )
        val today = Scoring.build(nights, Profile(), emptyList(), TimeZone.UTC).last()
        assertEquals("building", today.recovery.status)
        assertNull(today.recovery.value)
    }

    @Test
    fun sentinelRmssdIsIgnored() {
        val json = """
            {"date":"2026-12-01","meanNightlyRecoveryRMSSD":-1,"meanNightlyRecoveryRRI":1149,"meanNightlyRecoveryRespirationInterval":-1}
        """.trimIndent()
        val records = listOf(
            RawRecord(SOURCE_POLAR, "nightly_recharge", "2026-12-01", "2026-12-01", json),
            RawRecord(SOURCE_POLAR, "sleep", "2026-12-01", "2026-12-01", """
                {"date":"2026-12-01","durationMinutes":465,"goalMinutes":480,
                 "sleepStart":"2026-12-01T20:01:04.000Z","sleepEnd":"2026-12-02T03:46:04.000Z",
                 "phases":[{"secondsFromSleepStart":0,"state":"WAKE"},{"secondsFromSleepStart":600,"state":"NONREM12"}]}
            """.trimIndent()),
        )
        val day = Archive.days(records, TimeZone.of("Asia/Kolkata")).single()
        assertNull(day.rmssd)
        assertEquals(52, kotlin.math.round(day.rhr!!).toInt())
        assertNull(day.respirationMs)
        assertEquals(91, day.bedtimeMinute)
        assertTrue(day.asleepMinutes!! > 400.0)
    }

    @Test
    fun banisterMatchesThePublishedMaleFormula() {
        val minutes = 30.0
        val hr = 150.0
        val rest = 50.0
        val max = 190.0
        val hrr = (hr - rest) / (max - rest)
        val expected = minutes * hrr * 0.64 * exp(1.92 * hrr)
        assertEquals(expected, Algorithms.banisterTrimp(minutes, hr, rest, max, female = false), 0.001)
    }

    @Test
    fun loadGrowsWithTrimpAndStaysUnderTen() {
        val light = Algorithms.trimpToLoad(40.0)
        val hard = Algorithms.trimpToLoad(300.0)
        assertTrue(hard > light)
        assertTrue(hard < 10.0)
    }

    @Test
    fun rmssdOfAKnownSeries() {
        val intervals = listOf(800.0, 820.0, 790.0, 810.0)
        val diffs = listOf(20.0, -30.0, 20.0)
        val expected = kotlin.math.sqrt(diffs.sumOf { it * it } / diffs.size)
        assertEquals(expected, Algorithms.rmssd(intervals)!!, 0.001)
    }

    @Test
    fun loop2IsNotTheSupportedBand() {
        assertEquals(LoopSupport.Supported, classifyLoopName("Polar Loop Gen 2 A1B2C3D4"))
        assertEquals(LoopSupport.Supported, classifyLoopName("Polar Loop"))
        assertEquals(LoopSupport.Unsupported, classifyLoopName("Polar Loop 2"))
        assertEquals(LoopSupport.Unsupported, classifyLoopName("Polar H10"))
        assertEquals(LoopSupport.Unconfirmed, classifyLoopName(""))
        assertEquals(LoopSupport.Unconfirmed, classifyLoopName("Polar"))
    }

    @Test
    fun coachPayloadOmitsIdentity() {
        val day = Scoring.build(
            listOf(night("2026-12-03", 70.0, 54.0, 460.0, 92.0)),
            Profile(displayName = "Sample"),
            emptyList(),
            TimeZone.UTC,
        ).single()
        val json = CoachContext.payload(day, listOf(day), emptyList(), includeWeek = false, includeJournal = false)
        assertTrue(json.keys.all { it in CoachContext.allowedKeys })
        assertTrue("Sample" !in json.toString())
        assertTrue("device" !in json.toString())
    }

    private fun night(date: String, rmssd: Double, rhr: Double, asleep: Double, efficiency: Double) = DayInput(
        date = date,
        asleepMinutes = asleep,
        inBedMinutes = asleep,
        efficiency = efficiency,
        deviceGoalMinutes = 480.0,
        rmssd = rmssd,
        rhr = rhr,
    )

    @Test
    fun highRecoveryDoesNotOverrideHighLoad() {
        val today = Scoring.reading(scoredDay(), latest = true)
        assertEquals("Recovered, but ease off.", today.title)
        assertTrue("5% above" in today.body)
        assertTrue("4% below" in today.body)
        assertTrue("46 min short" in today.body)
        assertTrue("high load" in today.body)
        assertEquals("Consider lighter activity for now.", today.action)
        assertTrue("Consider lighter" !in today.body)
        assertTrue("Keep today's load moderate" !in today.body)
        assertTrue("training prescription" in (today.caveat ?: ""))
        val past = Scoring.reading(scoredDay(), latest = false)
        assertEquals("Recovered, with high load.", past.title)
        assertTrue("finished" in past.body)
        assertTrue("for now" !in past.body)
        assertNull(past.caveat)
    }

    @Test
    fun moderateLoadIsNotToldToEaseOff() {
        val today = Scoring.reading(scoredDay(load = 5.0, loadLabel = "Moderate"), latest = true)
        assertEquals("Strong recovery.", today.title)
        assertTrue("ease off" !in today.title.lowercase())
        assertTrue("5.0/10" in today.body)
        assertTrue("Keep today's load moderate" !in today.body)
        assertNull(today.caveat)
    }

    @Test
    fun missingLoadIsNotTreatedAsRoomForMore() {
        val today = Scoring.reading(
            scoredDay(load = null, loadLabel = "No activity", loadStatus = "empty"),
            latest = true,
        )
        assertEquals("Strong recovery.", today.title)
        assertTrue("room for more" !in today.body)
        assertNull(today.caveat)
    }

    @Test
    fun readingOmitsComparisonsItCannotMeasure() {
        val today = Scoring.reading(
            scoredDay(hrvPct = null, rhrPct = null, asleep = null, goal = null, load = 2.0, loadLabel = "Light"),
            latest = true,
        )
        assertTrue("above" !in today.body)
        assertTrue("below" !in today.body)
        assertTrue("short of target" !in today.body)
        assertTrue("2.0/10" in today.body)
    }

    @Test
    fun buildingReadingDoesNotInventAScore() {
        val today = Scoring.reading(
            scoredDay(status = "building", value = null, label = "Building", nights = 1, asleep = null, load = null, loadLabel = "No activity", loadStatus = "empty"),
            latest = true,
        )
        assertEquals("Baseline still forming", today.title)
        assertTrue("1 of 3" in today.body)
        assertTrue("80" !in today.body)
    }

    @Test
    fun sampleStagesCycleInsteadOfOneRemBlock() {
        val inputs = Archive.days(SampleArchive.records(LocalDate(2026, 12, 4)), TimeZone.UTC)
        assertTrue(inputs.size >= 14)
        inputs.forEach { day ->
            val asleep = day.asleepMinutes!!
            val rem = day.stages.first { it.state == "REM" }.minutes
            assertTrue(rem / asleep < 0.35, "${day.date} REM $rem of $asleep")
            assertTrue(rem / asleep > 0.15, "${day.date} REM $rem of $asleep")
            assertTrue(day.stages.any { it.state == "NONREM3" })
            assertEquals(day.inBedMinutes!!, day.stages.sumOf { it.minutes }, 0.2)
        }
        val days = Scoring.build(inputs, Profile(), emptyList(), TimeZone.UTC)
        val home = days.last { it.rest.asleepMinutes != null }
        assertEquals("score", home.recovery.status)
        assertNull(home.rest.stageNote)
        assertTrue("open the score" !in home.suggestion.lowercase())
        assertTrue("Keep today's load moderate" !in home.suggestion)
        days.filter { it.date != home.date }.forEach { day ->
            assertTrue("for now" !in day.suggestion, day.date)
        }
    }

    @Test
    fun unusualRemShareIsFlaggedWithoutChangingTheFormula() {
        val note = Algorithms.stageCaution(listOf(StageMinutes("REM", "REM", 352.0)), 434.0)
        assertTrue(note!!.contains("81%"))
        assertTrue("not part of the sleep score" in note)
        assertNull(Algorithms.stageCaution(listOf(StageMinutes("REM", "REM", 90.0)), 434.0))
    }

    @Test
    fun signedPercentKeepsTheDirection() {
        assertEquals("+5%", signedPercent(5))
        assertEquals("−4%", signedPercent(-4))
        assertEquals("0%", signedPercent(0))
    }

    private fun scoredDay(
        label: String = "Strong",
        value: Int? = 80,
        status: String = "score",
        hrvPct: Int? = 5,
        rhrPct: Int? = -4,
        asleep: Double? = 434.0,
        goal: Double? = 480.0,
        load: Double? = 6.7,
        loadLabel: String = "High",
        loadStatus: String = "score",
        nights: Int = 16,
    ) = DayView(
        date = "2026-12-04",
        recovery = RecoveryView(status, value, label, null, null, nights, listOf(ComponentView("temp", "Temperature", "−0.2 °C", "Usual", "")), "", "", null),
        rest = RestView(asleep, asleep?.plus(14.0), 92, 97.0, "", emptyList(), null, "", goalMinutes = goal),
        load = LoadView(loadStatus, load, loadLabel, "banister_trimp", "", 178.0, null, 9400, null, null, emptyList(), ""),
        baseline = BaselineView("79 ms", hrvPct?.let(::signedPercent), "50 bpm", rhrPct?.let(::signedPercent), "−0.2 °C", "", hrvPct, rhrPct, 12),
        timeline = emptyList(),
        suggestion = "",
        phases = emptyList(),
        inBedSeconds = 0,
        hrvMs = 79.0,
        rhrBpm = 50.0,
        tempDelta = -0.2,
        journal = emptyList(),
    )

    private fun confidenceBand(day: DayView): String = when (day.recovery.confidenceLabel) {
        "Low confidence" -> "low"
        "Medium confidence" -> "medium"
        "Usable baseline" -> "usable"
        "Mature baseline" -> "mature"
        else -> "none"
    }
}
