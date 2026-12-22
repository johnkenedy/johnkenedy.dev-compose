package dev.johnkenedy.site

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import dev.johnkenedy.site.res.Res
import dev.johnkenedy.site.res.inter_bold
import dev.johnkenedy.site.res.inter_medium
import dev.johnkenedy.site.res.inter_regular
import dev.johnkenedy.site.res.mono_bold
import dev.johnkenedy.site.res.mono_regular
import org.jetbrains.compose.resources.Font

/**
 * "Night library" palette: warm ink-dark paper lit by one candle.
 * Accent is candle amber; the heart is the one red thing.
 */
object Studio {
    val Ink = Color(0xFF0E0B10)
    val Surface = Color(0xFF1A1410)
    val Line = Color(0xFF4A3D30)
    val Paper = Color(0xFFF1E6CF)
    val Accent = Color(0xFFE8A54B)
    val Muted = Color(0xFFA99F8C)
    val Heart = Color(0xFFA84E3E)
}

@Composable
fun sans(): FontFamily = FontFamily(
    Font(Res.font.inter_regular, FontWeight.Normal),
    Font(Res.font.inter_medium, FontWeight.Medium),
    Font(Res.font.inter_bold, FontWeight.Bold),
)

@Composable
fun mono(): FontFamily = FontFamily(
    Font(Res.font.mono_regular, FontWeight.Normal),
    Font(Res.font.mono_bold, FontWeight.Bold),
)
