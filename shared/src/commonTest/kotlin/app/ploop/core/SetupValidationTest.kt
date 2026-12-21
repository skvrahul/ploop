package app.ploop.core

import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SetupValidationTest {
    private val filled = SetupInput(
        birthYear = "1990",
        birthMonth = "1",
        birthDay = "1",
        heightCm = "178",
        weightKg = "74",
        maxHeartRate = "190",
        restingHeartRate = "50",
        vo2Max = "48",
        sleepGoalHours = "8",
        trainingBackground = 20,
    )

    /**
     * The regression that made "Write setup to the Loop" do nothing: an ISO offset
     * timestamp makes the SDK throw while parsing, before it writes anything.
     */
    @Test
    fun deviceTimeMatchesPolarsLiteralPattern() {
        val time = SetupValidator.deviceTime(LocalDateTime(2026, 12, 12, 23, 10, 40, 123_000_000))
        assertEquals("2026-12-12T23:10:40Z", time)
        assertEquals("yyyy-MM-dd'T'HH:mm:ss'Z'", SetupValidator.DEVICE_TIME_PATTERN)
    }

    @Test
    fun deviceTimePadsEverySingleDigitField() {
        assertEquals("2026-01-02T03:04:05Z", SetupValidator.deviceTime(LocalDateTime(2026, 1, 2, 3, 4, 5)))
    }

    @Test
    fun filledFormIsAccepted() {
        val check = SetupValidator.check(filled)
        assertTrue(check is SetupCheck.Ready)
        assertEquals(480, check.values.sleepGoalMinutes)
        assertEquals(178.0, check.values.heightCm)
    }

    @Test
    fun blankFieldsNameTheFieldInsteadOfThrowing() {
        val check = SetupValidator.check(filled.copy(heightCm = ""))
        assertTrue(check is SetupCheck.Rejected)
        assertEquals(SetupField.Height, check.field)
        assertEquals("Height is needed, in cm.", check.message)
    }

    @Test
    fun outOfRangeValuesQuotePolarsLimits() {
        val tooTall = SetupValidator.check(filled.copy(heightCm = "280"))
        assertTrue(tooTall is SetupCheck.Rejected)
        assertEquals(SetupField.Height, tooTall.field)
        assertEquals("Polar accepts 90 to 240 cm.", tooTall.message)

        val slowHeart = SetupValidator.check(filled.copy(maxHeartRate = "60"))
        assertTrue(slowHeart is SetupCheck.Rejected)
        assertEquals(SetupField.MaxHeartRate, slowHeart.field)

        val longSleep = SetupValidator.check(filled.copy(sleepGoalHours = "14"))
        assertTrue(longSleep is SetupCheck.Rejected)
        assertEquals(SetupField.SleepGoal, longSleep.field)
    }

    @Test
    fun restingAboveMaxIsRejected() {
        val check = SetupValidator.check(filled.copy(restingHeartRate = "110", maxHeartRate = "105"))
        assertTrue(check is SetupCheck.Rejected)
        assertEquals(SetupField.RestingHeartRate, check.field)
        assertEquals("Resting heart rate must be below max heart rate.", check.message)
    }

    @Test
    fun birthDateIsCheckedBeforeTheRest() {
        val check = SetupValidator.check(filled.copy(birthMonth = "", heightCm = ""))
        assertTrue(check is SetupCheck.Rejected)
        assertEquals(SetupField.BirthDate, check.field)
    }

    @Test
    fun trainingBackgroundMustBeOneOfPolarsValues() {
        val check = SetupValidator.check(filled.copy(trainingBackground = 25))
        assertTrue(check is SetupCheck.Rejected)
        assertEquals(SetupField.TrainingBackground, check.field)
    }
}
