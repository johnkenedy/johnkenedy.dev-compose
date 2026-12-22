package dev.johnkenedy.site

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The screen inside a phone: status bar, the demo, a home indicator,
 * and a short boot sequence the first time it appears.
 */
@Composable
fun PhoneScreen(content: @Composable () -> Unit) {
    val boot = remember { Animatable(0f) }
    LaunchedEffect(Unit) { boot.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }

    Box(Modifier.fillMaxSize().background(Studio.Ink)) {
        ScreenLight(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize()) {
            StatusBar()
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = ((boot.value - 0.45f) / 0.55f).coerceIn(0f, 1f)
                        translationY = (1f - boot.value) * 24f
                    }
            ) { content() }
            HomeIndicator()
        }
        // Boot: a green ring sweeps closed, then fades as the demo comes in.
        val ringAlpha = (1f - boot.value * 1.8f).coerceIn(0f, 1f)
        if (ringAlpha > 0f) {
            Canvas(Modifier.align(Alignment.Center).size(46.dp).alpha(ringAlpha)) {
                drawArc(
                    Studio.Accent,
                    startAngle = -90f,
                    sweepAngle = 360f * (boot.value * 2.2f).coerceIn(0f, 1f),
                    useCenter = false,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
                )
            }
        }
    }
}

/** Soft light falling from the top of the screen, like a lit display in a dark room. */
@Composable
fun ScreenLight(modifier: Modifier) {
    Canvas(modifier) {
        drawRect(
            androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(Studio.Accent.copy(alpha = 0.10f), Studio.Ink.copy(alpha = 0f)),
                center = Offset(size.width * 0.5f, -size.height * 0.05f),
                radius = size.height * 0.6f,
            )
        )
    }
}

@Composable
private fun StatusBar() {
    Row(
        Modifier.fillMaxWidth().height(34.dp).padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            "9:41",
            style = TextStyle(
                fontFamily = mono(),
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = Studio.Paper,
            ),
        )
        Spacer(Modifier.weight(1f))
        // Signal bars + battery, drawn as plain shapes.
        Canvas(Modifier.size(width = 44.dp, height = 12.dp)) {
            val bar = 3.dp.toPx()
            val gap = 2.dp.toPx()
            for (i in 0 until 4) {
                val h = size.height * (0.4f + i * 0.2f)
                drawRoundRect(
                    Studio.Paper,
                    topLeft = Offset(i * (bar + gap), size.height - h),
                    size = Size(bar, h),
                    cornerRadius = CornerRadius(1f),
                )
            }
            val bx = 4 * (bar + gap) + 4.dp.toPx()
            val bw = size.width - bx - 2.dp.toPx()
            drawRoundRect(
                Studio.Paper,
                topLeft = Offset(bx, 1.dp.toPx()),
                size = Size(bw, size.height - 2.dp.toPx()),
                cornerRadius = CornerRadius(3f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f),
            )
            drawRoundRect(
                Studio.Paper,
                topLeft = Offset(bx + 2f, 1.dp.toPx() + 2f),
                size = Size((bw - 4f) * 0.8f, size.height - 2.dp.toPx() - 4f),
                cornerRadius = CornerRadius(2f),
            )
        }
    }
}

@Composable
private fun HomeIndicator() {
    Box(Modifier.fillMaxWidth().height(22.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .width(110.dp)
                .height(4.dp)
                .background(Studio.Paper.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
        )
    }
}

/** Small mono caption used by every demo. */
@Composable
fun Caption(text: String, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = Studio.Muted) {
    BasicText(
        text,
        modifier,
        style = TextStyle(fontFamily = mono(), fontSize = 11.sp, color = color, letterSpacing = 0.6.sp),
    )
}
