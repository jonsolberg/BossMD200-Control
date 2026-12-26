package se.jonsolberg.md200.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import se.jonsolberg.md200.R
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ------------------------------------------------------------------ seven-segment display

/** Segments per character, a–g as bits 0–6. */
private val SEGMENTS = mapOf(
    '0' to 0x3F, '1' to 0x06, '2' to 0x5B, '3' to 0x4F, '4' to 0x66, '5' to 0x6D, '6' to 0x7D, '7' to 0x07,
    '8' to 0x7F, '9' to 0x6F, '-' to 0x40, 'M' to 0x37, 'A' to 0x77, 'N' to 0x54, ' ' to 0,
)

/** Red three-digit display, drawn on the glass of the panel artwork. A '.' lights the point of the character before it. */
@Composable
fun SegmentDisplay(text: String, modifier: Modifier = Modifier) {
    val cells = ArrayList<Pair<Int, Boolean>>()
    text.forEach { ch ->
        if (ch == '.' && cells.isNotEmpty()) cells[cells.lastIndex] = cells.last().copy(second = true)
        else cells += (SEGMENTS[ch] ?: 0) to false
    }
    while (cells.size < 3) cells.add(0, 0 to false)
    Canvas(modifier.semantics { contentDescription = "Display: $text" }) {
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
    val off = Color(0xFF26100F)
    segs.forEachIndexed { i, p ->
        if (bits shr i and 1 == 1) {
            drawPath(p, DisplayRed.copy(alpha = 0.10f), style = Stroke(t * 1.7f, join = StrokeJoin.Round))
            drawPath(p, DisplayRed.copy(alpha = 0.16f), style = Stroke(t * 0.7f, join = StrokeJoin.Round))
        }
        drawPath(p, if (bits shr i and 1 == 1) DisplayRed else off)
    }
    drawCircle(if (dot) DisplayRed else off, t * 0.55f, pt(w + t * 1.1f, h))
}

// ------------------------------------------------------------------ panel layout

const val PANEL_HEIGHT = 790f

private val panelFont = FontFamily(Font(R.font.panel, FontWeight.Bold))

/**
 * The pedal: rendered artwork (tools/render_pedal.py) with the live parts on top. Each child is
 * centred on its own point, in the artwork's units: 600 wide, [PANEL_HEIGHT] high.
 */
@Composable
fun PanelLayout(modifier: Modifier = Modifier, content: @Composable PanelScope.() -> Unit) {
    BoxWithConstraints(modifier.aspectRatio(600f / PANEL_HEIGHT)) {
        val scope = PanelScope(maxWidth / 600f, LocalDensity.current)
        Image(painterResource(R.drawable.pedal_panel), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Layout({ scope.content() }) { children, c ->
            val u = c.maxWidth / 600f
            val placed = children.map { it.measure(Constraints()) to it.layoutId as Offset }
            layout(c.maxWidth, (u * PANEL_HEIGHT).roundToInt()) {
                placed.forEach { (p, at) -> p.place((at.x * u - p.width / 2f).roundToInt(), (at.y * u - p.height / 2f).roundToInt()) }
            }
        }
    }
}

class PanelScope(val unit: Dp, private val density: Density) {
    fun Modifier.at(x: Number, y: Number) = layoutId(Offset(x.toFloat(), y.toFloat()))
    fun size(units: Number): Dp = unit * units.toFloat()

    /** Text that changes; the rest is part of the artwork. */
    @Composable
    fun Print(text: String, x: Number, y: Number, size: Number) {
        val fs = with(density) { size(size).toSp() }
        Text(text, Modifier.at(x, y), color = Ink, fontSize = fs, lineHeight = fs, fontFamily = panelFont, fontWeight = FontWeight.Bold, softWrap = false)
    }

    /** A piece of artwork, [w] x [h] units. */
    @Composable
    fun Part(@DrawableRes id: Int, x: Number, y: Number, w: Number, h: Number = w) {
        Image(painterResource(id), null, Modifier.at(x, y).size(size(w), size(h)))
    }

    /** The black push buttons. The touch area is larger than the button. */
    @Composable
    fun PushButton(name: String, x: Number, y: Number, onTap: () -> Unit, onHold: (() -> Unit)? = null) {
        var down by remember { mutableStateOf(false) }
        val tap by rememberUpdatedState(onTap)
        val hold by rememberUpdatedState(onHold)
        val up = ImageBitmap.imageResource(R.drawable.pedal_button)
        val pressed = ImageBitmap.imageResource(R.drawable.pedal_button_down)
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
        ) { drawPart(if (down) pressed else up, this.size.height) }
    }
}

/** Draws square artwork centred here, [side] pixels wide; it may reach outside the canvas. */
private fun DrawScope.drawPart(image: ImageBitmap, side: Float) {
    val n = side.roundToInt()
    drawImage(
        image, dstOffset = IntOffset((center.x - side / 2).roundToInt(), (center.y - side / 2).roundToInt()),
        dstSize = IntSize(n, n), filterQuality = FilterQuality.Medium,
    )
}

/** Artwork canvases are this many times the radius of the part, to leave room for its shadow. */
private const val PART_MARGIN = 2.9f

// ------------------------------------------------------------------ knob

/** The skirt has 48 ridges; its artwork is a strip of 5 pictures that together turn it by one ridge. */
private const val RIDGE_DEGREES = 360f / 48
private const val KNOB_FRAMES = 5

/**
 * A knob of radius [r] turned to [angle], in degrees clockwise from the right. The light stays put
 * in [knob] while the ridges step round and the brushed [cap], with its dot, rotates.
 */
private fun DrawScope.drawKnob(knob: ImageBitmap, cap: ImageBitmap, small: Boolean, r: Float, angle: Float) {
    val frame = (((angle % RIDGE_DEGREES + RIDGE_DEGREES) % RIDGE_DEGREES) / RIDGE_DEGREES * KNOB_FRAMES).toInt().coerceIn(0, KNOB_FRAMES - 1)
    val w = knob.width / KNOB_FRAMES
    val side = (r * PART_MARGIN).roundToInt()
    drawImage(
        knob, srcOffset = IntOffset(frame * w, 0), srcSize = IntSize(w, knob.height),
        dstOffset = IntOffset((center.x - side / 2f).roundToInt(), (center.y - side / 2f).roundToInt()),
        dstSize = IntSize(side, side), filterQuality = FilterQuality.Medium,
    )
    val c = center - Offset(0f, r * if (small) 0.13f else 0.10f)
    val d = (2 * r * if (small) 0.86f else 0.739f).roundToInt()
    rotate(angle, c) {
        drawImage(
            cap, dstOffset = IntOffset((c.x - d / 2f).roundToInt(), (c.y - d / 2f).roundToInt()),
            dstSize = IntSize(d, d), filterQuality = FilterQuality.Medium,
        )
    }
}

/** Steel-capped knob, 0..127. Drag up/right to turn clockwise, double-tap to centre. */
@Composable
fun PedalKnob(
    value: Int,
    valueText: String,
    description: String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    onTurning: (Boolean) -> Unit = {},
) {
    var dragging by remember { mutableStateOf(false) }
    var accum by remember { mutableFloatStateOf(value.toFloat()) }
    val latest by rememberUpdatedState(value)
    val change by rememberUpdatedState(onValueChange)
    val turning by rememberUpdatedState(onTurning)
    LaunchedEffect(value) { if (!dragging) accum = value.toFloat() }
    val pxPerStep = with(LocalDensity.current) { 1.5.dp.toPx() }
    val image = ImageBitmap.imageResource(if (small) R.drawable.pedal_knob_small else R.drawable.pedal_knob)
    val cap = ImageBitmap.imageResource(R.drawable.pedal_cap)
    val haptics = LocalHapticFeedback.current
    // Follows the finger at once; glides when a preset or the pedal moves it.
    val angle by animateFloatAsState(125f + 290f * value / 127f, if (dragging) snap() else tween(260), label = "knob")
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
                    if (nv != latest) {
                        if (nv / 5 != latest / 5) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        change(nv)
                    }
                }
            }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { change(64) }) },
    ) { drawKnob(image, cap, small, size.minDimension / 2, angle) }
}

