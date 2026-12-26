package se.jonsolberg.md200.model

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Persists the preset library (slot = memory number, slot 0 stays empty) as JSON in app storage. */
class PresetStore(private val file: File) {

    fun load(): List<Preset> {
        if (!file.exists()) return defaults()
        return try {
            readPresets(JSONObject(file.readText()).getJSONArray("presets"))
        } catch (e: Exception) {
            defaults()
        }
    }

    fun save(presets: List<Preset>) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(JSONObject().put("version", 1).put("presets", presetArray(presets)).toString())
        tmp.renameTo(file)
    }

    companion object {
        const val DEVICE = "md200"
        const val APP = "MD-200 Control"

        private fun presetArray(presets: List<Preset>): JSONArray {
            val arr = JSONArray()
            presets.filter { it.sound != null || it.name.isNotEmpty() }.forEach { p ->
                val o = JSONObject().put("number", p.number).put("name", p.name).put("sync", p.sync.name)
                p.sound?.let { o.put("sound", it.toJson()) }
                arr.put(o)
            }
            return arr
        }

        private fun readPresets(arr: JSONArray): List<Preset> {
            val list = MutableList(Md200.SLOTS) { Preset(it) }
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val n = o.optInt("number", -1)
                if (n !in 1 until Md200.SLOTS) continue
                val sound = o.optJSONObject("sound")?.let { Sound.fromJson(it) }
                val sync = runCatching { SyncState.valueOf(o.optString("sync")) }.getOrNull() ?: SyncState.EDITED
                list[n] = Preset(n, o.optString("name"), sound, if (sound == null) SyncState.EMPTY else if (sync == SyncState.EMPTY) SyncState.EDITED else sync)
            }
            return list
        }

        /** Full backup: every preset (with slot number and sync state) plus the app settings. */
        fun backupJson(presets: List<Preset>, settings: JSONObject): String = JSONObject()
            .put("app", APP)
            .put("type", "backup")
            .put("version", 1)
            .put("device", DEVICE)
            .put("settings", settings)
            .put("presets", presetArray(presets))
            .toString(2)

        fun parseBackup(text: String): Pair<List<Preset>, JSONObject?> {
            val root = JSONObject(text)
            require(root.optString("device") == DEVICE) { "Not an MD-200 Control file." }
            require(root.optString("type") == "backup") { "This is a preset export, not a backup – use Import on the Presets tab." }
            return readPresets(root.optJSONArray("presets") ?: JSONArray()) to root.optJSONObject("settings")
        }

        /** Selected presets, without slot numbers, for sharing. */
        fun exportJson(presets: List<Preset>): String {
            val arr = JSONArray()
            presets.filter { it.sound != null }.forEach { p ->
                arr.put(JSONObject().put("name", p.name).put("sound", p.sound!!.toJson()))
            }
            return JSONObject()
                .put("app", APP)
                .put("type", "presets")
                .put("version", 1)
                .put("device", DEVICE)
                .put("presets", arr)
                .toString(2)
        }

        fun importJson(text: String): List<Pair<String, Sound>> {
            val root = JSONObject(text)
            require(root.optString("device") == DEVICE) { "Not an MD-200 Control file." }
            val arr = root.optJSONArray("presets") ?: throw IllegalArgumentException("No presets found in file.")
            val out = mutableListOf<Pair<String, Sound>>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val s = o.optJSONObject("sound") ?: continue
                out += o.optString("name") to Sound.fromJson(s)
            }
            return out
        }

        fun defaults(): List<Preset> {
            val list = MutableList(Md200.SLOTS) { Preset(it) }
            // mode, rate, depth, level, param 1-3
            val seeds = listOf(
                "Wide Chorus" to Sound(0, 38, 72, 76, 80, 20, 110),
                "Slow Flange" to Sound(2, 18, 96, 70, 78, 60, 10),
                "Vibe" to Sound(5, 52, 92, 84, 0, 40, 64),
                "Surf Trem" to Sound(7, 78, 88, 90, 0, 36, 70),
            )
            // From 5 up: memories 1-4 hold the factory sounds.
            seeds.forEachIndexed { i, (name, s) -> list[5 + i] = Preset(5 + i, name, s, SyncState.EDITED) }
            return list
        }
    }
}
