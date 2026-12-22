package dev.johnkenedy.site

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import kotlinx.browser.document
import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlinx.coroutines.delay
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement
import org.w3c.dom.events.Event
import org.w3c.dom.events.MouseEvent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random
import kotlin.time.TimeSource

/** Things the rest of the page tells the companion about. */
object Hearts {
    var phoneTaps by mutableIntStateOf(0)
}

// The companion's canvas box is 300 x 300; Jowl himself is the #jowl element the loop moves alongside it.
private const val BOX_W = 300.0

private class Line(val text: String, val id: Int, val sticky: Boolean)

/** True when Jowl centred at (x, y) would not sit on any text, link or button. */
private fun clearOfText(x: Double, y: Double): Boolean = js("""(() => {
  const words = /^(P|H1|H2|H3|H4|LI|SPAN|A|BUTTON|CODE|SMALL|B|I|EM|STRONG|LABEL|SUMMARY|INPUT|TEXTAREA|PRE|CANVAS|SVG|PATH)$/;
  for (const [dx, dy] of [[0, 0], [-34, -28], [34, -28], [-34, 22], [34, 22], [0, 34], [0, -38]]) {
    const el = document.elementFromPoint(x + dx, y + dy);
    if (el && words.test(el.tagName.toUpperCase()) && !el.closest('#buddy')) return false;
  }
  return true;
})()""")

/** A place to sit, tied to something on the page; spot() is where his centre goes right now (viewport px). */
private class Perch(val el: Element, val kind: String) {
    fun spot(): Pair<Double, Double>? {
        val r = el.getBoundingClientRect()
        if (r.width == 0.0 && r.height == 0.0) return null
        return when (kind) {
            "corner" -> r.right - 36.0 to r.top - 20.0                                  // sitting on a card's top corner
            else -> r.right + 58.0 to r.top + r.height * 0.5
        }
    }
}

/** Cards and the BriefBook note visible now; he lands on their top corners, never in mid-air. */
private fun perchesOnScreen(): List<Perch> {
    val out = mutableListOf<Perch>()
    val nodes = document.querySelectorAll(".card, [data-perch]")
    val vh = window.innerHeight.toDouble()
    for (i in 0 until nodes.length) {
        val e = nodes.item(i)?.unsafeCast<Element>() ?: continue
        val r = e.getBoundingClientRect()
        if (r.bottom < 0 || r.top > vh) continue
        out += Perch(e, e.getAttribute("data-perch") ?: "corner")
    }
    return out
}
private class Sample(val t: Long, val x: Double, val y: Double)

private fun selectionLength(): Int = js("(window.getSelection() ? window.getSelection().toString().length : 0)")
private fun pageHidden(): Boolean = js("document.hidden")
private fun jowlReady(): Boolean = js("window.jkJowlReady === true")

// how hard the page is being scrolled, so the owl flaps along with it; fades out once scrolling stops
private var scrollBeat = 0.0
private var scrollBeatAt = 0L
private fun hourNow(): Int = js("new Date().getHours()")

private val Greetings = setOf("visit", "night", "morning", "back", "linkedin", "leave-right", "cousin")

/** What the companion says. Pools give it a few ways to say the same thing, so repeats don't sound canned. */
private object Says {
    val fast = listOf("Slow down. I'm watching.", "That was fast. Suspiciously fast.", "Speedrunning a portfolio? Bold.", "I can't read that fast. Nobody can.", "60 frames per second. Not 600.")
    val shake = listOf("Shaking me won't help.", "I'm an owl, not a snow globe.", "Done? I'll wait.", "Earthquake? No. Just you.", "Feathers everywhere now. Thanks.")
    val circle = listOf("Round and round. Very mature.", "Circles. Really.", "The room is spinning. You did this.", "Hypnotized... must... hire... John.", "Again? I just stopped spinning.")
    val poke = listOf("Personal space.", "That's my good side.", "Boop. Noted.", "I bite. Gently.", "Careful. Reading glasses.")
    val wake = listOf("I wasn't asleep. I was reading.", "I'm up. I saw everything.", "Back? Good. I kept your place.", "Five more pages...", "I was compiling. In my head.")
    val scroll = listOf("Wheee! Fine, that was fun.", "Slow down. I'm reading too.", "You skipped three paragraphs.", "Scroll speed: concerning.")
    val room = listOf("Fine. I'll move.", "Your turn.", "I'll watch from over here.", "Don't mind me.", "Reading? I'll give you room.")
    val click = listOf("What was that for?", "Missed.", "That's not a button. Trust me.", "Clicking the void. Respect.")
}

