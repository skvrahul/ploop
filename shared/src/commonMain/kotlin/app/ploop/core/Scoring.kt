package app.ploop.core

import kotlin.math.abs
import kotlin.math.round

object Scoring {
    fun build(inputs: List<DayInput>, profile: Profile, journal: List<JournalEntry>, zone: kotlinx.datetime.TimeZone): List<DayView> {
        val sorted = inputs.sortedBy { it.date }
        val built = sorted.mapIndexed { index, day ->
            val prior = sorted.take(index)
            val through = sorted.take(index + 1)
            val nValid = through.count { it.isValid }
            dayView(day, prior, nValid, profile, journal.filter { it.day == day.date }, zone)
        }
        val home = built.lastOrNull { it.rest.asleepMinutes != null }?.date ?: built.lastOrNull()?.date
        return built.map { day ->
            val chosen = if (day.date == home) day.reading else day.retrospective
            day.copy(suggestion = flatten(chosen))
        }
    }

    fun correlations(inputs: List<DayInput>, journal: List<JournalEntry>): List<Correlation> {
        val sleep = inputs.filter { it.asleepMinutes != null }.associate { it.date to it.asleepMinutes!! }
        return JournalKinds.toggles.mapNotNull { (kind, label) ->
            val taggedDays = journal.filter { it.kind == kind }.map { it.day }.toSet()
            val tagged = sleep.filterKeys { it in taggedDays }.values
            val other = sleep.filterKeys { it !in taggedDays }.values
            if (tagged.size < 3 || other.size < 3) return@mapNotNull null
            val delta = round(tagged.average() - other.average()).toInt()
            Correlation(kind, label, tagged.size, other.size, delta)
        }
    }

    fun insights(latest: DayView?, correlations: List<Correlation>, nightsOnFile: Int): List<Insight> {
        if (latest == null) {
            return listOf(
                Insight(
                    "No night on file",
                    "Wear the Loop, then sync. Recovery stays blank until there are 3 valid nights. $nightsOnFile on file.",
                ),
            )
        }
        val out = mutableListOf<Insight>()
        if (latest.reading.title.isNotBlank()) {
            out += Insight(latest.reading.title, flatten(latest.reading))
        }
        correlations.firstOrNull()?.let { link ->
            val direction = if (link.deltaMinutes < 0) "shorter" else "longer"
            out += Insight(
                link.label,
                "On ${link.taggedN} tagged nights, sleep averaged ${abs(link.deltaMinutes)} min $direction than other nights. Association, not a cause.",
            )
        }
        return out
    }

    private fun dayView(
        day: DayInput,
        prior: List<DayInput>,
        nValid: Int,
        profile: Profile,
        journal: List<JournalEntry>,
        zone: kotlinx.datetime.TimeZone,
    ): DayView {
        val female = profile.sex == "female"
        val goal = profile.sleepGoalMinutes?.toDouble() ?: day.deviceGoalMinutes ?: 480.0
        val goalAssumed = profile.sleepGoalMinutes == null && day.deviceGoalMinutes == null
        val recovery = recovery(day, prior, nValid, goal, goalAssumed)
        val rest = rest(day, prior, goal, goalAssumed)
        val load = load(day, profile, female, zone)
        val timeline = timeline(day, journal, zone)
        val built = DayView(
            date = day.date,
            recovery = recovery,
            rest = rest,
            load = load,
            baseline = baseline(day, prior),
            timeline = timeline,
            suggestion = "",
            phases = day.phases,
            inBedSeconds = ((day.inBedMinutes ?: 0.0) * 60.0).toInt(),
            hrvMs = day.rmssd,
            rhrBpm = day.rhr,
            tempDelta = day.tempDelta,
            journal = journal,
            sleepStartLabel = clockLabel(day.sleepStart, zone),
            sleepEndLabel = clockLabel(day.sleepEnd, zone),
        )
        return built.copy(
            reading = reading(built, latest = true),
            retrospective = reading(built, latest = false),
        )
    }

