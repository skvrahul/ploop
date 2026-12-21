package app.ploop.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DeviceSyncTest {
    private val unsetUp = SetupProbe()
    private val setUp = SetupProbe(setupCompletedAt = "2026-12-12T20:00:00Z")

    private fun empty() = SyncDomain.entries.map { DomainOutcome(it, 0) }

    @Test
    fun emptySyncOnUnconfiguredBandAsksForSetup() {
        val summary = DeviceSync.summarize(unsetUp, empty(), "Polar Loop")
        assertEquals(SyncOutcomeKind.NeedsSetup, summary.kind)
        assertEquals(DeviceReadiness.NotSetUp, summary.readiness)
        assertTrue(summary.needsSetup)
        assertTrue(summary.headline.contains("not set up"))
    }

    @Test
    fun emptySyncAfterSetupBlamesTheMissingNightNotTheSetup() {
        val summary = DeviceSync.summarize(setUp, empty(), "Polar Loop")
        assertEquals(SyncOutcomeKind.NothingOnBand, summary.kind)
        assertEquals(DeviceReadiness.SetUpNoData, summary.readiness)
        assertFalse(summary.needsSetup)
    }

    @Test
    fun recordsWithoutNightsDoNotClaimNights() {
        val outcomes = listOf(
            DomainOutcome(SyncDomain.Sleep, 0),
            DomainOutcome(SyncDomain.Recharge, 0),
            DomainOutcome(SyncDomain.HeartRate, 4),
            DomainOutcome(SyncDomain.Steps, 2),
        )
        val summary = DeviceSync.summarize(setUp, outcomes, "Polar Loop")
        assertEquals(SyncOutcomeKind.Saved, summary.kind)
        assertEquals(DeviceReadiness.HasData, summary.readiness)
        assertEquals(6, summary.savedRecords)
        assertEquals(0, summary.nightsFound)
        assertTrue(summary.headline.contains("no nights yet"))
    }

    @Test
    fun nightsCountOnlySleepDomains() {
        val outcomes = listOf(
            DomainOutcome(SyncDomain.Sleep, 3),
            DomainOutcome(SyncDomain.Recharge, 2),
            DomainOutcome(SyncDomain.Sessions, 7),
        )
        val summary = DeviceSync.summarize(setUp, outcomes, "Polar Loop")
        assertEquals(5, summary.nightsFound)
        assertEquals(12, summary.savedRecords)
    }

    @Test
    fun failureCarriesTheReason() {
        val summary = DeviceSync.failure("The Loop did not answer.")
        assertEquals(SyncOutcomeKind.Failed, summary.kind)
        assertEquals("The Loop did not answer.", summary.detail)
        assertEquals(0, summary.savedRecords)
    }

    @Test
    fun domainLineSeparatesFailureFromEmptiness() {
        assertEquals(
            "Sleep · failed: 103",
            DeviceSync.domainLine(DomainOutcome(SyncDomain.Sleep, 0, "103")),
        )
        assertEquals("Sleep · none on band", DeviceSync.domainLine(DomainOutcome(SyncDomain.Sleep, 0)))
        assertEquals("Sleep · 2 nights", DeviceSync.domainLine(DomainOutcome(SyncDomain.Sleep, 2)))
    }

    @Test
    fun setupStepIsCurrentUntilDoneAndSyncStaysBlockedUntilThen() {
        assertEquals(StepState.Current, DeviceSync.stepState(BandStep.Find, false, DeviceReadiness.NotSetUp, 0))
        assertEquals(StepState.Blocked, DeviceSync.stepState(BandStep.Setup, false, DeviceReadiness.NotSetUp, 0))
        assertEquals(StepState.Blocked, DeviceSync.stepState(BandStep.Sync, false, DeviceReadiness.NotSetUp, 0))

        assertEquals(StepState.Done, DeviceSync.stepState(BandStep.Find, true, DeviceReadiness.NotSetUp, 0))
        assertEquals(StepState.Current, DeviceSync.stepState(BandStep.Setup, true, DeviceReadiness.NotSetUp, 0))
        assertEquals(StepState.Blocked, DeviceSync.stepState(BandStep.Sync, true, DeviceReadiness.NotSetUp, 0))

        assertEquals(StepState.Done, DeviceSync.stepState(BandStep.Setup, true, DeviceReadiness.SetUpNoData, 0))
        assertEquals(StepState.Current, DeviceSync.stepState(BandStep.Sync, true, DeviceReadiness.SetUpNoData, 0))
        assertEquals(StepState.Done, DeviceSync.stepState(BandStep.Sync, true, DeviceReadiness.HasData, 12))
    }

    @Test
    fun archiveStatusNeverClaimsAFreshSyncWithoutNights() {
        assertEquals(
            "No nights yet",
            DeviceSync.archiveStatus(usingSample = false, recordCount = 9, nightsOnFile = 0, syncLabel = "just now", stale = false),
        )
        assertEquals(
            "No band data",
            DeviceSync.archiveStatus(usingSample = false, recordCount = 0, nightsOnFile = 0, syncLabel = null, stale = false),
        )
        assertEquals(
            "Sample data",
            DeviceSync.archiveStatus(usingSample = true, recordCount = 40, nightsOnFile = 7, syncLabel = "just now", stale = false),
        )
        assertEquals(
            "Stale · 3 days ago",
            DeviceSync.archiveStatus(usingSample = false, recordCount = 40, nightsOnFile = 7, syncLabel = "3 days ago", stale = true),
        )
        assertEquals(
            "Synced just now",
            DeviceSync.archiveStatus(usingSample = false, recordCount = 40, nightsOnFile = 7, syncLabel = "just now", stale = false),
        )
    }

    @Test
    fun signalLabelUsesWordsNotDbm() {
        assertEquals("Signal unknown", DeviceSync.signalLabel(0))
        assertEquals("Signal strong", DeviceSync.signalLabel(-45))
        assertEquals("Signal fair", DeviceSync.signalLabel(-70))
        assertEquals("Signal weak · move closer", DeviceSync.signalLabel(-90))
    }

    @Test
    fun bandsOwnAnswerOutranksTheLocalSetupTimestamp() {
        val denied = SetupProbe(setupCompletedAt = "2026-12-10T08:00:00Z", bandReportsFtuDone = false)
        assertEquals(DeviceReadiness.NotSetUp, DeviceSync.readiness(denied, empty()))
        val summary = DeviceSync.summarize(denied, empty(), "Polar Loop")
        assertEquals(SyncOutcomeKind.NeedsSetup, summary.kind)
        assertEquals("Nothing to sync — the band reports setup as not done", summary.headline)

        val confirmed = SetupProbe(setupCompletedAt = null, bandReportsFtuDone = true)
        assertEquals(DeviceReadiness.SetUpNoData, DeviceSync.readiness(confirmed, empty()))
    }

    @Test
    fun setupOutcomesStateWhoConfirmedThem() {
        assertTrue(DeviceSync.setupWritten(true).ok)
        assertTrue(DeviceSync.setupWritten(true).headline.contains("confirmed by the band"))
        assertTrue(DeviceSync.setupWritten(null).ok)
        assertFalse(DeviceSync.setupWritten(false).ok)

        val failed = DeviceSync.setupFailed("Text '2026-12-12T23:10:40+05:30' could not be parsed", "DateTimeParseException")
        assertFalse(failed.ok)
        assertEquals("Setup was not written", failed.headline)
        assertTrue(failed.detail.contains("DateTimeParseException"))
        assertTrue(DeviceSync.setupFailed(null).detail.isNotBlank())
    }

    @Test
    fun aMissingLocalTimestampDoesNotClaimSetupWasNeverWritten() {
        assertEquals("Not confirmed on this phone", DeviceSync.knownSetupLine(null, null))
        assertEquals("Setup written from this phone", DeviceSync.knownSetupLine("2026-12-12T20:00:00Z", null))
        assertEquals("Band confirms setup", DeviceSync.knownSetupLine(null, true))
        assertEquals("Band says setup is not done", DeviceSync.knownSetupLine("2026-12-12T20:00:00Z", false))
    }

    @Test
    fun readinessPrefersEvidenceOverStoredSetupFlag() {
        val withData = listOf(DomainOutcome(SyncDomain.HeartRate, 1))
        assertEquals(DeviceReadiness.HasData, DeviceSync.readiness(unsetUp, withData))
        assertEquals(DeviceReadiness.NotSetUp, DeviceSync.readiness(unsetUp, empty()))
        assertEquals(DeviceReadiness.SetUpNoData, DeviceSync.readiness(setUp, empty()))
    }
}
