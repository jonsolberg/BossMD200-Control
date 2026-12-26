// MD-200 Control – Copyright (C) 2026 Jon Solberg – GPL v3 or later, see LICENSE.
package se.jonsolberg.md200.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import se.jonsolberg.md200.Md200ViewModel
import se.jonsolberg.md200.model.Ctl
import se.jonsolberg.md200.model.Md200
import se.jonsolberg.md200.model.Param
import se.jonsolberg.md200.model.SyncState
import se.jonsolberg.md200.model.formatParam
import se.jonsolberg.md200.model.pct
import kotlin.math.roundToInt

@Composable
fun PedalScreen(vm: Md200ViewModel, onOpenSettings: () -> Unit) {
    var storing by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 720.dp) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1.1f).verticalScroll(rememberScrollState())) { Panel(vm) { storing = true } }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Notices(vm, onOpenSettings)
                    MemoryBar(vm) { storing = true }
                    Extras(vm)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Notices(vm, onOpenSettings)
                MemoryBar(vm) { storing = true }
                Panel(vm) { storing = true }
                Extras(vm)
            }
        }
    }
    if (storing) StoreDialog(vm) { storing = false }
}

@Composable
private fun Notices(vm: Md200ViewModel, onOpenSettings: () -> Unit) {
    val connected by vm.midi.connected.collectAsState()
    if (connected == null) {
        Text(
            "Not connected. Choose a MIDI interface",
            Modifier.fillMaxWidth().background(Color(0xFF4A1A20)).clickable(onClick = onOpenSettings).padding(horizontal = 16.dp, vertical = 14.dp),
            fontSize = 14.sp, color = Color.White,
        )
        return
    }
    vm.pendingMode?.let { m ->
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer).padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Turn MODE on the pedal to ${Md200.MODES[m].name}", Modifier.weight(1f), fontSize = 14.sp)
            Key("Done", vm::modeTurned, filled = true)
        }
    }
}

