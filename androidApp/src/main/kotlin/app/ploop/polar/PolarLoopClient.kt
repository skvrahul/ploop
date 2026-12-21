package app.ploop.polar

import android.content.Context
import android.util.Log
import app.ploop.core.ActivityJson
import app.ploop.core.ArchiveJson
import app.ploop.core.HeartRateChunkJson
import app.ploop.core.HeartRateDayJson
import app.ploop.core.RawRecord
import app.ploop.core.RechargeJson
import app.ploop.core.SOURCE_POLAR
import app.ploop.core.SkinTempJson
import app.ploop.core.SleepNightJson
import app.ploop.core.SleepPhaseJson
import app.ploop.core.StepsJson
import app.ploop.core.SyncDomain
import app.ploop.core.WorkoutExerciseJson
import app.ploop.core.WorkoutExerciseSamplesJson
import app.ploop.BluetoothAccess
import app.ploop.core.WorkoutHr
import app.ploop.core.WorkoutJson
import com.polar.androidcommunications.api.ble.model.DisInfo
import com.polar.sdk.api.PolarBleApi
import com.polar.sdk.api.PolarBleApiCallback
import com.polar.sdk.api.PolarBleApiDefaultImpl
import com.polar.sdk.api.model.PolarDeviceInfo
import com.polar.sdk.api.model.PolarFirstTimeUseConfig
import com.polar.sdk.api.model.PolarHealthThermometerData
import com.polar.sdk.api.model.activity.Polar247HrSamplesData
import com.polar.sdk.api.model.activity.PolarActiveTime
import com.polar.sdk.api.model.activity.PolarDailySummaryData
import com.polar.sdk.api.model.activity.PolarStepsData
import com.polar.sdk.api.model.sleep.PolarNightlyRechargeData
import com.polar.sdk.api.model.sleep.PolarSleepData
import com.polar.sdk.api.model.trainingsession.PolarExercise
import com.polar.sdk.api.model.trainingsession.PolarTrainingSession
import com.polar.sdk.api.model.trainingsession.PolarTrainingSessionReference
import fi.polar.remote.representation.protobuf.ExerciseSamples2
import fi.polar.remote.representation.protobuf.Types
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.LocalDate
import java.util.UUID

class PolarLoopClient(context: Context) : PolarBleApiCallback(), PolarGateway {
    private val appContext = context.applicationContext
    private val api: PolarBleApi = PolarBleApiDefaultImpl.defaultImplementation(
        appContext,
        setOf(
            PolarBleApi.PolarBleSdkFeature.FEATURE_HR,
            PolarBleApi.PolarBleSdkFeature.FEATURE_BATTERY_INFO,
            PolarBleApi.PolarBleSdkFeature.FEATURE_DEVICE_INFO,
            PolarBleApi.PolarBleSdkFeature.FEATURE_POLAR_FILE_TRANSFER,
            PolarBleApi.PolarBleSdkFeature.FEATURE_POLAR_SLEEP_DATA,
            PolarBleApi.PolarBleSdkFeature.FEATURE_POLAR_ACTIVITY_DATA,
            PolarBleApi.PolarBleSdkFeature.FEATURE_POLAR_TRAINING_DATA,
            PolarBleApi.PolarBleSdkFeature.FEATURE_POLAR_DEVICE_TIME_SETUP,
            // Mac polarsync relies on these for the sync handshake and skin temperature.
            PolarBleApi.PolarBleSdkFeature.FEATURE_POLAR_DEVICE_CONTROL,
            PolarBleApi.PolarBleSdkFeature.FEATURE_POLAR_TEMPERATURE_DATA,
        ),
    )

    private val connected = MutableSharedFlow<PolarDeviceInfo>(extraBufferCapacity = 4)
    private val live = MutableStateFlow<Map<String, PolarDeviceInfo>>(emptyMap())
    private val ready = MutableStateFlow(emptySet<PolarBleApi.PolarBleSdkFeature>())
    private val battery = MutableStateFlow<Int?>(null)
    private val deviceInfo = MutableStateFlow<Map<String, String>>(emptyMap())
    private val runner = PolarSyncRunner(this)

    init {
        api.setApiCallback(this)
        api.setPolarFilter(false)
        api.setAutomaticReconnection(false)
        api.setApiLogger { Log.d("ploop", it) }
    }

    fun scan() = api.searchForDevice()

    override fun deviceConnected(polarDeviceInfo: PolarDeviceInfo) {
        live.value = live.value + (polarDeviceInfo.deviceId to polarDeviceInfo)
        connected.tryEmit(polarDeviceInfo)
    }

