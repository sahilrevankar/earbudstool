package com.example.earbudstool

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp

private fun DrawScope.bud(x: Float, baseY: Float, dir: Float) {
    val stemW = 15.dp.toPx()
    val stemH = 64.dp.toPx()
    val headR = 29.dp.toPx()
    val dark = Color(0xFF0E0E10)
    rotate(degrees = 9f * dir, pivot = Offset(x, baseY)) {
        drawRoundRect(dark, Offset(x - stemW / 2, baseY - stemH), Size(stemW, stemH), CornerRadius(stemW / 2))
        val cy = baseY - stemH - headR + 16.dp.toPx()
        drawCircle(dark, headR, Offset(x, cy))
        drawCircle(Accent, 15.dp.toPx(), Offset(x - dir * 17.dp.toPx(), cy + 7.dp.toPx()))
        drawCircle(dark, 6.dp.toPx(), Offset(x - dir * 17.dp.toPx(), cy + 7.dp.toPx()))
        drawRoundRect(Accent, Offset(x - 1.5f.dp.toPx(), baseY - stemH + 12.dp.toPx()), Size(3.dp.toPx(), 22.dp.toPx()), CornerRadius(2.dp.toPx()))
    }
}

@Composable
fun EarbudsArt(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(210.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2
        val cw = 232.dp.toPx()
        val ch = 92.dp.toPx()
        val cl = cx - cw / 2
        val ct = h - 30.dp.toPx() - ch
        drawOval(Color(0x44000000), Offset(cx - 128.dp.toPx(), h - 36.dp.toPx()), Size(256.dp.toPx(), 24.dp.toPx()))
        drawRoundRect(Color(0xFF1B1C20), Offset(cl, ct), Size(cw, ch), CornerRadius(42.dp.toPx()))
        drawRoundRect(Accent, Offset(cl + 10.dp.toPx(), ct + 10.dp.toPx()), Size(cw - 20.dp.toPx(), 38.dp.toPx()), CornerRadius(24.dp.toPx()))
        bud(cx - 50.dp.toPx(), ct + 8.dp.toPx(), -1f)
        bud(cx + 50.dp.toPx(), ct + 8.dp.toPx(), 1f)
        drawRoundRect(Color(0xFF1B1C20), Offset(cl, ct + 40.dp.toPx()), Size(cw, ch - 40.dp.toPx()), CornerRadius(42.dp.toPx()))
        drawLine(Color(0xFF2E3036), Offset(cl + 16.dp.toPx(), ct + 40.dp.toPx()), Offset(cl + cw - 16.dp.toPx(), ct + 40.dp.toPx()), 2.dp.toPx())
        drawCircle(Accent, 3.dp.toPx(), Offset(cx, ct + 66.dp.toPx()))
    }
}

@Composable
fun NavIcon(i: Int, color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val s = size.width
        val w = 2.dp.toPx()
        val st = Stroke(width = w, cap = StrokeCap.Round)
        when (i) {
            0 -> {
                drawCircle(color, s * 0.22f, Offset(s * 0.4f, s * 0.36f), style = st)
                drawLine(color, Offset(s * 0.58f, s * 0.42f), Offset(s * 0.62f, s * 0.88f), w, StrokeCap.Round)
            }
            1 -> {
                drawCircle(color, s * 0.15f, Offset(s * 0.32f, s * 0.74f))
                drawLine(color, Offset(s * 0.46f, s * 0.74f), Offset(s * 0.46f, s * 0.14f), w, StrokeCap.Round)
                drawLine(color, Offset(s * 0.46f, s * 0.14f), Offset(s * 0.82f, s * 0.26f), w, StrokeCap.Round)
            }
            2 -> {
                drawCircle(color, s * 0.3f, Offset(s * 0.5f, s * 0.4f), style = st)
                drawCircle(color, s * 0.08f, Offset(s * 0.5f, s * 0.4f))
                drawLine(color, Offset(s * 0.5f, s * 0.7f), Offset(s * 0.5f, s * 0.92f), w, StrokeCap.Round)
            }
            else -> {
                drawLine(color, Offset(s * 0.12f, s * 0.3f), Offset(s * 0.88f, s * 0.3f), w, StrokeCap.Round)
                drawLine(color, Offset(s * 0.12f, s * 0.7f), Offset(s * 0.88f, s * 0.7f), w, StrokeCap.Round)
                drawCircle(color, s * 0.11f, Offset(s * 0.32f, s * 0.3f))
                drawCircle(color, s * 0.11f, Offset(s * 0.68f, s * 0.7f))
            }
        }
    }
}
