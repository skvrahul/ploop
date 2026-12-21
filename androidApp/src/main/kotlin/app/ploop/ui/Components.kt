package app.ploop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.ploop.R

@Composable
internal fun ploopDarkTheme(): Boolean = PloopPalette.colors.canvas.red < 0.2f

@Composable
internal fun PloopLockup(modifier: Modifier = Modifier, height: Dp = 24.dp) {
    val dark = ploopDarkTheme()
    Image(
        painter = painterResource(if (dark) R.drawable.ploop_lockup_dark else R.drawable.ploop_lockup_light),
        contentDescription = "ploop",
        modifier = modifier
            .height(height)
            .aspectRatio(665f / 252f),
        contentScale = ContentScale.Fit,
    )
}

@Composable
internal fun ScreenColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        content = content,
    )
}

@Composable
internal fun QuietCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(PloopPalette.colors.surface)
            .padding(16.dp),
        content = content,
    )
}

@Composable
internal fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(top = 24.dp, bottom = 10.dp),
        style = MaterialTheme.typography.labelLarge,
        color = PloopPalette.colors.muted,
    )
}

@Composable
internal fun SampleBanner() {
    Text(
        "Sample data",
        modifier = Modifier
            .border(1.dp, PloopPalette.colors.border, MaterialTheme.shapes.small)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics { contentDescription = "Sample data, not from a Loop" },
        style = MaterialTheme.typography.labelLarge,
        color = PloopPalette.colors.muted,
    )
}

@Composable
internal fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(PloopPalette.colors.divider))
}

@Composable
internal fun MetricRow(
    name: String,
    value: String,
    comparison: String,
    comparisonColor: Color = PloopPalette.colors.muted,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val rowModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .then(
            if (onClick != null) {
                Modifier
                    .clickable(role = Role.Button, onClick = onClick)
                    .semantics {
                        contentDescription = listOfNotNull(name, value, comparison, detail).joinToString(" ")
                    }
            } else {
                Modifier.semantics {
                    contentDescription = listOfNotNull(name, value, comparison, detail).joinToString(" ")
                }
            },
        )
        .padding(vertical = 10.dp)
    Column(rowModifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = PloopPalette.colors.muted)
            Text(value, style = MaterialTheme.typography.titleMedium, color = PloopPalette.colors.text)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = PloopPalette.colors.muted,
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Box(Modifier.weight(1f))
            }
            Text(comparison, style = MaterialTheme.typography.bodyMedium, color = comparisonColor)
        }
    }
}

@Composable
internal fun ScorePillar(
    value: String,
    denom: String?,
    name: String,
    status: String,
    nameColor: Color,
    statusColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = listOfNotNull(name, value, denom, status).joinToString(" ") }
            .padding(vertical = 4.dp),
    ) {
        Text(
            value,
            style = MaterialTheme.typography.headlineLarge,
            color = PloopPalette.colors.text,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        if (denom != null) {
            Text(denom, style = MaterialTheme.typography.labelLarge, color = PloopPalette.colors.muted)
        }
        Text(name, style = MaterialTheme.typography.labelLarge, color = nameColor, modifier = Modifier.padding(top = 6.dp))
        Text(status, style = MaterialTheme.typography.bodyMedium, color = statusColor)
    }
}

@Composable
internal fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (selected) "$label, selected" else label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        if (selected) {
            Text("Selected", style = MaterialTheme.typography.labelLarge, color = PloopPalette.colors.muted)
        }
    }
}

@Composable
internal fun SegmentChoice(
    label: String,
    selected: Boolean,
    color: Color = PloopPalette.colors.text,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(
            label,
            style = if (selected) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            color = if (selected) color else PloopPalette.colors.muted,
        )
    }
}

@Composable
internal fun MethodDialog(
    title: String,
    inputs: List<String>,
    assumptions: List<String>,
    formula: String,
    source: String,
    version: String,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .clip(MaterialTheme.shapes.medium)
                .background(PloopPalette.colors.surface)
                .padding(20.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            MethodBlock("Inputs", inputs)
            MethodBlock("Assumptions", assumptions)
            Text("Formula", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
            Text(
                formula,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text("Source", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
            Text(source, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            Text("Version", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
            Text(version, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp).padding(top = 8.dp)) {
                Text("Close")
            }
        }
    }
}

@Composable
private fun MethodBlock(title: String, lines: List<String>) {
    if (lines.isEmpty()) return
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
    lines.forEach { line ->
        Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
    }
}
