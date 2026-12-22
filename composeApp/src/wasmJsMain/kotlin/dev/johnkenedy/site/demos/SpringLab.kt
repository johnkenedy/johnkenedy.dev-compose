package dev.johnkenedy.site.demos

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.johnkenedy.site.AppBar
import dev.johnkenedy.site.Pill
import dev.johnkenedy.site.Studio
import dev.johnkenedy.site.mono
import dev.johnkenedy.site.sans
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private data class Preset(val name: String, val damping: Float, val stiffness: Float)

private val presets = listOf(
    Preset("Bouncy", 0.30f, 320f),
    Preset("Smooth", 0.90f, 180f),
    Preset("Snappy", 0.65f, 1100f),
)

/**
 * Play with the two numbers behind every Compose spring and watch the curve they draw.
 */
@Composable
fun SpringLab() {
    var damping by remember { mutableFloatStateOf(0.30f) }
    var stiffness by remember { mutableFloatStateOf(320f) }
    val position = remember { Animatable(0f) }
    var target by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    // Ring buffer of recent positions so the graph shows the overshoot.
    val samples = remember { FloatArray(160) }
    var head by remember { mutableIntStateOf(0) }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            frame = withFrameNanos { it }
            samples[head] = position.value
            head = (head + 1) % samples.size
        }
    }

    fun fire() {
        target = 1 - target
        scope.launch {
            position.animateTo(target.toFloat(), spring(dampingRatio = damping, stiffness = stiffness))
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 10.dp)) {
        AppBar("Spring", "Animation")
        Spacer(Modifier.height(10.dp))

        // Track with the ball: tap anywhere on it to send the ball to the other side.
        Box(
            Modifier
                .fillMaxWidth()
                .height(58.dp)
                .background(Color.White.copy(alpha = 0.03f), RoundedCornerShape(16.dp))
                .border(1.dp, Studio.Line, RoundedCornerShape(16.dp))
                .pointerInput(Unit) { detectTapGestures { fire() } },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val pad = 26.dp.toPx()
                val y = size.height / 2
                drawLine(Studio.Line, Offset(pad, y), Offset(size.width - pad, y), 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 7f)), cap = StrokeCap.Round)
                val x = pad + (size.width - 2 * pad) * position.value
                drawCircle(Brush.radialGradient(listOf(Studio.Accent.copy(alpha = 0.45f), Color.Transparent), Offset(x, y), 30.dp.toPx()), 30.dp.toPx(), Offset(x, y))
                drawCircle(Studio.Accent, 12.dp.toPx(), Offset(x, y))
            }
        }
        Spacer(Modifier.height(8.dp))

        // Live graph of position over time, with the area under the curve lit.
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            @Suppress("UNUSED_EXPRESSION") frame
            val top = size.height * 0.18f
            val bottom = size.height * 0.88f
            fun yOf(v: Float) = bottom - (bottom - top) * v
            val dash = PathEffect.dashPathEffect(floatArrayOf(4f, 6f))
            drawLine(Studio.Line, Offset(0f, yOf(0f)), Offset(size.width, yOf(0f)), 1f, pathEffect = dash)
            drawLine(Studio.Line, Offset(0f, yOf(1f)), Offset(size.width, yOf(1f)), 1f, pathEffect = dash)
            val line = Path()
            val n = samples.size
            for (i in 0 until n) {
                val v = samples[(head + i) % n]
                val px = size.width * i / (n - 1)
                if (i == 0) line.moveTo(px, yOf(v)) else line.lineTo(px, yOf(v))
            }
            val area = Path().apply {
                addPath(line)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(Studio.Accent.copy(alpha = 0.22f), Color.Transparent), top, size.height))
            drawPath(line, Studio.Paper, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
        Spacer(Modifier.height(6.dp))

        // Presets: one tap to feel three very different springs.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (p in presets) {
                val on = abs(p.damping - damping) < 0.01f && abs(p.stiffness - stiffness) < 1f
                Pill(
                    p.name,
                    Modifier.weight(1f).pointerInput(p) {
                        detectTapGestures { damping = p.damping; stiffness = p.stiffness; fire() }
                    },
                    active = on,
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        LabSlider("dampingRatio", damping, 0.05f, 1f, { fmt2(it) }) { damping = it }
        Spacer(Modifier.height(4.dp))
        // Stiffness feels linear on a log scale.
        LabSlider("stiffness", toUnit(stiffness), 0f, 1f, { fromUnit(it).roundToInt().toString() }) { stiffness = fromUnit(it) }
        Spacer(Modifier.height(10.dp))

        val code = buildAnnotatedString {
            withStyle(SpanStyle(color = Studio.Muted)) { append("spring(dampingRatio = ") }
            withStyle(SpanStyle(color = Studio.Paper)) { append(fmt2(damping) + "f") }
            withStyle(SpanStyle(color = Studio.Muted)) { append(",\n       stiffness = ") }
            withStyle(SpanStyle(color = Studio.Paper)) { append("${stiffness.roundToInt()}f") }
            withStyle(SpanStyle(color = Studio.Muted)) { append(")") }
        }
        Box(
            Modifier.fillMaxWidth()
                .background(Color.White.copy(alpha = 0.03f), RoundedCornerShape(12.dp))
                .border(1.dp, Studio.Line, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            BasicText(code, style = TextStyle(fontFamily = mono(), fontSize = 11.sp, lineHeight = 16.sp))
        }
        Spacer(Modifier.height(6.dp))
    }
}

private const val MIN_STIFF = 30f
private const val MAX_STIFF = 1500f
private fun toUnit(s: Float) = ((ln(s) - ln(MIN_STIFF)) / (ln(MAX_STIFF) - ln(MIN_STIFF)))
private fun fromUnit(u: Float) = exp(ln(MIN_STIFF) + u * (ln(MAX_STIFF) - ln(MIN_STIFF)))

/** "%.2f" for Wasm, where String.format isn't available. */
private fun fmt2(v: Float): String {
    val r = (v * 100).roundToInt()
    return "${r / 100}.${(r % 100).toString().padStart(2, '0')}"
}

@Composable
private fun LabSlider(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    display: (Float) -> String,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            BasicText(label, style = TextStyle(fontFamily = mono(), fontSize = 11.sp, color = Studio.Muted))
            Spacer(Modifier.weight(1f))
            BasicText(display(value), style = TextStyle(fontFamily = mono(), fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Studio.Paper))
        }
        var widthPx by remember { mutableFloatStateOf(1f) }
        fun set(x: Float) = onChange(min + (max - min) * (x / widthPx).coerceIn(0f, 1f))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(24.dp)
                .pointerInput(Unit) { detectTapGestures { set(it.x) } }
                .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> set(change.position.x) } }
        ) {
            widthPx = size.width
            val y = size.height / 2
            val f = ((value - min) / (max - min)).coerceIn(0f, 1f)
            drawLine(Studio.Line, Offset(0f, y), Offset(size.width, y), 4f, cap = StrokeCap.Round)
            drawLine(Studio.Accent, Offset(0f, y), Offset(size.width * f, y), 4f, cap = StrokeCap.Round)
            drawCircle(Studio.Paper, 8.dp.toPx(), Offset(size.width * f, y))
        }
    }
}
