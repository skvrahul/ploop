package app.ploop.core

import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Limits copied from PolarFirstTimeUseConfig. The SDK throws on anything outside them,
 * so the form checks the same bounds and says which field is wrong.
 */
object SetupLimits {
    val heightCm = 90.0..240.0
    val weightKg = 15.0..300.0
    val maxHeartRate = 100..240
    val restingHeartRate = 20..120
    val vo2Max = 10..95
    val sleepGoalMinutes = 300..660
    val trainingBackground = listOf(10, 20, 30, 40, 50, 60)
    val birthYear = 1900..2025
}

data class SetupInput(
    val birthYear: String = "",
    val birthMonth: String = "",
    val birthDay: String = "",
    val heightCm: String = "",
    val weightKg: String = "",
    val maxHeartRate: String = "",
    val restingHeartRate: String = "",
    val vo2Max: String = "",
    val sleepGoalHours: String = "",
    val trainingBackground: Int = 20,
)

data class SetupValues(
    val birthYear: Int,
    val birthMonth: Int,
    val birthDay: Int,
    val heightCm: Double,
    val weightKg: Double,
    val maxHeartRate: Int,
    val restingHeartRate: Int,
    val vo2Max: Int,
    val sleepGoalMinutes: Int,
    val trainingBackground: Int,
)

enum class SetupField { BirthDate, Height, Weight, MaxHeartRate, RestingHeartRate, Vo2Max, SleepGoal, TrainingBackground }

sealed interface SetupCheck {
    data class Ready(val values: SetupValues) : SetupCheck
    data class Rejected(val field: SetupField, val message: String) : SetupCheck
}

object SetupValidator {
    /**
     * Polar parses deviceTime with the literal pattern below: a zone offset or fractional
     * seconds makes doFirstTimeUse throw before a single byte reaches the band.
     */
    const val DEVICE_TIME_PATTERN = "yyyy-MM-dd'T'HH:mm:ss'Z'"

    fun deviceTime(now: LocalDateTime): String = buildString {
        append(pad(now.year, 4))
        append('-')
        append(pad(now.monthNumber, 2))
        append('-')
        append(pad(now.dayOfMonth, 2))
        append('T')
        append(pad(now.hour, 2))
        append(':')
        append(pad(now.minute, 2))
        append(':')
        append(pad(now.second, 2))
        append('Z')
    }

    fun deviceTimeNow(zone: TimeZone = TimeZone.currentSystemDefault()): String =
        deviceTime(Clock.System.now().toLocalDateTime(zone))

    fun check(input: SetupInput): SetupCheck {
        val year = input.birthYear.trim().toIntOrNull()
        val month = input.birthMonth.trim().toIntOrNull()
        val day = input.birthDay.trim().toIntOrNull()
        if (year == null || month == null || day == null) {
            return SetupCheck.Rejected(SetupField.BirthDate, "Enter your birth date as year, month, and day.")
        }
        if (year !in SetupLimits.birthYear || month !in 1..12 || day !in 1..31) {
            return SetupCheck.Rejected(SetupField.BirthDate, "That birth date is not a real date.")
        }

        val height = input.heightCm.trim().toDoubleOrNull()
            ?: return SetupCheck.Rejected(SetupField.Height, "Height is needed, in cm.")
        if (height !in SetupLimits.heightCm) {
            return SetupCheck.Rejected(
                SetupField.Height,
                "Polar accepts ${range(SetupLimits.heightCm)} cm.",
            )
        }

        val weight = input.weightKg.trim().toDoubleOrNull()
            ?: return SetupCheck.Rejected(SetupField.Weight, "Weight is needed, in kg.")
        if (weight !in SetupLimits.weightKg) {
            return SetupCheck.Rejected(
                SetupField.Weight,
                "Polar accepts ${range(SetupLimits.weightKg)} kg.",
            )
        }

        val maxHr = input.maxHeartRate.trim().toIntOrNull()
            ?: return SetupCheck.Rejected(SetupField.MaxHeartRate, "Max heart rate is needed, in bpm.")
        if (maxHr !in SetupLimits.maxHeartRate) {
            return SetupCheck.Rejected(
                SetupField.MaxHeartRate,
                "Polar accepts ${SetupLimits.maxHeartRate.first} to ${SetupLimits.maxHeartRate.last} bpm.",
            )
        }

        val restHr = input.restingHeartRate.trim().toIntOrNull()
            ?: return SetupCheck.Rejected(SetupField.RestingHeartRate, "Resting heart rate is needed, in bpm.")
        if (restHr !in SetupLimits.restingHeartRate) {
            return SetupCheck.Rejected(
                SetupField.RestingHeartRate,
                "Polar accepts ${SetupLimits.restingHeartRate.first} to ${SetupLimits.restingHeartRate.last} bpm.",
            )
        }
        if (restHr >= maxHr) {
            return SetupCheck.Rejected(SetupField.RestingHeartRate, "Resting heart rate must be below max heart rate.")
        }

        val vo2 = input.vo2Max.trim().toIntOrNull()
            ?: return SetupCheck.Rejected(SetupField.Vo2Max, "VO2max is needed.")
        if (vo2 !in SetupLimits.vo2Max) {
            return SetupCheck.Rejected(
                SetupField.Vo2Max,
                "Polar accepts ${SetupLimits.vo2Max.first} to ${SetupLimits.vo2Max.last}.",
            )
        }

        val hours = input.sleepGoalHours.trim().toDoubleOrNull()
            ?: return SetupCheck.Rejected(SetupField.SleepGoal, "Sleep goal is needed, in hours.")
        val sleepMinutes = (hours * 60).toInt()
        if (sleepMinutes !in SetupLimits.sleepGoalMinutes) {
            return SetupCheck.Rejected(
                SetupField.SleepGoal,
                "Polar accepts ${SetupLimits.sleepGoalMinutes.first / 60} to ${SetupLimits.sleepGoalMinutes.last / 60} hours.",
            )
        }

        if (input.trainingBackground !in SetupLimits.trainingBackground) {
            return SetupCheck.Rejected(SetupField.TrainingBackground, "Choose a training background.")
        }

        return SetupCheck.Ready(
            SetupValues(
                birthYear = year,
                birthMonth = month,
                birthDay = day,
                heightCm = height,
                weightKg = weight,
                maxHeartRate = maxHr,
                restingHeartRate = restHr,
                vo2Max = vo2,
                sleepGoalMinutes = sleepMinutes,
                trainingBackground = input.trainingBackground,
            ),
        )
    }

    private fun range(bounds: ClosedFloatingPointRange<Double>): String =
        "${bounds.start.toInt()} to ${bounds.endInclusive.toInt()}"

    private fun pad(value: Int, width: Int): String = value.toString().padStart(width, '0')
}
