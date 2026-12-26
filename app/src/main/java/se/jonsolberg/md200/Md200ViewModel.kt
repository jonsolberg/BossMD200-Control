// MD-200 Control – Copyright (C) 2026 Jon Solberg – GPL v3 or later, see LICENSE.
package se.jonsolberg.md200

import android.app.Application
import android.content.Context
import android.media.midi.MidiDeviceInfo
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import se.jonsolberg.md200.midi.BleMidiDevice
import se.jonsolberg.md200.midi.BleMidiScanner
import se.jonsolberg.md200.midi.MidiClock
import se.jonsolberg.md200.midi.MidiController
import se.jonsolberg.md200.model.Ctl
import se.jonsolberg.md200.model.Md200
import se.jonsolberg.md200.model.Preset
import se.jonsolberg.md200.model.PresetStore
import se.jonsolberg.md200.model.Sound
import se.jonsolberg.md200.model.SyncState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class Md200ViewModel(app: Application) : AndroidViewModel(app) {

    val midi = MidiController(app)
    val ble = BleMidiScanner(app)
    val clock = MidiClock(midi)
    private val store = PresetStore(File(app.filesDir, "presets.json"))
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    // ---- pedal state: what the app last sent, or the pedal last reported ----
    var sound by mutableStateOf(Sound())
        private set
    var engaged by mutableStateOf(true)
        private set
    var presets by mutableStateOf(store.load())
        private set
    var current by mutableStateOf(prefs.getInt("current", 5).coerceIn(0, Md200.SLOTS - 1))
        private set
    /** Set when MODE has to be turned by hand on the pedal, because mode memories are off. */
    var pendingMode by mutableStateOf<Int?>(null)
        private set
    var tappedBpm by mutableStateOf<Int?>(null)
        private set
    var expression by mutableStateOf(0)
        private set
    /** Slot being saved in the guided save, or null. */
    var saveTarget by mutableStateOf<Int?>(null)
        private set
    var sending by mutableStateOf(false)
        private set
    val log = mutableStateListOf<String>()

    // ---- settings ----
    var midiChannel by mutableStateOf(prefs.getInt("channel", 0))
        private set
    var ccMap by mutableStateOf(Ctl.entries.associateWith { prefs.getInt("cc_${it.name}", it.defaultCc) })
        private set
    var modeMemories by mutableStateOf(prefs.getBoolean("modeMemories", false))
        private set
    var modeBase by mutableStateOf(prefs.getInt("modeBase", Md200.DEFAULT_MODE_BASE).coerceIn(1, Md200.MAX_MODE_BASE))
        private set
    /** Move the knobs in the app when they are turned on the pedal. */
    var followPedal by mutableStateOf(prefs.getBoolean("followPedal", true))
        private set
    var clockBpm by mutableStateOf(prefs.getInt("clockBpm", 120))
        private set
    var logOutgoing by mutableStateOf(false)

    private var lastDevice: String? = prefs.getString("lastDevice", null)
    private var sendJob: Job? = null
    /** Mode the pedal is believed to be in; null = unknown. */
    private var pedalMode: Int? = null
    private val taps = ArrayDeque<Long>()
    private val sentAt = HashMap<Int, Long>()
    private var programSentAt = 0L

    val currentPreset: Preset get() = presets[current]
    val isEdited: Boolean get() = currentPreset.sound != null && currentPreset.sound != sound
    val isConnected: Boolean get() = midi.connected.value != null
    val canStore: Boolean get() = isStorable(current)

    init {
        midi.onLog = ::addLog
        midi.onControlChange = ::receiveCc
        midi.onProgramChange = ::receiveProgram
        midi.onDevicesChanged = ::autoConnect
        midi.start()
        if (!isStorable(current)) current = Md200.MANUAL
        currentPreset.sound?.let { sound = it }
        clock.bpm = clockBpm
        autoConnect()
    }

    override fun onCleared() {
        clock.stop()
        ble.stop()
        midi.stop()
    }

    // ---------------------------------------------------------------- slots
    /** The mode a slot is reserved for, or null. */
    fun reservedMode(n: Int): Int? = (n - modeBase).takeIf { modeMemories && it in Md200.MODES.indices }

    fun isStorable(n: Int) = n in 1 until Md200.SLOTS && reservedMode(n) == null

    // ---------------------------------------------------------------- connection
    private fun autoConnect() {
        if (isConnected) return
        midi.devices.value.firstOrNull { MidiController.nameOf(it) == lastDevice }?.let(::connect)
    }

    fun connect(info: MidiDeviceInfo) {
        rememberDevice(MidiController.nameOf(info))
        pedalMode = null
        midi.connect(info)
    }

    fun connectBle(d: BleMidiDevice) {
        ble.stop()
        rememberDevice(d.name)
        pedalMode = null
        midi.connectBluetooth(d.device, d.name)
    }

    fun disconnect() {
        clock.stop()
        rememberDevice(null)
        midi.disconnect()
    }

    private fun rememberDevice(name: String?) {
        lastDevice = name
        prefs.edit().putString("lastDevice", name).apply()
    }

    // ---------------------------------------------------------------- sending
    private fun cc(ctl: Ctl, v: Int) {
        val n = ccMap.getValue(ctl)
        sentAt[n] = SystemClock.uptimeMillis()
        if (midi.sendCc(midiChannel, n, v) && logOutgoing) addLog("→ ch${midiChannel + 1} CC $n = $v (${ctl.label})")
    }

    /** Recalls a memory. The pedal turns its effect on when it gets a Program Change. */
    private fun program(n: Int) {
        programSentAt = SystemClock.uptimeMillis()
        if (midi.sendProgram(midiChannel, n) && logOutgoing) addLog("→ ch${midiChannel + 1} PC $n (${Md200.slotLabel(n)})")
    }

    fun setValue(ctl: Ctl, value: Int) {
        val next = sound.with(ctl, value)
        if (next == sound) return
        sound = next
        cc(ctl, value.coerceIn(0, 127))
    }

    fun setMode(m: Int) {
        if (m == sound.mode) return
        sound = sound.copy(mode = m)
        // Wait a moment: a drag round the dial passes several modes.
        sendSound(settle = 150)
    }

    fun sendAll() = sendSound()

    private fun sendSound(settle: Long = 0) {
        sendJob?.cancel()
        sendJob = viewModelScope.launch {
            delay(settle)
            sendNow()
        }
    }

    /**
     * Sends the whole sound. MODE has no CC, so with mode memories the app recalls the memory
     * that was saved in that mode, then puts the knob values on top of it.
     */
    private suspend fun sendNow() {
        val s = sound
        if (modeMemories) {
            program(modeBase + s.mode)
            pedalMode = s.mode
            pendingMode = null
            delay(PROGRAM_SETTLE_MS)
            if (!engaged) cc(Ctl.EFFECT, 0)
        } else {
            pendingMode = s.mode.takeIf { it != pedalMode }
        }
        for ((ctl, v) in s.values()) {
            cc(ctl, v)
            delay(12)
        }
    }

    /** The player has turned MODE on the pedal: send the knobs again for that mode. */
    fun modeTurned() {
        pedalMode = sound.mode
        pendingMode = null
        sendAll()
    }

    fun sendExpression(v: Int) {
        if (v == expression) return
        expression = v
        cc(Ctl.EXP, v)
    }

    fun toggleEffect() {
        engaged = !engaged
        cc(Ctl.EFFECT, if (engaged) 127 else 0)
    }

    /** Press and release, which is what the pedal expects from a switch. */
    fun press(ctl: Ctl) {
        viewModelScope.launch {
            cc(ctl, 127)
            delay(30)
            cc(ctl, 0)
        }
    }

    fun tap() {
        press(Ctl.MEM_TAP)
        val now = SystemClock.uptimeMillis()
        if (taps.isNotEmpty() && now - taps.last() > 2000) taps.clear()
        taps.addLast(now)
        while (taps.size > 4) taps.removeFirst()
        if (taps.size >= 2) {
            val avg = (taps.last() - taps.first()).toFloat() / (taps.size - 1)
            tappedBpm = (60000f / avg).roundToInt().coerceIn(20, 999)
        }
    }

    fun revert() {
        currentPreset.sound?.let {
            sound = it
            sendAll()
        }
    }

    // ---------------------------------------------------------------- receiving
    /** Messages the pedal (or MIDI thru) echoes right after we sent them must not move the knobs back. */
    private fun recent(t: Long?) = t != null && SystemClock.uptimeMillis() - t < ECHO_MS

    private fun receiveCc(ch: Int, n: Int, v: Int) {
        addLog("← ch${ch + 1} CC $n = $v")
        if (!followPedal || ch != midiChannel || recent(sentAt[n])) return
        val ctl = ccMap.entries.firstOrNull { it.value == n }?.key ?: return
        when (ctl) {
            Ctl.EFFECT -> engaged = v >= 64
            Ctl.EXP -> expression = v
            else -> sound = sound.with(ctl, v)
        }
    }

    private fun receiveProgram(ch: Int, n: Int) {
        addLog("← ch${ch + 1} PC $n (${Md200.slotLabel(n)})")
        if (!followPedal || ch != midiChannel || recent(programSentAt)) return
        engaged = true
        pendingMode = null
        val mode = reservedMode(n)
        if (mode != null) {
            sound = sound.copy(mode = mode)
            pedalMode = mode
            return
        }
        makeCurrent(n)
        val p = presets[n]
        if (p.sync == SyncState.SYNCED && p.sound != null) {
            sound = p.sound
            pedalMode = p.sound.mode
        } else {
            pedalMode = null
        }
    }

    // ---------------------------------------------------------------- presets
    private fun makeCurrent(n: Int) {
        current = n
        prefs.edit().putInt("current", n).apply()
    }

    /** Memories saved in the pedal are recalled by Program Change, the others are sent knob by knob. */
    fun select(n: Int) {
        if (n != Md200.MANUAL && !isStorable(n)) return
        sendJob?.cancel()
        makeCurrent(n)
        val p = presets[n]
        when {
            n == Md200.MANUAL -> {
                program(n)
                engaged = true
                pendingMode = null
                pedalMode = null
            }
            p.sync == SyncState.SYNCED && p.sound != null -> {
                sound = p.sound
                program(n)
                engaged = true
                pendingMode = null
                pedalMode = p.sound.mode
            }
            p.sound != null -> {
                sound = p.sound
                sendAll()
            }
            // Empty slot: keep the sound so it can be stored here.
        }
    }

    fun step(delta: Int) {
        var n = current
        do n = (n + delta + Md200.SLOTS) % Md200.SLOTS while (reservedMode(n) != null)
        select(n)
    }

    private fun replace(list: List<Preset>) {
        presets = list
        store.save(list)
    }

    private fun update(n: Int, transform: (Preset) -> Preset) =
        replace(presets.toMutableList().also { it[n] = transform(it[n]) })

    fun storeIn(n: Int, name: String) {
        if (!isStorable(n)) return
        update(n) { it.copy(name = name.trim(), sound = sound, sync = SyncState.EDITED) }
        makeCurrent(n)
    }

    fun markSynced(n: Int, synced: Boolean) = update(n) {
        if (it.sound == null) it else it.copy(sync = if (synced) SyncState.SYNCED else SyncState.EDITED)
    }

    fun rename(n: Int, name: String) = update(n) { it.copy(name = name.trim()) }

    fun reset(numbers: Collection<Int>) =
        replace(presets.toMutableList().also { l -> numbers.forEach { l[it] = Preset(it) } })

    /** Puts sounds into consecutive storable slots from [start]; returns how many fitted. */
    private fun place(items: List<Pair<String, Sound?>>, start: Int): Int {
        val slots = (start.coerceAtLeast(1) until Md200.SLOTS).filter(::isStorable)
        val list = presets.toMutableList()
        val placed = items.zip(slots)
        placed.forEach { (item, n) ->
            list[n] = Preset(n, item.first, item.second, if (item.second == null) SyncState.EMPTY else SyncState.EDITED)
        }
        replace(list)
        return placed.size
    }

    fun copy(numbers: List<Int>, dest: Int): Int = place(numbers.sorted().map { presets[it].name to presets[it].sound }, dest)

    fun exportJson(numbers: Collection<Int>): String = PresetStore.exportJson(numbers.sorted().map { presets[it] })

    fun importJson(text: String, startAt: Int): Int = place(PresetStore.importJson(text), startAt)

    fun exportBackup(): String {
        val ccs = JSONObject()
        ccMap.forEach { (ctl, n) -> ccs.put(ctl.name, n) }
        return PresetStore.backupJson(
            presets,
            JSONObject().put("midiChannel", midiChannel).put("modeMemories", modeMemories).put("modeBase", modeBase)
                .put("followPedal", followPedal)
                .put("clockBpm", clockBpm).put("cc", ccs),
        )
    }

    fun importBackup(text: String): Int {
        val (list, st) = PresetStore.parseBackup(text)
        replace(list)
        st?.let {
            updateChannel(it.optInt("midiChannel", midiChannel))
            updateModeBase(it.optInt("modeBase", modeBase))
            updateModeMemories(it.optBoolean("modeMemories", modeMemories))
            updateFollowPedal(it.optBoolean("followPedal", followPedal))
            updateClockBpm(it.optInt("clockBpm", clockBpm))
            it.optJSONObject("cc")?.let { o -> Ctl.entries.forEach { c -> updateCc(c, o.optInt(c.name, ccMap.getValue(c))) } }
        }
        currentPreset.sound?.let { sound = it }
        return presets.count { it.sound != null }
    }

    // ---------------------------------------------------------------- saving into the pedal
    /** The MD-200 can't write a memory over MIDI: the app sends the sound, the player saves it. */
    fun beginSave(n: Int) {
        val s = presets[n].sound ?: return
        if (!isConnected || !isStorable(n)) return
        sendJob?.cancel()
        makeCurrent(n)
        sound = s
        saveTarget = n
        sending = true
        sendJob = viewModelScope.launch {
            if (!engaged) toggleEffect()
            sendNow()
            sending = false
        }
    }

    fun finishSave(success: Boolean) {
        val n = saveTarget ?: return
        if (success) {
            update(n) { it.copy(sync = SyncState.SYNCED) }
            pedalMode = sound.mode
            pendingMode = null
        } else {
            sendJob?.cancel()
        }
        sending = false
        saveTarget = null
    }

    // ---------------------------------------------------------------- settings
    fun toggleClock() {
        if (clock.running.value) clock.stop() else if (isConnected) clock.start()
    }

    fun updateClockBpm(bpm: Int) {
        clockBpm = bpm.coerceIn(40, 300)
        clock.bpm = clockBpm
        prefs.edit().putInt("clockBpm", clockBpm).apply()
    }

    fun updateChannel(ch: Int) {
        midiChannel = ch.coerceIn(0, 15)
        prefs.edit().putInt("channel", midiChannel).apply()
    }

    fun updateFollowPedal(b: Boolean) {
        followPedal = b
        prefs.edit().putBoolean("followPedal", b).apply()
    }

    fun updateCc(ctl: Ctl, n: Int) {
        if (!Md200.validCc(n)) return
        ccMap = ccMap + (ctl to n)
        prefs.edit().putInt("cc_${ctl.name}", n).apply()
    }

    fun resetCcs() = Ctl.entries.forEach { updateCc(it, it.defaultCc) }

    fun updateModeMemories(on: Boolean) {
        modeMemories = on
        pendingMode = null
        prefs.edit().putBoolean("modeMemories", on).apply()
        leaveReserved()
    }

    fun updateModeBase(n: Int) {
        modeBase = n.coerceIn(1, Md200.MAX_MODE_BASE)
        prefs.edit().putInt("modeBase", modeBase).apply()
        leaveReserved()
    }

    private fun leaveReserved() {
        if (reservedMode(current) != null) makeCurrent(Md200.MANUAL)
    }

    /** Recalls one mode memory, to check what was saved there. */
    fun recallModeMemory(mode: Int) {
        program(modeBase + mode)
        engaged = true
        pedalMode = mode
        sound = sound.copy(mode = mode)
    }

    fun testEffect() {
        viewModelScope.launch {
            toggleEffect()
            delay(600)
            toggleEffect()
        }
    }

    // ---------------------------------------------------------------- log
    private fun addLog(line: String) {
        log.add(0, SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date()) + "  " + line)
        while (log.size > 300) log.removeAt(log.size - 1)
    }

    fun clearLog() = log.clear()

    private companion object {
        const val PROGRAM_SETTLE_MS = 100L
        const val ECHO_MS = 400L
    }
}
