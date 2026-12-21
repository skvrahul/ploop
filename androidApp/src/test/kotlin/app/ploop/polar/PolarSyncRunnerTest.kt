package app.ploop.polar

import app.ploop.core.RawRecord
import app.ploop.core.SyncDomain
import app.ploop.core.SyncOutcomeKind
import kotlinx.coroutines.test.runTest
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Drives the sync orchestration through a fake band, which is the only way to cover
 * the failure modes a real Loop produces: refused handshakes, PsFTP 103 on every day
 * file, and a band that is simply not set up yet.
 */
class PolarSyncRunnerTest {

    private class FakeGateway(
        private val name: String = "Polar Loop A1B2C3D4",
        private val connectError: Throwable? = null,
        private val syncInit: Boolean = true,
        private val syncInitError: Throwable? = null,
        private val records: Map<SyncDomain, List<RawRecord>> = emptyMap(),
        private val errors: Map<SyncDomain, Throwable> = emptyMap(),
        private val ftuDone: Boolean? = null,
    ) : PolarGateway {
        val connects = mutableListOf<String>()
        var started = 0
        var stopped = 0
        val fetched = mutableListOf<SyncDomain>()
        var window: Pair<LocalDate, LocalDate>? = null

        override suspend fun connect(deviceId: String): String {
            connects += deviceId
            connectError?.let { throw it }
            return name
        }

        override suspend fun isSetupDone(deviceId: String): Boolean? = ftuDone

        override suspend fun startSyncNotifications(deviceId: String): Boolean {
            started++
            syncInitError?.let { throw it }
            return syncInit
        }

        override suspend fun stopSyncNotifications(deviceId: String) {
            stopped++
        }

        override suspend fun fetch(
            domain: SyncDomain,
            deviceId: String,
            from: LocalDate,
            to: LocalDate,
        ): List<RawRecord> {
            fetched += domain
            window = from to to
            errors[domain]?.let { throw it }
            return records[domain].orEmpty()
        }

        override suspend fun battery(deviceId: String): Int? = 82

        override suspend fun diskSpace(deviceId: String): Pair<Long, Long>? = 1_000L to 4_000L

        override fun firmware(): String? = "2.1.9"
    }

    private fun record(type: String, day: String) =
        RawRecord(source = "polar", dataType = type, sourceRecordId = "$type-$day", recordedOn = day, payload = "{}")

    @Test
    fun unconfiguredBandReportsNeedsSetupAndStillClosesTheSession() = runTest {
        val gateway = FakeGateway()
        val report = PolarSyncRunner(gateway).run(
            deviceId = "A1B2C3D4",
            advertisedName = "Polar Loop A1B2C3D4",
            days = 7,
            setupCompletedAt = null,
            today = LocalDate.of(2026, 12, 12),
        )
        assertEquals(SyncOutcomeKind.NeedsSetup, report.summary.kind)
        assertTrue(report.records.isEmpty())
        assertEquals(1, gateway.started)
        assertEquals(1, gateway.stopped)
        assertEquals(SyncDomain.entries.toList(), gateway.fetched.toList())
    }

    @Test
    fun everyDayFileFailingIsReportedPerDomainNotAsSuccess() = runTest {
        val gateway = FakeGateway(
            errors = SyncDomain.entries.associateWith { IllegalStateException("103") },
        )
        val report = PolarSyncRunner(gateway).run("A1B2C3D4", "Polar Loop", 7, setupCompletedAt = "2026-12-10T08:00:00Z")
        assertEquals(SyncOutcomeKind.NothingOnBand, report.summary.kind)
        assertEquals(SyncDomain.entries.size, report.summary.domains.size)
        assertTrue(report.summary.domains.all { it.error == "103" })
    }

