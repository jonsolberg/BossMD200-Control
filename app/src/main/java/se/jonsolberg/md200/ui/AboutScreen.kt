// MD-200 Control – Copyright (C) 2026 Jon Solberg – GPL v3 or later, see LICENSE.
package se.jonsolberg.md200.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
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

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("MD-200 Control", style = MaterialTheme.typography.headlineSmall)
        Text("Version $version · an editor and preset library for the BOSS MD-200", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Section("How to use it") {
            Bullet("Connect a USB MIDI interface or a Bluetooth LE MIDI adapter to the pedal's MIDI jacks, then pick it under Settings → MIDI connection. The MIDI channel must match the pedal.")
            Bullet("Pedal: drag a knob up or right, double-tap to centre it. Tap or drag round the dial to pick a mode; the PARAM knobs change with it.")
            Bullet("Mode: MIDI can't turn the MODE knob. Set up mode memories under Settings, or turn it on the pedal when the app asks.")
            Bullet("Presets: one for each of the pedal's 127 memories. Green = saved in the pedal, amber = only in the app. Saving into the pedal is guided.")
            Bullet("MEMORY: tap for the next preset, hold to store.")
            Bullet("TAP DIVISION, the insert loop and the pedal's menu can only be set on the pedal.")
            Bullet("Use firmware 1.13 or later. Older versions ignore knob messages sent right after a memory change.")
        }

        Section("About") {
            Text("© 2026 Jon Solberg", fontSize = 14.sp)
            Hint("Free and open source under the GNU General Public License v3. No ads, no tracking.")
            Hint("MD-200 Control is an independent app and is not affiliated with BOSS or Roland.")
            OutlinedButton(onClick = { open(SITE) }, modifier = Modifier.fillMaxWidth()) { Text("jonsolberg.se – more apps and games") }
            OutlinedButton(onClick = { open(REPO) }, modifier = Modifier.fillMaxWidth()) { Text("Source code and help on GitHub") }
        }

        Section("Support") {
            Hint("If MD-200 Control is useful to you, you can support me.")
            Button(onClick = { open(KOFI) }, modifier = Modifier.fillMaxWidth()) { Text("❤️ Support me on Ko-fi") }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Text("•  $text", fontSize = 13.sp)
}
