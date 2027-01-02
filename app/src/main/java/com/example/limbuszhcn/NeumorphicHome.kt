package com.example.limbuszhcn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.limbuszhcn.update.GameUpdateState
import kotlinx.coroutines.delay
import com.example.limbuszhcn.ui.theme.LauncherColors as C

@Composable
internal fun NeumorphicHome(
    state: LauncherUiState,
    appUpdateAvailable: Boolean,
    panelMorph: PanelMorphTransition? = null,
    morphSourceKey: String? = null,
    modifier: Modifier = Modifier,
    onTranslation: () -> Unit,
    onFont: () -> Unit,
    onUpdates: () -> Unit,
    onAccounts: () -> Unit,
    onMigration: () -> Unit,
    onSettings: () -> Unit,
    onStatus: () -> Unit,
    onLaunch: () -> Unit,
    onRefresh: () -> Unit,
    onLaunchUpdates: () -> Unit = onUpdates,
    onFeatureBounds: (String, Rect) -> Unit = { _, _ -> }
) {
    val dark = C.Background.luminance() < .5f
    val surface = C.Background
    val storeHasUpdate by produceState(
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
    // A device-specific patch result takes priority over the public version listing.
    val hasUpdate = state.auroraGame?.let { it.updateFor(state.downloadTarget) != null } ?: storeHasUpdate
    BoxWithConstraints(modifier.background(surface)) {
        val layout = homeLayout(maxWidth.value, maxHeight.value, LocalDensity.current.fontScale)
        val features = listOf(
            HomeFeature("translation", "汉化中心", Glyph.Translation, onTranslation),
            HomeFeature("game-font", "游戏字体", Glyph.File, onFont),
            HomeFeature("updates", "更新与副本", Glyph.Upgrade, onUpdates, update = hasUpdate),
            HomeFeature("accounts", "账号管理", Glyph.Account, onAccounts),
            HomeFeature("migration", "数据迁移", Glyph.Import, onMigration,
                enabled = !state.busy && !state.probing && !state.canResumeGame && !state.gameInstallPending && !state.ai.hasPendingTask),
            HomeFeature("tools", "设置与工具", Glyph.Settings, onSettings, update = appUpdateAvailable)
        )
        val launchControl: @Composable (Modifier) -> Unit = { controlModifier ->
            val action = when {
                state.busy -> "处理中"
                state.canResumeGame -> "返回游戏"
                hasUpdate -> "更新游戏"
                state.installedVersion == null && state.container != null -> "导入游戏"
                else -> "启动游戏"
            }
            val ready = state.launchReady()
            val statusLabel = state.readiness(ready)
            val press = remember { MutableInteractionSource() }
            val pressed by press.collectIsPressedAsState()
            val statusPress = remember { MutableInteractionSource() }
            val statusPressed by statusPress.collectIsPressedAsState()
            val source = PanelMorphSource(action,
                if (hasUpdate && !state.canResumeGame) Glyph.Upgrade else Glyph.Play,
                if (layout.buttonSize < 112f) 12f else 14f, 18f,
                launchControl = true, busy = state.busy)
            val statusSize = (layout.buttonSize * .34f).coerceIn(36f, 44f)
            val statusSource = PanelMorphSource(statusLabel, Glyph.Info, 0f, 0f, busy = state.busy || state.probing,
                badgeSize = statusSize, failed = state.failed, ready = ready)
            val transition = panelMorph.takeIf { morphSourceKey == "status" }
            val launchTransition = panelMorph.takeIf { morphSourceKey == "launch" }
            SideEffect {
                transition?.source = statusSource
                launchTransition?.source = source
            }
            Column(controlModifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Box(Modifier.size(layout.buttonSize.dp)
                        .onGloballyPositioned { onFeatureBounds("launch", it.boundsInRoot()) }
                        .morphSourceVisibility(launchTransition)
                        .graphicsLayer { scaleX = if (pressed) .96f else 1f; scaleY = scaleX }
                        .softRelief(surface, dark, (layout.buttonSize / 2).dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(
                            if (dark) Color(0xFF35463B) else Color(0xFFF5F8F4), surface)))
                        .clickable(interactionSource = press, indication = null, role = Role.Button, enabled = !state.busy) {
                            when {
                                state.canResumeGame -> onLaunch()
                                hasUpdate || (state.installedVersion == null && state.container != null) -> onLaunchUpdates()
                                state.failed && !ready -> onRefresh()
                                else -> onLaunch()
                            }
                        }.semantics { stateDescription = statusLabel },
                        contentAlignment = Alignment.Center) {
                        HomeCapsuleContent(source, Modifier.fillMaxSize())
                    }
                    Box(Modifier.size(statusSize.dp)
                        .onGloballyPositioned { onFeatureBounds("status", it.boundsInRoot()) }
                        .graphicsLayer { scaleX = if (statusPressed) .94f else 1f; scaleY = scaleX }
                        .morphSourceVisibility(transition)
                        .softRelief(surface, dark, (statusSize / 2).dp)
                        .clip(CircleShape)
                        .background(statusSource.badgeColor())
                        .clickable(interactionSource = statusPress, indication = null, role = Role.Button, onClick = onStatus)
                        .semantics {
                            contentDescription = when {
                                state.busy || state.ai.hasPendingTask -> "查看当前任务"
                                state.failed -> "查看失败原因"
                                else -> "查看运行状态"
                            }
                            stateDescription = statusLabel
                        },
                        contentAlignment = Alignment.Center) {
                        HomeCapsuleContent(statusSource, Modifier.fillMaxSize())
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(if (state.busy) state.stage else if (hasUpdate && !state.canResumeGame) "有可用的游戏更新" else statusLabel,
                    color = C.Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                    fontSize = 12.sp, lineHeight = 14.sp, maxLines = layout.statusLines, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().height(layout.statusHeight.dp))
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = layout.horizontalPadding.dp, vertical = layout.verticalPadding.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.width(layout.contentWidth.dp).height(layout.headerHeight.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LauncherGlyph(Glyph.Bus, C.Accent, Modifier.size(28.dp))
                Column(Modifier.weight(1f)) {
                    Text("归途巴士", color = C.Ink, style = MaterialTheme.typography.headlineSmall,
                        fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (layout.showSubtitle) Text(state.installedVersionName?.let { "边狱巴士 · $it" } ?: "边狱巴士汉化启动器",
                        color = C.Muted, style = MaterialTheme.typography.bodySmall, fontSize = 12.sp, lineHeight = 16.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (layout.showSubtitle) Text("汉化版", color = C.Muted, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
            Spacer(Modifier.height(layout.sectionGap.dp))
            if (layout.sideBySide) {
                Row(Modifier.width(layout.contentWidth.dp).weight(1f), horizontalArrangement = Arrangement.spacedBy(layout.sectionGap.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    NeumorphicFeatures(features, surface, dark, layout, Modifier.width(layout.gridWidth.dp), onFeatureBounds, panelMorph, morphSourceKey)
                    launchControl(Modifier.width(layout.actionWidth.dp).fillMaxHeight())
                }
            } else {
                NeumorphicFeatures(features, surface, dark, layout, Modifier.width(layout.gridWidth.dp), onFeatureBounds, panelMorph, morphSourceKey)
                Spacer(Modifier.height(layout.sectionGap.dp))
                Spacer(Modifier.weight(1f))
                launchControl(Modifier.width(layout.contentWidth.dp))
            }
        }
    }
}

private data class HomeFeature(
    val key: String,
    val title: String,
    val glyph: Glyph,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val update: Boolean = false
)

@Composable
private fun NeumorphicFeatures(
    features: List<HomeFeature>, surface: Color, dark: Boolean, layout: HomeLayout, modifier: Modifier,
    onFeatureBounds: (String, Rect) -> Unit, panelMorph: PanelMorphTransition?, morphSourceKey: String?
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(layout.cardGap.dp)) {
        features.chunked(layout.columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(layout.cardGap.dp)) {
                row.forEach { feature ->
                    NeumorphicFeature(feature, surface, dark, layout, panelMorph.takeIf { morphSourceKey == feature.key },
                        Modifier.weight(1f).height(layout.cardHeight.dp)
                        .onGloballyPositioned { coordinates -> onFeatureBounds(feature.key, coordinates.boundsInRoot()) })
                }
            }
        }
    }
}

@Composable
private fun NeumorphicFeature(feature: HomeFeature, surface: Color, dark: Boolean, layout: HomeLayout,
    panelMorph: PanelMorphTransition?, modifier: Modifier) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val source = PanelMorphSource(feature.title, feature.glyph, layout.featureFontSize,
        layout.featureLineHeight, update = feature.update)
    SideEffect { panelMorph?.source = source }
    // Keep capsule contrast stable when a busy state temporarily blocks its action.
    Box(modifier.graphicsLayer {
        scaleX = if (pressed) .97f else 1f
        scaleY = scaleX
    }.morphSourceVisibility(panelMorph)
        .softRelief(surface, dark, (layout.cardHeight / 2).dp).clip(RoundedCornerShape((layout.cardHeight / 2).dp))
        .clickable(enabled = feature.enabled, interactionSource = press, indication = null, role = Role.Button, onClick = feature.onClick)
        .semantics { if (feature.update) stateDescription = "有可用更新" }, contentAlignment = Alignment.Center) {
        HomeCapsuleContent(source, Modifier.fillMaxSize())
    }
}

@Composable
internal fun PanelMorphSource.badgeColor(): Color = when {
    failed -> androidx.compose.ui.graphics.lerp(C.Panel, C.Error, .12f)
    ready -> C.AccentSoft
    else -> C.Panel
}

/** Identical endpoint content in the home capsule and inside the travelling shell. */
@Composable
internal fun HomeCapsuleContent(source: PanelMorphSource, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        if (source.badgeSize > 0f) {
            val icon = Modifier.size((source.badgeSize * .46f).dp)
            if (source.busy) CircularProgressIndicator(icon, color = C.Accent, strokeWidth = 2.dp)
            else LauncherGlyph(source.glyph, if (source.failed) C.Error else C.Accent, icon)
            return@Box
        }
        Column(Modifier.padding(horizontal = 8.dp, vertical = if (source.launchControl) 0.dp else 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val iconSize = if (source.launchControl) 24.dp else 20.dp
            if (source.busy) CircularProgressIndicator(Modifier.size(iconSize), color = C.Accent, strokeWidth = 2.dp)
            else LauncherGlyph(source.glyph, C.Accent, Modifier.size(iconSize))
            Text(source.title, color = if (source.launchControl) C.Accent else C.Ink,
                style = if (source.launchControl) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                fontSize = source.fontSize.sp, lineHeight = source.lineHeight.sp,
                fontWeight = if (source.launchControl) FontWeight.Bold else null,
                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (source.update) UpdateDot(Modifier.align(Alignment.TopEnd).padding(10.dp))
    }
}

private fun Modifier.morphSourceVisibility(transition: PanelMorphTransition?): Modifier =
    if (transition == null) this else graphicsLayer {
        alpha = if (transition.ownsSource && !transition.sliding) 0f else 1f
    }

private fun Modifier.softRelief(surface: Color, dark: Boolean, radius: Dp): Modifier = drawWithCache {
    val corner = radius.toPx()
    onDrawBehind {
        drawSoftRelief(Rect(0f, 0f, size.width, size.height), corner, surface, dark)
    }
}
