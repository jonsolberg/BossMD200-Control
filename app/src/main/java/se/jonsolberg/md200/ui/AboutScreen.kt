// MD-200 Control – Copyright (C) 2026 Jon Solberg – GPL v3 or later, see LICENSE.
package se.jonsolberg.md200.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val REPO = "https://github.com/jonsolberg/BossMD200-Control"
private const val SITE = "https://jonsolberg.se:8080/"
private const val KOFI = "https://ko-fi.com/jonsolberg"

/** Help, copyright and links. */
@Composable
fun AboutScreen() {
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    fun open(url: String) { runCatching { uri.openUri(url) } }
    val wide = Modifier.fillMaxWidth()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Column {
            Text("MD-200 Control", fontSize = 24.sp, fontWeight = FontWeight.Black)
            Hint("Version $version. Editor and sound library for the BOSS MD-200.")
        }
        Section("How to use it") {
            Help("Connect", "Settings → MIDI connection. The channel must match the pedal's.")
            Help("Edit", "Drag a knob up or right, double-tap to centre it. The PARAM knobs change with the mode.")
            Help("Mode", "MIDI can't turn the MODE knob. Set up mode memories in Settings, or turn it on the pedal when asked.")
            Help("Save", "Store keeps a sound in the app. Save to pedal sends it and shows which buttons to press on the pedal.")
            Help("Only on the pedal", "TAP DIVISION, the insert loop and the menu can't be reached over MIDI.")
            Help("Firmware", "Use 1.13 or later. Older versions ignore knob messages sent right after a memory change.")
        }
        Section("About") {
            Hint("© 2026 Jon Solberg. Free and open source under the GNU General Public License v3. No ads, no tracking. Not affiliated with BOSS or Roland.")
            Key("jonsolberg.se – more apps and games", { open(SITE) }, wide)
            Key("Source code and help on GitHub", { open(REPO) }, wide)
            Key("Support me on Ko-fi", { open(KOFI) }, wide, filled = true)
        }
    }
}

@Composable
private fun Help(title: String, text: String) {
    Column {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Hint(text)
    }
}
