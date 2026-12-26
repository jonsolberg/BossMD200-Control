// MD-200 Control – Copyright (C) 2026 Jon Solberg – GPL v3 or later, see LICENSE.
package se.jonsolberg.md200.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import se.jonsolberg.md200.Md200ViewModel
import se.jonsolberg.md200.R
import se.jonsolberg.md200.model.Ctl
import se.jonsolberg.md200.model.Md200
import se.jonsolberg.md200.model.Param
import se.jonsolberg.md200.model.SyncState
import se.jonsolberg.md200.model.formatParam
import se.jonsolberg.md200.model.optionValue
import se.jonsolberg.md200.model.pct
import kotlin.math.roundToInt

@Composable
fun PedalScreen(vm: Md200ViewModel, onOpenSettings: () -> Unit) {
    var storing by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 720.dp) {
            Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1.1f).verticalScroll(rememberScrollState())) { PedalFace(vm) { storing = true } }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Banners(vm, onOpenSettings)
                    PresetBar(vm) { storing = true }
                    KnobGuide(vm)
                    LiveEditPanel(vm)
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Banners(vm, onOpenSettings)
                PresetBar(vm) { storing = true }
                PedalFace(vm) { storing = true }
                KnobGuide(vm)
                LiveEditPanel(vm)
            }
        }
    }
    if (storing) StoreDialog(vm) { storing = false }
}

@Composable
private fun Banners(vm: Md200ViewModel, onOpenSettings: () -> Unit) {
    val connected by vm.midi.connected.collectAsState()
    val pending = vm.pendingMode
    if (connected == null) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF5A2A22), RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenSettings)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(9.dp).background(DisplayRed, CircleShape))
            Spacer(Modifier.width(10.dp))
            Text("Not connected — tap to choose a MIDI interface", fontSize = 13.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else if (pending != null) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp)).padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Turn MODE on the pedal to ${Md200.MODES[pending].name}", Modifier.weight(1f), fontSize = 13.sp)
            TextButton(onClick = vm::modeTurned) { Text("Done") }
        }
    }
}

