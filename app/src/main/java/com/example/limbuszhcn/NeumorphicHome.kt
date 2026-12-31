package com.example.limbuszhcn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.limbuszhcn.update.GameUpdateState
import kotlinx.coroutines.delay
import com.example.limbuszhcn.ui.theme.LauncherColors as C

@Composable
internal fun NeumorphicHome(
    state: LauncherUiState,
    appUpdateAvailable: Boolean,
    modifier: Modifier = Modifier,
    onTranslation: () -> Unit,
    onFont: () -> Unit,
    onUpdates: () -> Unit,
    onAccounts: () -> Unit,
    onMigration: () -> Unit,
    onSettings: () -> Unit,
    onStatus: () -> Unit,
    onLaunch: () -> Unit,
    onRefresh: () -> Unit
) {
    val dark = C.Background.luminance() < .5f
    val surface = if (dark) Color(0xFF232D28) else Color(0xFFE9EEEA)
    val hasUpdate by produceState(
        initialValue = state.gameUpdate.hasVerifiedUpdate(state.installedVersionName),
        state.gameUpdate, state.installedVersionName
    ) {
        while (true) {
            val now = System.currentTimeMillis()
            value = state.gameUpdate.hasVerifiedUpdate(state.installedVersionName, now)
            val expiresAt = state.gameUpdate.channels.values
                .filter { it.hasVerifiedUpdate(state.installedVersionName, now) }
                .maxOfOrNull { it.checkedAt + GameUpdateState.FRESHNESS_MS } ?: break
            delay((expiresAt - now).coerceAtLeast(1L))
        }
    }
    BoxWithConstraints(modifier.background(surface)) {
        val compact = maxHeight < 560.dp
        val columns = if (maxWidth >= 600.dp) 3 else 2
        val buttonSize = if (compact) 112.dp else 152.dp
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = 660.dp).fillMaxWidth().padding(top = 20.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LauncherGlyph(Glyph.Bus, C.Accent, Modifier.size(32.dp))
                Column(Modifier.weight(1f)) {
                    Text("归途巴士", color = C.Ink, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(state.installedVersionName?.let { "边狱巴士 · $it" } ?: "边狱巴士汉化启动器",
                        color = C.Muted, style = MaterialTheme.typography.bodySmall)
                }
                Text("汉化版", color = C.Muted, style = MaterialTheme.typography.labelMedium)
            }
            Column(Modifier.weight(1f).widthIn(max = 660.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                val features = listOf(
                    HomeFeature("汉化中心", Glyph.Translation, onTranslation),
                    HomeFeature("游戏字体", Glyph.File, onFont),
                    HomeFeature("更新与副本", Glyph.Upgrade, onUpdates, update = hasUpdate),
                    HomeFeature("账号管理", Glyph.Account, onAccounts),
                    HomeFeature("数据迁移", Glyph.Import, onMigration,
                        enabled = !state.busy && !state.probing && !state.canResumeGame && !state.gameInstallPending && !state.ai.hasPendingTask),
                    HomeFeature("设置与工具", Glyph.Settings, onSettings, update = appUpdateAvailable)
                )
                features.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        row.forEach { feature ->
                            NeumorphicFeature(feature, surface, dark, Modifier.weight(1f).aspectRatio(1f))
                        }
                    }
                }
            }
            val action = when {
                state.busy -> "处理中"
                state.canResumeGame -> "返回游戏"
                hasUpdate -> "更新游戏"
                state.installedVersion == null && state.container != null -> "安装游戏"
                else -> "启动游戏"
            }
            val press = remember { MutableInteractionSource() }
            val pressed by press.collectIsPressedAsState()
            Box(Modifier.padding(top = 14.dp, bottom = 8.dp).size(buttonSize)
                .graphicsLayer { scaleX = if (pressed) .96f else 1f; scaleY = scaleX }
                .softRelief(surface, dark, buttonSize / 2)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(
                    if (dark) Color(0xFF35463B) else Color(0xFFF5F8F4), surface)))
                .clickable(interactionSource = press, indication = null, role = Role.Button) {
                    when {
                        state.busy -> onStatus()
                        state.canResumeGame -> onLaunch()
                        state.gameUpdate.hasVerifiedUpdate(state.installedVersionName) ||
                            state.installedVersion == null && state.container != null -> onUpdates()
                        state.launchReady() || state.container == null && !state.failed -> onLaunch()
                        state.failed -> onStatus()
                        else -> onRefresh()
                    }
                }.semantics { stateDescription = if (state.busy) state.stage else state.readiness(state.launchReady()) },
                contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.busy) CircularProgressIndicator(Modifier.size(28.dp), color = C.Accent, strokeWidth = 2.dp)
                    else LauncherGlyph(if (hasUpdate && !state.canResumeGame) Glyph.Upgrade else Glyph.Play, C.Accent, Modifier.size(if (compact) 28.dp else 36.dp))
                    Text(action, color = C.Accent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
            Text(if (state.busy) state.stage else if (hasUpdate && !state.canResumeGame) "已确认有可用的游戏更新" else state.readiness(state.launchReady()),
                color = C.Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 660.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onStatus).padding(horizontal = 12.dp, vertical = 12.dp))
        }
    }
}

private data class HomeFeature(
    val title: String,
    val glyph: Glyph,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val update: Boolean = false
)

@Composable
private fun NeumorphicFeature(feature: HomeFeature, surface: Color, dark: Boolean, modifier: Modifier) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    Box(modifier.graphicsLayer {
        alpha = if (feature.enabled) 1f else .45f
        scaleX = if (pressed) .97f else 1f
        scaleY = scaleX
    }.softRelief(surface, dark, 22.dp).clip(RoundedCornerShape(22.dp))
        .clickable(enabled = feature.enabled, interactionSource = press, indication = null, role = Role.Button, onClick = feature.onClick)
        .semantics { if (feature.update) stateDescription = "有可用更新" }, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            LauncherGlyph(feature.glyph, C.Accent, Modifier.size(30.dp))
            Text(feature.title, color = C.Ink, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        }
        if (feature.update) UpdateDot(Modifier.align(Alignment.TopEnd).padding(18.dp))
    }
}

private fun Modifier.softRelief(surface: Color, dark: Boolean, radius: Dp): Modifier = drawWithCache {
    val corner = radius.toPx()
    val blur = 10.dp.toPx()
    val offset = 5.dp.toPx()
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = surface.toArgb() }
    val highlight = if (dark) Color(0xFF415047).copy(alpha = .65f) else Color.White.copy(alpha = .95f)
    val shade = if (dark) Color.Black.copy(alpha = .55f) else Color(0xFFABB9AE).copy(alpha = .65f)
    onDrawBehind {
        drawIntoCanvas { canvas ->
            paint.setShadowLayer(blur, -offset, -offset, highlight.toArgb())
            canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, corner, corner, paint)
            paint.setShadowLayer(blur, offset, offset, shade.toArgb())
            canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, corner, corner, paint)
            paint.clearShadowLayer()
            canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, corner, corner, paint)
        }
    }
}