// ------------------------------------------------------------------ mode dial

private class ModeName(val text: String, val x: Float, val y: Float, val side: Int)

/** The names as printed round the dial, in units from its centre. side: -1 ends at x, 0 centred, 1 starts at x. */
private val MODE_NAMES = listOf(
    ModeName("CHORUS", 0f, -72f, 0), ModeName("CE-1\nCHORUS", 36f, -59f, 1), ModeName("FLANGER", 56f, -30f, 1),
    ModeName("PHASER", 61f, 0f, 1), ModeName("VINTAGE\nPHASER", 56f, 29f, 1), ModeName("CLASSIC VIBE", 35f, 57f, 1),
    ModeName("VIBRATO", 0f, 74f, 0), ModeName("TREMOLO", -35f, 57f, -1), ModeName("ROTARY", -56f, 30f, -1),
    ModeName("AUTO\nWAH", -61f, 0f, -1), ModeName("SLICER", -56f, -30f, -1), ModeName("OVERTONE", -35f, -57f, -1),
)

const val DIAL_WIDTH = 240f
const val DIAL_HEIGHT = 172f

/** The twelve-way MODE dial. Tap a name, or drag round the dial. */
@Composable
fun ModeDial(selected: Int, name: String, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val select by rememberUpdatedState(onSelect)
    val now by rememberUpdatedState(selected)
    val image = ImageBitmap.imageResource(R.drawable.pedal_knob)
    val cap = ImageBitmap.imageResource(R.drawable.pedal_cap)
    val haptics = LocalHapticFeedback.current
    // Goes the short way round, also past the top.
    val angle = remember { Animatable(-90f + 30f * selected) }
    LaunchedEffect(selected) {
        val from = angle.value
        val turn = ((-90f + 30f * selected - from) % 360f + 540f) % 360f - 180f
        angle.animateTo(from + turn, tween(160))
    }

    fun pick(p: Offset, w: Float, h: Float) {
        val u = w / DIAL_WIDTH
        val dx = (p.x - w / 2) / u
        val dy = (p.y - h / 2) / u
        val d = dx * dx + dy * dy
        if (d < 80f) return
        val i = if (d < 57f * 57f) {
            val deg = Math.toDegrees(atan2(dy, dx).toDouble())
            (((deg + 90 + 360) % 360) / 30).roundToInt() % 12
        } else {
            MODE_NAMES.indices.minBy { k ->
                val m = MODE_NAMES[k]
                val x = m.x + m.side * 30f - dx
                x * x * 0.3f + (m.y - dy) * (m.y - dy)
            }
        }
        if (i != now) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            select(i)
        }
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
        val u = size.width / DIAL_WIDTH
        drawKnob(image, cap, small = false, r = 47f * u, angle = angle.value)
        // The names are printed on the artwork; the chosen one is lit on top of its print.
        val m = MODE_NAMES[selected]
        val fs = (15f * u).toSp()
        val l = measurer.measure(
            m.text,
            TextStyle(
                color = Color.White, fontSize = fs, lineHeight = fs, fontFamily = panelFont, fontWeight = FontWeight.Bold,
                textAlign = if (m.side < 0) TextAlign.End else TextAlign.Start,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
        val at = Offset(center.x + m.x * u - l.size.width * (1 - m.side) / 2f, center.y + m.y * u - l.size.height / 2f)
        drawRoundRect(Ink, at - Offset(4 * u, 1.5f * u), Size(l.size.width + 8 * u, l.size.height + 3 * u), CornerRadius(3 * u))
        drawText(l, topLeft = at)
        val a = Math.toRadians(-90.0 + 30 * selected)
        drawCircle(Color.White, 2.9f * u, center + Offset(cos(a).toFloat(), sin(a).toFloat()) * (53f * u))
    }
}

// ------------------------------------------------------------------ footswitch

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
    ) { drawFootswitch(down) }
}