    override fun deviceDisconnected(polarDeviceInfo: PolarDeviceInfo) {
        live.value = live.value - polarDeviceInfo.deviceId
        ready.value = emptySet()
    }

    override fun bleSdkFeatureReady(identifier: String, feature: PolarBleApi.PolarBleSdkFeature) {
        ready.value = ready.value + feature
    }

    override fun batteryLevelReceived(identifier: String, level: Int) {
        battery.value = level
    }

    override fun disInformationReceived(identifier: String, uuid: UUID, value: String) {
        deviceInfo.value = deviceInfo.value + (uuid.toString() to value)
    }

    override fun disInformationReceived(identifier: String, disInfo: DisInfo) {
        deviceInfo.value = deviceInfo.value + (disInfo.key to disInfo.value)
    }

    override fun htsNotificationReceived(identifier: String, data: PolarHealthThermometerData) = Unit

    internal suspend fun sync(
        deviceId: String,
        advertisedName: String,
        days: Int,
        setupCompletedAt: String?,
        onProgress: (String) -> Unit,
    ): SyncReport = runner.run(
        deviceId = deviceId,
        advertisedName = advertisedName,
        days = days,
        setupCompletedAt = setupCompletedAt,
        onProgress = onProgress,
    )

    /** Idempotent: a second connect while already connected must not hang on the callback. */
    override suspend fun connect(deviceId: String): String {
        if (!BluetoothAccess.granted(appContext)) throw SecurityException(BluetoothAccess.DENIED)
        if (!BluetoothAccess.radioOn(appContext)) throw IllegalStateException(BluetoothAccess.RADIO_OFF)
        live.value[deviceId]?.let { existing ->
            awaitFeatures()
            return existing.name
        }
        ready.value = emptySet()
        api.connectToDevice(deviceId)
        val info = withTimeout(CONNECT_TIMEOUT_MS) {
            connected.first { it.deviceId == deviceId || it.address.equals(deviceId, ignoreCase = true) }
        }
        awaitFeatures()
        return info.name
    }

    override suspend fun startSyncNotifications(deviceId: String): Boolean =
        api.sendInitializationAndStartSyncNotifications(deviceId)

    override suspend fun stopSyncNotifications(deviceId: String) {
        api.sendTerminateAndStopSyncNotifications(deviceId)
    }

    override suspend fun fetch(
        domain: SyncDomain,
        deviceId: String,
        from: LocalDate,
        to: LocalDate,
    ): List<RawRecord> = when (domain) {
        SyncDomain.Sleep -> api.getSleep(deviceId, from, to).mapNotNull { it.toRecord() }
        SyncDomain.Recharge -> api.getNightlyRecharge(deviceId, from, to).mapNotNull { it.toRecord() }
        SyncDomain.Steps -> api.getSteps(deviceId, from, to).mapNotNull { it.toRecord() }
        SyncDomain.Activity -> api.getDailySummaryData(deviceId, from, to).mapNotNull { it.toRecord() }
        SyncDomain.HeartRate -> api.get247HrSamples(deviceId, from, to).map { it.toRecord() }
        SyncDomain.Sessions -> api.getTrainingSessionReferences(deviceId, from, to).toList()
            .take(30)
            .map { ref -> api.getTrainingSession(deviceId, ref).toRecord(ref) }
    }

    override suspend fun battery(deviceId: String): Int? =
        battery.value ?: runCatching { api.getBatteryLevel(deviceId) }.getOrNull()?.takeIf { it in 0..100 }

    override suspend fun diskSpace(deviceId: String): Pair<Long, Long>? =
        runCatching { api.getDiskSpace(deviceId) }.getOrNull()?.let { it.freeSpace to it.totalSpace }

    override fun firmware(): String? =
        deviceInfo.value.entries.firstOrNull { it.key.contains("2a26", ignoreCase = true) }?.value

    /** Returns the band's own answer after the write, or null when it will not say. */
    suspend fun firstTimeUse(
        deviceId: String,
        config: PolarFirstTimeUseConfig,
        onProgress: (String) -> Unit,
    ): Boolean? {
        onProgress("Connecting for setup")
        connect(deviceId)
        onProgress("Writing your profile to the Loop")
        api.doFirstTimeUse(deviceId, config)
        onProgress("Asking the band to confirm setup")
        return isSetupDone(deviceId)
    }

