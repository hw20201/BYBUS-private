package com.example.limbuszhcn

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    val outer = if (frostedAction) Modifier else Modifier.padding(start = horizontalPadding,
        end = horizontalPadding, top = 8.dp, bottom = 16.dp)
    Box(Modifier.fillMaxWidth().then(outer)) {
        Surface(color = if (frostedAction) Color.Transparent else C.Background,
            contentColor = C.Ink, shape = RoundedCornerShape(if (frostedAction) glassRadius else 24.dp),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = description }) {
            Column(Modifier.padding(if (frostedAction) 0.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (frostedAction) 0.dp else 12.dp)) {
                if (!message.isNullOrBlank()) {
                    val messageArea = if (frostedAction) Modifier.heightIn(max = 88.dp)
                        .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)
                    else Modifier
                    Row(Modifier.fillMaxWidth().then(messageArea), verticalAlignment = Alignment.CenterVertically,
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
                    val track = Modifier.fillMaxWidth()
                        .then(if (frostedAction) Modifier.padding(horizontal = 22.dp, vertical = 12.dp) else Modifier)
                        .height(4.dp).clip(CircleShape)
                        .semantics { contentDescription = progressDescription }
                    if (progress == null) {
                        LinearProgressIndicator(modifier = track, color = C.Accent, trackColor = C.Line)
                    } else {
                        LinearProgressIndicator(progress = { progress.coerceIn(0, 100) / 100f },
                            modifier = track, color = C.Accent, trackColor = C.Line)
                    }
                }
                if (action != null) {
                    val actionShape = RoundedCornerShape(if (frostedAction) glassRadius else 16.dp)
                    FilledTonalButton(onClick = onAction, enabled = actionEnabled,
                        modifier = Modifier.fillMaxWidth().heightIn(min = if (frostedAction) 56.dp else 52.dp),
                        shape = actionShape,
                        colors = if (frostedAction) ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color.Transparent,
                            contentColor = C.Accent,
                            disabledContainerColor = Color.Transparent,
                            disabledContentColor = C.Muted)
                        else ButtonDefaults.filledTonalButtonColors(
                            containerColor = C.AccentSoft, contentColor = C.Accent)) {
                        if (frostedAction) {
                            LauncherGlyph(icon, LocalContentColor.current, Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(action)
                    }
                }
            }
        }
    }
}