    fun reading(day: DayView, latest: Boolean): Reading {
        val recovery = day.recovery
        if (recovery.status == "building") {
            val n = recovery.nightsOnFile
            return if (latest) {
                Reading(
                    title = "Baseline still forming",
                    body = "$n of 3 valid nights are on file. Recovery stays blank until then. Wear the Loop tonight.",
                )
            } else {
                Reading(
                    title = "Baseline was still forming",
                    body = "$n of 3 valid nights were on file by this day. Recovery stays blank until 3 exist.",
                )
            }
        }
        if (recovery.status != "score" || recovery.value == null) {
            return Reading(
                title = "No recovery score",
                body = "This day has no sleep or overnight heart signal.",
            )
        }
        val sentences = mutableListOf<String>()
        comparisonSentence(day, latest)?.let { sentences += it }
        tradeoffSentence(day.rest, day.load, latest)?.let { sentences += it }
        val action = actionSentence(recovery.label, day.load, latest)
        val caveat = if (action != null) {
            "Not a training prescription."
        } else {
            null
        }
        return Reading(
            title = titleFor(recovery.label, day.load, latest),
            body = sentences.joinToString(" "),
            caveat = caveat,
            action = action,
        )
    }

    private fun recovery(day: DayInput, prior: List<DayInput>, nValid: Int, goal: Double, goalAssumed: Boolean): RecoveryView {
        val formula = Algorithms.RECOVERY_FORMULA
        if (!day.isValid) {
            return RecoveryView("empty", null, "No night", null, null, nValid, emptyList(), formula, "", null)
        }
        val hrvHistory = prior.mapNotNull { Algorithms.lnRmssd(it.rmssd) }
        val rhrHistory = prior.mapNotNull { it.rhr }
        val tempHistory = prior.mapNotNull { it.tempDelta }
        val hrvZ = Algorithms.lnRmssd(day.rmssd)?.let { Algorithms.robustZ(it, hrvHistory) }?.coerceIn(-2.0, 2.0)
        val rhrZ = day.rhr?.let { Algorithms.robustZ(it, rhrHistory) }?.coerceIn(-2.0, 2.0)
        val sleepZ = Algorithms.sleepZ(day.asleepMinutes, goal, day.efficiency)
        val tempZ = day.tempDelta?.let { Algorithms.robustZ(it, tempHistory) }?.coerceIn(-2.0, 2.0)
        val tempPenalty = tempZ?.let { abs(it) }

        var signal = 0.0
        var present = 0.0
        if (hrvZ != null) {
            signal += Algorithms.W_HRV * hrvZ
            present += Algorithms.W_HRV
        }
        if (rhrZ != null) {
            signal -= Algorithms.W_RHR * rhrZ
            present += Algorithms.W_RHR
        }
        if (sleepZ != null) {
            signal += Algorithms.W_SLEEP * sleepZ
            present += Algorithms.W_SLEEP
        }
        if (tempPenalty != null) {
            signal -= Algorithms.W_TEMP * tempPenalty
            present += Algorithms.W_TEMP
        }

        val hrvPrior = prior.mapNotNull { it.rmssd }
        val rhrPrior = prior.mapNotNull { it.rhr }
        val tempPrior = prior.mapNotNull { it.tempDelta }
        val components = listOf(
            component(
                key = "hrv",
                label = "HRV",
                display = day.rmssd?.let { "${round(it).toInt()} ms" } ?: "—",
                z = hrvZ,
                effect = when {
                    hrvZ == null -> "Missing"
                    hrvZ > 0.25 -> "Helping"
                    hrvZ < -0.25 -> "Lower"
                    else -> "Usual"
                },
                detail = if (hrvZ == null) {
                    "Needs 3 earlier nights before HRV moves the score. This is Polar's nightly RMSSD, not an ECG interval."
                } else {
                    "ln(RMSSD) against earlier nights. Source: Polar Nightly Recharge."
                },
                lookback = lookback(hrvPrior.size),
                range = hrvPrior.takeIf { it.size >= 3 }?.let { "Median ${round(Algorithms.median(it)).toInt()} ms" }.orEmpty(),
            ),
            component(
                key = "rhr",
                label = "Resting HR",
                display = day.rhr?.let { "${round(it).toInt()} bpm" } ?: "—",
                z = rhrZ,
                effect = when {
                    rhrZ == null -> "Missing"
                    rhrZ < -0.25 -> "Helping"
                    rhrZ > 0.25 -> "Lower"
                    else -> "Usual"
                },
                detail = if (rhrZ == null) {
                    "Needs 3 earlier nights. Resting HR is 60000 divided by Polar's mean nightly pulse interval."
                } else {
                    "Lower than your recent nights helps. Higher than them pulls the score down. Source: Polar Nightly Recharge."
                },
                lookback = lookback(rhrPrior.size),
                range = rhrPrior.takeIf { it.size >= 3 }?.let { "Median ${round(Algorithms.median(it)).toInt()} bpm" }.orEmpty(),
            ),
            component(
                key = "sleep",
                label = "Sleep",
                display = day.asleepMinutes?.let { hours(it) } ?: "—",
                z = sleepZ,
                effect = when {
                    sleepZ == null -> "Missing"
                    sleepZ > 0.3 -> "Helping"
                    sleepZ < -0.3 -> "Lower"
                    else -> "Usual"
                },
                detail = "Asleep time against your target, with a smaller nod to efficiency. Stages are Polar's and are not a separate term.",
                lookback = if (goalAssumed) "Stand-in target, not a measured sleep need" else "Your sleep target",
                range = "Target ${hours(goal)}",
            ),
            component(
                key = "temp",
                label = "Temperature",
                display = day.tempDelta?.let { signedDegrees(it) } ?: "—",
                z = tempZ,
                effect = when {
                    tempPenalty == null -> "Missing"
                    tempPenalty > 0.5 -> "Lower"
                    else -> "Usual"
                },
                detail = when {
                    tempPenalty == null -> "No skin-temperature deviation, or not enough earlier nights to judge it."
                    tempPenalty == 0.0 -> "Matches the recent median, so temperature does not move this score. This is not a fever reading."
                    tempPenalty <= 0.5 -> "Close to your usual sleep skin temperature, so this reads as Usual. The formula still subtracts a small penalty for the absolute deviation (weight 0.10). Direction does not matter. This is not a fever reading."
                    else -> "Far enough from your usual sleep skin temperature to lower the score. The penalty is the absolute deviation (weight 0.10), so warmer or cooler both count. This is not a fever reading."
                },
                lookback = lookback(tempPrior.size),
                range = tempPrior.takeIf { it.size >= 3 }?.let { "Median ${signedDegrees(Algorithms.median(it))}" }.orEmpty(),
            ),
        )

        val respiration = day.respirationMs?.let {
            val seconds = round(it / 100.0) / 10.0
            "$seconds s between breaths, imported from Polar Nightly Recharge. It is not part of this score."
        }

        if (nValid < 3) {
            return RecoveryView(
                status = "building",
                value = null,
                label = "Building",
                confidence = null,
                confidenceLabel = null,
                nightsOnFile = nValid,
                components = components,
                formula = formula,
                expression = "No score yet. $nValid of 3 valid nights are on file.",
                respirationNote = respiration,
            )
        }

        val score = Algorithms.recoveryScore(signal)
        val confidence = Algorithms.confidence(nValid, present)
        val expression = "signal = 0.40*(${num(hrvZ)}) - 0.25*(${num(rhrZ)}) + 0.25*(${num(sleepZ)}) - 0.10*(${num(tempPenalty)}) = ${num(signal)}"
        return RecoveryView(
            status = "score",
            value = score,
            label = Algorithms.recoveryLabel(score),
            confidence = confidence?.value,
            confidenceLabel = Algorithms.confidenceLabel(confidence?.band),
            nightsOnFile = nValid,
            components = components,
            formula = formula,
            expression = expression,
            respirationNote = respiration,
        )
    }

