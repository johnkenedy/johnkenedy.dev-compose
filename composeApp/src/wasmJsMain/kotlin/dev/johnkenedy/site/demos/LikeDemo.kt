package dev.johnkenedy.site.demos

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.johnkenedy.site.AppBar
import dev.johnkenedy.site.Pill
import dev.johnkenedy.site.Studio
import dev.johnkenedy.site.mono
import dev.johnkenedy.site.sans
import dev.johnkenedy.site.drawBubble
import dev.johnkenedy.site.Hearts
import dev.johnkenedy.site.LocalOnScreen
import dev.johnkenedy.site.drawEyes
import dev.johnkenedy.site.drawHeart
import dev.johnkenedy.site.drawMouth
import dev.johnkenedy.site.rememberBoil
import kotlinx.browser.document
import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.w3c.dom.events.Event
import org.w3c.dom.events.MouseEvent
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlin.time.TimeSource

private class Particle(
    var x: Float, var y: Float,
    var vx: Float, var vy: Float,
    var spin: Float, var angle: Float,
    val size: Float, var life: Float, val maxLife: Float,
    val heart: Boolean,
)

/** How the heart feels, set by how fast you tap. Each mood springs back differently. */
private enum class Mood(
    val label: String, val damping: Float, val stiffness: Float,
    val particles: Int, val speed: Float, val lid: Float, val eyes: Float, val breath: Int, val color: Color,
) {
    // muted, like the owl's ink: warm when it's happy, flushed when excited, dusty when tired
    Calm("calm", 0.55f, 300f, 16, 520f, 0f, 1f, 1700, Studio.Heart),
    Excited("excited", 0.36f, 560f, 30, 760f, 0f, 1.14f, 900, Color(0xFFCC7A36)),
    Tired("tired", 0.9f, 90f, 4, 260f, 0.5f, 0.94f, 2600, Color(0xFF6B5058)),
}

private const val STORE_KEY = "jk.like.count"
private fun loadLikes(): Int = try { localStorage.getItem(STORE_KEY)?.toIntOrNull() ?: 0 } catch (_: Throwable) { 0 }
private fun saveLikes(n: Int) { try { localStorage.setItem(STORE_KEY, n.toString()) } catch (_: Throwable) { } }

/**
 * A like button with opinions: its eyes follow you across the page, it breathes and blinks,
 * and how it springs back depends on how fast you tap. It remembers your likes in this browser.
 */
