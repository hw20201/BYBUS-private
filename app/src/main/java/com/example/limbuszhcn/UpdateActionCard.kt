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
import androidx.compose.ui.unit.dp
import com.example.limbuszhcn.ui.theme.LauncherColors as C

/** The scroll region supplies the glass, inset and reserved space for every action. */
@Composable
internal fun UpdateActionCard(
    message: String?, icon: Glyph, busy: Boolean, progress: Int? = null,
    failed: Boolean = false, description: String, progressDescription: String,
    action: String? = null, actionEnabled: Boolean = true,
    onAction: () -> Unit = {}, onCancel: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(glassRadius)
    Surface(color = Color.Transparent, contentColor = C.Ink, shape = shape,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = description }) {
        Column {
            if (!message.isNullOrBlank() || busy) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LauncherGlyph(icon, if (failed) C.Error else C.Muted, Modifier.size(20.dp))
                    // Only the message scrolls. The percentage and cancel action stay reachable.
                    Text(message.orEmpty(), color = if (failed) C.Error else C.Muted,
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f)
                            .heightIn(max = 64.dp).verticalScroll(rememberScrollState()))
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
                val track = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 12.dp)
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
                FilledTonalButton(onClick = onAction, enabled = actionEnabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = shape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.Transparent, contentColor = C.Accent,
                        disabledContainerColor = Color.Transparent, disabledContentColor = C.Muted)) {
                    LauncherGlyph(icon, LocalContentColor.current, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(action)
                }
            }
        }
    }
}
