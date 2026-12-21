package app.ploop.core

import kotlinx.serialization.Serializable

/** The 2025 screenless Polar Loop. SDK docs call this generation Loop Gen 2. Not the older Loop 2. */
const val POLAR_LOOP_GEN2_CURRENT = "POLAR_LOOP_GEN2_CURRENT"

const val WELLNESS =
    "ploop is fitness and wellness software. It does not diagnose, detect disease, or tell you what treatment to take."

const val SOURCE_SAMPLE = "sample"
const val SOURCE_POLAR = "polar-ble-sdk"

enum class LoopSupport { Supported, Unconfirmed, Unsupported }

fun classifyLoopName(name: String): LoopSupport {
    val n = name.lowercase()
    if ("loop 2" in n || "loop2" in n) return LoopSupport.Unsupported
    if ("loop" in n) return LoopSupport.Supported
    if (n.isBlank() || n == "polar") return LoopSupport.Unconfirmed
    return LoopSupport.Unsupported
}

object JournalKinds {
    val toggles = listOf(
        "alcohol" to "Alcohol",
        "late_meal" to "Late meal",
        "caffeine_late" to "Caffeine late",
        "sick" to "Sick",
        "travel" to "Travel",
        "stress" to "Stressful day",
        "sauna" to "Sauna",
        "meditation" to "Meditation",
    )
    const val NOTE = "note"
    const val MEDICATION = "medication"
    const val ACTIVITY = "activity"

    fun label(kind: String): String = toggles.firstOrNull { it.first == kind }?.second ?: kind
    fun isToggle(kind: String): Boolean = toggles.any { it.first == kind }
}

@Serializable
data class Profile(
    val displayName: String = "",
    val sleepGoalMinutes: Int? = null,
    val sex: String = "",
    val maxHr: Int? = null,
    val restingHr: Int? = null,
    val theme: String = "dark",
)

@Serializable
data class RawRecord(
    val source: String,
    val dataType: String,
    val sourceRecordId: String,
    val recordedOn: String,
    val payload: String,
    val ingestedAt: String = "",
)

@Serializable
data class JournalEntry(
    val id: String,
    val day: String,
    val kind: String,
    val value: String? = null,
    val note: String? = null,
)

data class HrChunk(val minute: Double, val bpm: Double)

data class PhaseMark(val seconds: Int, val state: String)

data class WorkoutInput(
    val id: String,
    val title: String,
    val minutes: Int,
    val calories: Int,
    val start: String?,
    /** Exercise heart rate as recorded by the band, one sample per [heartRateIntervalMs]. */
    val heartRate: List<Int> = emptyList(),
    val heartRateIntervalMs: Int = 1000,
)

data class DayInput(
    val date: String,
    val asleepMinutes: Double? = null,
    val inBedMinutes: Double? = null,
    val efficiency: Double? = null,
    val deviceGoalMinutes: Double? = null,
    val bedtimeMinute: Int? = null,
    val sleepStart: String? = null,
    val sleepEnd: String? = null,
    val phases: List<PhaseMark> = emptyList(),
    val stages: List<StageMinutes> = emptyList(),
    val rmssd: Double? = null,
    val rhr: Double? = null,
    val respirationMs: Double? = null,
    val tempDelta: Double? = null,
    val steps: Int? = null,
    val activityCalories: Int? = null,
    val bmrCalories: Int? = null,
    val deviceActiveMinutes: Double? = null,
    val hrChunks: List<HrChunk> = emptyList(),
    val workouts: List<WorkoutInput> = emptyList(),
) {
    val isValid: Boolean get() = asleepMinutes != null || rmssd != null || rhr != null
}

data class StageMinutes(val state: String, val label: String, val minutes: Double)

data class ComponentView(
    val key: String,
    val label: String,
    val display: String,
    val effect: String,
    val detail: String,
    val lookback: String = "",
    val range: String = "",
)

data class RecoveryView(
    val status: String,
    val value: Int?,
    val label: String,
    val confidence: Double?,
    val confidenceLabel: String?,
    val nightsOnFile: Int,
    val components: List<ComponentView>,
    val formula: String,
    val expression: String,
    val respirationNote: String?,
)

