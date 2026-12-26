package se.jonsolberg.md200.ui

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import se.jonsolberg.md200.model.Ctl
import se.jonsolberg.md200.model.Md200
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import se.jonsolberg.md200.Md200ViewModel
import se.jonsolberg.md200.midi.MidiController
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(vm: Md200ViewModel) {
    val devices by vm.midi.devices.collectAsState()
    val connected by vm.midi.connected.collectAsState()
    val bleFound by vm.ble.found.collectAsState()
    val bleScanning by vm.ble.scanning.collectAsState()
    val bleError by vm.ble.error.collectAsState()
    val context = LocalContext.current
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
    val backupOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri)!!.use { it.write(vm.exportBackup().toByteArray()) }
        }.onSuccess { toast("Backup saved") }.onFailure { toast("Backup failed: ${it.message}") }
    }
    val backupIn = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            vm.importBackup(text)
        }.onSuccess { toast("Restored $it presets") }
            .onFailure { toast("Restore failed: ${it.message}") }
    }

    val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.all { it }) vm.ble.start()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Section("MIDI connection") {
            Text(
                connected?.let { "Connected to $it" } ?: "Not connected",
                fontWeight = FontWeight.SemiBold,
                color = if (connected != null) SyncGreen else MaterialTheme.colorScheme.error,
            )
            if (!vm.midi.isSupported) Text("This phone does not support Android MIDI.", color = MaterialTheme.colorScheme.error)
            Hint(
                "The pedal's USB port is only for updates, so use its MIDI IN jack: a USB MIDI interface on the phone " +
                    "or a Bluetooth LE MIDI adapter, and a BOSS BMIDI-5-35 (or equivalent) TRS cable. Connect MIDI OUT " +
                    "too and the app follows the pedal's knobs."
            )
            if (devices.isEmpty()) Hint("No MIDI devices found.")
            devices.forEach { info ->
                val name = MidiController.nameOf(info)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(name)
                        Text(MidiController.transportOf(info), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (connected == name) {
                        OutlinedButton(onClick = vm::disconnect) { Text("Disconnect") }
                    } else {
                        Button(onClick = { vm.connect(info) }) { Text("Connect") }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.midi.refresh() }) { Text("Refresh") }
                OutlinedButton(onClick = { if (bleScanning) vm.ble.stop() else permLauncher.launch(permissions) }) { Text(if (bleScanning) "Stop scan" else "Scan Bluetooth MIDI") }
            }
            bleError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            bleFound.forEach { d ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(d.name)
                        Text("Bluetooth LE MIDI", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(onClick = { vm.connectBle(d) }) { Text("Connect") }
                }
            }
        }

        Section("Pedal") {
            Text("MIDI channel", fontSize = 13.sp)
            Stepper("${vm.midiChannel + 1}", vm.midiChannel > 0, vm.midiChannel < 15) { vm.updateChannel(vm.midiChannel + it) }
            Hint("Must match RCH in the pedal's menu (1 from the factory). Pin and CCI must be on.")
            SwitchRow("Follow the pedal's knobs and switches", vm.followPedal, vm::updateFollowPedal)
            Hint("Needs a cable from the pedal's MIDI OUT, with TCH and CCO on in its menu.")
            SwitchRow("Change MODE from the app (mode memories)", vm.modeMemories, vm::updateModeMemories)
            ModeMemories(vm)
        }

        Section("MIDI clock") {
            val running by vm.clock.running.collectAsState()
            Hint("Locks the modulation to a tempo. SYN in the pedal's menu must be on Aut.")
            Text("${vm.clockBpm} BPM", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Slider(
                value = vm.clockBpm.toFloat(),
                onValueChange = { vm.updateClockBpm(it.roundToInt()) },
                valueRange = 40f..300f,
            )
            Button(onClick = vm::toggleClock, enabled = connected != null || running) { Text(if (running) "Stop clock" else "Start clock") }
        }

        Section("Saving to the pedal") {
            Hint(
                "The MD-200 can't write a memory over MIDI, so “To pedal” is guided: the app sends the sound, you hold MEMORY " +
                    "until Wrt shows, turn RATE to the memory and hold MEMORY again. Presets saved this way are recalled " +
                    "with Program Change; the others are sent knob by knob."
            )
        }

        Section("Backup (JSON)") {
            Hint(
                "Saves every sound and these settings in one .json file. " +
                    "Restoring replaces the app's library with the file's contents."
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { backupOut.launch("md200-backup.json") }) { Text("Export") }
                OutlinedButton(onClick = { backupIn.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Text("Import") }
            }
        }

        Section("Connection test") {
            Hint("Turns the effect off and on again. Watch the ON/OFF light.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = vm::testEffect, enabled = connected != null) { Text("Blink effect") }
                OutlinedButton(onClick = vm::sendAll, enabled = connected != null) { Text("Send all") }
            }
        }

        Section("Control change numbers") {
            Hint("Factory defaults. Change them here only if you changed them in the pedal's menu (1–31 and 64–95).")
            Ctl.entries.forEach { CcField(vm, it) }
            OutlinedButton(onClick = vm::resetCcs) { Text("Back to defaults") }
        }

        Section("MIDI monitor") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = vm.logOutgoing, onClick = { vm.logOutgoing = !vm.logOutgoing }, label = { Text("Show outgoing") })
                Spacer(Modifier.weight(1f))
                TextButton(onClick = vm::clearLog) { Text("Clear") }
            }
            if (vm.log.isEmpty()) Hint("Nothing yet. Incoming messages show here; turn on “Show outgoing” for what the app sends.")
            vm.log.take(80).forEach {
                Text(it, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
        }

    }
}

