package dev.johnkenedy.site

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Top of every demo screen: a title like a real app, and what the demo is about. */
@Composable
fun AppBar(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)) {
        BasicText(
            subtitle,
            style = TextStyle(fontFamily = sans(), fontWeight = FontWeight.Medium, fontSize = 12.sp, color = Studio.Muted),
        )
        Spacer(Modifier.size(2.dp))
        BasicText(
            title,
            style = TextStyle(fontFamily = sans(), fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Studio.Paper, letterSpacing = (-0.5).sp),
        )
    }
}

/** Small rounded label; `active` lights it in the accent. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, active: Boolean = false, dot: Boolean = false) {
    val bg = if (active) Studio.Accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f)
    val line = if (active) Studio.Accent.copy(alpha = 0.55f) else Studio.Line
    Row(
        modifier
            .background(bg, RoundedCornerShape(50))
            .border(1.dp, line, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (dot) {
            Box(Modifier.size(6.dp).background(Studio.Accent, CircleShape))
            Spacer(Modifier.width(8.dp))
        }
        BasicText(
            text,
            style = TextStyle(
                fontFamily = sans(),
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = if (active) Studio.Paper else Studio.Paper.copy(alpha = 0.8f),
            ),
        )
    }
}
