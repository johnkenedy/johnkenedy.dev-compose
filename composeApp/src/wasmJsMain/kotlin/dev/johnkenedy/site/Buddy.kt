package dev.johnkenedy.site

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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

/** True when a heart centred at (x, y) would not sit on any text, link or button. */
private fun clearOfText(x: Double, y: Double): Boolean = js("""(() => {
  const words = /^(P|H1|H2|H3|H4|LI|SPAN|A|BUTTON|CODE|SMALL|B|I|EM|STRONG|LABEL|SUMMARY|INPUT|TEXTAREA|PRE|CANVAS|SVG|PATH)$/;
  for (const [dx, dy] of [[0, 0], [-34, -28], [34, -28], [-34, 22], [34, 22], [0, 34], [0, -38]]) {
    const el = document.elementFromPoint(x + dx, y + dy);
    if (el && words.test(el.tagName.toUpperCase()) && !el.closest('#buddy')) return false;
  }
  return true;
})()""")

/** Where the text of a title really ends (its box can be narrower or wider than the letters). */
private fun textRight(e: Element): Double = js("(() => { const s = e.querySelector('.s2') || e; const r = document.createRange(); r.selectNodeContents(s); return r.getBoundingClientRect().right; })()")

/** A place to sit, tied to something on the page; spot() is where the heart's centre goes right now (viewport px). */
private class Perch(val el: Element, val kind: String) {
    fun spot(): Pair<Double, Double>? {
        val r = el.getBoundingClientRect()
        if (r.width == 0.0 && r.height == 0.0) return null
        return when (kind) {
            "title" -> textRight(el) + 58.0 to r.top + r.height * 0.5 + 6.0             // just after the title's last letter
            "corner" -> r.right - 36.0 to r.top - 20.0                                  // sitting on a card's top corner
            "branch" -> {                                                               // standing on a drawn branch, feet on its top edge
                val tx = el.getAttribute("data-tipx")?.toDoubleOrNull() ?: 0.75
                val ty = el.getAttribute("data-tipy")?.toDoubleOrNull() ?: 0.3
                r.left + r.width * tx to r.top + r.height * ty - 40.0
            }
            "after" -> {                                                                // after the last button of a group
                val last = el.lastElementChild?.getBoundingClientRect() ?: r
                last.right + 64.0 to last.top + last.height * 0.5 + 10.0
            }
            else -> r.right + 58.0 to r.top + r.height * 0.5
        }
    }
}

/** Branches, cards and the note visible now. A page can add its own with data-perch="branch|corner|title|after". */
private fun perchesOnScreen(): List<Perch> {
    val out = mutableListOf<Perch>()
    // titles and buttons are left out: he lands on branches, cards and the BriefBook note, not in mid-air
    val nodes = document.querySelectorAll(".card, .spec, [data-perch]")
    val vh = window.innerHeight.toDouble()
    for (i in 0 until nodes.length) {
        val e = nodes.item(i)?.unsafeCast<Element>() ?: continue
        val r = e.getBoundingClientRect()
        if (r.bottom < 0 || r.top > vh) continue
        val kind = e.getAttribute("data-perch") ?: when {
            e.matches(".cta") -> "after"
            e.matches(".card, .spec") -> "corner"
            else -> "title"
        }
        out += Perch(e, kind)
    }
    return out
}
private class Sample(val t: Long, val x: Double, val y: Double)

private fun selectionLength(): Int = js("(window.getSelection() ? window.getSelection().toString().length : 0)")
private fun pageHidden(): Boolean = js("document.hidden")

// how hard the page is being scrolled, so the owl flaps along with it; fades out once scrolling stops
private var scrollBeat = 0.0
private var scrollBeatAt = 0L
private fun hourNow(): Int = js("new Date().getHours()")

private val Greetings = setOf("visit", "night", "morning", "back", "linkedin", "leave-right", "cousin")

