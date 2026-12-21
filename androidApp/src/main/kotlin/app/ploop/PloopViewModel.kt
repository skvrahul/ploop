package app.ploop

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import app.ploop.core.AppState
import app.ploop.core.DeviceReadiness
import app.ploop.core.DeviceSync
import app.ploop.core.LoopSupport
import app.ploop.core.PloopRepository
import app.ploop.core.Profile
import app.ploop.core.SetupAttempt
import app.ploop.core.SetupProbe
import app.ploop.core.SyncOutcomeKind
import app.ploop.core.SyncSummary
import app.ploop.core.classifyLoopName
import app.ploop.db.PloopDatabase
import app.ploop.polar.PolarLoopClient
import com.polar.sdk.api.model.PolarFirstTimeUseConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.Executors

data class SeenLoop(
    val deviceId: String,
    val name: String,
    val rssi: Int,
    val support: LoopSupport,
    val setupCompletedAt: String? = null,
) {
    val label: String get() = name.ifBlank { "Unnamed Polar device" }
    val setupDone: Boolean get() = !setupCompletedAt.isNullOrBlank()
}

/** A band ploop has synced before, so it can be reached again without scanning. */
data class KnownLoop(
    val deviceId: String,
    val name: String,
    val setupCompletedAt: String? = null,
) {
    val label: String get() = name.ifBlank { "Your Loop" }
    val setupDone: Boolean get() = !setupCompletedAt.isNullOrBlank()

    fun asSeen(): SeenLoop = SeenLoop(
        deviceId = deviceId,
        name = name,
        rssi = 0,
        support = classifyLoopName(name),
        setupCompletedAt = setupCompletedAt,
    )
}

data class BandState(
    val scanning: Boolean = false,
    val busy: Boolean = false,
    val devices: List<SeenLoop> = emptyList(),
    val selectedId: String? = null,
    val status: String = "Step 1 · find your Loop.",
    val battery: Int? = null,
    val storage: String? = null,
    val firmware: String? = null,
    val deviceId: String? = null,
    val notes: List<String> = emptyList(),
    val summary: SyncSummary? = null,
    val setupResult: SetupAttempt? = null,
    val bandReportsFtuDone: Boolean? = null,
    val checkingSetup: Boolean = false,
    val lastSyncAttemptAt: String? = null,
    val known: KnownLoop? = null,
) {
    val selected: SeenLoop? get() = devices.firstOrNull { it.deviceId == selectedId }

    /** Setup is compulsory: readiness drives whether Sync is even offered. */
    val readiness: DeviceReadiness
        get() = DeviceSync.readiness(
            SetupProbe(
                setupCompletedAt = selected?.setupCompletedAt,
                bandReportsFtuDone = bandReportsFtuDone,
            ),
            summary?.domains.orEmpty(),
        )

    /** Until the band answers, ploop must not claim either way. */
    val setupKnown: Boolean get() = bandReportsFtuDone != null || selected?.setupDone == true
}

class PloopViewModel(app: Application) : AndroidViewModel(app) {
    private val dbThread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val driver = AndroidSqliteDriver(PloopDatabase.Schema, app, "ploop.db")
    private val repo = PloopRepository(PloopDatabase(driver))
    private val devices = DeviceStore(app)
    private var polarClient: PolarLoopClient? = null
    private var scanJob: Job? = null
    private var checkJob: Job? = null