private val chrome = listOf(Color(0xFFF2F2F2), Color(0xFF8C8F94), Color(0xFFE0E0E0), Color(0xFF6B6E73), Color(0xFFF2F2F2))
private val capChrome = listOf(Color(0xFFBFC2C6), Color(0xFFF7F7F7), Color(0xFF7D8085), Color(0xFFEDEDED), Color(0xFFBFC2C6))

/** The chrome switch from Iridium Control. */
private fun DrawScope.drawFootswitch(pressed: Boolean) {
    val r = size.minDimension / 2
    val c = center
    drawCircle(Color.Black.copy(alpha = 0.5f), radius = r * 0.98f, center = c + Offset(r * 0.04f, r * 0.08f))
    drawCircle(Brush.sweepGradient(chrome, c), radius = r * 0.96f, center = c)
    drawCircle(Color(0xFF1C1D20), radius = r * 0.78f, center = c)
    val k = if (pressed) 0.90f else 1f
    drawCircle(Brush.sweepGradient(capChrome, c), radius = r * 0.70f * k, center = c)
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFDFDFD), Color(0xFFA9ACB1)), center = c - Offset(r * 0.15f, r * 0.15f), radius = r * 0.6f),
        radius = r * 0.52f * k, center = c,
    )
    drawCircle(Color.Black.copy(alpha = 0.18f), radius = r * 0.52f * k, center = c, style = Stroke(1.2f))
}