/**
 * Jowl, loose on the page. He follows the cursor like a pet (only once you wander far enough),
 * looks at it, leans into its own motion, and reacts: to where you are on the page, to what you point at,
 * to how you move (too fast, shaking, circling, standing still), to scrolling, copying, resizing,
 * leaving the tab and coming back, and to heading for the top edge to leave. On touch screens it waits in the corner.
 */
@Composable
fun Buddy(containerId: String) {
    // The bubble is real HTML: this Compose version paints its web canvas opaque, so the canvas only holds
    // black, blended away with mix-blend-mode: lighten; Jowl himself is the #jowl drawings moved from here.
    val sayEl = remember { document.getElementById("$containerId-say")?.unsafeCast<HTMLElement>() }
    val jowl = remember { document.getElementById("jowl")?.unsafeCast<HTMLElement>() }
    val frames = remember {
        val m = mutableMapOf<String, HTMLElement>()
        val imgs = jowl?.querySelectorAll("img[data-f]")
        if (imgs != null) for (i in 0 until imgs.length) {
            val e = imgs.item(i)?.unsafeCast<HTMLElement>() ?: continue
            m[e.getAttribute("data-f") ?: continue] = e
        }
        m
    }
    val shownFrame = remember { arrayOf("idle") }          // the drawing the page starts with
    val shownEl = remember { sayEl?.querySelector(".shown")?.unsafeCast<HTMLElement>() }
    val restEl = remember { sayEl?.querySelector(".rest")?.unsafeCast<HTMLElement>() }
    val touch = remember { window.matchMedia("(hover: none)").matches }
    val still = remember { window.matchMedia("(prefers-reduced-motion: reduce)").matches }
    val clock = remember { TimeSource.Monotonic.markNow() }
    fun now() = clock.elapsedNow().inWholeMilliseconds

    // where things are, in viewport pixels
    var mouseX by remember { mutableStateOf(-1.0) }
    var mouseY by remember { mutableStateOf(-1.0) }
    var lastActive by remember { mutableLongStateOf(0L) }
    var posX by remember { mutableStateOf(window.innerWidth - 62.0) }
    var posY by remember { mutableStateOf(window.innerHeight - 62.0) }
    var velX by remember { mutableStateOf(0.0) }
    var velY by remember { mutableStateOf(0.0) }
    var targetX by remember { mutableStateOf(posX) }
    var targetY by remember { mutableStateOf(posY) }
    var overPhone by remember { mutableStateOf<Element?>(null) }   // a phone under the cursor: step aside
    var overControl by remember { mutableStateOf<Element?>(null) } // a button or link under the cursor: never cover it
    var perch by remember { mutableIntStateOf(0) }                 // corner fallback (0 = bottom right, 1 = bottom left)
    var anchor by remember { mutableStateOf<Perch?>(null) }        // the title, card or button it is sitting by
    var anchoredAt by remember { mutableLongStateOf(0L) }
    var stayFor by remember { mutableLongStateOf(10_000L) }
    var lastHop by remember { mutableLongStateOf(-10_000L) }
    var scrolledAt by remember { mutableLongStateOf(-10_000L) }
    var cornerBusy by remember { mutableStateOf(false) }
    var cornerCheckedAt by remember { mutableLongStateOf(-1_000L) }
    var bubbleCheckedAt by remember { mutableLongStateOf(-1_000L) }
    var bubbleAside by remember { mutableStateOf(false) }
    var bubbleSpot by remember { mutableIntStateOf(0) }
    val hop = remember { Animatable(0f) }
    val appear = remember { Animatable(0f) }

    // moods that come and go
    var leavingUntil by remember { mutableLongStateOf(0L) }
    var dizzyUntil by remember { mutableLongStateOf(0L) }
    // Spinning: each circle you draw adds a full turn, and a spring carries him there
    var spinTarget by remember { mutableStateOf(0.0) }
    var spinAngle by remember { mutableStateOf(0.0) }
    var spinVel by remember { mutableStateOf(0.0) }
    var wobbleUntil by remember { mutableLongStateOf(0L) }
    var asleep by remember { mutableStateOf(false) }
    var hiddenAt by remember { mutableLongStateOf(-1L) }
    var waveUntil by remember { mutableLongStateOf(0L) }
    val samples = remember { ArrayDeque<Sample>() }

    // ---------------------------------------------------------------- speech
    var line by remember { mutableStateOf<Line?>(null) }
    var lines by remember { mutableIntStateOf(0) }
    var typed by remember { mutableIntStateOf(0) }
    val bubble = remember { Animatable(0f) }
    var lastSpoke by remember { mutableLongStateOf(-10_000L) }
    val said = remember { mutableSetOf<String>() }
    val lastAt = remember { mutableMapOf<String, Long>() }
    val turn = remember { mutableMapOf<String, Int>() }

    fun speak(text: String, sticky: Boolean = false) { lines++; line = Line(text, lines, sticky); lastSpoke = now() }
    /** Once per visit. Waits its turn unless forced. */
    fun say(key: String, vararg texts: String, force: Boolean = false) {
        if (key in said) return
        if (!force && (line != null || now() - lastSpoke < 4000)) return
        said += key; speak(texts.random())
        if (key in Greetings) waveUntil = now() + 1800
    }
    /** Repeatable reactions: a cooldown per kind, and the next line of the pool each time. */
    fun react(key: String, pool: List<String>, cooldown: Long = 20_000) {
        if (now() - (lastAt[key] ?: -1_000_000L) < cooldown) return
        lastAt[key] = now()
        val i = turn[key] ?: 0; turn[key] = i + 1
        speak(pool[i % pool.size])
    }
    LaunchedEffect(line?.id) {
        val l = line ?: return@LaunchedEffect
        typed = 0
        hop.snapTo(0f); hop.animateTo(1f, tween(140)); hop.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 400f))
        bubble.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 500f))
        for (i in 1..l.text.length) { typed = i; delay(if (l.text[i - 1] in ".,!?") 150L else 36L) }
        if (l.sticky) return@LaunchedEffect          // stays up until something replaces it
        delay(if (touch || window.innerWidth <= 860) 1400L + l.text.length * 22L else 2200L + l.text.length * 30L)
        bubble.animateTo(0f, tween(220))
        line = null
    }
    LaunchedEffect(line?.id, typed) {
        val text = line?.text ?: return@LaunchedEffect
        shownEl?.textContent = text.take(typed)
        restEl?.textContent = text.drop(typed)
    }
    val talking = line != null && typed < (line?.text?.length ?: 0)

    fun wakeUp() {
        if (!asleep) return
        asleep = false
        line = null
        react("wake", Says.wake, 0)
        waveUntil = now() + 1800
    }

    // ---------------------------------------------------------------- how the cursor moves
    fun readGestures() {
        val t = now()
        while (samples.isNotEmpty() && t - samples.first().t > 2500) samples.removeFirst()
        if (samples.size < 6) return
        // too fast: average speed over the last 400 ms
        val recent = samples.filter { t - it.t < 400 }
        if (recent.size >= 4) {
            var d = 0.0
            for (i in 1 until recent.size) d += hypot(recent[i].x - recent[i - 1].x, recent[i].y - recent[i - 1].y)
            val dt = (recent.last().t - recent.first().t).coerceAtLeast(1)
            if (d / dt * 1000 > 2600) {
                dizzyUntil = t + 1500; react("fast", Says.fast); samples.clear(); return
            }
        }
        // shaking: the horizontal direction flips back and forth
        var flips = 0; var lastSign = 0.0; var acc = 0.0
        for (i in 1 until samples.size) {
            if (t - samples[i].t > 1100) continue
            acc += samples[i].x - samples[i - 1].x
            if (abs(acc) > 18) {
                val sgn = sign(acc)
                if (lastSign != 0.0 && sgn != lastSign) flips++
                lastSign = sgn; acc = 0.0
            }
        }
        if (flips >= 6) { wobbleUntil = t + 1600; react("shake", Says.shake); samples.clear(); return }
        // circling: the angle around the middle of the path keeps turning the same way
        val cx = samples.sumOf { it.x } / samples.size; val cy = samples.sumOf { it.y } / samples.size
        val radius = samples.sumOf { hypot(it.x - cx, it.y - cy) } / samples.size
        if (radius > 35) {
            var turned = 0.0
            for (i in 1 until samples.size) {
                var da = atan2(samples[i].y - cy, samples[i].x - cx) - atan2(samples[i - 1].y - cy, samples[i - 1].x - cx)
                while (da > PI) da -= 2 * PI
                while (da < -PI) da += 2 * PI
                turned += da
            }
            if (abs(turned) > 2 * PI * 1.1) {          // a bit more than one full turn
                if (abs(spinTarget - spinAngle) < 400) spinTarget += 360 * sign(turned)
                dizzyUntil = t + 2200; react("circle", Says.circle); samples.clear()
            }
        }
    }

    // ---------------------------------------------------------------- page events
    DisposableEffect(Unit) {
        var lastScrollY = window.scrollY; var lastScrollT = now()
        val move: (Event) -> Unit = { e ->
            val me = e.unsafeCast<MouseEvent>()
            mouseX = me.clientX.toDouble(); mouseY = me.clientY.toDouble()
            lastActive = now(); leavingUntil = 0L       // still on the page: not leaving after all
            wakeUp()
            samples.addLast(Sample(now(), mouseX, mouseY)); readGestures()
            val t = me.target?.unsafeCast<Element>()
            overPhone = t?.closest(".device")
            overControl = if (overPhone == null) t?.closest("a, button, summary, .btn, .tapbox, .seg, .tabs") else null
            val hover = t?.closest("[data-hover-say]")
            when {
                hover != null -> {
                    val texts = (hover.getAttribute("data-hover-say") ?: "").split("|")
                    say("hover:" + texts.first(), *texts.toTypedArray())
                }
                t?.closest(".device")?.querySelector("#phone-like") != null -> say("phone-like", "Tap the heart. It's been waiting.", "Go on, like it. I won't be jealous. Much.")
                t?.closest(".device")?.querySelector("#phone-spring") != null -> say("phone-spring", "Drag the sliders. Springs are fun.", "Bouncy. I respect that.")
                t?.closest(".device")?.querySelector("#phone-week1") != null -> say("phone-week1", "This one ships with video 1.", "Under construction. Like me, honestly.")
                t?.closest("a[href*='linkedin']") != null -> say("linkedin", "Go on, say hi.", "Connect. He doesn't bite. I might.", "He reads every message there.")
                t?.closest("a[href*='github']") != null -> say("github", "The code lives there.", "Stars are free. Just saying.", "My source is in there. Don't judge.")
                t?.closest("a[href*='youtube']") != null -> say("youtube", "I'm in every video, you know.", "Subscribe. I do the explaining.")
                t?.closest(".btn") != null -> say("work", "Good choice.", "Ooh, that one.", "Yes! Click it!")
            }
        }
        // Leaving: only when the cursor really exits the window through the top edge.
        // Moving to the header (the icons up there) keeps it calm.
        val out: (Event) -> Unit = { e ->
            val me = e.unsafeCast<MouseEvent>()
            if (me.relatedTarget == null && me.clientY <= 3) {
                leavingUntil = now() + 4000
                if (me.clientX < window.innerWidth * 0.6) say("leave", "Leaving? The code is on GitHub.", "You didn't tap a phone yet. I noticed.", "Go. I'll be here. Watching.", force = true)
                else say("leave-right", "Closing the tab? LinkedIn first.", "Before you go: LinkedIn. I'll know if you don't.", "Fine. Bye. I'll remember this.", force = true)
            }
        }
        val scroll: (Event) -> Unit = { _ ->
            val t = now(); val y = window.scrollY
            val speed = abs(y - lastScrollY) / (t - lastScrollT).coerceAtLeast(1) * 1000
            lastScrollY = y; lastScrollT = t; lastActive = t; scrolledAt = t
            scrollBeat = min(1.0, speed / 400.0); scrollBeatAt = t
            wakeUp()
            if (speed > 4500) react("scroll", Says.scroll, 30_000)
        }
        val click: (Event) -> Unit = { e ->
            val t = e.target?.unsafeCast<Element>()
            if (t?.closest("a, button, .device, input") == null && Random.nextFloat() < 0.35f) {
                react("click", Says.click, 25_000)
            }
        }
        val select: (Event) -> Unit = { _ -> if (selectionLength() > 12) say("copy", "Copying? It's all on GitHub anyway.", "Ctrl+C. I saw that. It's open source, go ahead.") }
        val resize: (Event) -> Unit = { _ -> wobbleUntil = now() + 900; say("resize", "Stretchy.", "The walls are moving.", "Responsive. Like me.") }
        val visibility: (Event) -> Unit = { _ ->
            if (pageHidden()) hiddenAt = now()
            else if (hiddenAt > 0 && now() - hiddenAt > 3000) { say("back", "You're back. I counted the seconds.", "Missed you. Don't tell anyone.", "Welcome back. Nothing broke. Probably.", force = true) }
        }
        window.addEventListener("mousemove", move)
        document.addEventListener("mouseout", out)
        window.addEventListener("scroll", scroll)
        window.addEventListener("click", click)
        document.addEventListener("selectionchange", select)
        window.addEventListener("resize", resize)
        document.addEventListener("visibilitychange", visibility)
        onDispose {
            window.removeEventListener("mousemove", move); document.removeEventListener("mouseout", out)
            window.removeEventListener("scroll", scroll); window.removeEventListener("click", click)
            document.removeEventListener("selectionchange", select); window.removeEventListener("resize", resize)
            document.removeEventListener("visibilitychange", visibility)
        }
    }

    // ---------------------------------------------------------------- the page around it
    LaunchedEffect(Unit) {
        if (still) appear.animateTo(1f, tween(600, delayMillis = 900, easing = FastOutSlowInEasing))
        else {
            // he flies in from off screen, on the side of the corner he's heading for, and lands;
            // first his drawings must be ready (see drawn.js), or Chrome can show two of him at once
            delay(900)
            var waited = 0
            while ((!jowlReady() || now() - scrolledAt < 600) && waited < 4000) { delay(100); waited += 100 }
            posX = if (perch == 0) window.innerWidth + 140.0 else -140.0
            posY = window.innerHeight * 0.3
            velX = 0.0; velY = 0.0
            appear.snapTo(1f)
        }
        // a hello that depends on you: how many times you came, and what time it is
        val visits = try { (localStorage.getItem("jk.buddy.visits")?.toIntOrNull() ?: 0) + 1 } catch (_: Throwable) { 1 }
        try { localStorage.setItem("jk.buddy.visits", visits.toString()) } catch (_: Throwable) { }
        delay(1200)
        val hour = hourNow()
        when {
            visits >= 2 -> { say("visit", "Visit number $visits. I keep count.", force = true) }
            hour < 6 || hour >= 23 -> say("night", "Up late? Me too. Owl hours.", "Coding at this hour? Respect.", force = true)
            hour in 6..9 -> say("morning", "Morning. Coffee first, then Compose.", force = true)
        }
        delay(600)
        val sections = listOf(
            ".hero" to listOf("Psst. That note is my app. Tap it.", "The phones are real Compose. Touch one."),
            "#work" to listOf("Every video adds a phone here.", "One phone per video. I check."),
            ".how" to listOf("My brain is Kotlin. My face is hand-drawn.", "I run on Compose. My feathers don't."),
            "#contact" to listOf("LinkedIn is the fastest way to reach him.", "You made it to the end. LinkedIn is right there."),
        )
        var idleAsked = false
        while (true) {
            val h = window.innerHeight
            // the built-in lines are the home page's; a page that tags its own sections speaks only those
            if (document.querySelector("[data-say]") == null) sections.lastOrNull { (sel, _) ->
                val r = document.querySelector(sel)?.getBoundingClientRect()
                r != null && r.top < h * 0.55
            }?.let { (sel, texts) -> say(sel, *texts.toTypedArray()) }
            // other pages tag their sections: <section data-say="line one|line two">
            val tagged = document.querySelectorAll("[data-say]")
            var current: Element? = null
            for (i in 0 until tagged.length) {
                val e = tagged.item(i)?.unsafeCast<Element>() ?: continue
                if (e.getBoundingClientRect().top < h * 0.55) current = e
            }
            current?.let { e ->
                val texts = (e.getAttribute("data-say") ?: "").split("|")
                say("sec:" + texts.first(), *texts.toTypedArray())
            }
            val quiet = now() - lastActive
            if (!touch && lastActive > 0) {
                if (quiet > 12_000 && !idleAsked) { idleAsked = true; say("idle", "Still reading? Take your time.", "Need a break? I'll guard the page.", "I'll wait. Owls are good at waiting.", force = line == null) }
                if (quiet > 30_000 && !asleep) { asleep = true; speak(listOf("Zzz...", "Zzz... one more chapter...", "Zzz... mmm, coroutines...").random(), sticky = true) }
            }
            if (quiet < 2000) idleAsked = false
            delay(400)
        }
    }

    // The tap on the phone's heart reaches here too.
    LaunchedEffect(Hearts.phoneTaps) {
        when (Hearts.phoneTaps) {
            1 -> say("cousin", "A like. The heart is pleased.", force = true)
            10 -> say("ten", "Ten likes. The heart is getting famous.", force = true)
            30 -> { say("jealous", "Thirty likes for a heart. I'm not jealous. Hoo.", force = true) }
            100 -> { say("hundred", "One hundred. Fine. I'm a little jealous.", force = true) }
        }
    }

    var blink by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val b = Animatable(0f)
        while (true) {
            delay(2400L + Random.nextLong(2800))
            b.animateTo(1f, tween(90)) { blink = value }
            b.animateTo(0f, tween(150)) { blink = value }
        }
    }

    // ---------------------------------------------------------------- drawing
    // Jowl is a set of drawings (one per pose and in-between), swapped like flip-book pages, on the #jowl element;
    // Compose paints nothing. Only what changed is written to the page.
    val lastTransform = remember { arrayOf("", "") }
    fun paint(t: Long, box: Double) {
        val ms = now()
        val secs = t / 1e9
        val s = (box * 0.24).toFloat()
        val leaving = ms < leavingUntil
        val dizzy = ms < dizzyUntil
        val speed = hypot(velX, velY)
        var tilt = (velX * 0.015).coerceIn(-8.0, 8.0).toFloat()
        // a small lean into the motion, plus the spin when you draw circles at him
        tilt += (spinAngle % 360).toFloat()
        val stretch = (speed / 2500.0).coerceAtMost(0.12).toFloat()
        val bob = if (asleep) sin(secs * 1.2).toFloat() * s * 0.04f else sin(secs * 1.8).toFloat() * s * 0.012f
        val ch = line?.let { l -> if (talking && !l.sticky) l.text[(typed - 1).coerceAtLeast(0)] else null }
        val lid = if (asleep) 1f else blink
        // Jowl is a set of drawings (one per pose and in-between), swapped like flip-book pages;
        // the motion around them (hop, bob, lean, stretch) is done here.
        val flap = max(if (speed > 140) min(1.0, speed / 500.0) else 0.0, scrollBeat * (1.0 - (ms - scrollBeatAt) / 500.0).coerceIn(0.0, 1.0))
        val pose = when {
            asleep -> "sleep"
            flap > 0.3 -> listOf("fly-up", "fly-mid", "fly-down", "fly-mid")[((secs * 12).toInt()) % 4]
            dizzy || leaving || ms < wobbleUntil || abs(spinTarget - spinAngle) > 5 -> "surprised"
            ms < waveUntil -> if (((secs * 5).toInt()) % 2 == 0) "wave" else "wave2"
            ch != null -> if (((secs * 7).toInt()) % 2 == 0) "talk" else "talk-shut"
            line != null -> "talk-shut"
            anchor?.el?.matches(".note-play") == true -> "point"
            lid > 0.75f -> "blink2"
            lid > 0.25f -> "blink1"
            else -> "idle"
        }
        if (pose != shownFrame[0]) {
            frames[shownFrame[0]]?.classList?.remove("on")
            frames[pose]?.classList?.add("on")
            shownFrame[0] = pose
        }
        jowl?.let { j ->
            val jw = j.offsetWidth.toDouble(); val jh = j.offsetHeight.toDouble()
            // standing on something: still, the way a bird on a branch is; the bob and hop are for the air
            val perched = anchor != null && speed < 40
            val lift = if (perched) 0.0 else (bob - hop.value * s * 0.12f).toDouble()
            // facing the middle of the page, so a raised or pointing wing never points off screen
            val flip = if (posX > window.innerWidth / 2.0) -1 else 1
            val tf = "translate(${(posX - jw / 2).toInt()}px, ${(posY - jh * 0.46 + lift).toInt()}px) rotate(${(tilt * 10).toInt() / 10.0}deg) scale(${((flip * (1f - stretch * 0.5f)) * 100).toInt() / 100.0}, ${((1f + stretch) * 100).toInt() / 100.0})"
            if (tf != lastTransform[0]) { j.style.transform = tf; lastTransform[0] = tf }
            val op = appear.value.toString()
            if (op != lastTransform[1]) { j.style.opacity = op; lastTransform[1] = op }
        }
    }

    // ---------------------------------------------------------------- motion
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            val t = withFrameNanos { it }
            val dt = ((t - last) / 1e9).coerceIn(0.0, 1.0 / 30); last = t
            val ms = now()
            val vw = window.innerWidth.toDouble(); val vh = window.innerHeight.toDouble()
            // He never sits on the text: he perches on the corner of a card or the BriefBook note, and falls back to a
            // bottom corner. He stays a while, hops away when the cursor comes close, flies along while the page
            // scrolls, and only picks a new spot once the scrolling stops.
            val scrolling = ms - scrolledAt < 350
            // Phones and narrow windows: a smaller Jowl, always in view in his corner.
            val compact = touch || vw <= 860
            // His drawings reach 118 px either side of his centre with the wings open (77 px when compact), 84 px above
            // and 94 px below it (61 compact): every spot keeps all of that on screen, with a margin.
            val sideRoom = if (compact) 92.0 else 146.0
            val lowRoom = if (compact) 74.0 else 112.0
            val corners = listOf(vw - sideRoom to vh - lowRoom, sideRoom to vh - lowRoom)
            fun fits(x: Double, y: Double) = x in sideRoom..(vw - sideRoom) && y in 130.0..(vh - lowRoom)
            fun nearCursor(x: Double, y: Double) = mouseX >= 0 && hypot(mouseX - x, mouseY - y) < 110
            val here = anchor?.spot()
            val valid = here != null && fits(here.first, here.second)
            val crowded = here?.let { nearCursor(it.first, it.second) } ?: nearCursor(corners[perch].first, corners[perch].second)
            val bored = ms - anchoredAt > stayFor
            if (!touch && !still && !asleep && !scrolling && ms - lastHop > 4000 && (crowded || bored || (anchor != null && !valid) || (anchor == null && ms - anchoredAt > 6000))) {
                val options = perchesOnScreen().map { it to it.spot() }
                    .filter { (p, xy) -> xy != null && fits(xy.first, xy.second) && !nearCursor(xy.first, xy.second) && p.el != anchor?.el && clearOfText(xy.first, xy.second) }
                val pick = options.maxByOrNull { (_, xy) -> -abs(xy!!.second - vh * 0.45) / vh + Random.nextDouble() * 0.6 }
                if (pick != null) { anchor = pick.first }
                else {
                    anchor = null
                    if (crowded) perch = corners.indices.maxBy { i -> hypot(mouseX - corners[i].first, mouseY - corners[i].second) }
                }
                if (crowded) react("room", Says.room, 12_000)
                anchoredAt = ms; lastHop = ms; stayFor = 25_000L + Random.nextLong(15_000)
            }
            if (touch || still) anchor = null
            val spot = anchor?.spot()
            if (spot != null) {
                targetX = spot.first
                targetY = if (scrolling) spot.second.coerceIn(130.0, vh - 50.0) else spot.second      // rides the edge while scrolling
            } else { targetX = corners[perch].first; targetY = corners[perch].second }
            targetX = targetX.coerceIn(sideRoom, vw - sideRoom)
            targetY = targetY.coerceIn(120.0, vh - lowRoom)
            if (anchor == null && ms - cornerCheckedAt > 600) {
                // when text comes under his corner he moves to the other one, if that one is free; he never hides
                cornerCheckedAt = ms
                val busy = !clearOfText(corners[perch].first, corners[perch].second - 30)
                if (busy && !cornerBusy && clearOfText(corners[1 - perch].first, corners[1 - perch].second - 30)) perch = 1 - perch
                cornerBusy = busy
            }
            val (k, c) = if (ms - scrolledAt < 350) 90.0 to 18.0 else 20.0 to 8.9       // stick closer while the page moves
            spinVel += (45.0 * (spinTarget - spinAngle) - 12.5 * spinVel) * dt
            spinAngle += spinVel * dt
            if (abs(spinTarget - spinAngle) < 0.3 && abs(spinVel) < 2) { spinAngle = 0.0; spinTarget = 0.0; spinVel = 0.0 }
            velX += (k * (targetX - posX) - c * velX) * dt
            velY += (k * (targetY - posY) - c * velY) * dt
            posX += velX * dt; posY += velY * dt
            val half = if (compact) 100.0 else BOX_W / 2
            sayEl?.let { b ->
                val kk = bubble.value
                val bw = b.offsetWidth.toDouble(); val bh = b.offsetHeight.toDouble()
                b.classList.toggle("side", compact)
                if (compact) { b.classList.remove("aside"); b.classList.remove("toleft") }
                val owlOnLeft = posX < vw / 2
                b.classList.toggle("flip", compact && owlOnLeft)
                if (compact) {
                    // beside him, not above him, on whichever side has room, with the tail pointing back at him
                    val gap = half * 0.24 + 14
                    val bx = if (owlOnLeft) (posX + gap).coerceAtMost(vw - bw - 8) else (posX - gap - bw).coerceAtLeast(8.0)
                    val by = posY - bh / 2 - hop.value * 10
                    b.style.transform = "translate(${bx.toInt()}px, ${by.toInt()}px) scale(${0.85 + 0.15 * kk})"
                } else {
                    // above his head, or beside him on whichever side has no text under it; tail toward him
                    val aboveX = (posX - bw / 2).coerceIn(8.0, vw - bw - 8)
                    val aboveY = posY - 100 - bh - hop.value * 18
                    val sideY = posY - 30 - bh - hop.value * 18
                    if (ms - bubbleCheckedAt > 300) {
                        bubbleCheckedAt = ms
                        fun freeAt(x: Double, y: Double) = x >= 8 && x + bw <= vw - 8 && y >= 80 &&
                            clearOfText(x + bw * 0.25, y + bh / 2) && clearOfText(x + bw * 0.75, y + bh / 2)
                        bubbleSpot = when {
                            freeAt(aboveX, aboveY) -> 0
                            freeAt(posX + 60, sideY) -> 1
                            freeAt(posX - 60 - bw, sideY) -> 2
                            else -> -1                                          // nowhere without text under it: keep quiet
                        }
                    }
                    bubbleAside = bubbleSpot > 0
                    val onLeft = bubbleSpot == 2
                    val bx = when (bubbleSpot) { 1 -> posX + 60; 2 -> (posX - 60 - bw).coerceAtLeast(8.0); else -> aboveX }
                    val by = if (bubbleAside) sideY else aboveY
                    val tail = when (bubbleSpot) { 1 -> 18.0; 2 -> bw - 18.0; else -> posX - bx }
                    b.classList.toggle("aside", bubbleAside)
                    b.classList.toggle("toleft", onLeft)
                    b.style.transform = "translate(${bx.toInt()}px, ${by.toInt()}px) scale(${0.85 + 0.15 * kk})"
                    b.style.setProperty("--tail", "${tail.toInt()}px")
                }
                b.style.opacity = (if (!compact && bubbleSpot < 0) 0.0 else kk * appear.value).toString()
            }
            paint(t, half * 2)
            // at rest (no flight, spin, blink, hop or bubble moving) nothing on screen changes faster than the
            // talking flip-book, so 20 updates a second show exactly the same; the phones get their time back
            val resting = hypot(velX, velY) < 3 && spinVel == 0.0 && blink == 0f && !hop.isRunning && !bubble.isRunning && !appear.isRunning
            if (resting) delay(45)
        }
    }
}
