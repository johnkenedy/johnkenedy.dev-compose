package dev.johnkenedy.site

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeJoin
import kotlinx.coroutines.delay
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// The heart's drawing, shared by the phone demo and the course's build-along, in the owl's hand-drawn style.

/**
 * Hand-drawn wobble: every point is nudged by a small offset that changes a few times a second,
 * the way a traditionally animated line "boils" between drawings. `boil` picks the drawing.
 */
internal class Wobble(private val boil: Int, private val amount: Float) {
    fun at(x: Float, y: Float, i: Int): Offset {
        val a = sin((i * 12.9898f + boil * 78.233f)) * 43758.547f
        val b = sin((i * 39.346f + boil * 11.135f)) * 24634.635f
        return Offset(x + (a - kotlin.math.floor(a) - .5f) * amount, y + (b - kotlin.math.floor(b) - .5f) * amount)
    }
}

/** Which hand-drawn frame to show; it changes a few times a second so the line "boils" like the owl's. */
@Composable internal fun rememberBoil(): Int {
    val onScreen = LocalOnScreen.current
    val boil by produceState(0, onScreen) { while (onScreen) { delay(130); value++ } }
    return boil
}

/**
 * A drawn heart centred on the origin, `s` is its width: two round lobes (real circle arcs),
 * sides that flow into a softly rounded tip.
 */
