package com.example.earbudstool

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Bg = Color(0xFF0B0B0D)
val PanelC = Color(0xFF16171A)
val LineC = Color(0xFF2A2C31)
val TextC = Color(0xFFF2F2F0)
val Muted = Color(0xFF8E9096)
val Accent = Color(0xFFF2C200)
val Bad = Color(0xFFE5534B)

@Composable
fun BudsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, onPrimary = Color.Black,
            background = Bg, surface = Bg, onSurface = TextC, onBackground = TextC, error = Bad
        ),
        content = content
    )
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().background(PanelC, RoundedCornerShape(20.dp)).padding(18.dp),
        content = content
    )
}

@Composable
fun Caps(t: String) {
    Text(t.uppercase(), color = Muted, fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Medium)
}

@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    compact: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val base = modifier.alpha(if (enabled) 1f else 0.4f).clip(shape)
    val styled = if (filled) base.background(Accent) else base.border(1.dp, LineC, shape)
    Box(
        styled.clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (compact) 10.dp else 18.dp, vertical = if (compact) 9.dp else 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = if (filled) Color.Black else TextC,
            fontSize = if (compact) 13.sp else 14.sp, fontWeight = FontWeight.Medium, maxLines = 1
        )
    }
}