    private fun component(
        key: String,
        label: String,
        display: String,
        z: Double?,
        effect: String,
        detail: String,
        lookback: String,
        range: String,
    ) = ComponentView(key, label, display, effect, detail, lookback, range)

    private fun rest(day: DayInput, prior: List<DayInput>, goal: Double, goalAssumed: Boolean): RestView {
        val asleep = day.asleepMinutes
        val parts = mutableListOf<Pair<Double, Double>>()
        if (asleep != null && goal > 0.0) {
            parts += (100.0 * asleep / goal).coerceAtMost(100.0) to 0.55
        }
        day.efficiency?.let { parts += it.coerceIn(0.0, 100.0) to 0.25 }
        val regularity = regularity(day.bedtimeMinute, prior.mapNotNull { it.bedtimeMinute })
        regularity?.score?.let { parts += it to 0.20 }
        val score = if (parts.isEmpty()) {
            null
        } else {
            round(parts.sumOf { it.first * it.second } / parts.sumOf { it.second }).toInt()
        }
        val summary = when {
            asleep == null -> "No sleep recorded for this day."
            else -> {
                val delta = round(asleep - goal).toInt()
                val target = hours(goal) + if (goalAssumed) " stand-in target" else " target"
                when {
                    delta < -15 -> "${-delta} min under the $target."
                    delta > 20 -> "$delta min past the $target."
                    else -> "Within a few minutes of the $target."
                }
            }
        }
        return RestView(
            asleepMinutes = asleep,
            inBedMinutes = day.inBedMinutes,
            score = score,
            efficiency = day.efficiency,
            summary = summary,
            stages = day.stages,
            regularityNote = regularity?.note,
            formula = Algorithms.REST_FORMULA,
            goalMinutes = goal,
            goalAssumed = goalAssumed,
            stageNote = Algorithms.stageCaution(day.stages, asleep),
        )
    }