internal fun DrawScope.drawHeart(s: Float, color: Color, boil: Int = 0) {
    val r = s * 0.27f          // lobe radius
    val d = s * 0.23f          // lobe centres sit at ±d
    val cy = -s * 0.12f        // lobe centres' height
    val tipY = s * 0.43f
    val left = Rect(Offset(-d - r, cy - r), Size(r * 2, r * 2))
    val right = Rect(Offset(d - r, cy - r), Size(r * 2, r * 2))
    val side = 145f * (PI / 180f).toFloat()        // where each lobe hands over to the side
    val lx = -d + r * cos(side); val ly = cy + r * sin(side)
    val tx = sin(side); val ty = -cos(side)         // direction of travel there, heading down to the tip
    val k = s * 0.2f
    val path = Path().apply {
        moveTo(0f, cy - kotlin.math.sqrt(r * r - d * d))
        arcTo(left, -31.6f, -183.4f, false)
        cubicTo(lx + tx * k, ly + ty * k, -s * 0.09f, tipY - s * 0.09f, -s * 0.025f, tipY - s * 0.01f)
        quadraticTo(0f, tipY + s * 0.012f, s * 0.025f, tipY - s * 0.01f)
        cubicTo(s * 0.09f, tipY - s * 0.09f, -lx - tx * k, ly + ty * k, -lx, ly)
        arcTo(right, 35f, -183.4f, false)
        close()
    }
    // resample the clean outline and nudge every point, so it reads as a hand-drawn line
    val w = Wobble(boil, s * 0.016f)
    val measure = PathMeasure().apply { setPath(path, true) }
    val n = 44
    val drawn = Path().apply {
        for (k in 0 until n) {
            val q = measure.getPosition(measure.length * k / n)
            val p = w.at(q.x, q.y, k)
            if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
        }
        close()
    }
    drawPath(drawn, color)
    if (color.alpha > 0.5f) {
        drawPath(drawn, Studio.Paper, style = Stroke(width = s * 0.035f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // a painted shine on the left lobe
        val a = w.at(-s * 0.36f, -s * 0.12f, 90); val m = w.at(-s * 0.33f, -s * 0.3f, 91); val b = w.at(-s * 0.18f, -s * 0.34f, 92)
        drawPath(Path().apply { moveTo(a.x, a.y); quadraticTo(m.x, m.y, b.x, b.y) }, Studio.Paper.copy(alpha = 0.55f),
            style = Stroke(width = s * 0.03f, cap = StrokeCap.Round))
    }
}

/** Eyes with lids: `lid` 0 is wide open, 1 is shut. */
internal fun DrawScope.drawEyes(s: Float, look: Offset, lid: Float, eyeScale: Float, boil: Int = 0, lidColor: Color = Studio.Heart) {
    val w = Wobble(boil, s * 0.012f)
    val ink = Stroke(width = s * 0.03f, cap = StrokeCap.Round)
    val eyeR = s * 0.115f * eyeScale
    val pupilR = eyeR * 0.5f
    val travel = eyeR - pupilR - 1f
    for ((i, side) in listOf(-1f, 1f).withIndex()) {
        val c = w.at(side * s * 0.2f, -s * 0.1f, 500 + i)
        drawCircle(Studio.Accent, eyeR, c)
        val p = c + Offset(look.x * travel, look.y * travel)
        drawCircle(Studio.Ink, pupilR, p)
        drawCircle(Color(0xFFFFF6E4), pupilR * 0.32f, Offset(p.x - pupilR * 0.36f, p.y - pupilR * 0.4f))
        if (lid > 0.01f) {
            val eye = Path().apply { addOval(Rect(c, eyeR + 0.5f)) }
            clipPath(eye) {
                drawRect(lidColor, Offset(c.x - eyeR - 1f, c.y - eyeR - 1f), Size(eyeR * 2 + 2f, (eyeR * 2 + 2f) * lid))
            }
        }
        drawCircle(Studio.Paper, eyeR, c, style = ink)
        // Shut eyes show as a soft curve, so a sleeping (or blinking) heart still has a face.
        if (lid > 0.8f) {
            val a = ((lid - 0.8f) / 0.2f).coerceIn(0f, 1f)
            val r = eyeR * 0.8f
            val y = c.y + eyeR * 0.1f
            val shut = Path().apply {
                moveTo(c.x - r, y)
                cubicTo(c.x - r * 0.5f, y + eyeR * 0.55f, c.x + r * 0.5f, y + eyeR * 0.55f, c.x + r, y)
            }
            drawPath(shut, Studio.Paper.copy(alpha = a), style = Stroke(width = s * 0.026f, cap = StrokeCap.Round))
        }
    }
    // the owl's raised brow, over the right eye
    val b0 = w.at(s * 0.08f, -s * 0.27f, 600); val bm = w.at(s * 0.2f, -s * 0.34f, 601); val b1 = w.at(s * 0.33f, -s * 0.26f, 602)
    drawPath(Path().apply { moveTo(b0.x, b0.y); quadraticTo(bm.x, bm.y, b1.x, b1.y) }, Studio.Paper, style = Stroke(width = s * 0.032f, cap = StrokeCap.Round))
}

/** Closed: a small smile (negative smile is a frown). Open: a round mouth with a tongue. */
internal fun DrawScope.drawMouth(s: Float, open: Float, smile: Float) {
    val y = s * 0.085f
    val w = s * 0.13f
    if (open < 0.06f) {
        val p = Path().apply {
            moveTo(-w * 0.55f, y - s * 0.005f)
            cubicTo(-w * 0.25f, y + s * 0.045f * smile, w * 0.25f, y + s * 0.045f * smile, w * 0.55f, y - s * 0.005f)
        }
        drawPath(p, Studio.Paper, style = Stroke(width = s * 0.022f, cap = StrokeCap.Round))
    } else {
        val o = open.coerceIn(0f, 1f)
        val mh = s * (0.03f + 0.095f * o)
        val mw = w * (1f - 0.25f * o)
        val oval = Rect(Offset(-mw, y + mh * 0.35f - mh), Offset(mw, y + mh * 0.35f + mh))
        val mouthPath = Path().apply { addOval(oval) }
        drawPath(mouthPath, Color(0xFF1A0E0A))
        clipPath(mouthPath) { drawCircle(Color(0xFFF08A6B), mw * 0.75f, Offset(0f, y + mh * 1.15f)) }
    }
}

/** A speech bubble over the heart; the text types in, the box keeps its final size so it does not jump. */
internal fun DrawScope.drawBubble(
    measurer: androidx.compose.ui.text.TextMeasurer, text: String, typed: Int, style: TextStyle,
    center: Offset, heartSize: Float, k: Float,
) {
    val maxW = (size.width * 0.86f).toInt()
    val full = measurer.measure(text, style, constraints = Constraints(maxWidth = maxW))
    val shown = measurer.measure(text.take(typed), style, constraints = Constraints(maxWidth = maxW))
    val padH = 12.dp.toPx(); val padV = 8.dp.toPx(); val tail = 7.dp.toPx()
    val bw = full.size.width + padH * 2
    val bh = full.size.height + padV * 2
    val bx = (center.x - bw / 2).coerceIn(0f, size.width - bw)
    val by = (center.y - heartSize * 0.5f - bh - tail - 6.dp.toPx()).coerceAtLeast(0f)
    scale(0.85f + 0.15f * k, pivot = Offset(center.x, by + bh)) {
        val bubble = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(bx, by, bx + bw, by + bh, CornerRadius(14.dp.toPx())))
            moveTo(center.x - tail, by + bh - 1f); lineTo(center.x, by + bh + tail); lineTo(center.x + tail, by + bh - 1f); close()
        }
        drawPath(bubble, Studio.Surface, alpha = k)
        drawPath(bubble, Studio.Paper.copy(alpha = 0.6f), alpha = k, style = Stroke(1.4.dp.toPx()))
        // the box is sized for the whole line, so it does not grow while the text types in
        drawText(shown, topLeft = Offset(bx + padH, by + padV), alpha = k)
    }
}