    private val _state = MutableStateFlow(AppState())
    val state = _state.asStateFlow()
    private val _band = MutableStateFlow(
        BandState(lastSyncAttemptAt = devices.lastSyncAttemptAt(), known = devices.known()),
    )
    val band = _band.asStateFlow()
    private val _notice = MutableStateFlow<String?>(null)
    val notice = _notice.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = db { repo.loadState() }
        }
    }

    fun saveProfile(profile: Profile) {
        viewModelScope.launch {
            db { repo.saveProfile(profile) }
            refresh()
        }
    }

    fun setToggle(day: String, kind: String, on: Boolean) {
        viewModelScope.launch {
            db { repo.setToggle(day, kind, on) }
            refresh()
        }
    }

    fun addNote(day: String, kind: String, text: String) {
        viewModelScope.launch {
            db { repo.addNote(day, kind, text) }
            refresh()
        }
    }

    fun addActivity(day: String, name: String, minutes: Int) {
        viewModelScope.launch {
            db { repo.addActivity(day, name, minutes) }
            refresh()
        }
    }

    fun deleteJournal(id: String) {
        viewModelScope.launch {
            db { repo.deleteJournal(id) }
            refresh()
        }
    }

    fun useSample(onLoaded: () -> Unit = {}) {
        viewModelScope.launch {
            val message = db { repo.useSample() }
            if (message != null) {
                _notice.value = message
                return@launch
            }
            _notice.value = null
            _state.value = db { repo.loadState() }
            onLoaded()
        }
    }

    fun deleteAll() {
        viewModelScope.launch {
            db { repo.clear() }
            devices.clear()
            _band.update { BandState() }
            refresh()
        }
    }

    fun import(context: Context, uri: Uri) {
        viewModelScope.launch {
            val text = try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
            } catch (_: Throwable) {
                _notice.value = "Could not read that file."
                return@launch
            }
            if (text.isNullOrBlank()) {
                _notice.value = "That file was empty."
                return@launch
            }
            val error = db { repo.importBundle(text) }
            if (error != null) {
                _notice.value = error
            } else {
                _notice.value = "Import replaced nights, journal, and targets on this phone."
                _state.value = db { repo.loadState() }
            }
        }
    }

    fun export(context: Context) {
        viewModelScope.launch {
            val file = db {
                val dir = File(context.cacheDir, "export").apply { mkdirs() }
                File(dir, "ploop-export.json").also { it.writeText(repo.exportJson()) }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(share, "Export ploop").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun scan() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _band.update {
                it.copy(scanning = true, devices = emptyList(), summary = null, status = "Looking for a Loop nearby.")
            }
            val job = launch {
                try {
                    polar().scan().collect { info ->
                        val seen = SeenLoop(
                            deviceId = info.deviceId,
                            name = info.name,
                            rssi = info.rssi,
                            support = classifyLoopName(info.name),
                            setupCompletedAt = devices.setupCompletedAt(info.deviceId),
                        )
                        _band.update { state ->
                            val next = (state.devices.filterNot { it.deviceId == seen.deviceId } + seen)
                                .sortedWith(compareBy({ it.support.ordinal }, { -it.rssi }))
                            // Auto-select the only supported Loop so the next step is obvious.
                            val supported = next.filter { it.support == LoopSupport.Supported }
                            val selection = state.selectedId
                                ?: supported.singleOrNull()?.deviceId
                            state.copy(devices = next, selectedId = selection)
                        }
                    }
                } catch (error: Throwable) {
                    _band.update { it.copy(status = error.message ?: "Scan stopped.") }
                }
            }
            withTimeoutOrNull(12_000) { job.join() }
            job.cancel()
            _band.update {
                it.copy(
                    scanning = false,
                    status = when {
                        it.devices.isEmpty() -> "No Polar device answered. Keep the Loop within arm's reach and try again."
                        it.selectedId == null -> "Step 1 · choose your Loop."
                        it.selected?.setupDone == true -> "Step 3 · sync this Loop."
                        else -> "Step 2 · first-time setup is required before syncing."
                    },
                )
            }
        }
    }

    fun bluetoothBlocked(message: String) {
        _band.update { it.copy(busy = false, checkingSetup = false, status = message) }
    }

    fun select(deviceId: String?) {
        _band.update {
            it.copy(selectedId = deviceId, summary = null, setupResult = null, bandReportsFtuDone = null)
        }
        deviceId?.let { checkSetup(it) }
    }

    /** Ask the band itself whether setup is done, so step 2 never guesses from a local flag. */
    fun checkSetup(deviceId: String) {
        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            _band.update { it.copy(checkingSetup = true, status = "Asking the band whether it is set up.") }
            val answer = try {
                polar().let { client ->
                    client.connect(deviceId)
                    client.isSetupDone(deviceId)
                }
            } catch (error: Throwable) {
                _band.update {
                    it.copy(
                        checkingSetup = false,
                        status = error.message ?: "Could not reach the band. Keep it within arm's reach.",
                    )
                }
                return@launch
            }
            _band.update { state ->
                state.copy(
                    checkingSetup = false,
                    bandReportsFtuDone = answer,
                    status = when (answer) {
                        true -> "Setup is done on this band. Step 3 · sync."
                        false -> "This band is not set up yet. Step 2 · write your profile to it."
                        null -> "The band did not report its setup state. Step 2 · write your profile to be sure."
                    },
                )
            }
        }
    }

    /** One tap on a band ploop already knows: connect by id, no scan, no setup walk-through. */
    fun syncKnown() {
        val known = _band.value.known ?: return
        _band.update { it.copy(selectedId = known.deviceId, devices = mergeKnown(it.devices, known)) }
        sync(known.asSeen())
    }

    private fun mergeKnown(devices: List<SeenLoop>, known: KnownLoop): List<SeenLoop> =
        if (devices.any { it.deviceId == known.deviceId }) devices else devices + known.asSeen()

    fun sync(device: SeenLoop) {
        if (device.support == LoopSupport.Unsupported) {
            _band.update { it.copy(status = "${device.label} is not the 2025 Polar Loop.") }
            return
        }
        viewModelScope.launch {
            _band.update { it.copy(busy = true, status = "Starting sync.", notes = emptyList(), summary = null) }
            devices.markSyncAttempt()
            val report = try {
                polar().sync(
                    deviceId = device.deviceId,
                    advertisedName = device.name,
                    days = 14,
                    setupCompletedAt = devices.setupCompletedAt(device.deviceId),
                ) { progress -> _band.update { it.copy(status = progress) } }
            } catch (error: Throwable) {
                null
            }
            if (report == null) {
                _band.update {
                    it.copy(busy = false, status = "Sync failed before it could read the band.", summary = null)
                }
                return@launch
            }
            if (report.summary.kind != SyncOutcomeKind.Failed) {
                devices.rememberDevice(report.deviceId, report.name)
            }
            if (report.summary.bandReportsFtuDone == true) {
                devices.markSetupComplete(report.deviceId)
            }
            if (report.records.isNotEmpty()) {
                db { repo.importDevice(report.records) }
            }
            _band.update {
                it.copy(
                    busy = false,
                    status = report.summary.headline,
                    summary = report.summary,
                    battery = report.battery,
                    storage = report.freeBytes?.let { free -> "${free / 1024} KB free" },
                    firmware = report.firmware,
                    deviceId = report.deviceId,
                    notes = report.notes,
                    lastSyncAttemptAt = devices.lastSyncAttemptAt(),
                    bandReportsFtuDone = report.summary.bandReportsFtuDone ?: it.bandReportsFtuDone,
                    known = devices.known(),
                )
            }
            refresh()
        }
    }

    fun firstTimeUse(deviceId: String, config: PolarFirstTimeUseConfig) {
        viewModelScope.launch {
            _band.update {
                it.copy(busy = true, status = "Writing setup to the Loop.", setupResult = null, summary = null)
            }
            try {
                val confirmed = polar().firstTimeUse(deviceId, config) { progress ->
                    _band.update { it.copy(status = progress) }
                }
                if (confirmed != false) {
                    devices.markSetupComplete(deviceId)
                    val name = _band.value.devices.firstOrNull { it.deviceId == deviceId }?.name.orEmpty()
                    devices.rememberDevice(deviceId, name)
                }
                val attempt = DeviceSync.setupWritten(confirmed)
                _band.update { state ->
                    state.copy(
                        busy = false,
                        status = attempt.headline,
                        setupResult = attempt,
                        bandReportsFtuDone = confirmed,
                        known = devices.known(),
                        devices = state.devices.map {
                            if (it.deviceId == deviceId) it.copy(setupCompletedAt = devices.setupCompletedAt(deviceId)) else it
                        },
                    )
                }
            } catch (error: Throwable) {
                Log.e("ploop", "First-time setup failed for $deviceId", error)
                val attempt = DeviceSync.setupFailed(error.message, error::class.simpleName)
                _band.update { it.copy(busy = false, status = attempt.headline, setupResult = attempt) }
            }
        }
    }

    private suspend fun <T> db(block: () -> T): T = withContext(dbThread) { block() }

    private fun polar(): PolarLoopClient = polarClient ?: PolarLoopClient(getApplication()).also { polarClient = it }

    override fun onCleared() {
        scanJob?.cancel()
        polarClient?.let { runCatching { it.shutdown() } }
        dbThread.close()
        super.onCleared()
    }
}