data class RestView(
    val asleepMinutes: Double?,
    val inBedMinutes: Double?,
    val score: Int?,
    val efficiency: Double?,
    val summary: String,
    val stages: List<StageMinutes>,
    val regularityNote: String?,
    val formula: String,
    val goalMinutes: Double? = null,
    val goalAssumed: Boolean = false,
    val stageNote: String? = null,
)

data class WorkoutView(
    val id: String,
    val title: String,
    val minutes: Int,
    val calories: Int,
    val time: String?,
    /** Minutes are relative to the start of the session, not the day. */
    val hrSamples: List<HrSample> = emptyList(),
    val avgBpm: Int? = null,
    val peakBpm: Int? = null,
    val lowBpm: Int? = null,
    val hrCoveredMinutes: Int? = null,
    val zones: List<HrZoneMinutes> = emptyList(),
    val trimp: Double? = null,
    /** This session's share of the day's TRIMP, when both are measured. */
    val dayLoadSharePct: Int? = null,
    val maxHrUsed: Int? = null,
    val restHrUsed: Int? = null,
    val maxHrAssumed: Boolean = false,
    val restHrAssumed: Boolean = false,
    val sexAssumed: Boolean = false,
    val female: Boolean = false,
) {
    val hasHeartRate: Boolean get() = hrSamples.isNotEmpty()
}

/** [minute] is minutes from midnight for a day, or minutes from the session start. Fractions keep 1 Hz samples apart. */
data class HrSample(val minute: Double, val bpm: Int)

data class HrZoneMinutes(val label: String, val minutes: Int)

data class LoadView(
    val status: String,
    val value: Double?,
    val label: String,
    val method: String,
    val methodNote: String,
    val trimp: Double?,
    val activeMinutes: Double?,
    val steps: Int?,
    val activeCalories: Int?,
    val bmrCalories: Int?,
    val workouts: List<WorkoutView>,
    val formula: String,
    val assumptions: List<String> = emptyList(),
    val maxHrAssumed: Boolean = false,
    val restHrAssumed: Boolean = false,
    val sexAssumed: Boolean = false,
    val maxHrUsed: Int? = null,
    val restHrUsed: Int? = null,
    val hrSamples: List<HrSample> = emptyList(),
    val hrCoveredMinutes: Int? = null,
    val zones: List<HrZoneMinutes> = emptyList(),
)

data class BaselineView(
    val hrv: String?,
    val hrvDelta: String?,
    val rhr: String?,
    val rhrDelta: String?,
    val temp: String?,
    val note: String,
    val hrvDeltaPct: Int? = null,
    val rhrDeltaPct: Int? = null,
    val comparedNights: Int = 0,
)

data class Reading(
    val title: String,
    val body: String,
    val caveat: String? = null,
    val action: String? = null,
)

/** [workoutId] is set when the row opens a session, so the timeline can be tapped through. */
data class TimelineItem(val time: String, val title: String, val workoutId: String? = null)

data class DayView(
    val date: String,
    val recovery: RecoveryView,
    val rest: RestView,
    val load: LoadView,
    val baseline: BaselineView,
    val timeline: List<TimelineItem>,
    val suggestion: String,
    val phases: List<PhaseMark>,
    val inBedSeconds: Int,
    val hrvMs: Double?,
    val rhrBpm: Double?,
    val tempDelta: Double?,
    val journal: List<JournalEntry>,
    val reading: Reading = Reading("", ""),
    val retrospective: Reading = Reading("", ""),
    val sleepStartLabel: String? = null,
    val sleepEndLabel: String? = null,
)

data class Insight(val title: String, val body: String)

data class Correlation(
    val kind: String,
    val label: String,
    val taggedN: Int,
    val otherN: Int,
    val deltaMinutes: Int,
)

data class AppState(
    val profile: Profile = Profile(),
    val days: List<DayView> = emptyList(),
    val defaultDate: String? = null,
    val correlations: List<Correlation> = emptyList(),
    val insights: List<Insight> = emptyList(),
    val usingSample: Boolean = false,
    val recordCount: Int = 0,
    val nightsOnFile: Int = 0,
    val lastIngestedAt: String? = null,
)
