package app.ploop.core

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.ploop.db.PloopDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RepositoryTest {
    @Test
    fun importingTheSameRecordTwiceDoesNotDuplicateIt() {
        val repo = repo()
        val record = RawRecord(SOURCE_POLAR, "steps", "2026-12-01", "2026-12-01", """{"date":"2026-12-01","steps":100}""")
        repo.importDevice(listOf(record))
        repo.importDevice(listOf(record.copy(payload = """{"date":"2026-12-01","steps":140}""")))
        val state = repo.loadState()
        assertEquals(1, state.recordCount)
        assertFalse(state.usingSample)
        assertEquals(140, state.days.single().load.steps)
    }

    @Test
    fun sampleArchiveScoresAndExportOmitsSecrets() {
        val repo = repo()
        assertNull(repo.useSample())
        val state = repo.loadState()
        assertTrue(state.usingSample)
        assertTrue(state.nightsOnFile >= 14)
        assertEquals("score", state.days.last().recovery.status)
        val exported = repo.exportJson()
        assertTrue("recovery.open" in exported)
        assertTrue("api_key" !in exported)
        assertEquals("Sample nights only load into an empty archive.", repoAfterDevice(repo))
    }

    @Test
    fun importRestoresAnExportAndRejectsUnknownFiles() {
        val repo = repo()
        assertNull(repo.useSample())
        val day = repo.loadState().defaultDate!!
        repo.setToggle(day, "travel", true)
        repo.saveProfile(Profile(displayName = "Sample", sleepGoalMinutes = 450, theme = "light"))
        val json = repo.exportJson()
        val count = repo.loadState().recordCount
        repo.clear()
        repo.saveProfile(Profile(displayName = "Changed"))
        assertEquals(0, repo.loadState().recordCount)
        assertNull(repo.importBundle(json))
        val state = repo.loadState()
        assertEquals(count, state.recordCount)
        assertEquals("Sample", state.profile.displayName)
        assertEquals(450, state.profile.sleepGoalMinutes)
        assertEquals("light", state.profile.theme)
        assertEquals(1, state.days.first { it.date == day }.journal.count { it.kind == "travel" })
        assertEquals("That file is not a ploop export.", repo.importBundle("nope"))
        assertEquals(count, repo.loadState().recordCount)
    }

    @Test
    fun journalToggleIsIdempotent() {
        val repo = repo()
        repo.useSample()
        val day = repo.loadState().defaultDate!!
        repo.setToggle(day, "caffeine_late", true)
        repo.setToggle(day, "caffeine_late", true)
        assertEquals(1, repo.loadState().days.first { it.date == day }.journal.count { it.kind == "caffeine_late" })
        repo.setToggle(day, "caffeine_late", false)
        assertEquals(0, repo.loadState().days.first { it.date == day }.journal.count { it.kind == "caffeine_late" })
    }

    private fun repo(): PloopRepository {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        PloopDatabase.Schema.create(driver)
        return PloopRepository(PloopDatabase(driver))
    }

    private fun repoAfterDevice(repo: PloopRepository): String? {
        repo.importDevice(listOf(RawRecord(SOURCE_POLAR, "steps", "2026-12-03", "2026-12-03", """{"date":"2026-12-03","steps":10}""")))
        return repo.useSample()
    }
}
