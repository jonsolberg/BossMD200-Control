package se.jonsolberg.md200.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val SyncGreen = Color(0xFF4CC26A)
val SyncAmber = Color(0xFFE8B23A)
val Ink = Color(0xFF131D25)
val DisplayRed = Color(0xFFFF3B2B)

private val scheme = darkColorScheme(
    primary = Color(0xFF8CC8E8),
    onPrimary = Ink,
    primaryContainer = Color(0xFF1E3A48),
    onPrimaryContainer = Color(0xFFD9EEF8),
    secondary = Color(0xFF8CC4E0),
    secondaryContainer = Color(0xFF284A5B),
    onSecondaryContainer = Color(0xFFE3F2FA),
    background = Color(0xFF101417),
    onBackground = Color(0xFFE4E8EA),
    surface = Color(0xFF14191C),
    onSurface = Color(0xFFE4E8EA),
    surfaceVariant = Color(0xFF20282D),
    onSurfaceVariant = Color(0xFFA9B4BA),
    surfaceContainer = Color(0xFF192024),
    surfaceContainerHigh = Color(0xFF20282D),
    surfaceContainerHighest = Color(0xFF263036),
    outline = Color(0xFF4B565C),
    error = Color(0xFFFF7A70),
)

@Composable
fun Md200Theme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = scheme, content = content)

/** A titled card, as on the other pedal apps. */
@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
fun Hint(text: String) {
    Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