/** The pedal's controls, placed as on the pedal. */
@Composable
private fun Panel(vm: Md200ViewModel, onStore: () -> Unit) {
    val s = vm.sound
    val m = s.info
    val context = LocalContext.current
    /** While a knob turns, the display shows its value, as on the pedal. */
    var turning by remember { mutableStateOf<Ctl?>(null) }
    val shown = turning?.let { t -> "${s.values().first { it.first == t }.second.let(::pct)}" } ?: Md200.slotLabel(vm.current)
    val beat = beat(vm.tappedBpm)

    PanelLayout(Modifier.fillMaxWidth().steelPaint()) {
        @Composable
        fun knob(ctl: Ctl, value: Int, x: Int, y: Int, size: Int, name: String, param: Param? = null) {
            val text = param?.let { formatParam(it, value) } ?: "${pct(value)}"
            PedalKnob(value, text, name, { vm.setValue(ctl, it) }, Modifier.at(x, y).size(size(size)), { turning = if (it) ctl else null })
            Print(text, x, y + size / 2 + (if (param == null) 13 else 17), 16, FontWeight.Medium)
        }

        SegmentDisplay(shown, Modifier.at(121, 115).size(size(140), size(84)))
        Print("RATE", 263, 50, 19)
        Print("DEPTH", 390, 50, 19)
        Print("E. LEVEL", 516, 50, 19)
        knob(Ctl.RATE, s.rate, 263, 115, 98, "RATE, ${m.rate}")
        knob(Ctl.DEPTH, s.depth, 390, 115, 98, "DEPTH, ${m.depth}")
        knob(Ctl.LEVEL, s.level, 516, 115, 98, "E.LEVEL, ${m.level}")

        ModeDial(s.mode, m.name, vm::setMode, Modifier.at(118, 278).size(size(246), size(170)))

        Box(Modifier.at(301, 202).size(size(100), size(2)).background(Ink))
        Print("PARAM", 399, 202, 17)
        Box(Modifier.at(497, 202).size(size(100), size(2)).background(Ink))
        listOf(m.p1, m.p2, m.p3).forEachIndexed { i, p -> Print("${i + 1} ${p.short}", 285 + 116 * i, 225, 15) }
        knob(Ctl.P1, s.p1, 285, 274, 78, "PARAM 1, ${m.p1.name}", m.p1)
        knob(Ctl.P2, s.p2, 401, 274, 78, "PARAM 2, ${m.p2.name}", m.p2)
        knob(Ctl.P3, s.p3, 517, 274, 78, "PARAM 3, ${m.p3.name}", m.p3)

        // MIDI reaches neither this button nor its setting, so its lamps stay dark.
        Print("TAP DIVISION", 97, 378, 16)
        PushButton("TAP DIVISION", 97, 408, {
            Toast.makeText(context, "TAP DIVISION can only be set on the pedal", Toast.LENGTH_SHORT).show()
        })
        listOf("1/1", "1/2", "1/4", "1/8", "TRI").forEachIndexed { i, t ->
            Print(t, 164 + 27 * i, 384, 12)
            Lamp(164 + 27 * i, 408, false)
        }

        Print("MEMORY", 360, 378, 16)
        PushButton("MEMORY", 360, 408, { vm.step(1) }, onStore)
        Print("(STORE: HOLD)", 360, 433, 11)
        listOf("MAN", "1", "2", "3", "4").forEachIndexed { i, t ->
            Print(t, 427 + 27 * i, 384, if (i == 0) 12 else 15)
            Lamp(427 + 27 * i, 408, vm.current == i, if (i == 0) LampGreen else LampRed)
        }

        // Where the top plate steps down to the footswitches.
        Box(Modifier.at(300, 490).size(size(600), size(5)).background(Color.Black.copy(alpha = 0.18f)))

        Print("ON/OFF", 107, 586, 25, FontWeight.Black)
        Box(Modifier.at(107, 615).size(size(120), size(13)).background(if (vm.engaged) LampRed else LampOff))
        Footswitch("ON/OFF", vm.engaged, vm::toggleEffect, Modifier.at(107, 692).size(size(104)))
        Print("MEMORY/\nTAP", 494, 571, 25, FontWeight.Black)
        Box(Modifier.at(494, 615).size(size(120), size(13)).background(if (beat) LampRed else LampOff))
        Footswitch("MEMORY/TAP", beat, vm::tap, Modifier.at(494, 692).size(size(104)))
    }
}

/** Lists the modes by name, for when the print round the dial is too small. */
@Composable
private fun ModeMenu(vm: Md200ViewModel) {
    var open by remember { mutableStateOf(false) }
    Box {
        Key("${vm.sound.info.name}  ▾", { open = true })
        DropdownMenu(open, { open = false }) {
            Md200.MODES.forEachIndexed { i, m -> DropdownMenuItem({ Text(m.name) }, { vm.setMode(i); open = false }) }
        }
    }
}

/** Blinks at the tapped tempo; steady until there is one. */
@Composable
private fun beat(bpm: Int?): Boolean {
    var on by remember { mutableStateOf(true) }
    LaunchedEffect(bpm) {
        on = true
        while (bpm != null) {
            on = true
            delay(90)
            on = false
            delay((60000L / bpm - 90).coerceAtLeast(40))
        }
    }
    return on
}

