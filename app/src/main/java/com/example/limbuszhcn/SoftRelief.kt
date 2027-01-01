package com.example.limbuszhcn

import android.graphics.Paint
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

/**
 * The home capsules' two-sided relief, drawn for arbitrary bounds so the panel
 * morph carries the very same shadow from the capsule endpoint into the panel.
 * [strength] scales both shadow colors; the fill stays the surface color.
 */
internal fun DrawScope.drawSoftRelief(
    bounds: Rect,
    corner: Float,
    surface: Color,
    dark: Boolean,
    strength: Float = 1f
) {
    val amount = strength.coerceIn(0f, 1f)
    if (amount <= 0f || bounds.width <= 0f || bounds.height <= 0f) return
    val blur = 10.dp.toPx()
    val offset = 5.dp.toPx()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surface.toArgb() }
    val highlight = (if (dark) Color(0xFF415047) else Color.White)
        .copy(alpha = (if (dark) .65f else .95f) * amount)
    val shade = (if (dark) Color.Black else Color(0xFFABB9AE))
        .copy(alpha = (if (dark) .55f else .65f) * amount)
    drawIntoCanvas { canvas ->
        paint.setShadowLayer(blur, -offset, -offset, highlight.toArgb())
        canvas.nativeCanvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom, corner, corner, paint)
        paint.setShadowLayer(blur, offset, offset, shade.toArgb())
        canvas.nativeCanvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom, corner, corner, paint)
        paint.clearShadowLayer()
        canvas.nativeCanvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom, corner, corner, paint)
    }
}
