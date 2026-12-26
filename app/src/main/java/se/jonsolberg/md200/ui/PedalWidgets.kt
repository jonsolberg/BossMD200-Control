package se.jonsolberg.md200.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Blue metallic paint: fine light and dark flakes on a flat colour. */
fun Modifier.steelPaint(): Modifier = drawWithCache {
    val rnd = Random(7)
    val flakes = List((size.width * size.height / 260f).toInt().coerceAtMost(7000)) {
        Triple(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height, rnd.nextFloat())
    }
    onDrawBehind {
        drawRect(Steel)
        flakes.forEach { (x, y, a) ->
            drawRect(if (a > 0.5f) Color.White.copy(alpha = (a - 0.4f) * 0.22f) else Color.Black.copy(alpha = a * 0.16f), Offset(x, y), Size(1.6f, 1.6f))
        }
    }
}

// ------------------------------------------------------------------ seven-segment display

/** Segments per character, a–g as bits 0–6. */
private val SEGMENTS = mapOf(
    '0' to 0x3F, '1' to 0x06, '2' to 0x5B, '3' to 0x4F, '4' to 0x66, '5' to 0x6D, '6' to 0x7D, '7' to 0x07,
    '8' to 0x7F, '9' to 0x6F, '-' to 0x40, 'M' to 0x37, 'A' to 0x77, 'N' to 0x54, ' ' to 0,
)

/** Red three-digit display. A '.' lights the point of the character before it. */
@Composable
fun SegmentDisplay(text: String, modifier: Modifier = Modifier) {
    val cells = ArrayList<Pair<Int, Boolean>>()
    text.forEach { ch ->
        if (ch == '.' && cells.isNotEmpty()) cells[cells.lastIndex] = cells.last().copy(second = true)
        else cells += (SEGMENTS[ch] ?: 0) to false
    }
    while (cells.size < 3) cells.add(0, 0 to false)
    Canvas(modifier.background(Color(0xFF14090A)).semantics { contentDescription = "Display: $text" }) {
        val h = size.height * 0.62f
        val w = minOf(h * 0.52f, size.width / 4.4f)
        val gap = w * 0.42f
        val x0 = (size.width - 3 * w - 2 * gap) / 2
        val y0 = (size.height - h) / 2
        cells.take(3).forEachIndexed { i, (bits, dot) ->
            drawDigit(Offset(x0 + i * (w + gap), y0), w, h, bits, dot)
        }
    }
}

