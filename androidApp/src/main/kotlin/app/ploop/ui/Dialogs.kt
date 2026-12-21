package app.ploop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.ploop.PloopViewModel
import app.ploop.core.DayView
import app.ploop.core.JournalKinds

@Composable
internal fun LogDialog(day: DayView, model: PloopViewModel, close: () -> Unit) {
    var note by rememberSaveable { mutableStateOf(day.journal.firstOrNull { it.kind == JournalKinds.NOTE }?.note.orEmpty()) }
    var meds by rememberSaveable { mutableStateOf(day.journal.firstOrNull { it.kind == JournalKinds.MEDICATION }?.note.orEmpty()) }
    var activity by rememberSaveable { mutableStateOf("") }
    var minutes by rememberSaveable { mutableStateOf("30") }
    Dialog(onDismissRequest = close) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .clip(MaterialTheme.shapes.medium)
                .background(PloopPalette.colors.surface)
                .padding(16.dp),
        ) {
            Text("Log", style = MaterialTheme.typography.titleLarge)
            JournalKinds.toggles.forEach { (kind, label) ->
                val on = day.journal.any { it.kind == kind }
                ChoiceRow(label, selected = on, onClick = { model.setToggle(day.date, kind, !on) })
            }
            OutlinedTextField(activity, { activity = it }, label = { Text("Activity") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(
                minutes,
                { minutes = it },
                label = { Text("Minutes") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            TextButton(
                onClick = {
                    model.addActivity(day.date, activity, minutes.toIntOrNull() ?: 30)
                    activity = ""
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Add activity") }
            OutlinedTextField(note, { note = it }, label = { Text("Note") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(meds, { meds = it }, label = { Text("Medication note") }, modifier = Modifier.fillMaxWidth())
            Text(
                "Notes and medication stay on this phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = PloopPalette.colors.muted,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row {
                TextButton(onClick = close, modifier = Modifier.heightIn(min = 48.dp)) { Text("Close") }
                TextButton(
                    onClick = {
                        model.addNote(day.date, JournalKinds.NOTE, note)
                        model.addNote(day.date, JournalKinds.MEDICATION, meds)
                        close()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Save notes") }
            }
        }
    }
}