    private data class Regularity(val score: Double, val note: String)

    private fun regularity(today: Int?, prior: List<Int>): Regularity? {
        if (today == null || prior.size < 3) return null
        val median = Algorithms.median(prior.map { eveningOffset(it).toDouble() })
        val delta = round(eveningOffset(today) - median).toInt()
        val score = (100.0 * (1.0 - abs(delta) / 180.0)).coerceAtLeast(0.0)
        val note = when {
            abs(delta) < 10 -> "Bedtime lined up with your recent nights."
            delta > 0 -> "Bedtime was $delta min later than your recent nights."
            else -> "Bedtime was ${-delta} min earlier than your recent nights."
        }
        return Regularity(score, note)
    }

    private fun load(
        day: DayInput,
        profile: Profile,
        female: Boolean,
        zone: kotlinx.datetime.TimeZone,
    ): LoadView {
        val measured = day.hrChunks.isNotEmpty() ||
            (day.steps != null && day.steps > 0) ||
            (day.activityCalories != null && day.activityCalories > 0)
        val rest = profile.restingHr?.toDouble() ?: day.rhr ?: 60.0
        val max = profile.maxHr?.toDouble() ?: 190.0
        val restAssumed = profile.restingHr == null && day.rhr == null
        val maxAssumed = profile.maxHr == null
        val sexAssumed = profile.sex.isBlank()
        val dayTrimp = day.hrChunks.takeIf { it.isNotEmpty() }?.let { dailyTrimp(it, rest, max, female) }
        val workouts = day.workouts.map { workout ->
            session(workout, zone, rest, max, female, dayTrimp, maxAssumed, restAssumed, sexAssumed)
        }
        if (!measured && workouts.isEmpty()) {
            return LoadView(
                "empty", null, "No activity", "none",
                "No heart rate, steps, or calories for this day.",
                null, null, day.steps, day.activityCalories, day.bmrCalories, workouts,
                Algorithms.LOAD_FORMULA,
            )
        }
        val activeFromHr = activeMinutes(day.hrChunks, rest)
        val active = activeFromHr ?: day.deviceActiveMinutes
        if (dayTrimp != null) {
            val trimp = dayTrimp
            val value = Algorithms.trimpToLoad(trimp)
            val assumptions = buildList {
                if (maxAssumed) add("Max heart rate is 190 until you set it. That default is an estimate.")
                if (restAssumed) add("Resting heart rate is 60 until a night or a setting provides one. That default is an estimate.")
                if (sexAssumed) add("TRIMP uses the published male coefficient (0.64, exponential 1.92) until you choose the female coefficient (0.86, exponential 1.67). The male coefficient is an estimate here.")
                if (!female && profile.sex == "male") add("TRIMP uses the published male coefficient (0.64, exponential 1.92).")
                if (female) add("TRIMP uses the published female coefficient (0.86, exponential 1.67).")
                add("Load is cardiovascular. It is not muscular load and it is not a WHOOP strain score.")
            }
            return LoadView(
                status = "score",
                value = value,
                label = Algorithms.loadLabel(value),
                method = "banister_trimp",
                methodNote = "Cardiovascular load from heart-rate samples.",
                trimp = trimp,
                activeMinutes = active,
                steps = day.steps,
                activeCalories = day.activityCalories,
                bmrCalories = day.bmrCalories,
                workouts = workouts,
                formula = Algorithms.LOAD_FORMULA,
                assumptions = assumptions,
                maxHrAssumed = maxAssumed,
                restHrAssumed = restAssumed,
                sexAssumed = sexAssumed,
                maxHrUsed = round(max).toInt(),
                restHrUsed = round(rest).toInt(),
                hrSamples = day.hrChunks.map { HrSample(it.minute, round(it.bpm).toInt()) },
                hrCoveredMinutes = coveredMinutes(day.hrChunks),
                zones = heartZones(day.hrChunks, max),
            )
        }
        val proxy = Algorithms.activityProxyLoad(day.steps, day.activityCalories)
        if (proxy == null) {
            return LoadView(
                "empty", null, "No activity", "none",
                "Sessions are listed. Daily load needs heart rate or steps.",
                null, active, day.steps, day.activityCalories, day.bmrCalories, workouts,
                Algorithms.LOAD_FORMULA,
            )
        }
        return LoadView(
            status = "score",
            value = proxy,
            label = Algorithms.loadLabel(proxy),
            method = "activity_proxy",
            methodNote = "Estimated from steps and device calories.",
            trimp = null,
            activeMinutes = active,
            steps = day.steps,
            activeCalories = day.activityCalories,
            bmrCalories = day.bmrCalories,
            workouts = workouts,
            formula = Algorithms.LOAD_FORMULA,
            assumptions = listOf(
                "Heart-rate samples were missing, so this number is a steps and calorie fallback, not TRIMP.",
                "Calories are the device estimate.",
                "This is not a WHOOP strain score.",
            ),
        )
    }