/** What the companion says. Pools give it a few ways to say the same thing, so repeats don't sound canned. */
private object Says {
    val fast = listOf("Whoa, slow down!", "Too fast! My eyes!", "Is this a speedrun?", "Zoom zoom. I can't keep up.", "Speed limit is 60 frames per second!")
    val shake = listOf("Are you trying to shake me off?", "Stop it, I'm getting seasick.", "Wobble wobble.", "Earthquake! Earthquake!", "I'm not a snow globe!")
    val circle = listOf("Round and round... I'm dizzy.", "Are you drawing circles at me?", "The room is spinning.", "Hypnotized... must... hire... John.", "Again? My eyes are still spinning.")
    val poke = listOf("Hey! Personal space.", "Hehe, that tickles.", "Boop.", "That's my nose. I think.", "I bounce, I don't break.")
    val wake = listOf("Oh! You're back.", "I wasn't sleeping. Promise.", "Huh? I'm up, I'm up.", "Five more minutes...", "I was compiling. In my head.")
    val scroll = listOf("Wheee!", "Slow down, I'm reading too.", "Rollercoaster!", "Scroll speed: legendary.")
    val room = listOf("Oops, your turn.", "Making room!", "I'll sit over here.", "Don't mind me.", "Reading? I'll move.")
    val click = listOf("What was that for?", "Missed me.", "That's not a button. Trust me.", "Click harder. Nothing happens.")
}

/**
 * The heart, loose on the page. It follows the cursor like a pet (only once you wander far enough),
 * looks at it, leans into its own motion, and reacts: to where you are on the page, to what you point at,
 * to how you move (too fast, shaking, circling, standing still), to scrolling, copying, resizing,
 * leaving the tab and coming back, and to heading for the top edge to leave. On touch screens it waits in the corner.
 */
