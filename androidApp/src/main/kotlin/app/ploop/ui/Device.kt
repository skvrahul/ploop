package app.ploop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.ploop.BandState
import app.ploop.PloopViewModel
import app.ploop.SeenLoop
import app.ploop.core.BandStep
import app.ploop.core.DeviceReadiness
import app.ploop.core.DeviceSync
import app.ploop.core.LoopSupport
import app.ploop.core.SetupAttempt
import app.ploop.core.SetupCheck
import app.ploop.core.SetupField
import app.ploop.core.SetupInput
import app.ploop.core.SetupValidator
import app.ploop.core.StepState
import app.ploop.core.SyncOutcomeKind
import com.polar.sdk.api.model.PolarFirstTimeUseConfig
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
internal fun BandScreen(band: BandState, model: PloopViewModel, back: () -> Unit) {
    val colors = PloopPalette.colors
    val bluetooth = rememberBluetoothGate { model.bluetoothBlocked(it) }
    LaunchedEffect(Unit) {
        if (!bluetooth.granted) bluetooth.request()
    }
    val selected = band.selected
    val readiness = band.readiness
    val setupRequired = selected != null && readiness == DeviceReadiness.NotSetUp
    var showSetup by rememberSaveable { mutableStateOf(false) }
    val setupOpen = showSetup || setupRequired

    ScreenColumn {
        TextButton(onClick = back, modifier = Modifier.heightIn(min = 48.dp)) { Text("Back") }
        Text("Set up your Loop", style = MaterialTheme.typography.titleLarge)
        Text(
            band.status,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.muted,
            modifier = Modifier.padding(top = 6.dp),
        )
        if (!bluetooth.granted) {
            Spacer(Modifier.height(10.dp))
            StateBanner(
                kind = BannerKind.Partial,
                title = "Bluetooth permission needed",
                body = "Connecting to the Loop needs Nearby devices permission. Without it, setup waits and then times out.",
                actionLabel = "Allow",
                onAction = { bluetooth.request() },
            )
        } else if (!bluetooth.radioOn) {
            Spacer(Modifier.height(10.dp))
            StateBanner(
                kind = BannerKind.Partial,
                title = "Bluetooth is off",
                body = "Sync and setup need the phone's Bluetooth radio on. ploop will ask before it tries to reach the Loop.",
                actionLabel = "Turn on",
                onAction = { bluetooth.request() },
            )
        }

        // A band ploop has synced before needs none of the steps below.
        band.known?.let { known ->
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(colors.surface)
                    .padding(14.dp),
            ) {
                Text("Your Loop", style = MaterialTheme.typography.labelLarge, color = colors.muted)
                Text(known.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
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
                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
                )
                Button(
                    onClick = { bluetooth.run { model.syncKnown() } },
                    enabled = !band.busy && !band.scanning,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(if (band.busy) "Working…" else "Sync now") }
                Text(
                    "Connects straight to this band. No scan, no setup walk-through.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        StepTracker(hasSelection = selected != null, readiness = readiness, syncedRecords = band.summary?.savedRecords ?: 0)

        // Step 1 — find
        SectionLabel(if (band.known != null) "Step 1 · Find another Loop" else "Step 1 · Find your Loop")
        Button(
            onClick = { bluetooth.run { model.scan() } },
            enabled = !band.scanning && !band.busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(if (band.scanning) "Looking for devices…" else if (band.devices.isEmpty()) "Find my Loop" else "Scan again") }

        if (band.devices.isEmpty() && !band.scanning) {
            Spacer(Modifier.height(10.dp))
            StateBanner(
                kind = BannerKind.Empty,
                title = "No devices yet",
                body = "The Loop keeps one Bluetooth peer. If it is still bonded to Polar Flow, turn that phone's Bluetooth off first.",
            )
        }
        band.devices.forEach { device ->
            DeviceCard(
                device = device,
                selected = device.deviceId == band.selectedId,
                enabled = device.support != LoopSupport.Unsupported && !band.busy,
                onSelect = { model.select(device.deviceId) },
            )
        }

        // Step 2 — setup, compulsory before sync
        SectionLabel("Step 2 · First-time setup")
        if (selected == null) {
            Text(
                "Choose a Loop above to continue.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
        } else {
            when {
                band.checkingSetup -> StateBanner(
                    kind = BannerKind.Syncing,
                    title = "Asking the band",
                    body = "Reading ${selected.label}'s setup state. Keep it within arm's reach.",
                )
                band.bandReportsFtuDone == false -> StateBanner(
                    kind = BannerKind.Baseline,
                    title = "The band says it is not set up",
                    body = "A new or reset Loop stores no sleep or activity files until a profile is written to it. " +
                        "This is why a sync can connect and still return nothing.",
                )
                band.bandReportsFtuDone == true -> StateBanner(
                    kind = BannerKind.Syncing,
                    title = "The band confirms setup is done",
                    body = "Nothing to do here. Sync in step 3.",
                )
                else -> StateBanner(
                    kind = BannerKind.Partial,
                    title = "Setup state unknown",
                    body = selected.setupCompletedAt?.let {
                        "ploop wrote a profile $it, but the band has not confirmed it this time."
                    } ?: "The band has not reported whether it is set up. Writing setup again is safe.",
                    actionLabel = "Ask the band",
                    onAction = { bluetooth.run { model.checkSetup(selected.deviceId) } },
                )
            }
            Spacer(Modifier.height(8.dp))
            if (!setupRequired) {
                OutlinedButton(
                    onClick = { showSetup = !showSetup },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(if (setupOpen) "Hide setup form" else "Write setup again") }
            }
            if (setupOpen) {
                FtuForm(
                    deviceId = selected.deviceId,
                    busy = band.busy,
                    status = band.status,
                    result = band.setupResult,
                    onWrite = { config -> bluetooth.run { model.firstTimeUse(selected.deviceId, config) } },
                )
            }
        }

        // Step 3 — sync
        SectionLabel("Step 3 · Sync")
        when {
            selected == null -> Text(
                "Sync unlocks once a Loop is selected and set up.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            setupRequired -> Text(
                "Finish step 2 first. Syncing an unconfigured band returns no nights.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.caution,
            )
            else -> Button(
                onClick = { bluetooth.run { model.sync(selected) } },
                enabled = !band.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(if (band.busy) "Working…" else "Sync ${selected.label}") }
        }

        band.summary?.let { summary ->
            Spacer(Modifier.height(14.dp))
            SyncResultPanel(
                headline = summary.headline,
                detail = summary.detail,
                kind = summary.kind,
                lines = summary.domains.map(DeviceSync::domainLine),
            )
        }

        if (band.battery != null || band.storage != null || band.firmware != null || band.deviceId != null) {
            SectionLabel("This band")
            band.battery?.let { MetricRow("Battery", "$it%", "") }
            band.storage?.let { MetricRow("Storage", it, "") }
            band.firmware?.let { MetricRow("Firmware", it, "") }
            band.deviceId?.let { MetricRow("Device id", it, "") }
        }

        band.notes.takeIf { it.isNotEmpty() }?.let { notes ->
            ExpandableEvidence(title = "Sync notes", summary = "${notes.size} notes from the last run") {
                notes.forEach {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        Text(
            "SDK 9.0.0. Sync reads sleep, recharge, steps, activity, heart rate, and workouts. It never deletes anything on the band.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            modifier = Modifier.padding(top = 12.dp),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StepTracker(hasSelection: Boolean, readiness: DeviceReadiness, syncedRecords: Int) {
    val colors = PloopPalette.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(colors.surface)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        BandStep.entries.forEachIndexed { index, step ->
            val state = DeviceSync.stepState(step, hasSelection, readiness, syncedRecords)
            val title = when (step) {
                BandStep.Find -> "Find your Loop"
                BandStep.Setup -> "First-time setup"
                BandStep.Sync -> "Sync"
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 32.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tint = when (state) {
                    StepState.Done -> colors.positive
                    StepState.Current -> colors.text
                    StepState.Blocked -> colors.muted
                }
                Box(
                    Modifier.size(8.dp).clip(MaterialTheme.shapes.extraSmall).background(tint),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "${index + 1}. $title",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (state == StepState.Blocked) colors.muted else colors.text,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    when (state) {
                        StepState.Done -> "Done"
                        StepState.Current -> "Now"
                        StepState.Blocked -> "Locked"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = tint,
                )
            }
        }
    }
}

@Composable
private fun DeviceCard(device: SeenLoop, selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    val colors = PloopPalette.colors
    val supportColor = when (device.support) {
        LoopSupport.Supported -> colors.positive
        LoopSupport.Unconfirmed -> colors.caution
        LoopSupport.Unsupported -> colors.concern
    }
    val setupLine = if (device.setupDone) "Setup done" else "Needs first-time setup"
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(colors.surface)
            .then(if (selected) Modifier.border(2.dp, colors.text, MaterialTheme.shapes.medium) else Modifier)
            .then(
                if (enabled) {
                    Modifier.clickable(role = Role.RadioButton, onClick = onSelect)
                } else {
                    Modifier
                },
            )
            .padding(14.dp)
            .semantics {
                contentDescription = listOf(
                    device.label,
                    DeviceSync.supportHeadline(device.support),
                    DeviceSync.signalLabel(device.rssi),
                    setupLine,
                    if (selected) "selected" else "not selected",
                ).joinToString(", ")
            },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                device.label,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) colors.text else colors.muted,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Text("Selected", style = MaterialTheme.typography.labelLarge, color = colors.text)
            }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Badge(DeviceSync.supportHeadline(device.support), supportColor)
            Badge(DeviceSync.signalLabel(device.rssi), colors.muted)
            if (device.support != LoopSupport.Unsupported) {
                Badge(setupLine, if (device.setupDone) colors.positive else colors.caution)
            }
        }
        Text(
            DeviceSync.supportDetail(device.support),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            "ID ${device.deviceId}",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun Badge(text: String, tint: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = tint,
        modifier = Modifier
            .border(1.dp, tint, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun SyncResultPanel(headline: String, detail: String, kind: SyncOutcomeKind, lines: List<String>) {
    val colors = PloopPalette.colors
    val tint = when (kind) {
        SyncOutcomeKind.Saved -> colors.positive
        SyncOutcomeKind.NothingOnBand -> colors.caution
        SyncOutcomeKind.NeedsSetup -> colors.caution
        SyncOutcomeKind.Failed -> colors.concern
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(colors.surface)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(MaterialTheme.shapes.extraSmall).background(tint))
            Spacer(Modifier.width(10.dp))
            Text(headline, style = MaterialTheme.typography.titleMedium)
        }
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = 6.dp))
        if (lines.isNotEmpty()) {
            Hairline(Modifier.padding(vertical = 10.dp))
            lines.forEach {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(vertical = 2.dp))
            }
        }
    }
}

@Composable
private fun FtuForm(
    deviceId: String,
    busy: Boolean,
    status: String,
    result: SetupAttempt?,
    onWrite: (PolarFirstTimeUseConfig) -> Unit,
) {
    var male by rememberSaveable { mutableStateOf(true) }
    var year by rememberSaveable { mutableStateOf("1990") }
    var month by rememberSaveable { mutableStateOf("1") }
    var day by rememberSaveable { mutableStateOf("1") }
    var height by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var maxHr by rememberSaveable { mutableStateOf("") }
    var restHr by rememberSaveable { mutableStateOf("") }
    var vo2 by rememberSaveable { mutableStateOf("40") }
    var training by rememberSaveable { mutableStateOf(20) }
    var sleepHours by rememberSaveable { mutableStateOf("8") }
    var rejected by remember { mutableStateOf<SetupCheck.Rejected?>(null) }
    val colors = PloopPalette.colors
    Text(
        "Polar needs all of these before the band will record anything. " +
            "ploop also uses the male/female choice as the TRIMP coefficient.",
        style = MaterialTheme.typography.bodyMedium,
        color = colors.muted,
        modifier = Modifier.padding(top = 8.dp),
    )
    ChoiceRow("Male", selected = male, onClick = { male = true })
    ChoiceRow("Female", selected = !male, onClick = { male = false })
    NumberField(year, { year = it }, "Birth year", rejected.on(SetupField.BirthDate))
    NumberField(month, { month = it }, "Birth month", rejected.on(SetupField.BirthDate))
    NumberField(day, { day = it }, "Birth day", rejected.on(SetupField.BirthDate))
    NumberField(height, { height = it }, "Height, cm", rejected.on(SetupField.Height))
    NumberField(weight, { weight = it }, "Weight, kg", rejected.on(SetupField.Weight))
    NumberField(maxHr, { maxHr = it }, "Max heart rate", rejected.on(SetupField.MaxHeartRate))
    NumberField(restHr, { restHr = it }, "Resting heart rate", rejected.on(SetupField.RestingHeartRate))
    NumberField(vo2, { vo2 = it }, "VO2max", rejected.on(SetupField.Vo2Max))
    NumberField(sleepHours, { sleepHours = it }, "Sleep goal, hours", rejected.on(SetupField.SleepGoal))
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        listOf(10 to "Occasional", 20 to "Regular", 30 to "Frequent", 40 to "Heavy", 50 to "Semi-pro", 60 to "Pro").forEach { (value, label) ->
            TextButton(onClick = { training = value }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (training == value) "$label · Selected" else label)
            }
        }
    }
    rejected?.let {
        Text(it.message, style = MaterialTheme.typography.bodyLarge, color = colors.concern)
    }
    Button(
        onClick = {
            val input = SetupInput(
                birthYear = year,
                birthMonth = month,
                birthDay = day,
                heightCm = height,
                weightKg = weight,
                maxHeartRate = maxHr,
                restingHeartRate = restHr,
                vo2Max = vo2,
                sleepGoalHours = sleepHours,
                trainingBackground = training,
            )
            when (val check = SetupValidator.check(input)) {
                is SetupCheck.Rejected -> rejected = check
                is SetupCheck.Ready -> {
                    rejected = null
                    val values = check.values
                    onWrite(
                        PolarFirstTimeUseConfig(
                            gender = if (male) PolarFirstTimeUseConfig.Gender.MALE else PolarFirstTimeUseConfig.Gender.FEMALE,
                            birthDate = LocalDate.of(values.birthYear, values.birthMonth, values.birthDay),
                            height = values.heightCm.toFloat(),
                            weight = values.weightKg.toFloat(),
                            maxHeartRate = values.maxHeartRate,
                            vo2Max = values.vo2Max,
                            restingHeartRate = values.restingHeartRate,
                            trainingBackground = values.trainingBackground,
                            // Polar parses this with a literal Z: an ISO offset makes the write throw.
                            deviceTime = LocalDateTime.now()
                                .format(DateTimeFormatter.ofPattern(SetupValidator.DEVICE_TIME_PATTERN)),
                            typicalDay = PolarFirstTimeUseConfig.TypicalDay.MOSTLY_SITTING,
                            sleepGoalMinutes = values.sleepGoalMinutes,
                        ),
                    )
                }
            }
        },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) { Text(if (busy) "Writing to the band…" else "Write setup to the Loop") }
    if (busy) {
        Text(status, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = 8.dp))
    }
    result?.let {
        Spacer(Modifier.height(10.dp))
        SyncResultPanel(
            headline = it.headline,
            detail = it.detail,
            kind = if (it.ok) SyncOutcomeKind.Saved else SyncOutcomeKind.Failed,
            lines = emptyList(),
        )
    }
}

private fun SetupCheck.Rejected?.on(field: SetupField): String? = this?.takeIf { it.field == field }?.message

@Composable
private fun NumberField(value: String, onValue: (String) -> Unit, label: String, error: String? = null) {
    OutlinedTextField(
        value,
        onValue,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}