    /**
     * One session, measured on its own samples. Nothing here is estimated: a session
     * without exercise heart rate keeps only what the band reported about it.
     */
    private fun session(
        workout: WorkoutInput,
        zone: kotlinx.datetime.TimeZone,
        rest: Double,
        max: Double,
        female: Boolean,
        dayTrimp: Double?,
        maxAssumed: Boolean,
        restAssumed: Boolean,
        sexAssumed: Boolean,
    ): WorkoutView {
        val base = WorkoutView(
            id = workout.id,
            title = workout.title,
            minutes = workout.minutes,
            calories = workout.calories,
            time = clockLabel(workout.start, zone),
        )
        val usable = workout.heartRate.filter { it in 30..220 }
        if (usable.isEmpty()) return base
        val interval = workout.heartRateIntervalMs.takeIf { it > 0 } ?: 1000
        val chunks = WorkoutHr.toHrChunks(0.0, interval, workout.heartRate)
        val trimp = chunks.takeIf { it.isNotEmpty() }?.let { dailyTrimp(it, rest, max, female) }
        return base.copy(
            hrSamples = chunks.map { HrSample(it.minute, round(it.bpm).toInt()) },
            avgBpm = round(usable.average()).toInt(),
            peakBpm = usable.max(),
            lowBpm = usable.min(),
            hrCoveredMinutes = coveredMinutes(chunks),
            zones = heartZones(chunks, max),
            trimp = trimp,
            dayLoadSharePct = if (trimp != null && dayTrimp != null && dayTrimp > 0.0) {
                round(100.0 * trimp / dayTrimp).toInt().coerceIn(0, 100)
            } else {
                null
            },
            maxHrUsed = round(max).toInt(),
            restHrUsed = round(rest).toInt(),
            maxHrAssumed = maxAssumed,
            restHrAssumed = restAssumed,
            sexAssumed = sexAssumed,
            female = female,
        )
    }

    private fun baseline(day: DayInput, prior: List<DayInput>): BaselineView {
        val hrvPrior = prior.mapNotNull { it.rmssd }
        val rhrPrior = prior.mapNotNull { it.rhr }
        val hrvPct = day.rmssd?.let { percentDelta(it, hrvPrior) }
        val rhrPct = day.rhr?.let { percentDelta(it, rhrPrior) }
        val compared = maxOf(hrvPrior.size, rhrPrior.size)
        val note = if (hrvPrior.size < 3 && rhrPrior.size < 3) {
            "Comparisons start after 3 earlier nights."
        } else {
            "Compared with $compared earlier nights."
        }
        return BaselineView(
            hrv = day.rmssd?.let { "${round(it).toInt()} ms" },
            hrvDelta = hrvPct?.let(::signedPercent),
            rhr = day.rhr?.let { "${round(it).toInt()} bpm" },
            rhrDelta = rhrPct?.let(::signedPercent),
            temp = day.tempDelta?.let { signedDegrees(it) },
            note = note,
            hrvDeltaPct = hrvPct,
            rhrDeltaPct = rhrPct,
            comparedNights = compared,
        )
    }

