package se.jonsolberg.md200.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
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

// ------------------------------------------------------------------ knob

/**
 * Steel-capped knob, 0..127. Drag up/right to turn clockwise, double-tap to centre.
 * The value is always printed under the label.
 */
@Composable
fun PedalKnob(
    label: String,
    value: Int,
    valueText: String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    description: String = label,
    knobSize: Dp = 58.dp,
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

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        Spacer(Modifier.height(4.dp))
        Canvas(
            Modifier
                .size(knobSize)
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
        Spacer(Modifier.height(3.dp))
        Text(valueText, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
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

/** The twelve-way MODE dial: tap a name, or drag round the dial. */
@Composable
fun ModeDial(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val select by rememberUpdatedState(onSelect)
    val now by rememberUpdatedState(selected)
    val plain = TextStyle(color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    val lit = plain.copy(color = Color.White, fontWeight = FontWeight.Bold)

    fun pick(p: Offset, w: Float, h: Float) {
        val dx = p.x - w / 2
        val dy = p.y - h / 2
        if (dx * dx + dy * dy < h * h * 0.004f) return
        val i = if (dx * dx + dy * dy < h * h * 0.16f) {
            // on the dial: go by angle
            val deg = Math.toDegrees(atan2(dy, dx).toDouble())
            (((deg + 90 + 360) % 360) / 30).roundToInt() % labels.size
        } else {
            // on the names: go by side and height
            labels.indices.filter { k ->
                val ca = cos(Math.toRadians(-90.0 + 30 * k)).toFloat()
                if (abs(dx) < h * 0.13f) abs(ca) < 0.2f else ca * dx > 0 && abs(ca) > 0.2f
            }.minBy { k -> abs(dy - sin(Math.toRadians(-90.0 + 30 * k)).toFloat() * h * 0.44f) }
        }
        if (i != now) select(i)
    }

    Canvas(
        modifier
            .semantics {
                contentDescription = "MODE"
                stateDescription = labels[selected].replace('\n', ' ')
                progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..11f, 10)
                setProgress { select(it.roundToInt().coerceIn(0, 11)); true }
            }
            .pointerInput(Unit) { detectTapGestures { pick(it, size.width.toFloat(), size.height.toFloat()) } }
            .pointerInput(Unit) {
                detectDragGestures { c, _ -> c.consume(); pick(c.position, size.width.toFloat(), size.height.toFloat()) }
            },
    ) {
        val c = center
        val ring = size.height * 0.36f
        labels.forEachIndexed { i, label ->
            val a = Math.toRadians(-90.0 + 30 * i)
            val ca = cos(a).toFloat()
            val sa = sin(a).toFloat()
            drawCircle(if (i == selected) Color.White else Ink, size.height * 0.012f, c + Offset(ca, sa) * ring)
            val l = measurer.measure(label, if (i == selected) lit else plain)
            val at = c + Offset(ca, sa) * (ring + size.height * 0.05f)
            val x = when {
                ca < -0.2f -> at.x - l.size.width - 4f
                ca > 0.2f -> at.x + 4f
                else -> at.x - l.size.width / 2f
            }
            val y = at.y - l.size.height / 2f + sa * size.height * 0.03f
            if (i == selected) drawRect(Ink, Offset(x - 8f, y - 2f), Size(l.size.width + 16f, l.size.height + 4f))
            drawText(l, topLeft = Offset(x, y))
        }
        drawSteelKnob(-90f + 30f * selected, ring * 0.80f, c)
    }
}

// ------------------------------------------------------------------ footswitch

/** Label, light bar and steel switch. */
@Composable
fun Footswitch(label: String, lit: Boolean, onPress: () -> Unit, modifier: Modifier = Modifier, size: Dp = 62.dp) {
    var down by remember { mutableStateOf(false) }
    val press by rememberUpdatedState(onPress)
    Column(modifier.width(132.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 1)
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(7.dp).background(if (lit) LampRed else Color(0xFF4E2630)))
        Spacer(Modifier.height(10.dp))
        Canvas(
            Modifier
                .size(size)
                .semantics {
                    contentDescription = label
                    stateDescription = if (lit) "On" else "Off"
                }
                .pointerInput(Unit) {
                    // Act on touch-down: a tapped tempo must not wait for the finger to lift.
                    detectTapGestures(onPress = { down = true; press(); tryAwaitRelease(); down = false })
                },
        ) {
            val r = this.size.minDimension / 2
            val c = center
            drawCircle(Color.Black.copy(alpha = 0.3f), r * 0.97f, c + Offset(0f, r * 0.08f))
            drawCircle(Color(0xFFB4B7B8), r * 0.95f, c)
            drawCircle(Color(0xFF55595B), r * 0.72f, c)
            val k = if (down) 0.62f else 0.67f
            drawCircle(if (down) Color(0xFFC4C2BC) else Color(0xFFDEDCD6), r * k, c)
            drawCircle(Color(0xFF8E8C87), r * k, c, style = Stroke(r * 0.03f))
        }
    }
}
