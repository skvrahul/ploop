package app.ploop.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.round
import kotlin.math.sqrt

object Algorithms {
    const val RECOVERY_ID = "recovery.open"
    const val RECOVERY_VERSION = "0.1.0"
    const val REST_ID = "rest.open"
    const val REST_VERSION = "0.1.0"
    const val LOAD_ID = "load.open"
    const val LOAD_VERSION = "0.1.0"

    const val W_HRV = 0.40
    const val W_RHR = 0.25
    const val W_SLEEP = 0.25
    const val W_TEMP = 0.10
    const val RECOVERY_K = 1.7

    const val RECOVERY_FORMULA =
        "hrv_z = clamp(robust_z(ln(RMSSD), earlier nights), -2, 2)\n" +
            "rhr_z = clamp(robust_z(resting HR, earlier nights), -2, 2)\n" +
            "sleep_z = clamp((adequacy - 0.70) / 0.15, -2, 2)\n" +
            "adequacy = 0.80 * (asleep / target) + 0.20 * efficiency\n" +
            "temp_penalty = abs(clamp(robust_z(skin-temp deviation, earlier nights), -2, 2))\n" +
            "signal = 0.40*hrv_z - 0.25*rhr_z + 0.25*sleep_z - 0.10*temp_penalty\n" +
            "Recovery = round(100 / (1 + exp(-1.7 * signal)))\n" +
            "Missing terms add nothing. Fewer than 3 valid nights: no score.\n" +
            "RMSSD here is optical pulse-interval variability, not an ECG RR interval."

    const val REST_FORMULA =
        "Rest = weighted mean of\n" +
            "  0.55 * min(100, 100 * asleep / target)\n" +
            "  0.25 * sleep efficiency\n" +
            "  0.20 * bedtime regularity, once 3 earlier nights exist\n" +
            "Missing parts are dropped and the remaining weights are rescaled.\n" +
            "Sleep stages come from the Polar device algorithm."

    const val LOAD_FORMULA =
        "When heart-rate samples exist, daily TRIMP is Banister's:\n" +
            "  HRr = (HR - resting) / (max - resting)\n" +
            "  male:   minutes * HRr * 0.64 * exp(1.92 * HRr)\n" +
            "  female: minutes * HRr * 0.86 * exp(1.67 * HRr)\n" +
            "Load = 10 * (1 - exp(-TRIMP / 160)), from 0 to 10.\n" +
            "Without heart rate, Load = 10 * (1 - exp(-units / 8))\n" +
            "  units = steps/2500 + active calories/400\n" +
            "That second number is a device-estimated stand-in, not TRIMP.\n" +
            "There is no muscular-load score in this version."

    const val RECOVERY_SOURCE =
        "HRV and resting heart rate come from Polar Nightly Recharge. Sleep comes from the Polar night. This score is ploop's. It is not WHOOP recovery and not Polar's Nightly Recharge status."

    const val REST_SOURCE =
        "Duration and stages come from the Polar device algorithm. The sleep score is ploop's weighted mix of duration, efficiency, and bedtime regularity. It is not a percent of sleep need."

    const val LOAD_SOURCE =
        "Heart rate, steps, and calories come from the Polar Loop. Load is ploop's cardiovascular score. It is not muscular load and it is not a WHOOP strain score."

    val RECOVERY_ASSUMPTIONS = listOf(
        "Fewer than 3 valid nights produces no score.",
        "Robust z-scores use the median and MAD of earlier nights, then clamp to −2..2.",
        "Temperature uses the absolute deviation, so warmer or cooler both subtract. A small deviation can still read as Usual and apply a small penalty.",
        "Missing inputs add nothing. Their weights are not given to the inputs that are present.",
        "RMSSD here is optical pulse-interval variability, not an ECG interval.",
    )

    val REST_ASSUMPTIONS = listOf(
        "Duration is 0.55 of the score, capped once asleep time reaches the target.",
        "Efficiency is 0.25. Bedtime regularity is 0.20 after 3 earlier nights.",
        "Missing parts are dropped and the remaining weights are rescaled.",
        "Stage minutes are shown beside the score. They are not terms in it.",
    )

    val LOAD_ASSUMPTIONS = listOf(
        "With heart-rate samples, load is Banister TRIMP scaled to 0–10.",
        "Without heart rate, load falls back to steps and device calories. That number is not TRIMP.",
        "There is no muscular-load term.",
        "This is not a WHOOP strain score.",
    )

    fun cleanSentinel(value: Double?): Double? {
        if (value == null || value.isNaN()) return null
        if (value <= -100.0) return null
        return value
    }

    fun rmssd(intervalsMs: List<Double>): Double? {
        val clean = intervalsMs.filter { it in 300.0..2000.0 }
        if (clean.size < 2) return null
        var sum = 0.0
        for (i in 0 until clean.size - 1) {
            val d = clean[i + 1] - clean[i]
            sum += d * d
        }
        return sqrt(sum / (clean.size - 1))
    }

    fun lnRmssd(rmssdMs: Double?): Double? {
        val v = rmssdMs ?: return null
        if (v < 5.0 || v > 300.0) return null
        return ln(v)
    }

    fun restingHr(rriMs: Double?): Double? {
        val v = cleanSentinel(rriMs) ?: return null
        if (v < 300.0 || v > 2000.0) return null
        return 60000.0 / v
    }