    private fun timeline(day: DayInput, journal: List<JournalEntry>, zone: kotlinx.datetime.TimeZone): List<TimelineItem> {
        val items = mutableListOf<TimelineItem>()
        clockLabel(day.sleepEnd, zone)?.let { items += TimelineItem(it, "Wake") }
        day.workouts.forEach { workout ->
            val time = clockLabel(workout.start, zone).orEmpty()
            val title = if (workout.minutes > 0) "${workout.title} · ${workout.minutes} min" else workout.title
            items += TimelineItem(time, title, workoutId = workout.id)
        }
        journal.filter { it.kind == JournalKinds.ACTIVITY }.forEach { entry ->
            val minutes = entry.value?.toIntOrNull()
            val name = entry.note?.ifBlank { null } ?: "Activity"
            val title = if (minutes != null) "Logged · $name · $minutes min" else "Logged · $name"
            items += TimelineItem("", title)
        }
        return items.sortedWith(compareBy({ it.time.isEmpty() }, { it.time }))
    }

    private fun dailyTrimp(chunks: List<HrChunk>, rest: Double, max: Double, female: Boolean): Double {
        val points = chunks.sortedBy { it.minute }
        var total = 0.0
        for (i in points.indices) {
            val gap = if (i + 1 < points.size) points[i + 1].minute - points[i].minute else 1.0
            val minutes = if (gap <= 0.0 || gap > 10.0) 1.0 else gap
            total += Algorithms.banisterTrimp(minutes, points[i].bpm, rest, max, female)
        }
        return total
    }

    private fun activeMinutes(chunks: List<HrChunk>, rest: Double): Double? {
        if (chunks.isEmpty()) return null
        val points = chunks.sortedBy { it.minute }
        var total = 0.0
        for (i in points.indices) {
            val gap = if (i + 1 < points.size) points[i + 1].minute - points[i].minute else 1.0
            val minutes = if (gap <= 0.0 || gap > 10.0) 1.0 else gap
            if (points[i].bpm >= rest + 25.0) total += minutes
        }
        return if (total <= 0.0) null else total
    }

    private fun percentDelta(value: Double, history: List<Double>): Int? {
        if (history.size < 3) return null
        val med = Algorithms.median(history)
        if (med == 0.0) return null
        return round(100.0 * (value - med) / med).toInt()
    }

    private fun coveredMinutes(chunks: List<HrChunk>): Int {
        val points = chunks.sortedBy { it.minute }
        var total = 0.0
        for (i in points.indices) {
            val gap = if (i + 1 < points.size) points[i + 1].minute - points[i].minute else 1.0
            if (gap > 0.0 && gap <= 10.0) total += gap
        }
        return round(total).toInt()
    }

    private fun heartZones(chunks: List<HrChunk>, max: Double): List<HrZoneMinutes> {
        if (chunks.isEmpty() || max <= 0.0) return emptyList()
        val buckets = DoubleArray(6)
        val points = chunks.sortedBy { it.minute }
        for (i in points.indices) {
            val gap = if (i + 1 < points.size) points[i + 1].minute - points[i].minute else 1.0
            val minutes = if (gap <= 0.0 || gap > 10.0) 0.0 else gap
            buckets[HrZones.index(points[i].bpm, max)] += minutes
        }
        return HrZones.labels.mapIndexedNotNull { index, name ->
            val minutes = round(buckets[index]).toInt()
            if (minutes <= 0) null else HrZoneMinutes(name, minutes)
        }
    }

    private fun lookback(nights: Int): String =
        if (nights >= 3) "$nights earlier nights" else "Fewer than 3 earlier nights"

    private fun comparisonSentence(day: DayView, latest: Boolean): String? {
        val hrv = day.baseline.hrvDeltaPct
        val rhr = day.baseline.rhrDeltaPct
        return when {
            hrv != null && rhr != null ->
                "${percentPhrase("HRV", hrv, "your recent baseline", latest)}; ${percentPhrase("resting HR", rhr, "it", latest)}."
            hrv != null -> "${percentPhrase("HRV", hrv, "your recent baseline", latest)}."
            rhr != null -> "${percentPhrase("Resting HR", rhr, "your recent baseline", latest)}."
            else -> null
        }
    }

