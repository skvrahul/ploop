package app.ploop.core

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

object SampleArchive {
    fun records(end: LocalDate, ingestedAt: String = "sample"): List<RawRecord> {
        val out = mutableListOf<RawRecord>()
        for (ago in 15 downTo 0) {
            val date = end.minus(ago, DateTimeUnit.DAY)
            val key = date.toString()
            val i = 15 - ago
            val asleep = 430 + (i % 5) * 12
            val rmssd = 68 + (i * 3) % 17
            val rhrBpm = 50 + (i % 5)
            val rri = (60000.0 / rhrBpm).toInt()
            val steps = 5200 + i * 280
            val calories = 380 + i * 18
            val temp = ((i % 5) - 2) * 0.1
            out += record("sleep", key, SleepNightJson(
                date = key,
                sleepStart = iso(date, 23, 5 + (i % 4) * 8),
                sleepEnd = iso(date.plus(1, DateTimeUnit.DAY), 6, 30),
                goalMinutes = 480,
                durationMinutes = asleep + 18,
                phases = samplePhases(asleep + 18, i),
                skinTemperature = SkinTempJson(celsius = 34.2, deviationFromBaseline = temp),
                source = SOURCE_SAMPLE,
            ))
            out += record("nightly_recharge", key, RechargeJson(
                date = key,
                meanNightlyRecoveryRRI = rri,
                meanNightlyRecoveryRMSSD = rmssd,
                meanNightlyRecoveryRespirationInterval = 5100 + i * 20,
                source = SOURCE_SAMPLE,
            ))
            out += record("activity", key, ActivityJson(
                date = key,
                steps = steps,
                activityCalories = calories,
                trainingCalories = if (i % 4 == 0) 180 else 0,
                bmrCalories = 1700,
                source = SOURCE_SAMPLE,
            ))
            out += record("heart_rate", key, HeartRateDayJson(
                date = key,
                chunks = buildList {
                    var minute = 0
                    while (minute < 24 * 60) {
                        val hour = minute / 60
                        val effort = i % 5
                        val bpm = when {
                            hour < 6 -> 52 + (i % 3)
                            hour in 7..8 -> 84 + effort * 2
                            hour in 12..13 -> 98 + effort * 3
                            hour in 18..19 && effort >= 3 -> 118
                            else -> 68 + (hour % 3)
                        }
                        add(HeartRateChunkJson(minute = minute.toDouble(), bpm = listOf(bpm)))
                        minute += 5
                    }
                },
                source = SOURCE_SAMPLE,
            ))
            if (i % 4 == 0) {
                out += record("workout", "$key-walk", WorkoutJson(
                    id = "$key-walk",
                    date = key,
                    start = iso(date, 17, 40),
                    durationSeconds = 22 * 60,
                    calories = 140,
                    sport = "Walk",
                    source = SOURCE_SAMPLE,
                ))
            }
        }
        return out.map { it.copy(ingestedAt = ingestedAt) }
    }

    private inline fun <reified T> record(type: String, id: String, payload: T): RawRecord {
        val date = when (payload) {
            is SleepNightJson -> payload.date
            is RechargeJson -> payload.date
            is ActivityJson -> payload.date
            is HeartRateDayJson -> payload.date
            is WorkoutJson -> payload.date
            else -> id.take(10)
        }
        return RawRecord(
            source = SOURCE_SAMPLE,
            dataType = type,
            sourceRecordId = id,
            recordedOn = date,
            payload = ArchiveJson.encode(payload),
        )
    }

    private fun iso(date: LocalDate, hour: Int, minute: Int): String =
        "%04d-%02d-%02dT%02d:%02d:00+05:30".format(date.year, date.monthNumber, date.dayOfMonth, hour, minute)

    private fun samplePhases(inBedMinutes: Int, seed: Int): List<SleepPhaseJson> {
        val total = inBedMinutes.coerceAtLeast(30)
        val wakeStart = 4
        val wakeMiddle = 4
        val wakeEnd = 6
        val sleep = (total - wakeStart - wakeMiddle - wakeEnd).coerceAtLeast(1)
        val pattern = listOf(
            "NONREM12", "NONREM3", "NONREM12", "REM",
            "NONREM12", "NONREM3", "NONREM12", "REM",
            "NONREM12", "NONREM3", "NONREM12", "REM",
            "NONREM12", "REM", "NONREM12",
        )
        val weights = mutableListOf(14, 8, 7, 5, 10, 6, 6, 6, 8, 4, 7, 7, 8, 6, 5)
        val jitter = seed % 3
        weights[0] += jitter
        weights[4] -= jitter
        val minutes = allocate(sleep, weights)
        val sequence = mutableListOf<Pair<String, Int>>()
        sequence += "WAKE" to wakeStart
        for (index in 0 until 8) sequence += pattern[index] to minutes[index]
        sequence += "WAKE" to wakeMiddle
        for (index in 8 until pattern.size) sequence += pattern[index] to minutes[index]
        sequence += "WAKE" to wakeEnd
        val marks = mutableListOf<SleepPhaseJson>()
        var cursor = 0
        for ((state, span) in sequence) {
            if (span <= 0) continue
            if (marks.lastOrNull()?.state != state) marks += SleepPhaseJson(cursor, state)
            cursor += span * 60
        }
        return marks
    }

    private fun allocate(total: Int, weights: List<Int>): List<Int> {
        val sum = weights.sum().coerceAtLeast(1)
        val base = weights.map { total * it / sum }.toMutableList()
        var leftover = total - base.sum()
        val order = weights.mapIndexed { index, weight -> index to (total * weight % sum) }
            .sortedByDescending { it.second }
        var cursor = 0
        while (leftover > 0) {
            base[order[cursor % order.size].first] += 1
            leftover -= 1
            cursor += 1
        }
        return base
    }
}
