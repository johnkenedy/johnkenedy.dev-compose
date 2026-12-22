package dev.johnkenedy.site

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import dev.johnkenedy.site.demos.BuildAlong
import dev.johnkenedy.site.demos.LikeDemo
import dev.johnkenedy.site.demos.SpringLab
import dev.johnkenedy.site.demos.WeekOne
import kotlinx.browser.document

/**
 * Each phone on the page is its own Compose viewport, mounted into a div from index.html.
 * Adding a phone = one composable + one line here + one frame in the HTML.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    phone("phone-like") { LikeDemo("phone-like") }
    // Showroom phones go live as each one is built in a video or live: add its frame in the HTML and it mounts.
    phone("phone-spring") { SpringLab() }
    phone("phone-week1") { WeekOne() }
    phone("phone-build") { BuildAlong() }     // the course page: runs the code of each step
    // the heart that walks the page
    ComposeViewport("buddy") { Buddy("buddy") }
}

/** Mounts a phone only when the page has a frame for it, so the showroom can hold empty bays. */
@OptIn(ExperimentalComposeUiApi::class)
private fun phone(id: String, content: @Composable () -> Unit) {
    if (document.getElementById(id) == null) return
    ComposeViewport(id) { PhoneScreen { content() } }
}
