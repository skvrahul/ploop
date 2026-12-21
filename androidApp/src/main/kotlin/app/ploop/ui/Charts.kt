package app.ploop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ploop.core.DayView
import app.ploop.core.HrSample
import app.ploop.core.HrZones
import app.ploop.core.trimLoad
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

internal data class TrendPoint(val date: String, val value: Float?)

internal fun hasPersonalBand(points: List<TrendPoint>): Boolean = points.mapNotNull { it.value }.size >= 4

@Composable
internal fun TrendBlock(
    summary: String,
    note: String,
    points: List<TrendPoint>,
    domain: ClosedFloatingPointRange<Float>,
    line: Color,
    description: String,
    onSelect: (String) -> Unit,
) {
    val colors = PloopPalette.colors
    if (summary.isNotBlank()) {
        Text(summary, style = MaterialTheme.typography.titleMedium)
    }
    if (note.isNotBlank()) {
        Text(
            note,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            modifier = Modifier.padding(top = if (summary.isNotBlank()) 4.dp else 0.dp),
        )
    }
    Spacer(Modifier.height(10.dp))
    if (points.isEmpty()) {
        Text("No days in this range.", color = colors.muted)
        return
    }
    TrendChart(points, domain, line, description, onSelect)
}

@Composable
private fun TrendChart(
    points: List<TrendPoint>,
    domain: ClosedFloatingPointRange<Float>,
    line: Color,
    description: String,
    onSelect: (String) -> Unit,
) {
    val colors = PloopPalette.colors
    val measurer = rememberTextMeasurer()
    val label = TextStyle(color = colors.muted, fontSize = 11.sp, fontFamily = FontFamily.SansSerif, fontFeatureSettings = "tnum")
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(196.dp)
            .semantics { contentDescription = description }
            .pointerInput(points, domain) {
                detectTapGestures { offset ->
                    if (points.isEmpty()) return@detectTapGestures
                    val left = 36.dp.toPx()
                    val plot = (size.width - left - 8.dp.toPx()).coerceAtLeast(1f)
                    val x = (offset.x - left).coerceIn(0f, plot)
                    val index = if (points.size == 1) 0 else (x / plot * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                    onSelect(points[index].date)
                }
            },
    ) {
        val left = 36.dp.toPx()
        val bottom = 22.dp.toPx()
        val top = 8.dp.toPx()
        val plotW = (size.width - left - 8.dp.toPx()).coerceAtLeast(1f)
        val plotH = (size.height - bottom - top).coerceAtLeast(1f)
        val span = (domain.endInclusive - domain.start).takeIf { it > 0f } ?: 1f
        fun yOf(value: Float): Float {
            val t = ((value - domain.start) / span).coerceIn(0f, 1f)
            return top + plotH - t * plotH
        }
        fun xOf(index: Int): Float = if (points.size <= 1) left + plotW / 2f else left + plotW * index / (points.size - 1)
        val present = points.mapNotNull { it.value }
        if (present.size >= 4) {
            val sorted = present.sorted()
            fun quartile(fraction: Double) = sorted[((sorted.size - 1) * fraction).roundToInt()]
            val high = yOf(quartile(0.75))
            val low = yOf(quartile(0.25))
            drawRoundRect(
                color = colors.muted.copy(alpha = 0.18f),
                topLeft = Offset(left, min(high, low)),
                size = Size(plotW, abs(low - high).coerceAtLeast(2f)),
                cornerRadius = CornerRadius(8f, 8f),
            )
        }
        listOf(domain.start, (domain.start + domain.endInclusive) / 2f, domain.endInclusive).forEach { tick ->
            val y = yOf(tick)
            drawLine(colors.divider, Offset(left, y), Offset(left + plotW, y), strokeWidth = 1f)
            val text = if (domain.endInclusive >= 50f) tick.roundToInt().toString() else trimLoad(tick.toDouble())
            drawText(measurer, text, topLeft = Offset(0f, y - 7.dp.toPx()), style = label)
        }
        var previous: Offset? = null
        points.forEachIndexed { index, point ->
            val value = point.value
            if (value == null) {
                previous = null
                return@forEachIndexed
            }
            val current = Offset(xOf(index), yOf(value))
            previous?.let { drawLine(line, it, current, strokeWidth = 2.5.dp.toPx()) }
            drawCircle(line, radius = 3.dp.toPx(), center = current)
            previous = current
        }
        val indexes = if (points.size <= 7) points.indices.toList() else listOf(0, points.lastIndex / 2, points.lastIndex).distinct()
        indexes.forEach { index ->
            val text = shortDate(points[index].date)
            val layout = measurer.measure(text, label)
            val x = (xOf(index) - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
            drawText(measurer, text, topLeft = Offset(x, size.height - layout.size.height), style = label)
        }
    }
}

@Composable
internal fun HypnogramChart(day: DayView) {
    val phases = day.phases.sortedBy { it.seconds }
    if (phases.isEmpty() || day.inBedSeconds <= 0) return
    val colors = PloopPalette.colors
    val measurer = rememberTextMeasurer()
    val label = TextStyle(color = colors.muted, fontSize = 11.sp, fontFamily = FontFamily.SansSerif)
    val known = setOf("WAKE", "REM", "NONREM12", "NONREM3")
    val hasGap = phases.first().seconds > 60 || phases.any { it.state !in known }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(168.dp)
            .semantics {
                contentDescription = "Sleep stages from ${day.sleepStartLabel ?: "the start"} to ${day.sleepEndLabel ?: "the end"}"
            },
    ) {
        val left = 52.dp.toPx()
        val top = 4.dp.toPx()
        val bottom = 20.dp.toPx()
        val plotW = (size.width - left).coerceAtLeast(1f)
        val plotH = (size.height - top - bottom).coerceAtLeast(1f)
        listOf("Awake", "REM", "Light", "Deep").forEachIndexed { index, name ->
            val y = top + plotH * index / 4f
            drawText(measurer, name, topLeft = Offset(0f, y + 4f), style = label)
        }
        val end = day.inBedSeconds.toFloat().coerceAtLeast(1f)
        phases.forEachIndexed { index, phase ->
            val next = phases.getOrNull(index + 1)?.seconds ?: day.inBedSeconds
            val span = next - phase.seconds
            if (span <= 0) return@forEachIndexed
            val lane = when (phase.state) {
                "WAKE" -> 0
                "REM" -> 1
                "NONREM12" -> 2
                "NONREM3" -> 3
                else -> return@forEachIndexed
            }
            val color = when (phase.state) {
                "WAKE" -> colors.awake
                "REM" -> colors.sleep
                "NONREM12" -> colors.lightSleep
                else -> colors.deepSleep
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(left + plotW * phase.seconds / end, top + plotH * lane / 4f + 3f),
                size = Size((plotW * span / end).coerceAtLeast(1f), plotH / 4f - 6f),
                cornerRadius = CornerRadius(4f, 4f),
            )
        }
        val start = day.sleepStartLabel ?: "Start"
        val stop = day.sleepEndLabel ?: "End"
        drawText(measurer, start, topLeft = Offset(left, size.height - 14.dp.toPx()), style = label)
        val endLayout = measurer.measure(stop, label)
        drawText(
            measurer,
            stop,
            topLeft = Offset((size.width - endLayout.size.width).coerceAtLeast(left), size.height - 14.dp.toPx()),
            style = label,
        )
    }
    Text(
        if (hasGap) "Awake, REM, light, deep, and a gap where no stage was recorded." else "Awake, REM, light, and deep. Time runs left to right.",
        style = MaterialTheme.typography.bodyMedium,
        color = colors.muted,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
internal fun SessionHeartChart(samples: List<HrSample>, maxHr: Int?) {
    HeartRateChart(
        samples = samples,
        maxHr = maxHr,
        spanMinutes = samples.maxOfOrNull { it.minute }?.coerceAtLeast(1.0) ?: 1.0,
        clockTime = false,
        gapMinutes = 5.0,
        summary = "Heart rate across this session",
    )
}

@Composable
internal fun HeartChart(samples: List<HrSample>, coveredMinutes: Int?, maxHr: Int?) {
    HeartRateChart(
        samples = samples,
        maxHr = maxHr,
        spanMinutes = 24.0 * 60.0,
        clockTime = true,
        gapMinutes = 10.0,
        summary = "Heart rate through the day, ${coveredMinutes ?: 0} minutes covered",
    )
}

/**
 * Heart rate over zone bands. Dragging reads the sample under the finger:
 * its time, bpm, and the zone that colour comes from. Bands use the max heart
 * rate already in use for the day's load; there is no second axis.
 */
@Composable
private fun HeartRateChart(
    samples: List<HrSample>,
    maxHr: Int?,
    spanMinutes: Double,
    clockTime: Boolean,
    gapMinutes: Double,
    summary: String,
) {
    if (samples.isEmpty()) return
    val colors = PloopPalette.colors
    val zoneColors = listOf(colors.muted, colors.sleep, colors.positive, colors.load, colors.caution, colors.concern)
    val ordered = remember(samples) { samples.sortedBy { it.minute } }
    var selected by remember(ordered) { mutableStateOf<HrSample?>(null) }
    val reading = selected?.let { sample ->
        val zone = if (maxHr != null && maxHr > 0) HrZones.name(sample.bpm.toDouble(), maxHr.toDouble()) else "Zone unknown"
        val share = if (maxHr != null && maxHr > 0) " · ${(100.0 * sample.bpm / maxHr).roundToInt()}% of ${maxHr} bpm max" else ""
        "${heartTimeLabel(sample.minute, clockTime)} · ${sample.bpm} bpm · $zone$share"
    }
    Text(
        reading ?: "Drag across the line to read one sample.",
        style = MaterialTheme.typography.bodyMedium,
        color = if (reading == null) colors.muted else colors.text,
    )
    val measurer = rememberTextMeasurer()
    val label = TextStyle(color = colors.muted, fontSize = 11.sp, fontFamily = FontFamily.SansSerif, fontFeatureSettings = "tnum")
    val dataMin = ordered.minOf { it.bpm }
    val dataMax = ordered.maxOf { it.bpm }
    val minBpm = min(dataMin - 4, if (maxHr != null) (maxHr * 0.48).roundToInt() else dataMin).coerceAtLeast(30)
    val maxBpm = maxOf(dataMax + 4, maxHr ?: dataMax)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(200.dp)
            .semantics { contentDescription = reading?.let { "$summary. Selected $it" } ?: summary }
            .pointerInput(ordered, spanMinutes) {
                fun pick(x: Float) {
                    val left = 36.dp.toPx()
                    val plotW = (size.width - left - 4.dp.toPx()).coerceAtLeast(1f)
                    val fraction = ((x - left) / plotW).coerceIn(0f, 1f)
                    val minute = fraction * spanMinutes
                    selected = ordered.minBy { abs(it.minute - minute) }
                }
                detectTapGestures { pick(it.x) }
            }
            .pointerInput(ordered, spanMinutes) {
                fun pick(x: Float) {
                    val left = 36.dp.toPx()
                    val plotW = (size.width - left - 4.dp.toPx()).coerceAtLeast(1f)
                    val fraction = ((x - left) / plotW).coerceIn(0f, 1f)
                    val minute = fraction * spanMinutes
                    selected = ordered.minBy { abs(it.minute - minute) }
                }
                detectHorizontalDragGestures { change, _ -> pick(change.position.x) }
            },
    ) {
        val left = 36.dp.toPx()
        val bottom = 22.dp.toPx()
        val top = 8.dp.toPx()
        val plotW = (size.width - left - 4.dp.toPx()).coerceAtLeast(1f)
        val plotH = (size.height - bottom - top).coerceAtLeast(1f)
        val span = (maxBpm - minBpm).coerceAtLeast(1)
        fun yOf(bpm: Int): Float = top + plotH - plotH * (bpm - minBpm) / span
        fun xOf(minute: Double): Float = left + plotW * (minute / spanMinutes).toFloat().coerceIn(0f, 1f)
        if (maxHr != null && maxHr > 0) {
            val edges = HrZones.lowerFraction.toList() + 1.05
            edges.zipWithNext().forEachIndexed { index, (start, end) ->
                val y1 = yOf((start * maxHr).roundToInt())
                val y2 = yOf((end * maxHr).roundToInt())
                val topY = min(y1, y2).coerceAtLeast(top)
                val botY = maxOf(y1, y2).coerceAtMost(top + plotH)
                if (botY > topY) {
                    drawRect(
                        zoneColors[index].copy(alpha = 0.18f),
                        topLeft = Offset(left, topY),
                        size = Size(plotW, botY - topY),
                    )
                }
            }
        }
        listOf(minBpm, (minBpm + maxBpm) / 2, maxBpm).forEach { tick ->
            val y = yOf(tick)
            drawLine(colors.divider, Offset(left, y), Offset(left + plotW, y), strokeWidth = 1f)
            drawText(measurer, tick.toString(), topLeft = Offset(0f, y - 7.dp.toPx()), style = label)
        }
        var previous: Offset? = null
        var previousMinute = 0.0
        ordered.forEachIndexed { index, sample ->
            if (index > 0 && sample.minute - previousMinute > gapMinutes) previous = null
            val current = Offset(xOf(sample.minute), yOf(sample.bpm))
            val tint = if (maxHr != null && maxHr > 0) {
                zoneColors[HrZones.index(sample.bpm.toDouble(), maxHr.toDouble())]
            } else {
                colors.load
            }
            previous?.let { drawLine(tint, it, current, strokeWidth = 2.dp.toPx()) }
            previous = current
            previousMinute = sample.minute
        }
        selected?.let { sample ->
            val at = Offset(xOf(sample.minute), yOf(sample.bpm))
            drawLine(colors.text, Offset(at.x, top), Offset(at.x, top + plotH), strokeWidth = 1.dp.toPx())
            drawCircle(colors.text, radius = 4.dp.toPx(), center = at)
        }
        listOf(0.0, spanMinutes / 2.0, spanMinutes).distinct().forEach { minute ->
            val text = heartTimeLabel(minute, clockTime)
            val layout = measurer.measure(text, label)
            val x = (xOf(minute) - layout.size.width / 2f).coerceIn(left, size.width - layout.size.width)
            drawText(measurer, text, topLeft = Offset(x, size.height - layout.size.height), style = label)
        }
    }
    if (maxHr != null && maxHr > 0) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("<50", "Z1", "Z2", "Z3", "Z4", "Z5").forEachIndexed { index, name ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(8.dp)) { drawCircle(zoneColors[index]) }
                    Text(
                        name,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.muted,
                        modifier = Modifier.padding(start = 3.dp),
                    )
                }
            }
        }
    }
}

private fun heartTimeLabel(minute: Double, clock: Boolean): String {
    if (clock && minute >= 24.0 * 60.0) return "24:00"
    val totalSeconds = (minute * 60.0).roundToInt().coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val mins = (totalSeconds % 3600) / 60
    val secs = totalSeconds % 60
    return if (clock) {
        if (secs == 0) "%02d:%02d".format(hours % 24, mins) else "%02d:%02d:%02d".format(hours % 24, mins, secs)
    } else if (hours > 0) {
        "%d:%02d:%02d".format(hours, mins, secs)
    } else {
        "%d:%02d".format(mins, secs)
    }
}