/** Lets the app switch MODE, which the pedal has no control change for. */
@Composable
private fun ModeMemories(vm: Md200ViewModel) {
    Hint(
        "MIDI can't turn the MODE knob, but recalling a memory changes the mode. Give up 12 memories, one saved in each " +
            "mode, and the app recalls the right one and sends the knobs on top. When off, you turn MODE yourself."
    )
    if (!vm.modeMemories) return
    Text("First of the 12 memories", fontSize = 13.sp)
    Stepper("${vm.modeBase}", vm.modeBase > 1, vm.modeBase < Md200.MAX_MODE_BASE) { vm.updateModeBase(vm.modeBase + it) }
    Hint(
        "Do this once for each line: turn MODE on the pedal, hold MEMORY until Wrt shows, turn RATE to the memory and hold " +
            "MEMORY again. It overwrites those memories in the pedal. Tap a line to check it."
    )
    Md200.MODES.forEachIndexed { i, m ->
        Row(
            Modifier.fillMaxWidth().clickable { vm.recallModeMemory(i) }.padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(Md200.slotLabel(vm.modeBase + i), Modifier.width(64.dp), fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
            Text(m.name, fontSize = 14.sp)
        }
    }
}

@Composable
private fun CcField(vm: Md200ViewModel, ctl: Ctl) {
    val stored = vm.ccMap.getValue(ctl)
    var text by remember(stored) { mutableStateOf("$stored") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(ctl.label, Modifier.weight(1f), fontSize = 14.sp)
        Text(ctl.menu, Modifier.width(52.dp), fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            text,
            { t ->
                text = t.filter(Char::isDigit).take(2)
                text.toIntOrNull()?.let { vm.updateCc(ctl, it) }
            },
            Modifier.width(76.dp), singleLine = true,
            isError = text.toIntOrNull()?.let(Md200::validCc) != true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
}

@Composable
private fun Stepper(value: String, canDown: Boolean, canUp: Boolean, step: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { step(-1) }, enabled = canDown) { Text("−") }
        Text(value, Modifier.width(64.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        OutlinedButton(onClick = { step(1) }, enabled = canUp) { Text("+") }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