@Composable
private fun MemoryBar(vm: Md200ViewModel, onStore: () -> Unit) {
    val p = vm.currentPreset
    val connected by vm.midi.connected.collectAsState()
    val manual = vm.current == Md200.MANUAL
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Key("◀", { vm.step(-1) })
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(
                    when {
                        manual -> "Manual"
                        p.sound == null -> "${vm.current}  Empty"
                        else -> "${vm.current}  ${p.name.ifEmpty { "Untitled" }}"
                    },
                    fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val (txt, col) = when {
                    manual -> "The panel's own knobs" to MaterialTheme.colorScheme.onSurfaceVariant
                    vm.isEdited -> "Changed" to SyncAmber
                    p.sync == SyncState.SYNCED -> "Saved in the pedal" to SyncGreen
                    p.sync == SyncState.EDITED -> "Only in the app" to SyncAmber
                    else -> "Store the current sound here" to MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(txt, fontSize = 13.sp, color = col)
            }
            Key("▶", { vm.step(1) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Key("Store", onStore, Modifier.weight(1f), filled = true)
            if (vm.isEdited) Key("Revert", vm::revert, Modifier.weight(1f))
            else if (p.sound != null && p.sync != SyncState.SYNCED) {
                Key("Save to pedal", { vm.beginSave(vm.current) }, Modifier.weight(1.4f), enabled = connected != null)
            }
            Key("Send all", vm::sendAll, Modifier.weight(1f), enabled = connected != null)
        }
    }
}

@Composable
private fun Extras(vm: Md200ViewModel) {
    val m = vm.sound.info
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Section("Mode") {
            ModeMenu(vm)
            listOf(
                "RATE" to m.rate, "DEPTH" to m.depth, "E.LEVEL" to m.level,
                m.p1.short to m.p1.name, m.p2.short to m.p2.name, m.p3.short to m.p3.name,
            ).forEach { (k, what) ->
                Row {
                    Text(k, Modifier.width(96.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(what, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Section("Expression ${pct(vm.expression)}%") {
            Slider(vm.expression.toFloat(), { vm.sendExpression(it.roundToInt()) }, valueRange = 0f..127f)
            Hint("Moves what EPF is set to in the pedal's menu.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Key("CTL 1", { vm.press(Ctl.CTL1) }, Modifier.weight(1f))
                Key("CTL 2", { vm.press(Ctl.CTL2) }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StoreDialog(vm: Md200ViewModel, onDismiss: () -> Unit) {
    val first = remember { if (vm.canStore) vm.current else (1 until Md200.SLOTS).firstOrNull { vm.isStorable(it) && vm.presets[it].sound == null } ?: 5 }
    var slot by remember { mutableStateOf("$first") }
    var name by remember { mutableStateOf(vm.presets[first].name) }
    val connected by vm.midi.connected.collectAsState()
    val n = slot.toIntOrNull()?.takeIf(vm::isStorable)
    fun store(toPedal: Boolean) {
        n ?: return
        vm.storeIn(n, name)
        if (toPedal) vm.beginSave(n)
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Store sound") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    slot, { slot = it.filter(Char::isDigit).take(3) }, label = { Text("Memory 1–127") }, singleLine = true, isError = n == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Name") }, singleLine = true)
                val old = n?.let { vm.presets[it] }
                Hint(
                    when {
                        n == null -> "Choose a free memory from 1 to 127."
                        old?.sound != null && n != first -> "Replaces ${old.name.ifEmpty { "Untitled" }} in the app."
                        else -> "Store keeps it in the app."
                    }
                )
            }
        },
        confirmButton = {
            Row {
                TextButton(enabled = n != null, onClick = { store(false) }) { Text("Store") }
                TextButton(enabled = n != null && connected != null, onClick = { store(true) }) { Text("Store + pedal") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The pedal can only write a memory by hand, so walk through it. */
@Composable
fun SaveGuide(vm: Md200ViewModel) {
    val n = vm.saveTarget ?: return
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Save to memory $n") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (vm.sending) {
                    Text("Sending the sound…")
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    val steps = buildList {
                        if (vm.pendingMode != null) add("Turn MODE to ${vm.sound.info.name}, then tap Send again.")
                        add("Hold MEMORY until the display shows Wrt.")
                        add("Turn RATE until it shows ${Md200.slotLabel(n)}.")
                        add("Hold MEMORY again to write it.")
                    }
                    steps.forEachIndexed { i, t -> Text("${i + 1}.  $t") }
                    if (vm.pendingMode != null) Key("Send again", vm::modeTurned)
                }
            }
        },
        confirmButton = { TextButton(enabled = !vm.sending, onClick = { vm.finishSave(true) }) { Text("Saved") } },
        dismissButton = { TextButton(onClick = { vm.finishSave(false) }) { Text("Cancel") } },
    )
}
