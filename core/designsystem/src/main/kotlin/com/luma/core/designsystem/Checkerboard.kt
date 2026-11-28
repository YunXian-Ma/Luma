package com.luma.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Transparency backdrop for cutout PNGs. */
@Composable
fun Checkerboard(modifier: Modifier, dark: Boolean = true) {
    val a = if (dark) Color(0xFF2A2C31) else Color(0xFFECEDF1)
    val b = if (dark) Color(0xFF3A3D44) else Color(0xFFFFFFFF)
    Canvas(modifier) {
        val cell = 12.dp.toPx()
        drawRect(a)
        var y = 0
        while (y * cell < size.height) {
            var x = y % 2
            while (x * cell < size.width) {
                drawRect(b, Offset(x * cell, y * cell), Size(cell, cell))
                x += 2
            }
            y++
        }
    }
}
