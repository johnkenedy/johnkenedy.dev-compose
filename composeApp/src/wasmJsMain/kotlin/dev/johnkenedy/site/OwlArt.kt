package dev.johnkenedy.site

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.sin

internal object OwlInk {
    val Body = Color(0xFF3B2E4F)
    val Belly = Color(0xFF4A3B62)
    val Paper = Color(0xFFF1E6CF)
    val Amber = Color(0xFFE8A54B)
    val Pupil = Color(0xFF0B0909)
    val Glint = Color(0xFFFFF6E4)
}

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

/**
 * The owl, centred on the origin; `s` is its width. Same eyes as BriefBook's mark: amber, tufted,
 * one eyebrow always raised. `open` drops the lower beak while it talks.
 */
internal fun DrawScope.drawOwl(s: Float, look: Offset, lid: Float, open: Float, boil: Int, flap: Float = 0f) {
    val w = Wobble(boil, s * 0.018f)
    val ink = Stroke(width = s * 0.035f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thin = Stroke(width = s * 0.022f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    // body: an egg, drawn as a wobbly closed curve
    val body = Path().apply {
        val n = 28
        for (k in 0..n) {
            val t = (k % n) / n.toFloat() * 2f * kotlin.math.PI.toFloat()
            val rx = s * 0.5f
            val ry = s * (if (sin(t) < 0) 0.5f else 0.58f)
            val p = w.at(kotlin.math.cos(t) * rx, s * 0.08f + sin(t) * ry, k)
            if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
        }
        close()
    }
    drawPath(body, OwlInk.Body)
    drawPath(body, OwlInk.Paper, style = ink)

    // belly feathers
    for ((row, y) in listOf(0.34f, 0.46f).withIndex()) {
        val xs = if (row == 0) listOf(-0.16f, 0.1f) else listOf(-0.03f)
        for ((j, x) in xs.withIndex()) {
            val a = w.at(s * (x - 0.09f), s * y, 100 + row * 10 + j)
            val m = w.at(s * x, s * (y + 0.05f), 120 + row * 10 + j)
            val b = w.at(s * (x + 0.09f), s * y, 140 + row * 10 + j)
            drawPath(Path().apply { moveTo(a.x, a.y); quadraticTo(m.x, m.y, b.x, b.y) }, OwlInk.Paper.copy(alpha = .5f), style = thin)
        }
    }
    // wings: folded along the body, or lifted out to the sides while it flies (flap 0..1)
    for (side in listOf(-1f, 1f)) {
        val a = w.at(side * s * 0.46f, s * 0.02f, 200 + side.toInt())
        val m = w.at(side * s * (0.6f + 0.25f * flap), s * (0.3f - 0.42f * flap), 210 + side.toInt())
        val b = w.at(side * s * (0.4f + 0.38f * flap), s * (0.52f - 0.52f * flap), 220 + side.toInt())
        val wing = Path().apply { moveTo(a.x, a.y); quadraticTo(m.x, m.y, b.x, b.y); quadraticTo((a.x + b.x) / 2, (a.y + b.y) / 2 + s * 0.06f, a.x, a.y + s * 0.04f); close() }
        drawPath(wing, OwlInk.Belly)
        drawPath(wing, OwlInk.Paper, style = thin)
    }
    // feet
    for (side in listOf(-1f, 1f)) for (toe in listOf(-0.04f, 0.03f)) {
        val a = w.at(side * s * 0.16f + toe * s, s * 0.63f, 300 + (side * 10 + toe * 100).toInt())
        drawLine(OwlInk.Amber, a, Offset(a.x + toe * s * 0.6f, a.y + s * 0.08f), strokeWidth = s * 0.04f, cap = StrokeCap.Round)
    }
    // ear tufts
    for (side in listOf(-1f, 1f)) {
        val a = w.at(side * s * 0.44f, -s * 0.3f, 400 + side.toInt())
        val m = w.at(side * s * 0.52f, -s * 0.58f, 410 + side.toInt())
        val b = w.at(side * s * 0.28f, -s * 0.42f, 420 + side.toInt())
        drawPath(Path().apply { moveTo(a.x, a.y); quadraticTo(m.x, m.y - s * 0.06f, b.x, b.y) }, OwlInk.Paper, style = ink)
    }
    // eyes
    val r = s * 0.2f
    for ((i, side) in listOf(-1f, 1f).withIndex()) {
        val c = w.at(side * s * 0.22f, -s * 0.16f, 500 + i)
        drawCircle(OwlInk.Amber, r, c)
        drawCircle(OwlInk.Paper, r, c, style = ink)
        val p = Offset(c.x + look.x * r * 0.38f, c.y + look.y * r * 0.38f)
        drawCircle(OwlInk.Pupil, r * 0.48f, p)
        drawCircle(OwlInk.Glint, r * 0.15f, Offset(p.x - r * 0.18f, p.y - r * 0.2f))
        if (lid > 0f) {
            clipPath(Path().apply { addOval(Rect(Offset(c.x - r, c.y - r), Size(r * 2, r * 2))) }) {
                drawRect(OwlInk.Body, topLeft = Offset(c.x - r, c.y - r), size = Size(r * 2, r * 2 * lid))
            }
            if (lid > .9f) drawLine(OwlInk.Paper, Offset(c.x - r * .8f, c.y + r * .1f), Offset(c.x + r * .8f, c.y + r * .1f), strokeWidth = s * .03f, cap = StrokeCap.Round)
        }
    }
    // the raised brow, over the right eye
    val b0 = w.at(s * 0.06f, -s * 0.42f, 600); val bm = w.at(s * 0.24f, -s * 0.52f, 601); val b1 = w.at(s * 0.42f, -s * 0.4f, 602)
    drawPath(Path().apply { moveTo(b0.x, b0.y); quadraticTo(bm.x, bm.y, b1.x, b1.y) }, OwlInk.Paper, style = Stroke(width = s * 0.045f, cap = StrokeCap.Round))
    // beak: the lower half drops while it talks
    val top = w.at(0f, s * 0.0f, 700)
    val upper = Path().apply { moveTo(top.x - s * 0.06f, top.y); lineTo(top.x + s * 0.06f, top.y); lineTo(top.x, top.y + s * 0.1f); close() }
    drawPath(upper, OwlInk.Amber); drawPath(upper, OwlInk.Paper, style = thin)
    if (open > 0.05f) {
        val drop = s * 0.07f * open
        val lower = Path().apply { moveTo(top.x - s * 0.045f, top.y + s * 0.06f + drop); lineTo(top.x + s * 0.045f, top.y + s * 0.06f + drop); lineTo(top.x, top.y + s * 0.13f + drop); close() }
        drawPath(lower, OwlInk.Amber); drawPath(lower, OwlInk.Paper, style = thin)
    }
}
