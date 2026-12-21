package app.ploop.polar

import app.ploop.core.DeviceSync
import app.ploop.core.DomainOutcome
import app.ploop.core.LoopSupport
import app.ploop.core.RawRecord
import app.ploop.core.SetupProbe
import app.ploop.core.SyncDomain
import app.ploop.core.SyncSummary
import app.ploop.core.classifyLoopName
import java.time.LocalDate

/** Everything the sync needs from a band, with no Polar SDK types in the signature. */
internal interface PolarGateway {
    /** Returns the connected device name, or throws with a readable reason. */
    suspend fun connect(deviceId: String): String

    /** The band's own setup state, or null when it will not answer. */
    suspend fun isSetupDone(deviceId: String): Boolean?

    /** Polar's sync-notification handshake; false means the band refused it. */
    suspend fun startSyncNotifications(deviceId: String): Boolean

    suspend fun stopSyncNotifications(deviceId: String)

    suspend fun fetch(domain: SyncDomain, deviceId: String, from: LocalDate, to: LocalDate): List<RawRecord>

    suspend fun battery(deviceId: String): Int?

    suspend fun diskSpace(deviceId: String): Pair<Long, Long>?

    fun firmware(): String?
}

internal data class SyncReport(
    val summary: SyncSummary,
    val records: List<RawRecord>,
    val deviceId: String,
    val name: String,
    val battery: Int?,
    val freeBytes: Long?,
    val totalBytes: Long?,
    val firmware: String?,
    val notes: List<String>,
)

/**
 * Orchestrates one sync: connect, sync-notification handshake, each domain, then an honest verdict.
 * Kept free of SDK types so it can be driven by a fake gateway in tests.
 */
internal class PolarSyncRunner(private val gateway: PolarGateway) {

    suspend fun run(
        deviceId: String,
        advertisedName: String,
        days: Int,
        setupCompletedAt: String?,
        today: LocalDate = LocalDate.now(),
        onProgress: (String) -> Unit = {},
    ): SyncReport {
        val label = advertisedName.ifBlank { deviceId }
        if (classifyLoopName(advertisedName) == LoopSupport.Unsupported) {
            return failed(
                deviceId,
                label,
                "$label is not the 2025 Polar Loop. ploop does not read Polar Loop 2.",
            )
        }
        onProgress("Connecting to $label")
        val name = try {
            gateway.connect(deviceId)
        } catch (error: Throwable) {
            return failed(
                deviceId,
                label,
                error.message ?: "The Loop did not answer. It may still be bonded to another phone.",
            )
        }
        if (classifyLoopName(name) == LoopSupport.Unsupported) {
            return failed(deviceId, name.ifBlank { label }, "$name is not the 2025 Polar Loop.")
        }

        val notes = mutableListOf<String>()
        onProgress("Checking whether the band is set up")
        val bandReportsFtuDone = runCatching { gateway.isSetupDone(deviceId) }.getOrNull()
        if (bandReportsFtuDone == false) {
            notes += "The band reports first-time setup as not done, so it has no files to hand over."
        }
        onProgress("Opening the band's file session")
        val syncInit = try {
            gateway.startSyncNotifications(deviceId)
        } catch (error: Throwable) {
            notes += "The band refused the sync handshake: ${error.message ?: error::class.simpleName}"
            false
        }
        if (!syncInit) {
            notes += "Reading without Polar's sync handshake. Some files may be unavailable."
        }

        val to = today
        val from = to.minusDays((days.coerceIn(1, 30) - 1).toLong())
        val records = mutableListOf<RawRecord>()
        val outcomes = mutableListOf<DomainOutcome>()
        for (domain in SyncDomain.entries) {
            onProgress("Reading ${domain.label.lowercase()}")
            try {
                val fetched = gateway.fetch(domain, deviceId, from, to)
                records += fetched
                outcomes += DomainOutcome(domain, fetched.size)
            } catch (error: Throwable) {
                outcomes += DomainOutcome(domain, 0, error.message ?: error::class.simpleName ?: "unknown error")
            }
        }

        val battery = runCatching { gateway.battery(deviceId) }.getOrNull()
        val disk = runCatching { gateway.diskSpace(deviceId) }.getOrNull()
        runCatching { gateway.stopSyncNotifications(deviceId) }

        val probe = SetupProbe(
            setupCompletedAt = setupCompletedAt,
            bandReportsFtuDone = bandReportsFtuDone,
            syncInitAccepted = syncInit,
            freeBytes = disk?.first,
            totalBytes = disk?.second,
        )
        val summary = DeviceSync.summarize(probe, outcomes, name.ifBlank { label })
        notes += "ploop did not delete anything on the band."
        return SyncReport(
            summary = summary,
            records = records,
            deviceId = deviceId,
            name = name.ifBlank { label },
            battery = battery,
            freeBytes = disk?.first,
            totalBytes = disk?.second,
            firmware = gateway.firmware(),
            notes = notes,
        )
    }

    private fun failed(deviceId: String, name: String, message: String) = SyncReport(
        summary = DeviceSync.failure(message),
        records = emptyList(),
        deviceId = deviceId,
        name = name,
        battery = null,
        freeBytes = null,
        totalBytes = null,
        firmware = null,
        notes = emptyList(),
    )
}
