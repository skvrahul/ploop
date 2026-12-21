package app.ploop.core

import app.ploop.db.PloopDatabase
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlinx.serialization.Serializable
import kotlin.random.Random

class PloopRepository(private val db: PloopDatabase) {
    fun loadState(): AppState {
        val zone = TimeZone.currentSystemDefault()
        val profile = readProfile()
        val records = readRecords()
        val journal = readJournal()
        val inputs = Archive.days(records, zone)
        val days = Scoring.build(inputs, profile, journal, zone)
        val links = Scoring.correlations(inputs, journal)
        val nights = inputs.count { it.isValid }
        val home = days.lastOrNull { it.rest.asleepMinutes != null } ?: days.lastOrNull()
        return AppState(
            profile = profile,
            days = days,
            defaultDate = home?.date,
            correlations = links,
            insights = Scoring.insights(home, links, nights),
            usingSample = records.isNotEmpty() && records.all { it.source == SOURCE_SAMPLE },
            recordCount = records.size,
            nightsOnFile = nights,
            lastIngestedAt = records.map { it.ingestedAt }.filter { it.isNotBlank() && it != "sample" }.maxOrNull(),
        )
    }

    fun saveProfile(profile: Profile) {
        db.ploopQueries.upsertProfile(
            display_name = profile.displayName.trim(),
            sleep_goal_minutes = profile.sleepGoalMinutes?.toLong(),
            sex = profile.sex,
            max_hr = profile.maxHr?.toLong(),
            resting_hr = profile.restingHr?.toLong(),
            theme = if (profile.theme == "light") "light" else "dark",
        )
    }

    fun setToggle(day: String, kind: String, on: Boolean) {
        require(JournalKinds.isToggle(kind))
        val existing = db.ploopQueries.journalFor(day, kind).executeAsList()
        if (!on) {
            existing.forEach { db.ploopQueries.softDeleteJournal(now(), it.id) }
            return
        }
        if (existing.isNotEmpty()) return
        db.ploopQueries.insertJournal(
            id = randomId(),
            day = day,
            kind = kind,
            entry_value = "yes",
            note = null,
            created_at = now(),
        )
    }

    fun addNote(day: String, kind: String, text: String) {
        require(kind == JournalKinds.NOTE || kind == JournalKinds.MEDICATION)
        db.ploopQueries.journalFor(day, kind).executeAsList().forEach {
            db.ploopQueries.softDeleteJournal(now(), it.id)
        }
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        db.ploopQueries.insertJournal(
            id = randomId(),
            day = day,
            kind = kind,
            entry_value = null,
            note = trimmed.take(500),
            created_at = now(),
        )
    }

    fun addActivity(day: String, name: String, minutes: Int) {
        val title = name.trim().ifBlank { "Activity" }.take(80)
        val bounded = minutes.coerceIn(1, 600)
        db.ploopQueries.insertJournal(randomId(), day, JournalKinds.ACTIVITY, bounded.toString(), title, now())
    }

    fun deleteJournal(id: String) {
        db.ploopQueries.softDeleteJournal(now(), id)
    }

    fun useSample(): String? {
        if (readRecords().any { it.source != SOURCE_SAMPLE }) {
            return "Sample nights only load into an empty archive."
        }
        val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
        db.transaction {
            db.ploopQueries.deleteBySource(SOURCE_SAMPLE)
            SampleArchive.records(today, now()).forEach { insert(it) }
        }
        return null
    }

    fun importDevice(records: List<RawRecord>) {
        val stamped = now()
        db.transaction {
            db.ploopQueries.deleteBySource(SOURCE_SAMPLE)
            records.forEach { insert(it.copy(source = it.source.ifBlank { SOURCE_POLAR }, ingestedAt = it.ingestedAt.ifBlank { stamped })) }
        }
    }

    fun importBundle(json: String): String? {
        val bundle = try {
            ArchiveJson.format.decodeFromString<ExportBundle>(json)
        } catch (_: Throwable) {
            return "That file is not a ploop export."
        }
        if (bundle.schemaVersion != 1) return "This export version is not supported."
        val stamped = now()
        db.transaction {
            db.ploopQueries.deleteAllRecords()
            db.ploopQueries.deleteAllJournal()
            saveProfile(bundle.profile)
            bundle.records.forEach { insert(it) }
            bundle.journal.forEach { entry ->
                db.ploopQueries.insertJournal(
                    id = entry.id.ifBlank { randomId() },
                    day = entry.day,
                    kind = entry.kind,
                    entry_value = entry.value,
                    note = entry.note,
                    created_at = stamped,
                )
            }
        }
        return null
    }

    fun clear() {
        db.transaction {
            db.ploopQueries.deleteAllRecords()
            db.ploopQueries.deleteAllJournal()
        }
    }

    fun exportJson(): String {
        val bundle = ExportBundle(
            profile = readProfile(),
            journal = readJournal(),
            records = readRecords(),
            algorithms = mapOf(
                Algorithms.RECOVERY_ID to Algorithms.RECOVERY_VERSION,
                Algorithms.REST_ID to Algorithms.REST_VERSION,
                Algorithms.LOAD_ID to Algorithms.LOAD_VERSION,
            ),
        )
        return ArchiveJson.format.encodeToString(bundle)
    }

    private fun insert(record: RawRecord) {
        db.ploopQueries.upsertRecord(
            source = record.source,
            data_type = record.dataType,
            source_record_id = record.sourceRecordId,
            recorded_on = record.recordedOn,
            payload = record.payload,
            ingested_at = record.ingestedAt.ifBlank { now() },
        )
    }

    private fun readProfile(): Profile {
        val row = db.ploopQueries.selectProfile().executeAsOneOrNull() ?: return Profile()
        return Profile(
            displayName = row.display_name,
            sleepGoalMinutes = row.sleep_goal_minutes?.toInt(),
            sex = row.sex,
            maxHr = row.max_hr?.toInt(),
            restingHr = row.resting_hr?.toInt(),
            theme = row.theme,
        )
    }

    private fun readRecords(): List<RawRecord> =
        db.ploopQueries.allRecords().executeAsList().map {
            RawRecord(it.source, it.data_type, it.source_record_id, it.recorded_on, it.payload, it.ingested_at)
        }

    private fun readJournal(): List<JournalEntry> =
        db.ploopQueries.activeJournal().executeAsList().map {
            JournalEntry(it.id, it.day, it.kind, it.entry_value, it.note)
        }

    private fun now(): String = Clock.System.now().toString()
}

@Serializable
data class ExportBundle(
    val schemaVersion: Int = 1,
    val device: String = POLAR_LOOP_GEN2_CURRENT,
    val algorithms: Map<String, String>,
    val profile: Profile,
    val journal: List<JournalEntry>,
    val records: List<RawRecord>,
)

private fun randomId(): String = buildString(32) {
    val alphabet = "0123456789abcdef"
    repeat(32) { append(alphabet[Random.nextInt(alphabet.length)]) }
}
