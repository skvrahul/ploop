package app.ploop.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ploop.PloopViewModel
import app.ploop.core.Algorithms
import app.ploop.core.AppState
import app.ploop.core.DeviceSync
import app.ploop.core.SyncOutcomeKind
import app.ploop.core.WELLNESS
import kotlin.math.roundToInt

@Composable
internal fun SettingsScreen(
    state: AppState,
    model: PloopViewModel,
    todayLayout: TodayLayout,
    onTodayLayout: (TodayLayout) -> Unit,
    openBand: () -> Unit,
    onSample: () -> Unit,
) {
    val context = LocalContext.current
    val colors = PloopPalette.colors
    val notice by model.notice.collectAsStateWithLifecycle()
    val band by model.band.collectAsStateWithLifecycle()
    val bluetooth = rememberBluetoothGate { model.bluetoothBlocked(it) }
    var name by remember(state.profile.displayName) { mutableStateOf(state.profile.displayName) }
    var goal by remember(state.profile.sleepGoalMinutes) { mutableStateOf(state.profile.sleepGoalMinutes?.let { (it / 60.0).toString() } ?: "") }
    var maxHr by remember(state.profile.maxHr) { mutableStateOf(state.profile.maxHr?.toString() ?: "") }
    var restHr by remember(state.profile.restingHr) { mutableStateOf(state.profile.restingHr?.toString() ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) model.import(context, uri)
    }
    ScreenColumn {
        PloopLockup(height = 22.dp)
        Text("Settings", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
        notice?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp))
        }
        SectionLabel("Device & sync")
        QuietCard {
            val age = rememberSyncAge(state.lastIngestedAt)
            val healthy = !state.usingSample && state.recordCount > 0 && state.nightsOnFile > 0 && !age.stale
            Text(
                DeviceSync.archiveStatus(
                    usingSample = state.usingSample,
                    recordCount = state.recordCount,
                    nightsOnFile = state.nightsOnFile,
                    syncLabel = age.label,
                    stale = age.stale,
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = if (healthy) colors.text else colors.caution,
            )
            Text(
                "${state.recordCount} records · ${state.nightsOnFile} valid nights on file",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            band.known?.let { known ->
                Hairline(Modifier.padding(vertical = 12.dp))
                Text(known.label, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOf(
                        DeviceSync.knownSetupLine(
                            known.setupCompletedAt,
                            band.bandReportsFtuDone.takeIf { band.selectedId == known.deviceId || band.deviceId == known.deviceId },
                        ),
                        "ID ${known.deviceId}",
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                Button(
                    onClick = { bluetooth.run { model.syncKnown() } },
                    enabled = !band.busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(if (band.busy) band.status else "Sync ${known.label} now") }
                band.summary?.let { summary ->
                    Text(
                        summary.headline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (summary.kind == SyncOutcomeKind.Saved) colors.muted else colors.caution,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Hairline(Modifier.padding(vertical = 12.dp))
            }
            ChoiceRow("Set up or sync another Loop", selected = false, onClick = openBand)
            Text(
                "Find, set up, and sync the 2025 screenless Loop. First-time setup is required before a sync returns anything.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            Text("Google Drive backup", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 16.dp))
            Text("Planned · not active in v0", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
        SectionLabel("Personal targets")
        QuietCard {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Text("Kept on this phone.", style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(bottom = 8.dp))
            OutlinedTextField(
                goal,
                { goal = it },
                label = { Text("Sleep target, hours") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                maxHr,
                { maxHr = it },
                label = { Text("Max heart rate") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Text("190 is the estimate until you save a number.", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            OutlinedTextField(
                restHr,
                { restHr = it },
                label = { Text("Resting heart rate") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Text("TRIMP coefficient", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp))
            listOf("" to "Unset", "male" to "Male", "female" to "Female").forEach { (value, label) ->
                ChoiceRow(label, selected = state.profile.sex == value, onClick = { model.saveProfile(state.profile.copy(sex = value)) })
            }
            Text(
                "Unset uses the published male coefficient, and Load says so.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            Button(
                onClick = {
                    model.saveProfile(
                        state.profile.copy(
                            displayName = name,
                            sleepGoalMinutes = goal.toDoubleOrNull()?.let { (it * 60).roundToInt().coerceIn(300, 660) },
                            maxHr = maxHr.toIntOrNull()?.coerceIn(100, 230),
                            restingHr = restHr.toIntOrNull()?.coerceIn(30, 110),
                        ),
                    )
                },
                modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp),
            ) { Text("Save targets") }
        }
        SectionLabel("Data & privacy")
        QuietCard {
            OutlinedButton(onClick = { model.export(context) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Export everything")
            }
            TextButton(onClick = { confirmImport = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Import an export")
            }
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Delete ploop data on this phone")
            }
            Text(
                "Records ${state.recordCount} · valid nights ${state.nightsOnFile}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(WELLNESS, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = 8.dp))
        }
        SectionLabel("Appearance")
        QuietCard {
            ChoiceRow("Dark", selected = state.profile.theme != "light", onClick = { model.saveProfile(state.profile.copy(theme = "dark")) })
            ChoiceRow("Light", selected = state.profile.theme == "light", onClick = { model.saveProfile(state.profile.copy(theme = "light")) })
            Text(
                "Today layout",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 12.dp),
            )
            Text(
                "Two sprint compositions. Takeaway first is the recommended default.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
            )
            ChoiceRow(
                "Takeaway first",
                selected = todayLayout == TodayLayout.TakeawayFirst,
                onClick = { onTodayLayout(TodayLayout.TakeawayFirst) },
            )
            ChoiceRow(
                "Pillars first",
                selected = todayLayout == TodayLayout.PillarsFirst,
                onClick = { onTodayLayout(TodayLayout.PillarsFirst) },
            )
        }
        SectionLabel("Advanced")
        QuietCard {
            Text(
                "${Algorithms.RECOVERY_ID} ${Algorithms.RECOVERY_VERSION}. ${Algorithms.REST_ID} ${Algorithms.REST_VERSION}, shown as Sleep score. ${Algorithms.LOAD_ID} ${Algorithms.LOAD_VERSION}.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
        }
        SectionLabel("Developer")
        QuietCard {
            Button(onClick = onSample, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Preview with sample data") }
            Text(
                "Loads 16 made-up nights so you can walk Today, Trends, and Settings. They stay labeled as sample. A real Loop sync replaces them, and sample data will not load over a real archive.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete data on this phone?") },
            text = { Text("This clears the ploop database and journal. It does not factory-reset the Loop, and it cannot delete a file you already exported.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; model.deleteAll() }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
        )
    }
    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text("Replace data on this phone?") },
            text = { Text("Import replaces nights, journal, and targets with the file. This does not change the Loop.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmImport = false
                    picker.launch(arrayOf("application/json", "*/*"))
                }) { Text("Choose file") }
            },
            dismissButton = { TextButton(onClick = { confirmImport = false }) { Text("Cancel") } },
        )
    }
}