private fun DrawScope.drawDigit(o: Offset, w: Float, h: Float, bits: Int, dot: Boolean) {
    val t = w * 0.19f
    val slant = 0.09f
    fun pt(x: Float, y: Float) = Offset(o.x + x + (h - y) * slant - h * slant / 2, o.y + y)
    fun seg(x1: Float, y1: Float, x2: Float, y2: Float): Path {
        val e = t * 0.12f
        val k = t / 2
        val horizontal = y1 == y2
        val p = if (horizontal) listOf(
            pt(x1 + e, y1), pt(x1 + k + e, y1 - k), pt(x2 - k - e, y1 - k), pt(x2 - e, y1), pt(x2 - k - e, y1 + k), pt(x1 + k + e, y1 + k),
        ) else listOf(
            pt(x1, y1 + e), pt(x1 + k, y1 + k + e), pt(x1 + k, y2 - k - e), pt(x1, y2 - e), pt(x1 - k, y2 - k - e), pt(x1 - k, y1 + k + e),
        )
        return Path().apply { p.forEachIndexed { i, q -> if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
    }
    val m = h / 2
    val segs = listOf(
        seg(0f, 0f, w, 0f), seg(w, 0f, w, m), seg(w, m, w, h), seg(0f, h, w, h), seg(0f, m, 0f, h), seg(0f, 0f, 0f, m), seg(0f, m, w, m),
    )
    val off = Color(0xFF301214)
    segs.forEachIndexed { i, p ->
        drawPath(p, if (bits shr i and 1 == 1) Color(0xFFFF3022) else off)
    }
    drawCircle(if (dot) Color(0xFFFF3022) else off, t * 0.55f, pt(w + t * 1.1f, h))
}

// ------------------------------------------------------------------ panel layout

/**
 * Places each child centred on its own point of the panel, measured on the pedal itself:
 * 600 units wide, [PANEL_HEIGHT] high.
 */
@Composable
fun PanelLayout(modifier: Modifier = Modifier, content: @Composable PanelScope.() -> Unit) {
    BoxWithConstraints(modifier) {
        val scope = PanelScope(maxWidth / 600f, LocalDensity.current)
        Layout({ scope.content() }) { children, c ->
            val u = c.maxWidth / 600f
            val placed = children.map { it.measure(Constraints()) to it.layoutId as Offset }
            layout(c.maxWidth, (u * PANEL_HEIGHT).roundToInt()) {
                placed.forEach { (p, at) -> p.place((at.x * u - p.width / 2f).roundToInt(), (at.y * u - p.height / 2f).roundToInt()) }
            }
        }
    }
}

const val PANEL_HEIGHT = 790f

class PanelScope(val unit: Dp, private val density: Density) {
    fun Modifier.at(x: Number, y: Number) = layoutId(Offset(x.toFloat(), y.toFloat()))
    fun size(units: Number): Dp = unit * units.toFloat()

    @Composable
    fun Print(text: String, x: Number, y: Number, size: Number = 17, weight: FontWeight = FontWeight.Bold, color: Color = Ink) {
        val fs = with(density) { size(size).toSp() }
        Text(
            text, Modifier.at(x, y), color = color, fontSize = fs, lineHeight = fs * 1.1f, fontWeight = weight,
            textAlign = TextAlign.Center, softWrap = false,
        )
    }

    /** Small indicator hole, lit or dark. */
    @Composable
    fun Lamp(x: Number, y: Number, lit: Boolean, color: Color = LampRed) {
        Canvas(Modifier.at(x, y).size(size(16))) {
            drawCircle(Ink)
            drawCircle(if (lit) color else Color(0xFF2C3A42), this.size.minDimension * 0.36f)
        }
    }

    /** The black push buttons. The touch area is larger than the button. */
    @Composable
    fun PushButton(name: String, x: Number, y: Number, onTap: () -> Unit, onHold: (() -> Unit)? = null) {
        var down by remember { mutableStateOf(false) }
        val tap by rememberUpdatedState(onTap)
        val hold by rememberUpdatedState(onHold)
        Canvas(
            Modifier.at(x, y).size(size(110), size(76))
                .semantics {
                    contentDescription = name
                    role = Role.Button
                    onClick { tap(); true }
                    if (onHold != null) onLongClick { hold?.invoke(); true }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = { down = true; tryAwaitRelease(); down = false },
                        onTap = { tap() }, onLongPress = { (hold ?: tap)() },
                    )
                },
        ) {
            val b = Size(this.size.width * 0.46f, this.size.height * 0.38f)
            val o = Offset((this.size.width - b.width) / 2, (this.size.height - b.height) / 2)
            drawRoundRect(Ink, o, b, CornerRadius(b.height * 0.16f))
            val e = b.height * if (down) 0.18f else 0.12f
            drawRoundRect(if (down) Color(0xFF111416) else Color(0xFF24292C), o + Offset(e, e), Size(b.width - 2 * e, b.height - 2 * e), CornerRadius(b.height * 0.1f))
        }
    }
}

// ------------------------------------------------------------------ knob

/** Steel-capped knob, 0..127. Drag up/right to turn clockwise, double-tap to centre. */
@Composable
fun PedalKnob(
    value: Int,
    valueText: String,
    description: String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onTurning: (Boolean) -> Unit = {},
) {
    var dragging by remember { mutableStateOf(false) }
    var accum by remember { mutableFloatStateOf(value.toFloat()) }
    val latest by rememberUpdatedState(value)
    val change by rememberUpdatedState(onValueChange)
    val turning by rememberUpdatedState(onTurning)
    LaunchedEffect(value) { if (!dragging) accum = value.toFloat() }
    val pxPerStep = with(LocalDensity.current) { 1.5.dp.toPx() }
    fun stop() { dragging = false; turning(false) }

    Canvas(
        modifier
            .semantics {
                contentDescription = description
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..127f)
                setProgress { change(it.roundToInt()); true }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { dragging = true; accum = latest.toFloat(); turning(true) },
                    onDragEnd = ::stop, onDragCancel = ::stop,
                ) { c, d ->
                    c.consume()
                    accum = (accum + (d.x - d.y) / pxPerStep).coerceIn(0f, 127f)
                    val nv = accum.roundToInt()
                    if (nv != latest) change(nv)
                }
            }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { change(64) }) },
    ) { drawSteelKnob(135f + 270f * value / 127f) }
}

/** Black skirt, brushed cap and a white dot; [angle] in degrees clockwise from the right. */
fun DrawScope.drawSteelKnob(angle: Float, r: Float = size.minDimension / 2f, c: Offset = center) {
    drawCircle(Color.Black.copy(alpha = 0.28f), r * 0.98f, c + Offset(0f, r * 0.07f))
    drawCircle(Color(0xFF17191B), r * 0.96f, c)
    drawCircle(Color(0xFF4A4F53), r * 0.90f, c, style = Stroke(r * 0.03f))
    val brushed = listOf(
        Color(0xFFC9CCCE), Color(0xFF8A8E91), Color(0xFFDADCDD), Color(0xFF7F8386),
        Color(0xFFCDD0D1), Color(0xFF8D9194), Color(0xFFD5D7D8), Color(0xFF85898C), Color(0xFFC9CCCE),
    )
    drawCircle(Brush.sweepGradient(brushed, c), r * 0.76f, c)
    val a = Math.toRadians(angle.toDouble())
    val dot = c + Offset(cos(a).toFloat(), sin(a).toFloat()) * (r * 0.56f)
    drawCircle(Color(0xFF3A3E41), r * 0.135f, dot)
    drawCircle(Color.White, r * 0.105f, dot)
}

