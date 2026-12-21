package app.ploop.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object CoachContext {
    val allowedKeys = setOf(
        "note",
        "recovery",
        "confidence",
        "recovery_label",
        "rest_hours",
        "rest_score",
        "load",
        "load_label",
        "load_method",
        "hrv_ms",
        "rhr_bpm",
        "temp_delta_c",
        "steps",
        "suggestion",
        "week",
        "journal_tags",
    )

    fun payload(
        day: DayView?,
        week: List<DayView>,
        journal: List<JournalEntry>,
        includeWeek: Boolean,
        includeJournal: Boolean,
    ): JsonObject {
        if (day == null) {
            return buildJsonObject { put("note", "No day selected.") }
        }
        return buildJsonObject {
            day.recovery.value?.let { put("recovery", it) }
            day.recovery.confidence?.let { put("confidence", round2(it)) }
            day.recovery.label.takeIf { day.recovery.value != null }?.let { put("recovery_label", it) }
            day.rest.asleepMinutes?.let { put("rest_hours", round2(it / 60.0)) }
            day.rest.score?.let { put("rest_score", it) }
            day.load.value?.let { put("load", it) }
            if (day.load.value != null) {
                put("load_label", day.load.label)
                put("load_method", day.load.method)
            }
            day.hrvMs?.let { put("hrv_ms", round2(it)) }
            day.rhrBpm?.let { put("rhr_bpm", round2(it)) }
            day.tempDelta?.let { put("temp_delta_c", round2(it)) }
            day.load.steps?.let { put("steps", it) }
            put("suggestion", day.suggestion)
            if (includeWeek) put("week", weekArray(week))
            if (includeJournal) put("journal_tags", journalArray(journal))
        }
    }

    private fun weekArray(days: List<DayView>): JsonArray = buildJsonArray {
        days.takeLast(7).forEach { day ->
            add(buildJsonObject {
                put("date", day.date)
                day.recovery.value?.let { put("recovery", it) }
                day.rest.asleepMinutes?.let { put("rest_hours", round2(it / 60.0)) }
                day.load.value?.let { put("load", it) }
            })
        }
    }

    private fun journalArray(entries: List<JournalEntry>): JsonArray = buildJsonArray {
        entries
            .filter { JournalKinds.isToggle(it.kind) }
            .groupBy { it.day }
            .toSortedMap()
            .forEach { (day, tags) ->
                add(buildJsonObject {
                    put("date", day)
                    put("tags", JsonArray(tags.map { JsonPrimitive(JournalKinds.label(it.kind)) }))
                })
            }
    }

    private fun round2(value: Double): Double = kotlin.math.round(value * 100.0) / 100.0
}