    /** The band is the only honest source: a Loop reset elsewhere still has a local timestamp here. */
    override suspend fun isSetupDone(deviceId: String): Boolean? =
        runCatching { api.isFtuDone(deviceId) }
            .onFailure { Log.w("ploop", "isFtuDone failed for $deviceId", it) }
            .getOrNull()

    private suspend fun awaitFeatures() {
        withTimeoutOrNull(FEATURE_TIMEOUT_MS) {
            ready.first {
                PolarBleApi.PolarBleSdkFeature.FEATURE_POLAR_SLEEP_DATA in it ||
                    PolarBleApi.PolarBleSdkFeature.FEATURE_POLAR_FILE_TRANSFER in it
            }
        }
    }

    fun shutdown() {
        runCatching { api.shutDown() }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 45_000L
        const val FEATURE_TIMEOUT_MS = 20_000L
    }
}

private fun PolarSleepData.toRecord(): RawRecord? {
    val result = result ?: return null
    val date = (result.sleepResultDate ?: this.date)?.toString() ?: return null
    val start = result.sleepStartTime
    val end = result.sleepEndTime
    val duration = if (start != null && end != null) Duration.between(start, end).toMinutes().toInt() else null
    val skin = result.sleepSkinTemperatureResult?.let {
        SkinTempJson(it.sleepSkinTemperatureCelsius.toDouble(), it.deviationFromBaseLine.toDouble())
    }
    val json = SleepNightJson(
        date = date,
        sleepStart = start?.toOffsetDateTime()?.toString(),
        sleepEnd = end?.toOffsetDateTime()?.toString(),
        goalMinutes = result.sleepGoalMinutes,
        durationMinutes = duration,
        phases = result.sleepWakePhases.orEmpty().map { SleepPhaseJson(it.secondsFromSleepStart, it.state.name) },
        deviceId = result.deviceId,
        skinTemperature = skin,
    )
    return RawRecord(SOURCE_POLAR, "sleep", date, date, ArchiveJson.encode(json))
}

private fun PolarNightlyRechargeData.toRecord(): RawRecord? {
    val date = (sleepResultDate ?: createdTimestamp.toLocalDate()).toString()
    val json = RechargeJson(
        date = date,
        meanNightlyRecoveryRRI = meanNightlyRecoveryRRI,
        meanNightlyRecoveryRMSSD = meanNightlyRecoveryRMSSD,
        meanNightlyRecoveryRespirationInterval = meanNightlyRecoveryRespirationInterval,
    )
    return RawRecord(SOURCE_POLAR, "nightly_recharge", date, date, ArchiveJson.encode(json))
}

private fun PolarStepsData.toRecord(): RawRecord? {
    val day = date?.toString() ?: return null
    return RawRecord(SOURCE_POLAR, "steps", day, day, ArchiveJson.encode(StepsJson(day, steps ?: 0)))
}

private fun PolarDailySummaryData.toRecord(): RawRecord? {
    val day = date?.toString() ?: return null
    val active = activityClassTimes?.let { times ->
        listOf(
            times.timeLightActivity,
            times.timeContinuousModerateActivity,
            times.timeIntermittentModerateActivity,
            times.timeContinuousVigorousActivity,
            times.timeIntermittentVigorousActivity,
        ).sumOf { it.asMinutes() }.takeIf { it > 0 }
    }
    val json = ActivityJson(
        date = day,
        steps = steps ?: 0,
        activityCalories = activityCalories ?: 0,
        trainingCalories = trainingCalories ?: 0,
        bmrCalories = bmrCalories ?: 0,
        activeMinutes = active,
    )
    return RawRecord(SOURCE_POLAR, "activity", day, day, ArchiveJson.encode(json))
}

private fun Polar247HrSamplesData.toRecord(): RawRecord {
    val day = date.toString()
    val chunks = samples.mapNotNull { sample ->
        val bpm = sample.hrSamples.filter { it in 1..249 }
        if (bpm.isEmpty()) return@mapNotNull null
        val minute = sample.startTime.hour * 60.0 + sample.startTime.minute + sample.startTime.second / 60.0
        HeartRateChunkJson(minute, sample.triggerType.name, bpm)
    }
    return RawRecord(SOURCE_POLAR, "heart_rate", day, day, ArchiveJson.encode(HeartRateDayJson(day, chunks)))
}

