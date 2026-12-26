// MD-200 Control – Copyright (C) 2026 Jon Solberg – GPL v3 or later, see LICENSE.
package se.jonsolberg.md200.model

import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Everything the MD-200 lets MIDI control. The numbers are the factory defaults; each can be
 * changed in the pedal's menu (display name in [menu]), so the app keeps its own editable map.
 */
enum class Ctl(val label: String, val menu: String, val defaultCc: Int) {
    RATE("RATE", "RTC", 17),
    DEPTH("DEPTH", "DPC", 18),
    LEVEL("E.LEVEL", "ELC", 19),
    P1("PARAM 1", "P1C", 20),
    P2("PARAM 2", "P2C", 21),
    P3("PARAM 3", "P3C", 22),
    EFFECT("Effect on/off", "EFC", 27),
    MEM_TAP("MEMORY/TAP switch", "MEC", 82),
    CTL1("CTL 1", "C1C", 80),
    CTL2("CTL 2", "C2C", 81),
    EXP("Expression", "EPC", 16),
}

/** What a PARAM knob does; [options] is set when the knob picks between types. */
data class Param(val short: String, val name: String, val options: List<String>? = null)

data class Mode(
    val name: String,
    val p1: Param,
    val p2: Param,
    val p3: Param,
    val rate: String = "Speed",
    val depth: String = "Modulation depth",
    val level: String = "Effect level",
)

object Md200 {
    /** Slot 0 is MANUAL (the panel); 1–127 are memories. The slot is also the Program Change sent. */
    const val SLOTS = 128
    const val MANUAL = 0

    private val lowCut = Param("LOW CUT", "Low cut frequency")
    private val tone = Param("TONE", "Tone")
    private val drive = Param("DRIVE", "Drive")
    private val resonance = Param("RESO", "Resonance")
    private val manual = Param("MANUAL", "Centre frequency")

    /** In MODE knob order, clockwise from the top. */
    val MODES = listOf(
        Mode("Chorus", Param("SWEET", "Sweetness"), lowCut, Param("HIGH CUT", "High cut frequency")),
        Mode("CE-1 Chorus", Param("TYPE", "Type", listOf("Chorus", "Vibrato")), Param("LOW", "Low level"), Param("HIGH", "High level")),
        Mode("Flanger", resonance, manual, lowCut),
        Mode("Phaser", resonance, manual, lowCut),
        Mode("Vintage Phaser", Param("TYPE", "Distortion", listOf("Off", "Crunch")), drive, tone),
        Mode("Classic Vibe", Param("TYPE", "Distortion", listOf("Off", "Fuzz")), drive, tone),
        Mode("Vibrato", Param("COMPLEX", "Modulation complexity"), Param("DIR/EFF", "Direct / effect balance"), tone),
        Mode("Tremolo", Param("TYPE", "Type", listOf("Tremolo", "Pan")), Param("WAVE", "Waveform"), tone),
        Mode(
            "Rotary", Param("SLOW", "Slow speed"), Param("FAST", "Fast speed"), Param("ROT/HORN", "Rotor / horn balance"),
            rate = "Slow / fast", depth = "Preamp distortion",
        ),
        Mode("Auto Wah", resonance, Param("FREQ", "Centre frequency"), Param("FILTER", "Filter type", listOf("LPF", "HPF", "BPF"))),
        Mode("Slicer", Param("PATTERN", "Pattern"), Param("ATTACK", "Attack"), Param("DUTY", "Note length"), depth = "Effect / direct balance"),
        Mode("Overtone", Param("LOWER", "Octave down level"), Param("UNISON", "Detuned unison level"), Param("UPPER", "Octave up level")),
    )

    /** Highest slot the block of 12 mode memories can start at. */
    val MAX_MODE_BASE = SLOTS - MODES.size
    const val DEFAULT_MODE_BASE = 116

    fun validCc(n: Int) = n in 1..31 || n in 64..95

    /** A slot as the pedal's own display writes it: MAN, M-1, M10, M.00. */
    fun slotLabel(n: Int): String = when {
        n == MANUAL -> "MAN"
        n < 10 -> "M-$n"
        n < 100 -> "M$n"
        else -> "M.%02d".format(n - 100)
    }
}

fun pct(v: Int): Int = (v * 100f / 127f).roundToInt()

/** The value in the middle of option [i] of [n]. */
fun optionValue(i: Int, n: Int): Int = (2 * i + 1) * 64 / n

fun formatParam(p: Param, v: Int): String = p.options?.let { it[v * it.size / 128] } ?: "${pct(v)}"

/** One MD-200 sound, as far as MIDI can reach it (TAP DIVISION, for one, is only on the pedal). */
data class Sound(
    val mode: Int = 0,
    val rate: Int = 48,
    val depth: Int = 64,
    val level: Int = 64,
    val p1: Int = 64,
    val p2: Int = 64,
    val p3: Int = 64,
) {
    val info: Mode get() = Md200.MODES[mode]

    fun values(): List<Pair<Ctl, Int>> = listOf(
        Ctl.RATE to rate, Ctl.DEPTH to depth, Ctl.LEVEL to level, Ctl.P1 to p1, Ctl.P2 to p2, Ctl.P3 to p3,
    )

    fun with(ctl: Ctl, raw: Int): Sound {
        val v = raw.coerceIn(0, 127)
        return when (ctl) {
            Ctl.RATE -> copy(rate = v)
            Ctl.DEPTH -> copy(depth = v)
            Ctl.LEVEL -> copy(level = v)
            Ctl.P1 -> copy(p1 = v)
            Ctl.P2 -> copy(p2 = v)
            Ctl.P3 -> copy(p3 = v)
            else -> this
        }
    }

    fun summary(): String = "${info.name} · rate ${pct(rate)} · depth ${pct(depth)} · level ${pct(level)}"

    fun toJson(): JSONObject = JSONObject()
        .put("mode", mode).put("modeName", info.name)
        .put("rate", rate).put("depth", depth).put("level", level)
        .put("param1", p1).put("param2", p2).put("param3", p3)

    companion object {
        fun fromJson(o: JSONObject): Sound {
            val d = Sound()
            fun v(key: String, def: Int) = o.optInt(key, def).coerceIn(0, 127)
            return Sound(
                o.optInt("mode", 0).coerceIn(0, Md200.MODES.size - 1),
                v("rate", d.rate), v("depth", d.depth), v("level", d.level),
                v("param1", d.p1), v("param2", d.p2), v("param3", d.p3),
            )
        }
    }
}

enum class SyncState { EMPTY, EDITED, SYNCED }

data class Preset(
    val number: Int,
    val name: String = "",
    val sound: Sound? = null,
    val sync: SyncState = SyncState.EMPTY,
)
