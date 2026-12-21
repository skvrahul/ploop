package app.ploop.core

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object ArchiveJson {
    val format = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    inline fun <reified T> encode(value: T): String = format.encodeToString(value)
    inline fun <reified T> decode(text: String): T = format.decodeFromString(text)
}

@Serializable
data class SleepPhaseJson(val secondsFromSleepStart: Int = 0, val state: String = "UNKNOWN")

@Serializable
data class SkinTempJson(val celsius: Double? = null, val deviationFromBaseline: Double? = null)

@Serializable
data class SleepNightJson(
    val date: String,
    val sleepStart: String? = null,
    val sleepEnd: String? = null,
    val goalMinutes: Int? = null,
    val durationMinutes: Int? = null,
    val phases: List<SleepPhaseJson> = emptyList(),
    val deviceId: String? = null,
    val skinTemperature: SkinTempJson? = null,
    val source: String = SOURCE_POLAR,
)

@Serializable
data class RechargeJson(
    val date: String,
    val meanNightlyRecoveryRRI: Int? = null,
    val meanNightlyRecoveryRMSSD: Int? = null,
    val meanNightlyRecoveryRespirationInterval: Int? = null,
    val source: String = SOURCE_POLAR,
)

@Serializable
data class StepsJson(val date: String, val steps: Int = 0, val source: String = SOURCE_POLAR)

@Serializable
data class ActivityJson(
    val date: String,
    val steps: Int = 0,
    val activityCalories: Int = 0,
    val trainingCalories: Int = 0,
    val bmrCalories: Int = 0,
    val activeMinutes: Int? = null,
    val source: String = SOURCE_POLAR,
)

@Serializable
data class HeartRateChunkJson(val minute: Double, val trigger: String = "timed", val bpm: List<Int> = emptyList())

@Serializable
data class HeartRateDayJson(
    val date: String,
    val chunks: List<HeartRateChunkJson> = emptyList(),
    val source: String = SOURCE_POLAR,
)

@Serializable
data class WorkoutExerciseSamplesJson(
    /** Recording interval in milliseconds (1 Hz → 1000). */
    val recordingIntervalMs: Int = 1000,
    val heartRate: List<Int> = emptyList(),
    val format: String = "SAMPLES",
)

@Serializable
data class WorkoutExerciseJson(
    val index: Int = 0,
    val path: String = "",
    val dataTypes: List<String> = emptyList(),
    val samples: WorkoutExerciseSamplesJson? = null,
)

@Serializable
data class WorkoutJson(
    val id: String,
    val date: String,
    val start: String? = null,
    val durationSeconds: Int = 0,
    val calories: Int = 0,
    val sport: String = "Activity",
    val source: String = SOURCE_POLAR,
    val exercises: List<WorkoutExerciseJson> = emptyList(),
    /** Flattened HR from the first exercise that has samples (Mac export parity). */
    val heartRate: List<Int> = emptyList(),
    val heartRateIntervalMs: Int? = null,
)

object Archive {
    fun days(records: List<RawRecord>, zone: TimeZone): List<DayInput> {
        val byDate = linkedMapOf<String, MutableDay>()
        fun day(date: String) = byDate.getOrPut(date) { MutableDay(date) }
        for (record in records) {
            val date = record.recordedOn
            if (date.isBlank()) continue
            when (record.dataType) {
                "sleep" -> runCatching { ArchiveJson.decode<SleepNightJson>(record.payload) }.getOrNull()
                    ?.let { day(date).sleep = it }
                "nightly_recharge" -> runCatching { ArchiveJson.decode<RechargeJson>(record.payload) }.getOrNull()
                    ?.let { day(date).recharge = it }
                "steps" -> runCatching { ArchiveJson.decode<StepsJson>(record.payload) }.getOrNull()
                    ?.let { day(date).steps = it }
                "activity" -> runCatching { ArchiveJson.decode<ActivityJson>(record.payload) }.getOrNull()
                    ?.let { day(date).activity = it }
                "heart_rate" -> runCatching { ArchiveJson.decode<HeartRateDayJson>(record.payload) }.getOrNull()
                    ?.let { day(date).heart = it }
                "workout" -> runCatching { ArchiveJson.decode<WorkoutJson>(record.payload) }.getOrNull()
                    ?.let { day(date).workouts += it }
            }
        }
        return byDate.values.map { it.toInput(zone) }.sortedBy { it.date }
    }

    private class MutableDay(val date: String) {
        var sleep: SleepNightJson? = null
        var recharge: RechargeJson? = null
        var steps: StepsJson? = null
        var activity: ActivityJson? = null
        var heart: HeartRateDayJson? = null
        val workouts = mutableListOf<WorkoutJson>()

