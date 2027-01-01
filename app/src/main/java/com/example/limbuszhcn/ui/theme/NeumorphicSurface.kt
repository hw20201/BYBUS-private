package com.example.limbuszhcn.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The same quiet raised surface for settings, source choosers and dialogs. */
internal fun Modifier.neumorphicSurface(color: Color, radius: Dp = 22.dp): Modifier = drawWithCache {
    val dark = color.luminance() < .5f
    val corner = radius.toPx()
    val blur = 7.dp.toPx()
    val offset = 3.dp.toPx()
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }
    val light = if (dark) Color(0xFF526056).copy(alpha = .35f) else Color.White.copy(alpha = .9f)
    val shade = if (dark) Color.Black.copy(alpha = .4f) else Color(0xFFA6B3A9).copy(alpha = .4f)
    onDrawBehind {
        drawIntoCanvas { canvas ->
            paint.setShadowLayer(blur, -offset, -offset, light.toArgb())
            canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, corner, corner, paint)
            paint.setShadowLayer(blur, offset, offset, shade.toArgb())
            canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, corner, corner, paint)
            paint.clearShadowLayer()
            canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, corner, corner, paint)
        }
    }
}