private fun PolarTrainingSession.toRecord(ref: PolarTrainingSessionReference): RawRecord {
    val summary = sessionSummary
    val duration = if (summary != null && summary.hasDuration()) {
        val span = summary.duration
        span.hours * 3600 + span.minutes * 60 + span.seconds
    } else {
        0
    }
    val calories = if (summary != null && summary.hasCalories()) summary.calories else 0
    val sportId = exercises.firstOrNull()?.exerciseSummary?.sport?.value ?: 0L
    val sport = if (sportId > 0L) "Sport $sportId" else "Activity"
    val start = if (summary != null) summary.start.toIso() else null
    val day = ref.date.toString()
    val exportedExercises = exercises
        .sortedBy { it.index }
        .map { it.toWorkoutExerciseJson() }
    val primary = WorkoutHr.primarySamples(exportedExercises)
    val json = WorkoutJson(
        id = ref.path,
        date = day,
        start = start,
        durationSeconds = duration,
        calories = calories,
        sport = sport,
        exercises = exportedExercises,
        heartRate = primary?.heartRate.orEmpty(),
        heartRateIntervalMs = primary?.recordingIntervalMs,
    )
    val hrN = json.heartRate.count { it > 0 }
    Log.i(
        "ploop-polar",
        "workout ${ref.path}: $hrN HR samples @ ${json.heartRateIntervalMs ?: "n/a"} ms " +
            "(${exportedExercises.size} exercise(s))",
    )
    return RawRecord(SOURCE_POLAR, "workout", ref.path, day, ArchiveJson.encode(json))
}

private fun PolarExercise.toWorkoutExerciseJson(): WorkoutExerciseJson {
    val types = exerciseDataTypes.map { it.deviceFileName.ifBlank { it.name } }
    return WorkoutExerciseJson(
        index = index,
        path = path,
        dataTypes = types,
        samples = decodeExerciseSamples(this),
    )
}

/** Prefer absolute SAMPLES.BPB; fall back to decoded SAMPLES2.GZB deltas. */
private fun decodeExerciseSamples(exercise: PolarExercise): WorkoutExerciseSamplesJson? {
    val absolute = exercise.samples
    if (absolute != null && absolute.heartRateSamplesCount > 0) {
        val intervalMs = if (absolute.hasRecordingInterval()) {
            val span = absolute.recordingInterval
            WorkoutHr.durationToMs(span.hours, span.minutes, span.seconds, span.millis)
        } else {
            1000
        }
        val hr = WorkoutHr.sanitizeAbsolute(absolute.heartRateSamplesList)
        if (hr.any { it > 0 }) {
            return WorkoutExerciseSamplesJson(
                recordingIntervalMs = intervalMs.coerceAtLeast(1),
                heartRate = hr,
                format = "SAMPLES",
            )
        }
    }
    val advanced = exercise.samplesAdvanced ?: return null
    for (list in advanced.exerciseIntervalledSample2ListList) {
        val hr = decodeDeltaHeartRate(list)
        if (hr.none { it > 0 }) continue
        val intervalMs = if (list.hasRecordingIntervalMs()) list.recordingIntervalMs else 1000
        return WorkoutExerciseSamplesJson(
            recordingIntervalMs = (if (intervalMs > 0) intervalMs else 1000).coerceAtLeast(1),
            heartRate = hr,
            format = "SAMPLES2",
        )
    }
    return null
}

private fun decodeDeltaHeartRate(list: ExerciseSamples2.PbExerciseIntervalledSample2List): List<Int> {
    val deltas = list.heartRateSamplesList
    if (deltas.isEmpty()) return emptyList()
    val sync = buildMap {
        for (point in list.syncPointList) {
            if (!point.hasIndex()) continue
            // Match Mac: treat a non-zero absolute as a sync (hasHeartRateSample may be absent).
            val absolute = if (point.hasHeartRateSample()) point.heartRateSample else 0
            if (absolute > 0) put(point.index, absolute)
        }
    }
    return WorkoutHr.decodeDeltaHeartRate(deltas, sync)
}

private fun PolarActiveTime.asMinutes(): Int = hours * 60 + minutes

private fun Types.PbLocalDateTime.toIso(): String {
    val offset = if (hasTimeZoneOffset()) timeZoneOffset else 0
    val sign = if (offset >= 0) "+" else "-"
    val absolute = kotlin.math.abs(offset)
    return "%04d-%02d-%02dT%02d:%02d:%02d%s%02d:%02d".format(
        date.year,
        date.month,
        date.day,
        time.hour,
        time.minute,
        time.seconds,
        sign,
        absolute / 60,
        absolute % 60,
    )
}