// ------------------------------------------------------------------ mode dial

private class ModeName(val text: String, val x: Float, val y: Float, val side: Int)

/** The names as printed round the dial, in units from its centre. side: -1 ends at x, 0 centred, 1 starts at x. */
private val MODE_NAMES = listOf(
    ModeName("CHORUS", 0f, -68f, 0), ModeName("CE-1\nCHORUS", 38f, -57f, 1), ModeName("FLANGER", 57f, -28f, 1),
    ModeName("PHASER", 62f, 0f, 1), ModeName("VINTAGE\nPHASER", 57f, 27f, 1), ModeName("CLASSIC VIBE", 36f, 53f, 1),
    ModeName("VIBRATO", 0f, 70f, 0), ModeName("TREMOLO", -36f, 53f, -1), ModeName("ROTARY", -57f, 28f, -1),
    ModeName("AUTO\nWAH", -62f, 0f, -1), ModeName("SLICER", -57f, -28f, -1), ModeName("OVERTONE", -36f, -53f, -1),
)

/** The twelve-way MODE dial, 246 x 170 units. Tap a name, or drag round the dial. */
@Composable
fun ModeDial(selected: Int, name: String, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val select by rememberUpdatedState(onSelect)
    val now by rememberUpdatedState(selected)

    fun pick(p: Offset, w: Float, h: Float) {
        val u = w / 246f
        val dx = (p.x - w / 2) / u
        val dy = (p.y - h / 2) / u
        val d = dx * dx + dy * dy
        if (d < 80f) return
        val i = if (d < 58f * 58f) {
            val deg = Math.toDegrees(atan2(dy, dx).toDouble())
            (((deg + 90 + 360) % 360) / 30).roundToInt() % 12
        } else {
            MODE_NAMES.indices.minBy { k ->
                val m = MODE_NAMES[k]
                val x = m.x + m.side * 30f - dx
                x * x * 0.3f + (m.y - dy) * (m.y - dy)
            }
        }
        if (i != now) select(i)
    }

    Canvas(
        modifier
            .semantics {
                contentDescription = "MODE"
                stateDescription = name
                progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..11f, 10)
                setProgress { select(it.roundToInt().coerceIn(0, 11)); true }
            }
            .pointerInput(Unit) { detectTapGestures { pick(it, size.width.toFloat(), size.height.toFloat()) } }
            .pointerInput(Unit) {
                detectDragGestures { c, _ -> c.consume(); pick(c.position, size.width.toFloat(), size.height.toFloat()) }
            },
    ) {
        val u = size.width / 246f
        val c = center
        MODE_NAMES.forEachIndexed { i, m ->
            val on = i == selected
            val a = Math.toRadians(-90.0 + 30 * i)
            drawCircle(if (on) Color.White else Ink, 2.6f * u, c + Offset(cos(a).toFloat(), sin(a).toFloat()) * (54f * u))
            val fs = (13.5f * u).toSp()
            val l = measurer.measure(
                m.text,
                TextStyle(
                    color = if (on) Color.White else Ink, fontSize = fs, lineHeight = fs, fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.02).em, textAlign = if (m.side < 0) TextAlign.End else TextAlign.Start,
                ),
            )
            val x = c.x + m.x * u - l.size.width * (1 - m.side) / 2f
            val y = c.y + m.y * u - l.size.height / 2f
            if (on) drawRect(Ink, Offset(x - 3 * u, y - u), Size(l.size.width + 6 * u, l.size.height + 2 * u))
            drawText(l, topLeft = Offset(x, y))
        }
        drawSteelKnob(-90f + 30f * selected, 48f * u, c)
    }
}

// ------------------------------------------------------------------ footswitch

/** Steel switch; the label and light bar are printed on the panel. */
@Composable
fun Footswitch(label: String, lit: Boolean, onPress: () -> Unit, modifier: Modifier = Modifier) {
    var down by remember { mutableStateOf(false) }
    val press by rememberUpdatedState(onPress)
    Canvas(
        modifier
            .semantics {
                contentDescription = label
                stateDescription = if (lit) "On" else "Off"
                role = Role.Button
                onClick { press(); true }
            }
            .pointerInput(Unit) {
                // Act on touch-down: a tapped tempo must not wait for the finger to lift.
                detectTapGestures(onPress = { down = true; press(); tryAwaitRelease(); down = false })
            },
    ) {
        val r = size.minDimension / 2
        val c = center
        drawCircle(Color.Black.copy(alpha = 0.3f), r * 0.97f, c + Offset(0f, r * 0.08f))
        drawCircle(Color(0xFFB4B7B8), r * 0.95f, c)
        drawCircle(Color(0xFF55595B), r * 0.72f, c)
        val k = if (down) 0.62f else 0.67f
        drawCircle(if (down) Color(0xFFC4C2BC) else Color(0xFFDEDCD6), r * k, c)
        drawCircle(Color(0xFF8E8C87), r * k, c, style = Stroke(r * 0.03f))
    }
}
