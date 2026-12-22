package dev.johnkenedy.site

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import dev.johnkenedy.site.demos.BuildAlong
import dev.johnkenedy.site.demos.LikeDemo
import dev.johnkenedy.site.demos.SpringLab
import dev.johnkenedy.site.demos.WeekOne
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.browser.document
import kotlinx.coroutines.delay
import org.w3c.dom.Element

/**
 * Each phone on the page is its own Compose viewport, mounted into a div from index.html.
 * Adding a phone = one composable + one line here + one frame in the HTML.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    phone("phone-like") { LikeDemo("phone-like") }
    // Showroom phones go live as each one is built in a video: add its frame in the HTML and it mounts.
    phone("phone-spring") { SpringLab() }
    phone("phone-week1") { WeekOne() }
    phone("phone-build") { BuildAlong() }     // the course page: runs the code of each step
    // the heart that walks the page
    ComposeViewport("buddy") { Buddy("buddy") }
}

/**
 * Mounts a phone only when the page has a frame for it, so the showroom can hold empty bays.
 * Off screen its demo keeps its state but its idle animations rest (see LocalOnScreen), so it stops drawing.
 */
@OptIn(ExperimentalComposeUiApi::class)
private fun phone(id: String, content: @Composable () -> Unit) {
    val frame = document.getElementById(id) ?: return
    ComposeViewport(id) {
        var onScreen by remember { mutableStateOf(nearScreen(frame)) }
        LaunchedEffect(Unit) { while (true) { onScreen = nearScreen(frame); delay(250) } }
        CompositionLocalProvider(LocalOnScreen provides onScreen) { PhoneScreen { content() } }
    }
}

/** Whether this phone is on screen; demos let their idle animations (breathing, blinking, boiling lines) rest when it isn't. */
val LocalOnScreen = compositionLocalOf { true }

/** On screen or about to be (a little margin, so the demo is already running when it scrolls in), and the tab is shown. */
private fun nearScreen(e: Element): Boolean =
    js("(() => { const r = e.getBoundingClientRect(); return !document.hidden && r.bottom > -150 && r.top < innerHeight + 150; })()")