@Composable
fun Buddy(containerId: String) {
    val el = remember { document.getElementById(containerId)?.unsafeCast<HTMLElement>() }
    // The bubble is real HTML: this Compose version paints its web canvas opaque, so the canvas only holds
    // the heart on black, blended onto the page with mix-blend-mode: lighten (black disappears, light stays).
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
    val shownFrame = remember { arrayOf("") }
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
    var frame by remember { mutableLongStateOf(0L) }
    var cornerBusy by remember { mutableStateOf(false) }
    var cornerCheckedAt by remember { mutableLongStateOf(-1_000L) }
    var bubbleCheckedAt by remember { mutableLongStateOf(-1_000L) }
    var bubbleAside by remember { mutableStateOf(false) }
    val hop = remember { Animatable(0f) }
    val appear = remember { Animatable(0f) }

    // moods that come and go
    var leavingUntil by remember { mutableLongStateOf(0L) }
    var dizzyUntil by remember { mutableLongStateOf(0L) }
    // Spinning: each circle adds a full turn to the target, and a spring carries the angle there.
    // Circling again mid-spin just adds another turn, so it never jumps back to the start.
    var spinTarget by remember { mutableStateOf(0.0) }
    var spinAngle by remember { mutableStateOf(0.0) }
    var spinVel by remember { mutableStateOf(0.0) }
    var wobbleUntil by remember { mutableLongStateOf(0L) }
    var blushUntil by remember { mutableLongStateOf(0L) }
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
        if (!force && (touch || window.innerWidth <= 860) && cornerBusy) return   // waits for a corner with nothing to read under it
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
                // the same way you circled, one more turn at most queued up
                val dir = sign(turned)
                if (abs(spinTarget - spinAngle) < 400) spinTarget += 360 * dir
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
                t?.closest(".device")?.querySelector("#phone-like") != null -> say("phone-like", "Tap the heart. He drew it before me.", "Go on, like it. I won't be jealous.")
                t?.closest(".device")?.querySelector("#phone-spring") != null -> say("phone-spring", "Drag the sliders. Springs are fun.", "Bouncy. I respect that.")
                t?.closest(".device")?.querySelector("#phone-week1") != null -> say("phone-week1", "This one ships with video 1.", "Under construction. Like me, honestly.")
                t?.closest("a[href*='linkedin']") != null -> say("linkedin", "Go on, say hi.", "Connect. He doesn't bite.", "He reads every message there.")
                t?.closest("a[href*='github']") != null -> say("github", "The code lives there.", "Stars are free, just saying.", "My source code is in there. Don't look.")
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
                if (me.clientX < window.innerWidth * 0.6) say("leave", "Leaving already? The code is on GitHub.", "Wait! You didn't tap a phone yet.", "Don't go! I'll behave. Probably.", force = true)
                else say("leave-right", "Closing the tab? LinkedIn first!", "Before you go: LinkedIn. Pretty please.", "Noooo. Okay. Bye. Come back soon.", force = true)
            }
        }
        val scroll: (Event) -> Unit = { _ ->
            val t = now(); val y = window.scrollY
            val speed = abs(y - lastScrollY) / (t - lastScrollT).coerceAtLeast(1) * 1000
            lastScrollY = y; lastScrollT = t; lastActive = t; scrolledAt = t
            scrollBeat = min(1.0, speed / 1200.0); scrollBeatAt = t
            wakeUp()
            if (speed > 4500) react("scroll", Says.scroll, 30_000)
        }
        val click: (Event) -> Unit = { e ->
            val t = e.target?.unsafeCast<Element>()
            if (t?.closest("a, button, .device, input") == null && Random.nextFloat() < 0.35f) {
                blushUntil = now() + 900; react("click", Says.click, 25_000)
            }
        }
        val select: (Event) -> Unit = { _ -> if (selectionLength() > 12) say("copy", "Copying? It's all on GitHub anyway.", "Ctrl+C spotted. Go ahead, it's open source.") }
        val resize: (Event) -> Unit = { _ -> wobbleUntil = now() + 900; say("resize", "Stretchy!", "Whoa, the walls are moving.", "Responsive, like me.") }
        val visibility: (Event) -> Unit = { _ ->
            if (pageHidden()) hiddenAt = now()
            else if (hiddenAt > 0 && now() - hiddenAt > 3000) { blushUntil = now() + 1500; say("back", "You're back! I counted the seconds.", "Missed you. Don't tell anyone.", "Welcome back. Nothing broke. Probably.", force = true) }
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
        appear.animateTo(1f, tween(600, delayMillis = 900, easing = FastOutSlowInEasing))
        // a hello that depends on you: how many times you came, and what time it is
        val visits = try { (localStorage.getItem("jk.buddy.visits")?.toIntOrNull() ?: 0) + 1 } catch (_: Throwable) { 1 }
        try { localStorage.setItem("jk.buddy.visits", visits.toString()) } catch (_: Throwable) { }
        delay(1200)
        val hour = hourNow()
        when {
            visits >= 2 -> { blushUntil = now() + 1500; say("visit", "Visit number $visits. You must like it here.", force = true) }
            hour < 6 || hour >= 23 -> say("night", "Up late? Me too.", "Coding at this hour? Respect.", force = true)
            hour in 6..9 -> say("morning", "Good morning! Coffee first, then Compose.", force = true)
        }
        delay(600)
        val sections = listOf(
            ".hero" to listOf("Psst. That note is my app. Go on, tap it.", "The phones are real Compose. Touch one."),
            "#work" to listOf("Every video adds a phone here.", "More phones coming. One per video."),
            ".how" to listOf("I'm Compose too, you know.", "Fun fact: I'm made of Kotlin."),
            "#contact" to listOf("LinkedIn is the fastest way to reach him.", "You made it to the end! LinkedIn is right there."),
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
                if (quiet > 12_000 && !idleAsked) { idleAsked = true; say("idle", "Still reading? Take your time.", "Need a coffee break?", "I'll wait. I'm good at waiting.", force = line == null) }
                if (quiet > 30_000 && !asleep) { asleep = true; speak(listOf("Zzz...", "Zzz... recompose... zzz", "Zzz... mmm, coroutines...").random(), sticky = true) }
            }
            if (quiet < 2000) idleAsked = false
            delay(400)
        }
    }

    // The tap on the phone's heart reaches here too.
    LaunchedEffect(Hearts.phoneTaps) {
        when (Hearts.phoneTaps) {
            1 -> say("cousin", "A like! Owls approve.", force = true)
            10 -> say("ten", "Ten likes. The heart is getting famous.", force = true)
            30 -> { blushUntil = now() + 1500; say("jealous", "Thirty likes for a heart. I'm not jealous. Hoo.", force = true) }
            100 -> { blushUntil = now() + 1500; say("hundred", "One hundred. Okay, I'm a little jealous.", force = true) }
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
            // It never sits on the text: it perches next to a section title, on the corner of a card, or beside
            // the buttons, and falls back to a bottom corner. It stays a while, hops away when the cursor comes
            // close, rides along while the page scrolls, and only picks a new spot once the scrolling stops.
            val scrolling = ms - scrolledAt < 350
            // Phones and narrow windows: a smaller heart in the corner that ducks below the bottom edge while the
            // page scrolls or when something readable is under it, and only comes up to talk.
            val compact = touch || vw <= 860
            val corners = if (compact) listOf(vw - 40.0 to vh - 42.0, 40.0 to vh - 42.0) else listOf(vw - 64.0 to vh - 64.0, 64.0 to vh - 64.0)
            fun fits(x: Double, y: Double) = x in 50.0..(vw - 50.0) && y in 130.0..(vh - 50.0)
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
            if (touch || still) { anchor = null; perch = 0 }
            val spot = anchor?.spot()
            if (spot != null) {
                targetX = spot.first
                targetY = if (scrolling) spot.second.coerceIn(130.0, vh - 50.0) else spot.second      // rides the edge while scrolling
            } else { targetX = corners[perch].first; targetY = corners[perch].second }
            targetX = targetX.coerceIn(if (compact) 36.0 else 60.0, vw - if (compact) 36.0 else 60.0)
            targetY = targetY.coerceIn(120.0, vh - if (compact) 36.0 else 50.0)
            if (compact) {
                if (ms - cornerCheckedAt > 250) { cornerCheckedAt = ms; cornerBusy = !clearOfText(corners[perch].first, corners[perch].second) }
                if (line == null && (ms - scrolledAt < 1200 || cornerBusy)) targetY = vh + 10.0
            }
            val (k, c) = if (ms - scrolledAt < 350) 90.0 to 18.0 else 20.0 to 8.9       // stick closer while the page moves
            velX += (k * (targetX - posX) - c * velX) * dt
            velY += (k * (targetY - posY) - c * velY) * dt
            posX += velX * dt; posY += velY * dt
            spinVel += (45.0 * (spinTarget - spinAngle) - 12.5 * spinVel) * dt
            spinAngle += spinVel * dt
            if (abs(spinTarget - spinAngle) < 0.3 && abs(spinVel) < 2) { spinAngle = 0.0; spinTarget = 0.0; spinVel = 0.0 }   // settled: back to upright, no drift
            val half = (el?.offsetWidth?.toDouble() ?: BOX_W) / 2
            el?.style?.transform = "translate(${(posX - half).toInt()}px, ${(posY - half).toInt()}px)"
            el?.style?.opacity = appear.value.toString()
            sayEl?.let { b ->
                val kk = bubble.value
                val bw = b.offsetWidth.toDouble(); val bh = b.offsetHeight.toDouble()
                b.classList.toggle("side", compact)
                if (compact) { b.classList.remove("aside"); b.classList.remove("toleft") }
                val heartOnLeft = posX < vw / 2
                b.classList.toggle("flip", compact && heartOnLeft)
                if (compact) {
                    // beside the heart, not above it, on whichever side has room, with the tail pointing back at it
                    val gap = half * 0.24 + 14
                    val bx = if (heartOnLeft) (posX + gap).coerceAtMost(vw - bw - 8) else (posX - gap - bw).coerceAtLeast(8.0)
                    val by = posY - bh / 2 - hop.value * 10
                    b.style.transform = "translate(${bx.toInt()}px, ${by.toInt()}px) scale(${0.85 + 0.15 * kk})"
                } else {
                    // above his head, unless that would cover text: then up and to the side, tail toward him
                    var bx = (posX - bw / 2).coerceIn(8.0, vw - bw - 8)
                    var by = posY - 100 - bh - hop.value * 18
                    var tail = posX - bx
                    if (ms - bubbleCheckedAt > 300) { bubbleCheckedAt = ms; bubbleAside = !clearOfText(bx + bw / 2, by + bh / 2) }
                    var onLeft = false
                    if (bubbleAside) {
                        val right = posX + 60 + bw < vw - 8
                        bx = if (right) posX + 60 else (posX - 60 - bw).coerceAtLeast(8.0)
                        by = posY - 30 - bh - hop.value * 18
                        tail = if (right) 18.0 else bw - 18.0
                        onLeft = !right
                    }
                    b.classList.toggle("aside", bubbleAside)
                    b.classList.toggle("toleft", bubbleAside && onLeft)
                    b.style.transform = "translate(${bx.toInt()}px, ${by.toInt()}px) scale(${0.85 + 0.15 * kk})"
                    b.style.setProperty("--tail", "${tail.toInt()}px")
                }
                b.style.opacity = (kk * appear.value).toString()
            }
            frame = t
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
    Canvas(Modifier.fillMaxSize()) {
        @Suppress("UNUSED_EXPRESSION") frame
        drawRect(Color.Black)
        val ms = now()
        val secs = frame / 1e9
        val s = size.width * 0.24f
        val leaving = ms < leavingUntil
        val dizzy = ms < dizzyUntil
        val speed = hypot(velX, velY)
        var tilt = (velX * 0.015).coerceIn(-8.0, 8.0).toFloat()
        if (ms < wobbleUntil) tilt += (sin(secs * 22) * 14 * ((wobbleUntil - ms) / 1600.0)).toFloat()
        tilt += (spinAngle % 360).toFloat()
        val stretch = (speed / 2500.0).coerceAtMost(0.12).toFloat()
        val bob = if (asleep) sin(secs * 1.2).toFloat() * s * 0.04f else sin(secs * 1.8).toFloat() * s * 0.012f
        val ch = line?.let { l -> if (talking && !l.sticky) l.text[(typed - 1).coerceAtLeast(0)] else null }
        val lid = if (asleep) 1f else blink
        // Jowl is a set of drawings (one per pose and in-between), swapped like flip-book pages;
        // the motion around them (hop, bob, lean, stretch, spin) is done here.
        val flap = max(if (speed > 140) min(1.0, speed / 500.0) else 0.0, scrollBeat * (1.0 - (ms - scrollBeatAt) / 500.0).coerceIn(0.0, 1.0))
        val pose = when {
            asleep -> "sleep"
            flap > 0.45 -> listOf("fly-up", "fly-mid", "fly-down", "fly-mid")[((secs * 12).toInt()) % 4]
            dizzy || leaving -> "surprised"
            ms < waveUntil -> if (((secs * 5).toInt()) % 2 == 0) "wave" else "wave2"
            ch != null -> if (((secs * 7).toInt()) % 2 == 0) "talk" else "talk-shut"
            line != null -> "talk-shut"
            anchor?.kind == "after" -> "point"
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
            val lift = (bob - hop.value * s * 0.12f).toDouble()
            val flip = if (pose == "point") -1 else 1
            j.style.transform = "translate(${(posX - jw / 2).toInt()}px, ${(posY - jh * 0.46 + lift).toInt()}px) rotate(${tilt}deg) scale(${(flip * (1f - stretch * 0.5f))}, ${1f + stretch})"
            j.style.opacity = appear.value.toString()
            j.classList.toggle("blush", ms < blushUntil)
        }
    }
}
