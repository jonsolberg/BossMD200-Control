// MD-200 Control – Copyright (C) 2026 Jon Solberg – GPL v3 or later, see LICENSE.
package se.jonsolberg.md200

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import se.jonsolberg.md200.ui.AboutScreen
import se.jonsolberg.md200.ui.LampRed
import se.jonsolberg.md200.ui.Md200Theme
import se.jonsolberg.md200.ui.PedalScreen
import se.jonsolberg.md200.ui.PresetsScreen
import se.jonsolberg.md200.ui.SaveGuide
import se.jonsolberg.md200.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(dark, dark)
        setContent { Md200Theme { App(viewModel()) } }
        if (savedInstanceState == null) UpdateChecker.start(this)
    }
}

@Composable
private fun App(vm: Md200ViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(tab != 0) { tab = 0 }
    Scaffold(bottomBar = { Tabs(tab) { tab = it } }) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when (tab) {
                0 -> PedalScreen(vm, onOpenSettings = { tab = 2 })
                1 -> PresetsScreen(vm, onOpenPreset = { tab = 0 })
                2 -> SettingsScreen(vm)
                else -> AboutScreen()
            }
        }
    }
    SaveGuide(vm)
}

/** Text tabs; the current one is lit like the light bars above the footswitches. */
@Composable
private fun Tabs(selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Color.Black).navigationBarsPadding()) {
        listOf("Pedal", "Memories", "Settings", "About").forEachIndexed { i, label ->
            Column(
                Modifier.weight(1f).selectable(i == selected, role = Role.Tab) { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(4.dp).background(if (i == selected) LampRed else Color.Transparent))
                Text(
                    label, Modifier.padding(vertical = 17.dp), fontSize = 14.sp, maxLines = 1,
                    fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (i == selected) Color.White else Color(0xFFA9B4BA),
                )
            }
        }
    }
}
