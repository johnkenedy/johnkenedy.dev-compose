package dev.johnkenedy.site.demos

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.johnkenedy.site.AppBar
import dev.johnkenedy.site.Pill
import dev.johnkenedy.site.Studio
import dev.johnkenedy.site.mono
import kotlin.math.floor

/**
 * The next phone on the bench: a state machine being drafted, with a token stepping
 * from state to state, until the week's video ships with the real demo.
 */
@Composable
fun WeekOne() {
    val t = rememberInfiniteTransition()
    val step by t.animateFloat(0f, 3f, infiniteRepeatable(tween(4200, easing = LinearEasing)))
    val dash by t.animateFloat(0f, 24f, infiniteRepeatable(tween(1100, easing = LinearEasing)))
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontFamily = mono(), fontSize = 12.sp, color = Studio.Paper)
    val labels = listOf("label = 0", "label = 1", "label = 2")

    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 10.dp)) {
        AppBar("suspend", "Coroutines · video 1")
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth().height(300.dp)) {
                val bw = size.width * 0.66f
                val bh = 44.dp.toPx()
                val x = (size.width - bw) / 2
                val gap = (size.height - 3 * bh) / 2
                val active = floor(step).toInt().coerceIn(0, 2)
                val within = step - floor(step)
                val dashed = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), -dash)
                for (i in 0 until 3) {
                    val top = i * (bh + gap)
                    val on = i == active
                    if (on) {
                        drawRoundRect(
                            Brush.radialGradient(listOf(Studio.Accent.copy(alpha = 0.35f), Color.Transparent), Offset(size.width / 2, top + bh / 2), bw * 0.7f),
                            topLeft = Offset(x - 20f, top - 20f), size = Size(bw + 40f, bh + 40f), cornerRadius = CornerRadius(30f),
                        )
                    }
                    drawRoundRect(
                        if (on) Studio.Accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.03f),
                        topLeft = Offset(x, top), size = Size(bw, bh), cornerRadius = CornerRadius(14.dp.toPx()),
                    )
                    drawRoundRect(
                        if (on) Studio.Accent else Studio.Line,
                        topLeft = Offset(x, top), size = Size(bw, bh), cornerRadius = CornerRadius(14.dp.toPx()),
                        style = Stroke(1.5.dp.toPx()),
                    )
                    val m = measurer.measure(labels[i], labelStyle.copy(color = if (on) Studio.Paper else Studio.Muted))
                    drawText(m, topLeft = Offset(size.width / 2 - m.size.width / 2f, top + bh / 2 - m.size.height / 2f))
                    if (i < 2) {
                        val cx = size.width / 2
                        val y0 = top + bh + 6f
                        val y1 = top + bh + gap - 6f
                        drawLine(Studio.Line, Offset(cx, y0), Offset(cx, y1), 2f, pathEffect = dashed)
                        if (i == active && within > 0.55f) {
                            // The token travels to the next state.
                            val k = ((within - 0.55f) / 0.45f).coerceIn(0f, 1f)
                            drawCircle(Studio.Accent, 5.dp.toPx(), Offset(cx, y0 + (y1 - y0) * k))
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Pill("Ships with video 1", dot = true)
        }
        Spacer(Modifier.height(6.dp))
    }
}