    private fun percentPhrase(name: String, pct: Int, baseline: String, latest: Boolean): String {
        val verb = if (latest) "is" else "was"
        if (pct == 0) return "$name $verb in line with $baseline"
        val direction = if (pct > 0) "above" else "below"
        return "$name $verb ${abs(pct)}% $direction $baseline"
    }

    private fun tradeoffSentence(rest: RestView, load: LoadView, latest: Boolean): String? {
        val sleep = sleepGlance(rest, latest)
        val effort = loadGlance(load, latest)
        return when {
            sleep != null && effort != null && latest -> "$sleep and $effort."
            sleep != null && effort != null -> "$sleep. ${effort.replaceFirstChar { it.uppercase() }}."
            sleep != null -> "$sleep."
            effort != null -> "${effort.replaceFirstChar { it.uppercase() }}."
            else -> null
        }
    }

    private fun sleepGlance(rest: RestView, latest: Boolean): String? {
        val asleep = rest.asleepMinutes ?: return null
        val goal = rest.goalMinutes ?: return null
        val delta = round(asleep - goal).toInt()
        return when {
            delta <= -15 && latest -> "You slept ${-delta} min short of target"
            delta <= -15 -> "Sleep was ${-delta} min short of target"
            delta >= 20 && latest -> "You slept $delta min past target"
            delta >= 20 -> "Sleep was $delta min past target"
            else -> "Sleep was within a few minutes of target"
        }
    }

    private fun loadGlance(load: LoadView, latest: Boolean): String? {
        val value = load.value ?: return null
        val shown = trimLoad(value)
        val word = load.label.lowercase()
        val heavy = load.label == "High" || load.label == "Very high"
        return when {
            latest && heavy -> "have already logged $word load"
            latest -> "load so far is $shown/10 ($word)"
            heavy -> "load finished $word"
            else -> "load finished at $shown/10 ($word)"
        }
    }

    private fun titleFor(label: String, load: LoadView, latest: Boolean): String {
        val heavy = load.value != null && (load.label == "High" || load.label == "Very high")
        return when (label) {
            "Strong" -> when {
                heavy && latest -> "Recovered, but ease off."
                heavy -> "Recovered, with high load."
                latest -> "Strong recovery."
                else -> "Recovery was strong."
            }
            "Steady" -> when {
                heavy && latest -> "Steady recovery, high load."
                heavy -> "Steady recovery, with high load."
                latest -> "Steady recovery."
                else -> "Recovery was steady."
            }
            "Reduced" -> if (latest) "Recovery is reduced." else "Recovery was reduced."
            else -> if (latest) "Recovery is low." else "Recovery was low."
        }
    }

    private fun actionSentence(label: String, load: LoadView, latest: Boolean): String? {
        if (!latest) return null
        val value = load.value
        if (value == null) {
            return if (label == "Reduced" || label == "Low") {
                "A lighter day fits the recovery score. Load was not available."
            } else {
                null
            }
        }
        val heavy = load.label == "High" || load.label == "Very high"
        return when {
            heavy -> "Consider lighter activity for now."
            label == "Strong" && value < 3.5 -> "There is room for more activity if you want it."
            label == "Reduced" || label == "Low" -> "A lighter day fits these signals."
            else -> null
        }
    }

    private fun flatten(reading: Reading): String =
        listOfNotNull(reading.title, reading.body, reading.action, reading.caveat).filter { it.isNotBlank() }.joinToString(" ")

    private fun eveningOffset(minute: Int): Int = floorMod(minute - 18 * 60, 24 * 60)

    private fun floorMod(value: Int, mod: Int): Int {
        val remainder = value % mod
        return if (remainder < 0) remainder + mod else remainder
    }

    private fun num(value: Double?): String = if (value == null) "missing" else ((round(value * 100.0) / 100.0).toString())
}

fun hours(minutes: Double): String {
    val total = round(minutes).toInt()
    val h = total / 60
    val m = total % 60
    return if (h <= 0) "${m}m" else "${h}h ${m.toString().padStart(2, '0')}m"
}

fun signedDegrees(value: Double): String {
    val tenths = round(value * 10.0) / 10.0
    val sign = if (tenths > 0) "+" else ""
    return "$sign$tenths °C"
}

fun trimLoad(value: Double): String {
    val tenths = round(value * 10.0) / 10.0
    return tenths.toString()
}

fun signedPercent(pct: Int): String = when {
    pct > 0 -> "+$pct%"
    pct < 0 -> "−${-pct}%"
    else -> "0%"
}