    @Test
    fun heartRateWithoutSleepSavesRecordsButClaimsNoNights() = runTest {
        val gateway = FakeGateway(
            records = mapOf(
                SyncDomain.HeartRate to listOf(record("hr", "2026-12-11"), record("hr", "2026-12-12")),
                SyncDomain.Steps to listOf(record("steps", "2026-12-12")),
            ),
        )
        val report = PolarSyncRunner(gateway).run("A1B2C3D4", "Polar Loop", 7, setupCompletedAt = "2026-12-10T08:00:00Z")
        assertEquals(SyncOutcomeKind.Saved, report.summary.kind)
        assertEquals(3, report.records.size)
        assertEquals(0, report.summary.nightsFound)
        assertEquals(82, report.battery)
        assertEquals(1_000L, report.freeBytes)
    }

    /** A Loop reset elsewhere still has a local setup timestamp, so the band's answer wins. */
    @Test
    fun bandDenyingSetupOverridesPloopsStoredTimestamp() = runTest {
        val gateway = FakeGateway(ftuDone = false)
        val report = PolarSyncRunner(gateway).run("A1B2C3D4", "Polar Loop", 7, setupCompletedAt = "2026-12-10T08:00:00Z")
        assertEquals(SyncOutcomeKind.NeedsSetup, report.summary.kind)
        assertTrue(report.summary.headline.contains("reports setup as not done"))
        assertTrue(report.notes.any { it.contains("no files to hand over") })
    }

    @Test
    fun refusedHandshakeIsNotedAndTheSyncContinues() = runTest {
        val gateway = FakeGateway(
            syncInitError = IllegalStateException("device busy"),
            records = mapOf(SyncDomain.Sleep to listOf(record("sleep", "2026-12-11"))),
        )
        val report = PolarSyncRunner(gateway).run("A1B2C3D4", "Polar Loop", 7, setupCompletedAt = "2026-12-10T08:00:00Z")
        assertEquals(SyncOutcomeKind.Saved, report.summary.kind)
        assertEquals(1, report.summary.nightsFound)
        assertTrue(report.notes.any { it.contains("device busy") })
        assertTrue(report.notes.any { it.contains("without Polar's sync handshake") })
    }

    @Test
    fun connectFailureSurfacesTheReasonAndNeverTouchesTheBand() = runTest {
        val gateway = FakeGateway(connectError = IllegalStateException("The Loop did not answer."))
        val report = PolarSyncRunner(gateway).run("A1B2C3D4", "Polar Loop", 7, setupCompletedAt = null)
        assertEquals(SyncOutcomeKind.Failed, report.summary.kind)
        assertEquals("The Loop did not answer.", report.summary.detail)
        assertEquals(0, gateway.started)
        assertTrue(gateway.fetched.isEmpty())
    }

    @Test
    fun loop2IsRejectedBeforeConnecting() = runTest {
        val gateway = FakeGateway(name = "Polar Loop 2 ABCDEF")
        val report = PolarSyncRunner(gateway).run("ABCDEF", "Polar Loop 2 ABCDEF", 7, setupCompletedAt = null)
        assertEquals(SyncOutcomeKind.Failed, report.summary.kind)
        assertTrue(gateway.connects.isEmpty())
    }

    @Test
    fun readWindowCoversTheRequestedDaysInclusive() = runTest {
        val gateway = FakeGateway()
        PolarSyncRunner(gateway).run(
            deviceId = "A1B2C3D4",
            advertisedName = "Polar Loop",
            days = 7,
            setupCompletedAt = "2026-12-10T08:00:00Z",
            today = LocalDate.of(2026, 12, 12),
        )
        assertEquals(LocalDate.of(2026, 12, 6) to LocalDate.of(2026, 12, 12), gateway.window)
    }

    @Test
    fun progressNarratesConnectHandshakeAndEachDomain() = runTest {
        val steps = mutableListOf<String>()
        PolarSyncRunner(FakeGateway()).run(
            deviceId = "A1B2C3D4",
            advertisedName = "Polar Loop",
            days = 7,
            setupCompletedAt = null,
            today = LocalDate.of(2026, 12, 12),
            onProgress = { steps += it },
        )
        assertTrue(steps.first().startsWith("Connecting"))
        assertTrue(steps.any { it.contains("set up") })
        assertTrue(steps.any { it.contains("file session") })
        assertFalse(steps.any { it.contains("Saved") })
        assertEquals(SyncDomain.entries.size + 3, steps.size)
    }
}