@Composable
fun LikeDemo(containerId: String) {
    val saved = remember { loadLikes() }
    var likes by remember { mutableIntStateOf(saved) }
    var tappedThisVisit by remember { mutableStateOf(false) }
    var mood by remember { mutableStateOf(Mood.Calm) }
    val clock = remember { TimeSource.Monotonic.markNow() }
    val taps = remember { ArrayDeque<Long>() }
    var lastTap by remember { mutableLongStateOf(-1L) }

    var pointer by remember { mutableStateOf<Offset?>(null) }
    var frame by remember { mutableLongStateOf(0L) }
    var canvasCenter by remember { mutableStateOf(Offset.Zero) }
    var heartSize by remember { mutableFloatStateOf(1f) }
    val particles = remember { mutableListOf<Particle>() }
    val squash = remember { Animatable(1f) }
    val pulse = remember { Animatable(0f) }
    val blink = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var boxOrigin by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current.density

    // Speech: one line at a time, typed out letter by letter while the mouth moves.
    var speech by remember { mutableStateOf<Speech?>(null) }
    var spoken by remember { mutableIntStateOf(0) }
    var typed by remember { mutableIntStateOf(0) }
    val bubble = remember { Animatable(0f) }
    fun say(text: String) { spoken++; speech = Speech(text, spoken) }
    LaunchedEffect(speech?.id) {
        val line = speech ?: return@LaunchedEffect
        typed = 0
        bubble.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 500f))
        for (i in 1..line.text.length) {
            typed = i
            delay(if (line.text[i - 1] in ".,!?") 150L else 38L)
        }
        delay(1700L + line.text.length * 25L)
        bubble.animateTo(0f, tween(220))
        speech = null
    }
    val talking = speech != null && typed < (speech?.text?.length ?: 0)

    val onScreenNow = remember { booleanArrayOf(true) }
    onScreenNow[0] = LocalOnScreen.current
    // The eyes follow the mouse anywhere on the page, not only over the phone.
    DisposableEffect(containerId, density) {
        val listener: (Event) -> Unit = listener@{ e ->
            if (!onScreenNow[0]) return@listener
            val me = e.unsafeCast<MouseEvent>()
            val rect = document.getElementById(containerId)?.getBoundingClientRect()
            if (rect != null) {
                pointer = Offset(
                    ((me.clientX - rect.left) * density).toFloat() - boxOrigin.x,
                    ((me.clientY - rect.top) * density).toFloat() - boxOrigin.y,
                )
            }
        }
        window.addEventListener("mousemove", listener)
        onDispose { window.removeEventListener("mousemove", listener) }
    }

    // It cools down by itself: excited fades back to calm, tired needs a few quiet seconds.
    LaunchedEffect(Unit) {
        while (true) {
            delay(250)
            val now = clock.elapsedNow().inWholeMilliseconds
            val quiet = if (lastTap < 0) Long.MAX_VALUE else now - lastTap
            mood = when {
                mood == Mood.Tired && quiet < 2600 -> Mood.Tired
                taps.count { now - it < 1200 } >= 3 -> Mood.Excited
                else -> Mood.Calm
            }
        }
    }

    // It speaks first: a hello, or a welcome back with the count it remembers.
    LaunchedEffect(Unit) {
        delay(1400)
        if (!tappedThisVisit) say(if (saved > 0) "You came back! $saved likes so far." else "Hi! Tap me.")
    }
    // Left alone for a while, it checks on you (once per quiet spell).
    LaunchedEffect(Unit) {
        var asked = false
        while (true) {
            delay(1000)
            val now = clock.elapsedNow().inWholeMilliseconds
            // a first visit gets 15 s to look around; after a tap, 12 s of quiet is enough
            val quiet = if (lastTap < 0) now - 3000 else now - lastTap
            if (quiet < 12000) asked = false
            else if (!asked && speech == null) { asked = true; say(if (lastTap < 0) "Still there? I don't bite." else "Still there?") }
        }
    }
    var lastMood by remember { mutableStateOf(Mood.Calm) }
    LaunchedEffect(mood) {
        when {
            mood == Mood.Excited && lastMood == Mood.Calm -> say("Faster! FASTER!")
            mood == Mood.Tired -> say("Okay... I need a minute.")
            mood == Mood.Calm && lastMood == Mood.Tired -> say("I'm back. Go easy on me.")
        }
        lastMood = mood
    }

    // A blink every few seconds, so it looks alive even when nobody taps it (only while the phone is on screen).
    val onScreen = LocalOnScreen.current
    LaunchedEffect(onScreen) {
        while (onScreen) {
            delay(2200L + Random.nextLong(2800))
            blink.animateTo(1f, tween(90, easing = FastOutSlowInEasing))
            blink.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
        }
    }

    val breath = if (onScreen) breathe(mood.breath) else 0.5f
    val lid by animateFloatAsState(mood.lid, tween(500, easing = FastOutSlowInEasing))
    // The mouth: follows the letters while it talks, gasps when pressed, grins when excited.
    val mouthTarget = when {
        talking -> speech!!.text[(typed - 1).coerceAtLeast(0)].let { ch ->
            when { ch.lowercaseChar() in "aeiou" -> 0.85f; ch == ' ' -> 0.1f; ch.isLetter() -> 0.4f; else -> 0.15f }
        }
        squash.value < 0.95f -> 0.75f
        mood == Mood.Excited -> 0.35f
        else -> 0f
    }
    val mouth by animateFloatAsState(mouthTarget, spring(dampingRatio = 0.7f, stiffness = 900f))
    val tint by animateColorAsState(mood.color, tween(700))
    val smile by animateFloatAsState(when (mood) { Mood.Excited -> 1.4f; Mood.Tired -> -0.4f; else -> 1f }, tween(400))
    val eyeScale by animateFloatAsState(mood.eyes, spring(dampingRatio = 0.6f, stiffness = 300f))

    // Lean toward the pointer, on a soft spring so it settles instead of snapping.
    val targetTilt = pointer?.let { ((it.x - canvasCenter.x) / (heartSize * 2.4f)).coerceIn(-1f, 1f) * 11f } ?: 0f
    val tilt by animateFloatAsState(targetTilt, spring(dampingRatio = 0.75f, stiffness = 120f))
    val look = pointer?.let { lookComponent(it, canvasCenter, heartSize) } ?: Offset.Zero
    val lookX by animateFloatAsState(look.x, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow))
    val lookY by animateFloatAsState(look.y, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow))

    // Physics loop: runs only while there are particles in the air.
    // Every tap bumps `bursts`, which restarts the loop. A true/false flag here could get stuck:
    // if the loop finished and a tap came before the next recomposition, the flag went
    // true -> false -> true unseen, the loop never restarted, and particles froze in the middle.
    var bursts by remember { mutableIntStateOf(0) }
    LaunchedEffect(bursts) {
        if (bursts == 0) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (particles.isNotEmpty()) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceAtMost(1f / 30f)
            last = now
            val it = particles.iterator()
            while (it.hasNext()) {
                val p = it.next()
                p.vy += 900f * dt
                p.vx *= 0.982f
                p.vy *= 0.982f
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.angle += p.spin * dt
                p.life -= dt
                if (p.life <= 0f) it.remove()
            }
            frame = now
        }
        frame = withFrameNanos { it } // one last redraw so nothing is left on screen
    }

    fun tap() {
        val now = clock.elapsedNow().inWholeMilliseconds
        taps.addLast(now)
        while (taps.isNotEmpty() && now - taps.first() > 5000) taps.removeFirst()
        lastTap = now
        if (mood != Mood.Tired && taps.size >= 14) { mood = Mood.Tired; taps.clear() }
        else if (mood != Mood.Tired && taps.count { now - it < 1200 } >= 3) mood = Mood.Excited
        val m = mood

        likes++
        Hearts.phoneTaps++
        val first = !tappedThisVisit
        tappedThisVisit = true
        saveLikes(likes)
        when {
            likes % 25 == 0 -> say("$likes likes! You're the best.")
            first -> say("Oh! That felt nice.")
            m == Mood.Calm && speech == null && likes % 4 == 0 -> say(calmLines[(likes / 4) % calmLines.size])
        }
        scope.launch {
            // Press in quickly, then let the mood's spring bring it back.
            squash.animateTo(0.82f, tween(80, easing = FastOutSlowInEasing))
            squash.animateTo(1f, spring(dampingRatio = m.damping, stiffness = m.stiffness))
        }
        scope.launch {
            pulse.snapTo(if (m == Mood.Tired) 0.35f else 1f)
            pulse.animateTo(0f, spring(dampingRatio = 1f, stiffness = 70f))
        }
        repeat(m.particles) {
            val a = (-PI / 2 + (Random.nextFloat() - 0.5f) * PI * 1.3f).toFloat()
            val speed = m.speed * (0.55f + Random.nextFloat() * 0.6f)
            val life = 0.9f + Random.nextFloat() * 0.6f
            particles += Particle(
                x = canvasCenter.x, y = canvasCenter.y - heartSize * 0.12f,
                vx = cos(a) * speed, vy = sin(a) * speed,
                spin = (Random.nextFloat() - 0.5f) * 8f, angle = 0f,
                size = 5f + Random.nextFloat() * 8f, life = life, maxLife = life,
                heart = Random.nextFloat() < 0.45f,
            )
        }
        bursts++
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 10.dp)) {
        AppBar("Like", "Micro-interaction")
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .onGloballyPositioned { boxOrigin = it.positionInRoot() }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent()
                            val pos = e.changes.firstOrNull()?.position
                            when (e.type) {
                                PointerEventType.Exit -> Unit
                                PointerEventType.Press -> {
                                    pointer = pos
                                    if (pos != null && hypot(pos.x - canvasCenter.x, pos.y - canvasCenter.y) < heartSize * 0.75f) tap()
                                }
                                else -> pointer = pos
                            }
                        }
                    }
                },
        ) {
            val measurer = rememberTextMeasurer()
            val boil = rememberBoil()
            val bubbleStyle = TextStyle(fontFamily = sans(), fontWeight = FontWeight.Medium, fontSize = 13.sp, color = Studio.Paper, textAlign = TextAlign.Start)
            Canvas(Modifier.fillMaxSize()) {
                @Suppress("UNUSED_EXPRESSION") frame // read so the canvas redraws every physics frame
                canvasCenter = Offset(size.width / 2, size.height * 0.6f)
                heartSize = min(size.width, size.height) * 0.5f

                // Light pooling under the heart; it flares on every like.
                // Squashed into an ellipse where it would reach an edge, so it fades out instead of being cut.
                val glowR = heartSize * (1.0f + pulse.value * 0.3f + breath * 0.04f)
                val roomY = min(canvasCenter.y, size.height - canvasCenter.y) * 0.98f
                val roomX = min(canvasCenter.x, size.width - canvasCenter.x) * 0.98f
                scale(min(1f, roomX / glowR), min(1f, roomY / glowR), pivot = canvasCenter) {
                    drawCircle(
                        Brush.radialGradient(
                            listOf(tint.copy(alpha = 0.22f + pulse.value * 0.2f), Color.Transparent),
                            center = canvasCenter, radius = glowR,
                        ),
                        radius = glowR, center = canvasCenter,
                    )
                }
                val b = 1f + (breath - 0.5f) * 0.03f
                translate(canvasCenter.x, canvasCenter.y) {
                    rotate(tilt, pivot = Offset.Zero) {
                        scale(b * (1f + (1f - squash.value) * 0.45f), b * squash.value, pivot = Offset(0f, heartSize * 0.42f)) {
                            drawHeart(heartSize, tint, boil)
                            drawEyes(heartSize, Offset(lookX, lookY), maxOf(lid, blink.value), eyeScale, boil, tint)
                            drawMouth(heartSize, mouth, smile)
                        }
                    }
                }
                for (p in particles) {
                    val t = (p.life / p.maxLife).coerceIn(0f, 1f)
                    val alpha = t * t * (3f - 2f * t) // smoothstep: fades out gently instead of popping
                    val grow = 0.6f + 0.4f * t
                    translate(p.x, p.y) {
                        rotate(p.angle * 57.3f, pivot = Offset.Zero) {
                            if (p.heart) drawHeart(p.size * 1.7f * grow, tint.copy(alpha = alpha))
                            else drawCircle(Studio.Paper.copy(alpha = alpha * 0.85f), p.size * 0.42f * grow, Offset.Zero)
                        }
                    }
                }
                speech?.let { line ->
                    if (bubble.value > 0.01f) drawBubble(measurer, line.text, typed, bubbleStyle, canvasCenter, heartSize, bubble.value)
                }
            }
        }

        // The spring that just ran, with the numbers of the current mood.
        CodeCard(mood)
        Spacer(Modifier.height(12.dp))

        // The count, rolling up like a real counter.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
            AnimatedContent(
                targetState = likes,
                transitionSpec = {
                    (slideInVertically(spring(dampingRatio = 0.8f, stiffness = 380f)) { it / 2 } + fadeIn(tween(160))) togetherWith
                        (slideOutVertically(spring(dampingRatio = 0.8f, stiffness = 380f)) { -it / 2 } + fadeOut(tween(120)))
                },
            ) { n ->
                BasicText(
                    "$n",
                    style = TextStyle(fontFamily = sans(), fontWeight = FontWeight.Bold, fontSize = 38.sp, color = Studio.Paper, letterSpacing = (-1).sp),
                )
            }
            Spacer(Modifier.width(8.dp))
            BasicText(
                if (likes == 1) "like" else "likes",
                Modifier.padding(bottom = 8.dp),
                style = TextStyle(fontFamily = sans(), fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Studio.Muted),
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val text = when {
                !tappedThisVisit -> "Tap the heart"
                else -> "Mood: ${mood.label}"
            }
            AnimatedContent(text, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }) { t ->
                Pill(t, dot = true, active = !tappedThisVisit || mood == Mood.Excited)
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun CodeCard(mood: Mood) {
    val damping by animateFloatAsState(mood.damping, tween(400, easing = LinearEasing))
    val stiffness by animateFloatAsState(mood.stiffness, tween(400, easing = LinearEasing))
    val code = buildAnnotatedString {
        withStyle(SpanStyle(color = Studio.Accent)) { append("// ${mood.label}\n") }
        withStyle(SpanStyle(color = Studio.Muted)) { append("squash.animateTo(1f, spring(\n  dampingRatio = ") }
        withStyle(SpanStyle(color = Studio.Paper)) { append(fmt2(damping) + "f") }
        withStyle(SpanStyle(color = Studio.Muted)) { append(",\n  stiffness = ") }
        withStyle(SpanStyle(color = Studio.Paper)) { append("${stiffness.roundToInt()}f") }
        withStyle(SpanStyle(color = Studio.Muted)) { append("))") }
    }
    Box(
        Modifier.fillMaxWidth()
            .background(Color.White.copy(alpha = 0.03f), RoundedCornerShape(12.dp))
            .border(1.dp, Studio.Line, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        BasicText(code, style = TextStyle(fontFamily = mono(), fontSize = 10.5.sp, lineHeight = 15.sp))
    }
}

/** "%.2f" for Wasm, where String.format isn't available. */
private fun fmt2(v: Float): String {
    val n = (v * 100).roundToInt()
    return "${n / 100}.${(n % 100).toString().padStart(2, '0')}"
}

/** Where the pupils should sit, as a fraction of their travel, given the pointer. */
private fun lookComponent(pointer: Offset, center: Offset, heartSize: Float): Offset {
    val dx = pointer.x - center.x
    val dy = pointer.y - (center.y - heartSize * 0.05f)
    val dist = hypot(dx, dy)
    if (dist < 1f) return Offset.Zero
    val reach = (dist / (heartSize * 1.2f)).coerceAtMost(1f)
    val a = atan2(dy, dx)
    return Offset(cos(a) * reach, sin(a) * reach)
}



private class Speech(val text: String, val id: Int)

private val calmLines = listOf("Again!", "That tickles.", "More, please.", "You're good at this.")

/** The slow in-and-out of its breath, one period long each way. */
@Composable
private fun breathe(period: Int): Float {
    val breathing = rememberInfiniteTransition()
    val breath by breathing.animateFloat(0f, 1f, infiniteRepeatable(tween(period, easing = FastOutSlowInEasing), RepeatMode.Reverse))
    return breath
}
