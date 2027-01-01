package com.example.limbuszhcn

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.limbuszhcn.ui.theme.LauncherColors as C

/** One quiet surface for transfer status and its action, aligned with the page cards. */
@Composable
internal fun UpdateActionCard(
    message: String?, icon: Glyph, busy: Boolean, progress: Int? = null,
    failed: Boolean = false, description: String, progressDescription: String,
    horizontalPadding: Dp = 24.dp, action: String? = null, actionEnabled: Boolean = true,
    frostedAction: Boolean = false,
    onAction: () -> Unit = {}, onCancel: (() -> Unit)? = null
) {
    Box(Modifier.fillMaxWidth().padding(start = horizontalPadding, end = horizontalPadding,
        top = 8.dp, bottom = 16.dp)) {
        Surface(color = C.Background, contentColor = C.Ink, shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = description }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!message.isNullOrBlank()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LauncherGlyph(icon, if (failed) C.Error else C.Muted, Modifier.size(20.dp))
                        Text(message, color = if (failed) C.Error else C.Muted,
                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        if (busy && progress != null) {
                            Text("${progress.coerceIn(0, 100)}%", color = C.Accent,
                                style = MaterialTheme.typography.labelLarge)
                        }
                        if (busy && onCancel != null) {
                            ActionIconButton(Glyph.Close, "取消更新", onCancel,
                                modifier = Modifier.clip(CircleShape).background(C.Panel))
                        }
                    }
                }
                if (busy) {
                    val track = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
                        .semantics { contentDescription = progressDescription }
                    if (progress == null) {
                        LinearProgressIndicator(modifier = track, color = C.Accent, trackColor = C.Line)
                    } else {
                        LinearProgressIndicator(progress = { progress.coerceIn(0, 100) / 100f },
                            modifier = track, color = C.Accent, trackColor = C.Line)
                    }
                }
                if (action != null) {
                    val actionShape = RoundedCornerShape(16.dp)
                    FilledTonalButton(onClick = onAction, enabled = actionEnabled,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .then(if (frostedAction) frostedUpdateAction(actionShape) else Modifier),
                        shape = actionShape,
                        colors = if (frostedAction) ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color.Transparent,
                            contentColor = C.Accent,
                            disabledContainerColor = Color.Transparent,
                            disabledContentColor = C.Muted)
                        else ButtonDefaults.filledTonalButtonColors(
                            containerColor = C.AccentSoft, contentColor = C.Accent)) {
                        Text(action)
                    }
                }
            }
        }
    }
}

/** A thin diffuse tint and fine matte grain; labels stay sharp above the material. */
@Composable
private fun frostedUpdateAction(shape: RoundedCornerShape): Modifier {
    val dark = C.Background.luminance() < .5f
    val tint = C.Panel.copy(alpha = .5f)
    val glow = Color.White.copy(alpha = if (dark) .06f else .46f)
    val edge = C.Line.copy(alpha = .65f)
    val grain = C.Muted.copy(alpha = .045f)
    return Modifier.clip(shape).background(Brush.verticalGradient(listOf(glow, tint)), shape)
        .border(BorderStroke(.5.dp, edge), shape).drawWithCache {
            val step = 4.dp.toPx()
            val points = mutableListOf<Offset>()
            var row = 0
            var y = step / 2
            while (y < size.height) {
                var column = 0
                var x = step / 2
                while (x < size.width) {
                    val jitter = ((row * 17 + column * 11) % 7 - 3) * step / 12
                    points.add(Offset(x + jitter, y + jitter / 2))
                    column++
                    x += step
                }
                row++
                y += step
            }
            onDrawBehind {
                drawPoints(points, PointMode.Points, grain, strokeWidth = .45.dp.toPx(), cap = StrokeCap.Round)
            }
        }
}
