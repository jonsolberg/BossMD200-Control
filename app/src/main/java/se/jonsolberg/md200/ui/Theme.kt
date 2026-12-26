package se.jonsolberg.md200.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val SyncGreen = Color(0xFF57C98A)
val SyncAmber = Color(0xFFE5B04A)
val Steel = Color(0xFF4A93BA)
val Ink = Color(0xFF0C161C)
val LampRed = Color(0xFFFF3B4E)
val LampOff = Color(0xFF4E2630)
val LampGreen = Color(0xFF3BE08A)

private val scheme = darkColorScheme(
    primary = Color(0xFF7DBEE0),
    onPrimary = Ink,
    primaryContainer = Color(0xFF1E3A48),
    onPrimaryContainer = Color(0xFFD9EEF8),
    secondary = Color(0xFF7DBEE0),
    secondaryContainer = Color(0xFF284A5B),
    onSecondaryContainer = Color(0xFFE3F2FA),
    background = Color(0xFF121517),
    onBackground = Color(0xFFE4E8EA),
    surface = Color(0xFF121517),
    onSurface = Color(0xFFE4E8EA),
    surfaceVariant = Color(0xFF242A2E),
    onSurfaceVariant = Color(0xFFA9B4BA),
    surfaceContainer = Color(0xFF191E21),
    surfaceContainerHigh = Color(0xFF1E2427),
    surfaceContainerHighest = Color(0xFF2A3135),
    outline = Color(0xFF4B565C),
    error = Color(0xFFFF7A70),
)

private val square = RoundedCornerShape(2.dp)

@Composable
fun Md200Theme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = scheme,
    shapes = Shapes(square, square, square, square, square),
    content = content,
)

/** Flat, square key. [filled] marks the main action of a group. */
@Composable
fun Key(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, filled: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .then(if (filled) Modifier.background(c.primary, square) else Modifier.border(BorderStroke(1.dp, c.outline), square))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minWidth = 48.dp, minHeight = 46.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (filled) c.onPrimary else c.onSurface, maxLines = 1)
    }
}

/** A titled part of a page, separated by a rule instead of a card. */
@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline))
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
fun Hint(text: String) {
    Text(text, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
