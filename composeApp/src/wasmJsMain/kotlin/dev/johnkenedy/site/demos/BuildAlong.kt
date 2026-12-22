package dev.johnkenedy.site.demos

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.johnkenedy.site.Studio
import dev.johnkenedy.site.drawEyes
import dev.johnkenedy.site.drawHeart
import dev.johnkenedy.site.drawMouth
import dev.johnkenedy.site.rememberBoil
import dev.johnkenedy.site.mono
import dev.johnkenedy.site.sans
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun pageStep(): Int = js("(window.jkStep|0)")

/**
 * The course page's "build along" phone. The page shows the code of a step; this phone runs that exact code.
 * The page sets window.jkStep (0..4); the phone follows it.
 */
@Composable
fun BuildAlong() {
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) { step = pageStep().coerceIn(0, 4); delay(80) }
    }
    val titles = listOf("Hello", "Layout", "State", "Animation", "The heart")
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
        BasicText("Step ${step + 1} of 5", style = TextStyle(fontFamily = mono(), fontSize = 11.sp, color = Studio.Accent))
        AnimatedContent(step, transitionSpec = {
            (fadeIn(tween(260)) + slideInVertically { it / 6 }) togetherWith fadeOut(tween(160))
        }) { s ->
            BasicText(titles[s], style = TextStyle(fontFamily = sans(), fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Studio.Paper))
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
            AnimatedContent(step, transitionSpec = {
                (fadeIn(tween(320, 120)) + scaleIn(spring(0.7f, 300f), initialScale = 0.92f)) togetherWith
                    (fadeOut(tween(140)) + slideOutVertically { -it / 10 })
            }) { s ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    when (s) {
                        0 -> StepHello()
                        1 -> StepLayout()
                        2 -> StepState()
                        3 -> StepAnimation()
                        else -> StepHeart()
                    }
                }
            }
        }
    }
}

private val titleStyle @Composable get() = TextStyle(fontFamily = sans(), fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Studio.Paper, textAlign = TextAlign.Center)
private val bodyStyle @Composable get() = TextStyle(fontFamily = sans(), fontSize = 15.sp, color = Studio.Muted, textAlign = TextAlign.Center)

@Composable private fun StepHello() {
    BasicText("Hello, Compose!", style = titleStyle)
}

/** A pill button made from scratch: Box + shape + pointer input, squashing on press. */
@Composable
private fun PillButton(label: String, filled: Boolean = true, onTap: () -> Unit = {}) {
    var pressed by remember { mutableStateOf(false) }
    val k by animateFloatAsState(if (pressed) 0.92f else 1f, spring(0.45f, 600f))
    Box(
        Modifier
            .graphicsLayer { scaleX = k; scaleY = k }
            .background(if (filled) Studio.Accent else Color.Transparent, RoundedCornerShape(50))
            .border(1.dp, if (filled) Studio.Accent else Studio.Line, RoundedCornerShape(50))
            .pointerInput(Unit) {
                detectTapGestures(onPress = { pressed = true; tryAwaitRelease(); pressed = false }, onTap = { onTap() })
            }
            .padding(horizontal = 22.dp, vertical = 11.dp)
    ) { BasicText(label, style = TextStyle(fontFamily = sans(), fontWeight = FontWeight.Medium, fontSize = 15.sp, color = Studio.Paper)) }
}

@Composable private fun StepLayout() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BasicText("Hello, Compose!", style = titleStyle)
        BasicText("A Column stacks things.", style = bodyStyle)
        PillButton("Tap me")
    }
}

@Composable private fun StepState() {
    var count by remember { mutableIntStateOf(0) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AnimatedContent(count, transitionSpec = {
            (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
        }) { c -> BasicText("$c", style = TextStyle(fontFamily = sans(), fontWeight = FontWeight.Bold, fontSize = 64.sp, color = Studio.Paper)) }
        BasicText(if (count == 1) "tap so far" else "taps so far", style = bodyStyle)
        PillButton("Tap me") { count++ }
    }
}

@Composable private fun StepAnimation() {
    var count by remember { mutableIntStateOf(0) }
    val bump = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val boil = rememberBoil()
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Canvas(Modifier.size(110.dp).graphicsLayer { scaleX = bump.value; scaleY = bump.value }) {
            drawCircle(Brush.radialGradient(listOf(Studio.Accent.copy(alpha = 0.35f), Color.Transparent)), size.minDimension * 0.7f)
            translate(size.width / 2, size.height / 2) { drawHeart(size.minDimension * 0.7f, Studio.Heart, boil) }
        }
        BasicText("$count", style = TextStyle(fontFamily = sans(), fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Studio.Paper))
        PillButton("Like") {
            count++
            scope.launch { bump.snapTo(0.82f); bump.animateTo(1f, spring(Spring.DampingRatioHighBouncy, 420f)) }
        }
    }
}

/** The final step: the heart from the home page, eyes and all. */
@Composable private fun StepHeart() {
    var count by remember { mutableIntStateOf(0) }
    val squash = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    var mouth by remember { mutableStateOf(0f) }
    val boil = rememberBoil()
    LaunchedEffect(count) { if (count > 0) { mouth = 0.8f; delay(380); mouth = 0f } }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(
            Modifier.size(170.dp).pointerInput(Unit) {
                detectTapGestures {
                    count++
                    scope.launch { squash.snapTo(0.78f); squash.animateTo(1f, spring(0.4f, 500f)) }
                }
            }
        ) {
            val s = size.minDimension * 0.62f
            drawCircle(Brush.radialGradient(listOf(Studio.Accent.copy(alpha = 0.32f), Color.Transparent)), size.minDimension * 0.55f)
            translate(size.width / 2, size.height / 2) {
                scale(1f + (1f - squash.value) * 0.45f, squash.value, pivot = Offset(0f, s * 0.42f)) {
                    drawHeart(s, Studio.Heart, boil)
                    drawEyes(s, Offset(0f, -0.3f), 0f, 1f, boil)
                    drawMouth(s, mouth, 1f)
                }
            }
        }
        BasicText("$count likes", style = TextStyle(fontFamily = sans(), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Studio.Paper))
        BasicText("Tap the heart. You built this.", style = bodyStyle)
    }
}
