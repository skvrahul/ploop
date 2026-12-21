package app.ploop.core

/**
 * Pure setup/sync interpretation shared by UI and the Android sync runner.
 * A sync that transfers records is not the same as a band that has usable nights,
 * so every outcome here states what actually arrived.
 */

enum class SyncDomain(val label: String, val unit: String) {
    Sleep("Sleep", "nights"),
    Recharge("Nightly recharge", "nights"),
    Steps("Steps", "days"),
    Activity("Activity", "days"),
    HeartRate("Heart rate", "days"),
    Sessions("Workouts", "sessions"),
}

data class DomainOutcome(
    val domain: SyncDomain,
    val records: Int = 0,
    val error: String? = null,
)

/**
 * What ploop knows about the band being set up, independent of this sync's results.
 * The band's own answer outranks ploop's local record: a Loop that was reset elsewhere
 * still has a setup timestamp on this phone.
 */
data class SetupProbe(
    val setupCompletedAt: String? = null,
    val bandReportsFtuDone: Boolean? = null,
    val syncInitAccepted: Boolean = false,
    val freeBytes: Long? = null,
    val totalBytes: Long? = null,
) {
    val setupDone: Boolean get() = bandReportsFtuDone ?: !setupCompletedAt.isNullOrBlank()
}

/** Outcome of writing a profile to the band, shown next to the button that triggered it. */
data class SetupAttempt(
    val ok: Boolean,
    val headline: String,
    val detail: String,
)

enum class DeviceReadiness { NotSetUp, SetUpNoData, HasData }

enum class SyncOutcomeKind { Saved, NothingOnBand, NeedsSetup, Failed }

data class SyncSummary(
    val kind: SyncOutcomeKind,
    val headline: String,
    val detail: String,
    val savedRecords: Int,
    val nightsFound: Int,
    val readiness: DeviceReadiness,
    val domains: List<DomainOutcome>,
    /** The band's own answer from this sync, or null when it was not asked or would not say. */
    val bandReportsFtuDone: Boolean? = null,
) {
    val needsSetup: Boolean get() = kind == SyncOutcomeKind.NeedsSetup
}

/** Steps the pairing screen walks through, in order. */
enum class BandStep { Find, Setup, Sync }

enum class StepState { Blocked, Current, Done }

object DeviceSync {
    val SLEEP_DOMAINS = setOf(SyncDomain.Sleep, SyncDomain.Recharge)

    fun readiness(probe: SetupProbe, domains: List<DomainOutcome>): DeviceReadiness {
        val records = domains.sumOf { it.records }
        return when {
            records > 0 -> DeviceReadiness.HasData
            probe.setupDone -> DeviceReadiness.SetUpNoData
            else -> DeviceReadiness.NotSetUp
        }
    }

    fun summarize(probe: SetupProbe, domains: List<DomainOutcome>, deviceLabel: String): SyncSummary {
        val saved = domains.sumOf { it.records }
        val nights = domains.filter { it.domain in SLEEP_DOMAINS }.sumOf { it.records }
        val readiness = readiness(probe, domains)
        val kind = when {
            saved > 0 -> SyncOutcomeKind.Saved
            readiness == DeviceReadiness.NotSetUp -> SyncOutcomeKind.NeedsSetup
            else -> SyncOutcomeKind.NothingOnBand
        }
        val headline = when (kind) {
            SyncOutcomeKind.Saved ->
                if (nights > 0) "Saved $saved records · $nights nights" else "Saved $saved records · no nights yet"
            SyncOutcomeKind.NeedsSetup ->
                if (probe.bandReportsFtuDone == false) {
                    "Nothing to sync — the band reports setup as not done"
                } else {
                    "Nothing to sync — $deviceLabel is not set up"
                }
            SyncOutcomeKind.NothingOnBand -> "Connected, but the band has no files yet"
            SyncOutcomeKind.Failed -> "Sync failed"
        }
        val detail = when (kind) {
            SyncOutcomeKind.Saved -> if (nights > 0) {
                "Recovery needs 3 valid nights before it shows a score."
            } else {
                "Heart rate or activity arrived, but no sleep night did. Wear the Loop overnight, then sync."
            }
            SyncOutcomeKind.NeedsSetup ->
                "The Loop stores nothing until a profile is written to it. Run first-time setup, wear it, then sync."
            SyncOutcomeKind.NothingOnBand ->
                "Setup is done, so the band is still recording its first night. Wear it overnight, then sync."
            SyncOutcomeKind.Failed -> "No records were read."
        }
        return SyncSummary(
            kind = kind,
            headline = headline,
            detail = detail,
            savedRecords = saved,
            nightsFound = nights,
            readiness = readiness,
            domains = domains,
            bandReportsFtuDone = probe.bandReportsFtuDone,
        )
    }

