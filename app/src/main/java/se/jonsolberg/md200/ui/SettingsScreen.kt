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
import androidx.compose.material3.FilterChip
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
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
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
                        Key("Disconnect", vm::disconnect)
                    } else {
                        Key("Connect", { vm.connect(info) }, filled = true)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Key("Refresh", { vm.midi.refresh() })
                Key(if (bleScanning) "Stop scan" else "Scan Bluetooth MIDI", { if (bleScanning) vm.ble.stop() else permLauncher.launch(permissions) })
            }
            bleError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            bleFound.forEach { d ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(d.name)
                        Text("Bluetooth LE MIDI", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Key("Connect", { vm.connectBle(d) }, filled = true)
                }
            }
        }

        Section("MIDI channel") {
            Stepper("${vm.midiChannel + 1}", { vm.updateChannel(vm.midiChannel - 1) }, { vm.updateChannel(vm.midiChannel + 1) })
            Hint("Must match RCH in the pedal's menu (1 from the factory). CCI and PIN must be on. For knob feedback, TCH and CCO too.")
        }

        ModeMemories(vm)

        Section("MIDI clock") {
            val running by vm.clock.running.collectAsState()
            Hint("Locks the modulation to a tempo. SYN in the pedal's menu must be on Aut.")
            Text("${vm.clockBpm} BPM", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Slider(
                value = vm.clockBpm.toFloat(),
                onValueChange = { vm.updateClockBpm(it.roundToInt()) },
                valueRange = 40f..300f,
            )
            Key(if (running) "Stop clock" else "Start clock", vm::toggleClock, enabled = connected != null || running, filled = !running)
        }

        Section("Control change numbers") {
            Hint("Factory defaults. Change them here only if you changed them in the pedal's menu (1–31 and 64–95).")
            Ctl.entries.forEach { CcField(vm, it) }
            Key("Back to defaults", vm::resetCcs)
        }

        Section("Backup (JSON)") {
            Hint(
                "Saves every sound and these settings in one .json file. " +
                    "Restoring replaces the app's library with the file's contents."
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Key("Export", { backupOut.launch("md200-backup.json") }, filled = true)
                Key("Import", { backupIn.launch(arrayOf("application/json", "text/plain", "*/*")) })
            }
        }

        Section("Connection test") {
            Hint("Turns the effect off and on again. Watch the ON/OFF light.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Key("Blink effect", vm::testEffect, enabled = connected != null)
                Key("Send all", vm::sendAll, enabled = connected != null)
            }
        }

        Section("MIDI monitor") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = vm.logOutgoing, onClick = { vm.logOutgoing = !vm.logOutgoing }, label = { Text("Show outgoing") })
                Spacer(Modifier.weight(1f))
                Key("Clear", vm::clearLog)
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
    Section("Mode memories") {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Switch) { vm.updateModeMemories(!vm.modeMemories) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Change MODE from the app", Modifier.weight(1f), fontSize = 15.sp)
            Switch(checked = vm.modeMemories, onCheckedChange = vm::updateModeMemories)
        }
        Hint(
            "The MD-200 has no MIDI message for MODE, but recalling a memory changes it. Give up 12 memories, one saved " +
                "in each mode, and the app recalls the right one and sends the knobs on top. Off: you turn MODE on the pedal yourself."
        )
        if (!vm.modeMemories) return@Section
        Text("First memory", fontSize = 13.sp)
        Stepper("${vm.modeBase}", { vm.updateModeBase(vm.modeBase - 1) }, { vm.updateModeBase(vm.modeBase + 1) })
        Hint(
            "Once, for each line: turn MODE on the pedal, hold MEMORY until Wrt shows, turn RATE to the memory, and hold " +
                "MEMORY again. This overwrites those memories in the pedal. Then tap a line to check it."
        )
        Md200.MODES.forEachIndexed { i, m ->
            Row(
                Modifier.fillMaxWidth().clickable { vm.recallModeMemory(i) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Md200.slotLabel(vm.modeBase + i), Modifier.width(64.dp), fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                Text(m.name, fontSize = 15.sp)
            }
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
private fun Stepper(value: String, down: () -> Unit, up: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Key("−", down)
        Text(value, Modifier.width(72.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Key("+", up)
    }
}