/** The pedal, with everything where it is on the real one. */
@Composable
private fun PedalFace(vm: Md200ViewModel, onStore: () -> Unit) {
    val s = vm.sound
    val m = s.info
    val context = LocalContext.current
    /** While a knob turns, the display shows its value, as on the pedal. */
    var turning by remember { mutableStateOf<Ctl?>(null) }
    val shown = turning?.let { t -> "${s.values().first { it.first == t }.second.let(::pct)}" } ?: Md200.slotLabel(vm.current)
    val beat = beat(vm.tappedBpm)
    val shape = RoundedCornerShape(12.dp)

    PanelLayout(Modifier.fillMaxWidth().shadow(14.dp, shape).clip(shape)) {
        @Composable
        fun knob(ctl: Ctl, value: Int, x: Int, name: String, param: Param? = null) {
            val text = param?.let { formatParam(it, value) } ?: "${pct(value)}"
            val small = param != null
            PedalKnob(
                value, text, name, { vm.setValue(ctl, it) },
                Modifier.at(x, if (small) 272 else 122).size(size(if (small) 78 else 98)), small, { turning = if (it) ctl else null },
            )
            Print(text, x, if (small) 320 else 181, 16)
        }

        SegmentDisplay(shown, Modifier.at(121, 122).size(size(146), size(88)))
        knob(Ctl.RATE, s.rate, 263, "RATE, ${m.rate}")
        knob(Ctl.DEPTH, s.depth, 390, "DEPTH, ${m.depth}")
        knob(Ctl.LEVEL, s.level, 516, "E.LEVEL, ${m.level}")

        ModeDial(s.mode, m.name, vm::setMode, Modifier.at(120, 274).size(size(DIAL_WIDTH), size(DIAL_HEIGHT)))

        listOf(m.p1, m.p2, m.p3).forEachIndexed { i, p -> Print("${i + 1}  ${p.short}", 285 + 116 * i, 223, 16) }
        knob(Ctl.P1, s.p1, 285, "PARAM 1, ${m.p1.name}", m.p1)
        knob(Ctl.P2, s.p2, 401, "PARAM 2, ${m.p2.name}", m.p2)
        knob(Ctl.P3, s.p3, 517, "PARAM 3, ${m.p3.name}", m.p3)

        // MIDI reaches neither this button nor its setting, so its LEDs stay dark.
        PushButton("TAP DIVISION", 97, 406, {
            Toast.makeText(context, "TAP DIVISION can only be set on the pedal", Toast.LENGTH_SHORT).show()
        })
        PushButton("MEMORY", 360, 406, { vm.step(1) }, onStore)
        if (vm.current <= 4) Part(if (vm.current == 0) R.drawable.pedal_led_green else R.drawable.pedal_led_red, 427 + 27 * vm.current, 406, 34)

        if (vm.engaged) Part(R.drawable.pedal_bar_lit, 107, 618, 160, 54)
        Footswitch("ON/OFF", vm.engaged, vm::toggleEffect, Modifier.at(107, 694).size(size(92)))
        if (beat) Part(R.drawable.pedal_bar_lit, 494, 618, 160, 54)
        Footswitch("MEMORY/TAP", beat, vm::tap, Modifier.at(494, 694).size(size(92)))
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
private fun PresetBar(vm: Md200ViewModel, onStore: () -> Unit) {
    val p = vm.currentPreset
    val connected by vm.midi.connected.collectAsState()
    val manual = vm.current == Md200.MANUAL
    val tight = PaddingValues(horizontal = 8.dp)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.step(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous preset") }
                Box(
                    Modifier
                        .background(Color(0xFF0B0B0C), RoundedCornerShape(6.dp))
                        .border(1.dp, Color(0xFF333336), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        if (manual) "MAN" else "%03d".format(vm.current),
                        color = DisplayRed, fontFamily = FontFamily.Monospace, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                    )
                }
                IconButton(onClick = { vm.step(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next preset") }
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        if (manual) "Manual" else p.name.ifEmpty { if (p.sound == null) "Empty slot" else "Untitled" },
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val (txt, col) = when {
                        manual -> "The panel's own knobs" to Color.Gray
                        vm.isEdited -> "Modified" to SyncAmber
                        p.sync == SyncState.SYNCED -> "In the pedal" to SyncGreen
                        p.sync == SyncState.EDITED -> "Only in the app" to SyncAmber
                        else -> "Empty" to Color.Gray
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(col, CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Text(txt, fontSize = 12.sp, color = col, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onStore, modifier = Modifier.weight(1f), contentPadding = tight) { Text("Store") }
                if (vm.isEdited) {
                    OutlinedButton(onClick = vm::revert, modifier = Modifier.weight(1f), contentPadding = tight) { Text("Revert") }
                } else if (p.sound != null && p.sync != SyncState.SYNCED) {
                    OutlinedButton(
                        onClick = { vm.beginSave(vm.current) }, enabled = connected != null,
                        modifier = Modifier.weight(1f), contentPadding = tight,
                    ) { Text("To pedal") }
                }
                OutlinedButton(onClick = vm::sendAll, modifier = Modifier.weight(1f), contentPadding = tight) { Text("Send all") }
            }
        }
    }
}

/** What each knob does in the selected mode. */
@Composable
private fun KnobGuide(vm: Md200ViewModel) {
    val s = vm.sound
    val m = s.info
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("${m.name} knobs", style = MaterialTheme.typography.titleSmall)
            GuideRow("RATE", m.rate, "${pct(s.rate)}")
            GuideRow("DEPTH", m.depth, "${pct(s.depth)}")
            GuideRow("E.LEVEL", m.level, "${pct(s.level)}")
            GuideRow("PARAM 1", m.p1.name, formatParam(m.p1, s.p1))
            GuideRow("PARAM 2", m.p2.name, formatParam(m.p2, s.p2))
            GuideRow("PARAM 3", m.p3.name, formatParam(m.p3, s.p3))
            Hint("Drag a knob up/right to turn it, double-tap to centre. Tap or drag on the dial to pick a mode. Hold MEMORY to store.")
        }
    }
}

@Composable
private fun GuideRow(knob: String, what: String, value: String) {
    Row {
        Text(knob, Modifier.width(78.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(what, Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun LiveEditPanel(vm: Md200ViewModel) {
    val s = vm.sound
    val m = s.info
    var modeMenu by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Live edit", style = MaterialTheme.typography.titleSmall)

            Text("Mode", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box {
                OutlinedButton(onClick = { modeMenu = true }) {
                    Text(m.name)
                    Icon(Icons.Default.ArrowDropDown, null)
                }
                DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                    Md200.MODES.forEachIndexed { i, mode ->
                        DropdownMenuItem(text = { Text(mode.name) }, onClick = { vm.setMode(i); modeMenu = false })
                    }
                }
            }

            // The PARAM knob that picks a type, as buttons.
            listOf(Triple(Ctl.P1, m.p1, s.p1), Triple(Ctl.P2, m.p2, s.p2), Triple(Ctl.P3, m.p3, s.p3)).forEach { (ctl, p, v) ->
                p.options?.let { o -> ChoiceRow(p.name, o, v * o.size / 128) { vm.setValue(ctl, optionValue(it, o.size)) } }
            }

            Text("Expression pedal: ${pct(vm.expression)}%", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(value = vm.expression.toFloat(), onValueChange = { vm.sendExpression(it.roundToInt()) }, valueRange = 0f..127f)
            Hint("Moves whichever knob EPF is set to in the pedal's menu.")

            Text("External switches", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.press(Ctl.CTL1) }) { Text("CTL 1") }
                OutlinedButton(onClick = { vm.press(Ctl.CTL2) }) { Text("CTL 2") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceRow(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEachIndexed { i, o ->
                FilterChip(selected = i == selected, onClick = { onSelect(i) }, label = { Text(o, fontSize = 12.sp) })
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
        title = { Text("Store preset") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    slot, { slot = it.filter(Char::isDigit).take(3) }, label = { Text("Number (1–127)") }, singleLine = true, isError = n == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Name") }, singleLine = true)
                val old = n?.let { vm.presets[it] }
                Hint(
                    when {
                        n == null -> "Choose a free number from 1 to 127."
                        old?.sound != null && n != first -> "Replaces ${old.name.ifEmpty { "Untitled" }} in the app."
                        else -> "Stores the sound in the app. “Store + pedal” then walks you through saving it into the pedal."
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
        title = { Text("Save preset $n into the pedal") },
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
                    if (vm.pendingMode != null) OutlinedButton(onClick = vm::modeTurned) { Text("Send again") }
                }
            }
        },
        confirmButton = { TextButton(enabled = !vm.sending, onClick = { vm.finishSave(true) }) { Text("Saved") } },
        dismissButton = { TextButton(onClick = { vm.finishSave(false) }) { Text("Cancel") } },
    )
}