    fun failure(message: String, domains: List<DomainOutcome> = emptyList()): SyncSummary = SyncSummary(
        kind = SyncOutcomeKind.Failed,
        headline = "Sync failed",
        detail = message,
        savedRecords = 0,
        nightsFound = 0,
        readiness = DeviceReadiness.NotSetUp,
        domains = domains,
    )

    /**
     * Line under a remembered band. A missing local timestamp is not evidence the band
     * was never set up: ploop only records a write that succeeded from this phone.
     */
    fun knownSetupLine(localSetupAt: String?, bandReportsFtuDone: Boolean?): String = when (bandReportsFtuDone) {
        true -> "Band confirms setup"
        false -> "Band says setup is not done"
        null -> if (!localSetupAt.isNullOrBlank()) "Setup written from this phone" else "Not confirmed on this phone"
    }

    /** [bandConfirmed] is the band's own answer, or null when it would not say. */
    fun setupWritten(bandConfirmed: Boolean?): SetupAttempt = when (bandConfirmed) {
        true -> SetupAttempt(
            ok = true,
            headline = "Setup written and confirmed by the band",
            detail = "Wear the Loop, then sync. Recovery needs 3 valid nights before it shows a score.",
        )
        null -> SetupAttempt(
            ok = true,
            headline = "Setup written",
            detail = "The band did not report its setup state, so sync is the real test. Wear it, then sync.",
        )
        false -> SetupAttempt(
            ok = false,
            headline = "The band still reports setup as not done",
            detail = "The write went through but the Loop did not accept it. Keep it within arm's reach and write setup again.",
        )
    }

    fun setupFailed(message: String?, errorName: String? = null): SetupAttempt = SetupAttempt(
        ok = false,
        headline = "Setup was not written",
        detail = listOfNotNull(message?.takeIf { it.isNotBlank() }, errorName?.let { "($it)" })
            .joinToString(" ")
            .ifBlank { "The Loop did not answer. Keep it within arm's reach and try again." },
    )

    fun domainLine(outcome: DomainOutcome): String = when {
        outcome.error != null -> "${outcome.domain.label} · failed: ${outcome.error}"
        outcome.records == 0 -> "${outcome.domain.label} · none on band"
        else -> "${outcome.domain.label} · ${outcome.records} ${outcome.domain.unit}"
    }

    /** Plain words beat raw dBm in a picker. */
    fun signalLabel(rssi: Int): String = when {
        rssi == 0 -> "Signal unknown"
        rssi >= -60 -> "Signal strong"
        rssi >= -75 -> "Signal fair"
        else -> "Signal weak · move closer"
    }

    fun supportHeadline(support: LoopSupport): String = when (support) {
        LoopSupport.Supported -> "Supported"
        LoopSupport.Unconfirmed -> "Unconfirmed model"
        LoopSupport.Unsupported -> "Not supported"
    }

    fun supportDetail(support: LoopSupport): String = when (support) {
        LoopSupport.Supported -> "2025 screenless Polar Loop"
        LoopSupport.Unconfirmed -> "The advertisement did not name a model. Select it only if this is your Loop."
        LoopSupport.Unsupported -> "ploop only reads the 2025 Polar Loop (Loop Gen 2)."
    }

    fun stepState(step: BandStep, hasSelection: Boolean, readiness: DeviceReadiness, syncedRecords: Int): StepState =
        when (step) {
            BandStep.Find -> if (hasSelection) StepState.Done else StepState.Current
            BandStep.Setup -> when {
                !hasSelection -> StepState.Blocked
                readiness == DeviceReadiness.NotSetUp -> StepState.Current
                else -> StepState.Done
            }
            BandStep.Sync -> when {
                !hasSelection -> StepState.Blocked
                readiness == DeviceReadiness.NotSetUp -> StepState.Blocked
                syncedRecords > 0 -> StepState.Done
                else -> StepState.Current
            }
        }

    /** Honest one-liner for Today/Settings: never claim fresh data the archive does not have. */
    fun archiveStatus(usingSample: Boolean, recordCount: Int, nightsOnFile: Int, syncLabel: String?, stale: Boolean): String =
        when {
            usingSample -> "Sample data"
            recordCount == 0 -> "No band data"
            nightsOnFile == 0 -> "No nights yet"
            stale -> "Stale · ${syncLabel ?: "unknown"}"
            else -> "Synced ${syncLabel ?: "recently"}"
        }
}