        fun toInput(zone: TimeZone): DayInput {
            val night = sleep
            val phases = night?.phases?.map { PhaseMark(it.secondsFromSleepStart, it.state) }.orEmpty()
            val inBed = night?.durationMinutes?.toDouble()
            val inBedSeconds = ((inBed ?: 0.0) * 60.0).toInt()
            val stages = Algorithms.stageMinutes(phases, inBedSeconds)
            val wake = stages.firstOrNull { it.state == "WAKE" }?.minutes ?: 0.0
            val asleep = when {
                stages.isNotEmpty() && inBed != null -> (inBed - wake).coerceAtLeast(0.0)
                inBed != null -> inBed
                else -> null
            }
            val efficiency = if (stages.isNotEmpty() && inBed != null && inBed > 0.0) {
                100.0 * (asleep ?: 0.0) / inBed
            } else {
                null
            }
            val activitySteps = activity?.steps
            val stepFile = steps?.steps
            val stepCount = when {
                activitySteps != null && stepFile != null -> maxOf(activitySteps, stepFile)
                activitySteps != null -> activitySteps
                else -> stepFile
            }
            val dayChunks = heart?.chunks.orEmpty().mapNotNull { chunk ->
                val beats = chunk.bpm.filter { it in 30..220 }
                if (beats.isEmpty()) null else HrChunk(chunk.minute, beats.average())
            }
            val workoutChunks = workouts.flatMap { workout ->
                val series = workout.heartRate.ifEmpty {
                    WorkoutHr.primarySamples(workout.exercises)?.heartRate.orEmpty()
                }
                if (series.isEmpty()) return@flatMap emptyList()
                val startMinute = minuteOfDay(workout.start, zone)?.toDouble() ?: return@flatMap emptyList()
                val interval = workout.heartRateIntervalMs
                    ?: WorkoutHr.primarySamples(workout.exercises)?.recordingIntervalMs
                    ?: 1000
                WorkoutHr.toHrChunks(startMinute, interval, series)
            }
            val chunks = WorkoutHr.mergeDayAndWorkoutHr(dayChunks, workoutChunks)
            return DayInput(
                date = date,
                asleepMinutes = asleep,
                inBedMinutes = inBed,
                efficiency = efficiency,
                deviceGoalMinutes = night?.goalMinutes?.toDouble(),
                bedtimeMinute = minuteOfDay(night?.sleepStart, zone),
                sleepStart = night?.sleepStart,
                sleepEnd = night?.sleepEnd,
                phases = phases,
                stages = stages,
                rmssd = Algorithms.usableRmssd(recharge?.meanNightlyRecoveryRMSSD?.toDouble()),
                rhr = Algorithms.restingHr(recharge?.meanNightlyRecoveryRRI?.toDouble()),
                respirationMs = Algorithms.cleanSentinel(recharge?.meanNightlyRecoveryRespirationInterval?.toDouble())
                    ?.takeIf { it in 1500.0..15000.0 },
                tempDelta = Algorithms.usableTempDelta(night?.skinTemperature?.deviationFromBaseline),
                steps = stepCount,
                activityCalories = activity?.let { it.activityCalories + it.trainingCalories },
                bmrCalories = activity?.bmrCalories,
                deviceActiveMinutes = activity?.activeMinutes?.toDouble(),
                hrChunks = chunks,
                workouts = workouts.map { workout ->
                    val primary = WorkoutHr.primarySamples(workout.exercises)
                    WorkoutInput(
                        id = workout.id,
                        title = workout.sport.ifBlank { "Activity" },
                        minutes = workout.durationSeconds / 60,
                        calories = workout.calories,
                        start = workout.start,
                        heartRate = workout.heartRate.ifEmpty { primary?.heartRate.orEmpty() },
                        heartRateIntervalMs = workout.heartRateIntervalMs
                            ?: primary?.recordingIntervalMs ?: 1000,
                    )
                },
            )
        }
    }
}

internal fun minuteOfDay(iso: String?, zone: TimeZone): Int? {
    val local = localTime(iso, zone) ?: return null
    return local.hour * 60 + local.minute
}

internal fun clockLabel(iso: String?, zone: TimeZone): String? {
    val local = localTime(iso, zone) ?: return null
    return "%02d:%02d".format(local.hour, local.minute)
}

private fun localTime(iso: String?, zone: TimeZone): kotlinx.datetime.LocalDateTime? {
    val instant = parseInstant(iso) ?: return null
    return instant.toLocalDateTime(zone)
}

internal fun parseInstant(raw: String?): Instant? {
    if (raw.isNullOrBlank()) return null
    val iso = raw.trim()
    runCatching { return Instant.parse(iso) }
    val stripped = iso.replace(Regex("\\.\\d+"), "")
    return runCatching { Instant.parse(stripped) }.getOrNull()
}