    fun usableRmssd(value: Double?): Double? {
        val v = cleanSentinel(value) ?: return null
        if (v < 5.0 || v > 300.0) return null
        return v
    }

    fun usableTempDelta(value: Double?): Double? {
        val v = cleanSentinel(value) ?: return null
        if (abs(v) > 5.0) return null
        return v
    }

    fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    fun robustZ(value: Double, history: List<Double>): Double? {
        if (history.size < 3) return null
        val med = median(history)
        val mad = median(history.map { abs(it - med) })
        if (mad > 1e-9) return (value - med) / (1.4826 * mad)
        val mean = history.sum() / history.size
        val variance = history.sumOf { (it - mean) * (it - mean) } / history.size
        val sd = sqrt(variance)
        if (sd < 1e-9) return 0.0
        return (value - mean) / sd
    }

    fun sleepZ(asleep: Double?, goal: Double?, efficiency: Double?): Double? {
        if (asleep == null || goal == null || goal <= 0.0) return null
        var adequacy = asleep / goal
        if (efficiency != null) adequacy = 0.80 * adequacy + 0.20 * (efficiency / 100.0)
        return ((adequacy - 0.70) / 0.15).coerceIn(-2.0, 2.0)
    }

    fun recoveryScore(signal: Double): Int {
        val raw = 100.0 / (1.0 + exp(-RECOVERY_K * signal))
        return round(raw).toInt().coerceIn(0, 100)
    }

    data class Confidence(val value: Double, val band: String)

    fun confidence(nights: Int, presentWeight: Double): Confidence? {
        if (nights < 3) return null
        val (base, band) = when {
            nights < 7 -> 0.45 to "low"
            nights < 14 -> 0.62 to "medium"
            nights < 28 -> 0.78 to "usable"
            else -> 0.90 to "mature"
        }
        val coverage = presentWeight.coerceIn(0.0, 1.0)
        return Confidence(base * (0.65 + 0.35 * coverage), band)
    }

    fun banisterPerMinute(hr: Double, hrRest: Double, hrMax: Double, female: Boolean): Double {
        if (hrMax <= hrRest) return 0.0
        val hrr = ((hr - hrRest) / (hrMax - hrRest)).coerceIn(0.0, 1.2)
        val (scale, growth) = if (female) 0.86 to 1.67 else 0.64 to 1.92
        return hrr * scale * exp(growth * hrr)
    }

    fun banisterTrimp(minutes: Double, hr: Double, hrRest: Double, hrMax: Double, female: Boolean): Double =
        minutes * banisterPerMinute(hr, hrRest, hrMax, female)

    fun trimpToLoad(trimp: Double): Double {
        val load = 10.0 * (1.0 - exp(-trimp / 160.0))
        return round(load * 10.0) / 10.0
    }

    fun activityProxyLoad(steps: Int?, activeCalories: Int?): Double? {
        val units = (steps ?: 0) / 2500.0 + (activeCalories ?: 0) / 400.0
        if (units <= 0.0) return null
        val load = 10.0 * (1.0 - exp(-units / 8.0))
        return round(load * 10.0) / 10.0
    }

    fun stageMinutes(phases: List<PhaseMark>, inBedSeconds: Int): List<StageMinutes> {
        if (phases.isEmpty() || inBedSeconds <= 0) return emptyList()
        val sorted = phases.sortedBy { it.seconds }
        val totals = linkedMapOf<String, Double>()
        for (i in sorted.indices) {
            val start = sorted[i].seconds
            val end = if (i + 1 < sorted.size) sorted[i + 1].seconds else inBedSeconds
            val minutes = (end - start).coerceAtLeast(0) / 60.0
            totals[sorted[i].state] = (totals[sorted[i].state] ?: 0.0) + minutes
        }
        val order = listOf("NONREM3", "NONREM12", "REM", "WAKE")
        return order.mapNotNull { state ->
            val minutes = totals[state] ?: return@mapNotNull null
            if (minutes <= 0.0) null else StageMinutes(state, stageLabel(state), minutes)
        }
    }

    fun stageLabel(state: String): String = when (state) {
        "NONREM3" -> "Deep"
        "NONREM12" -> "Light"
        "REM" -> "REM"
        "WAKE" -> "Awake"
        else -> state
    }

    fun stageCaution(stages: List<StageMinutes>, asleep: Double?): String? {
        if (asleep == null || asleep < 60.0) return null
        val rem = stages.firstOrNull { it.state == "REM" }?.minutes ?: return null
        val share = rem / asleep
        if (share < 0.40) return null
        val pct = round(100.0 * share).toInt()
        return "REM is ${round(rem).toInt()} min of ${round(asleep).toInt()} min asleep ($pct%). That share is unusually high. Stages are shown as recorded and are not part of the sleep score."
    }

    fun recoveryLabel(score: Int): String = when {
        score >= 80 -> "Strong"
        score >= 60 -> "Steady"
        score >= 40 -> "Reduced"
        else -> "Low"
    }

    fun loadLabel(value: Double): String = when {
        value < 3.5 -> "Light"
        value < 6.5 -> "Moderate"
        value < 8.5 -> "High"
        else -> "Very high"
    }

    fun confidenceLabel(band: String?): String? = when (band) {
        "low" -> "Low confidence"
        "medium" -> "Medium confidence"
        "usable" -> "Usable baseline"
        "mature" -> "Mature baseline"
        else -> null
    }
}
