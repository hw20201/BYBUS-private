package com.example.limbuszhcn


import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import com.example.limbuszhcn.ui.theme.LauncherColors as C
internal val LocalDetailDismiss = staticCompositionLocalOf<() -> Unit> { {} }

/** Fixed header and a bounded scrolling body on both tablets and compact windows. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun LauncherDetailSurface(layout: LauncherLayout, page: String,
    onDismiss: () -> Unit, onBack: (() -> Unit)? = null, compactContent: Boolean = false,
    sourceBounds: Rect? = null, panelMorph: PanelMorphTransition = remember { PanelMorphTransition() },
    navigation: @Composable (String) -> Unit = {},
    footer: @Composable (String) -> Unit = {}, content: @Composable (String) -> Unit) {
    // Loaded pages share a stable height; first-load placeholders use a compact bounded panel.
    val panelHeight by androidx.compose.animation.core.animateDpAsState(
        if (compactContent) minOf(layout.panelHeight.dp, 240.dp) else layout.panelHeight.dp,
        tween(240), label = "detail content height")
    val pageStates = rememberSaveableStateHolder()
    val accountForm = page=="portal" || page=="feedback"
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val currentDismiss by rememberUpdatedState(onDismiss)
    var closing by remember { mutableStateOf(false) }
    val presentation = panelMorph.presentation
    var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
    var overlayReady by remember { mutableStateOf(false) }
    val requestDismiss: () -> Unit = remember { { closing = true } }
    androidx.activity.compose.BackHandler(onBack = onBack ?: requestDismiss)
    LaunchedEffect(closing, overlayReady, presentation) {
        if (!overlayReady) return@LaunchedEffect
        val dismissAfterTransition = closing
        // Let Animatable interrupt the prior animation so a quick reversal keeps its velocity.
        scope.launch {
            presentation.animateTo(if (dismissAfterTransition) 0f else 1f,
                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 520f,
                    visibilityThreshold = .001f))
            if (dismissAfterTransition) currentDismiss()
        }
    }
    val body: @Composable (DetailPanelDrag, Dp) -> Unit = { drag, contentHeight ->
      val compact = layout.compactHeight || contentHeight < 480.dp
      val settleDrag: (Float) -> Unit = remember(drag, contentHeight) { { velocity ->
          if (DetailPanelDragPolicy.dismiss(drag.offset / density, contentHeight.value, velocity / density)) {
              drag.stop()
              requestDismiss()
          } else drag.settle(velocity)
      } }
      val bodyDrag = remember(drag, settleDrag) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                if (source == NestedScrollSource.Drag && available.y < 0 && drag.offset > 0)
                    Offset(0f, drag.drag(available.y)) else Offset.Zero

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (source == NestedScrollSource.Drag && available.y > 0)
                    Offset(0f, drag.drag(available.y)) else Offset.Zero

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drag.offset == 0f) return Velocity.Zero
                settleDrag(available.y)
                return Velocity(0f, available.y)
            }
        }
      }
        Column(Modifier.fillMaxWidth().height(contentHeight)) {
            Column(Modifier.fillMaxWidth().draggable(rememberDraggableState { drag.drag(it) },
                Orientation.Vertical, startDragImmediately = drag.offset > 0,
                onDragStarted = { drag.stop() }, onDragStopped = { velocity -> settleDrag(velocity) })) {
                Box(Modifier.fillMaxWidth().height(if (compact) 12.dp else 22.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(width = 32.dp, height = 4.dp).clip(CircleShape).background(C.Line)
                        .semantics { contentDescription = "下拉关闭面板" })
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = layout.detailPadding.dp,
                    vertical = if (compact) 0.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) ActionIconButton(Glyph.Chevron, "返回上一页", onBack, rotation = 180f)
                Crossfade(page, animationSpec = tween(180), modifier = Modifier.weight(1f).padding(end = 12.dp), label = "detail title") { active ->
                    ControlText(when (active) {
                        NetworkPartner.PAGE -> NetworkPartner.NAME
                        "portal" -> "上游 BYBUS 账号"; "feedback" -> "问题反馈"
                        "game-font" -> "游戏字体"
                        "migration" -> "数据迁移"
                        "maintenance" -> "维护与关于"; "accounts" -> "账号与后台"; "game-accounts" -> "游戏账号"; "mods" -> "Mod 与音乐"
                        "tools" -> "设置与工具"; "status" -> "运行状态"; "error" -> "准备未完成"
                        "project" -> "翻译项目"; "coverage" -> "汉化覆盖"; "updates" -> "游戏更新"; "app-update" -> "应用更新"
                        "translation" -> "汉化源与更新"; "ai-translation" -> "AI 翻译"; "ai-entries" -> "翻译条目"; "ai-base-update" -> "更新原包译文"; "clear-data" -> "清除数据"
                        "repair" -> "修复"; "resource-preparation" -> "准备游戏资源"; "google" -> "Google 账号与付款"; "desktop-icon" -> "桌面图标"; "game-orientation" -> "游戏画面"; else -> "使用说明与版本"
                    }, style = if(compact || layout.panelWidth<376) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall)
                }
                GuideButton(GuideBook.detail(page), automatic = page != NetworkPartner.PAGE)
                ActionIconButton(Glyph.Close, "关闭面板", requestDismiss)
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = layout.detailPadding.dp), color = C.Line.copy(alpha = .55f))
            if (!compact) navigation(page)
            // A child page starts at its top; returning restores its parent's scroll and disclosure state.
            Crossfade(page, animationSpec = tween(180), modifier = Modifier.weight(1f).fillMaxWidth()
                .nestedScroll(bodyDrag), label = "detail page") { active ->
                CompositionLocalProvider(LocalOverscrollConfiguration provides null,LocalGuideArea provides active,
                    LocalDetailDismiss provides requestDismiss) {
                    pageStates.SaveableStateProvider(active) {
                        // Keep edge drags inside an opaque viewport; do not stretch the scrolling layer.
                        val viewport = Modifier.fillMaxSize().background(C.Panel).clipToBounds()
                            .then(if(active=="portal" || active=="feedback") Modifier.imePadding() else Modifier)
                        if (active == "migration") {
                            // Migration owns its scrolling; give it the actual remaining viewport.
                            Column(viewport) {
                                if (compact) navigation(active)
                                Box(Modifier.weight(1f).fillMaxWidth().padding(layout.detailPadding.dp)) { content(active) }
                                if (compact) footer(active)
                            }
                        } else {
                            Column(viewport.verticalScroll(rememberScrollState())) {
                                // A short window must keep the body reachable even with tall actions.
                                if (compact) navigation(active)
                                Column(Modifier.fillMaxWidth().padding(start = layout.detailPadding.dp,
                                    top = layout.detailPadding.dp, end = layout.detailPadding.dp,
                                    bottom = layout.detailPadding.dp + 8.dp)) { content(active) }
                                if (compact) footer(active)
                            }
                        }
                    }
                }
            }
            if (!compact) footer(page)
        }
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { coordinates ->
        overlayOrigin = coordinates.positionInRoot()
        overlayReady = true
    }.semantics { paneTitle = "详情面板" }) {
        // Keep the account sheet anchored to the real window. The editor
        // scrolls within the remaining space instead of moving the title.
        val safeInsets = if(accountForm) WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
            else WindowInsets.safeDrawing
        val systemPadding = safeInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom).asPaddingValues()
        val safeTop = with(LocalDensity.current) { safeInsets.getTop(this).toDp() }
        val safeBottom = systemPadding.calculateBottomPadding()
        val direction = LocalLayoutDirection.current
        // Draw in the host window from the first frame, including the status-bar backdrop.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val contentHeight = minOf(panelHeight, (maxHeight - safeTop - safeBottom -
                if (layout.centeredDetails) 32.dp else 0.dp).coerceAtLeast(0.dp))
            val centerShift = if (layout.centeredDetails) (safeTop - safeBottom) / 2 else 0.dp
            val surfaceHeight = contentHeight + if (layout.centeredDetails) 0.dp else safeBottom
            val travel = (DetailPanelDragPolicy.travel(maxHeight.value, surfaceHeight.value, layout.centeredDetails) - centerShift.value) * density
            val drag = remember(contentHeight, density, travel) {
                DetailPanelDrag(contentHeight.value * density, density, scope, travel, requestDismiss)
            }
            LaunchedEffect(page, drag) { drag.reset() }
            Box(Modifier.matchParentSize().drawBehind {
                drawRect(Color.Black.copy(alpha = .24f * drag.scrimFraction * presentation.value))
            }.pointerInput(requestDismiss) { detectTapGestures { requestDismiss() } })
            val availableWidth = (maxWidth - systemPadding.calculateStartPadding(direction) -
                systemPadding.calculateEndPadding(direction) - 48.dp).coerceAtLeast(0.dp)
            val targetWidth = if (layout.centeredDetails) minOf(layout.panelWidth.dp, availableWidth) else maxWidth
            val targetLeft = if (layout.centeredDetails) (maxWidth - targetWidth) / 2 +
                (systemPadding.calculateLeftPadding(direction) - systemPadding.calculateRightPadding(direction)) / 2 else 0.dp
            val targetTop = if (layout.centeredDetails) (maxHeight - surfaceHeight) / 2 + centerShift
                else maxHeight - surfaceHeight
            val destination = PanelMorphBounds(targetLeft.value * density, targetTop.value * density + drag.offset,
                targetWidth.value * density, surfaceHeight.value * density)
            val source = sourceBounds?.takeIf { it.width > 0f && it.height > 0f }?.let { bounds ->
                PanelMorphBounds(bounds.left, bounds.top, bounds.width, bounds.height)
                    .relativeTo(overlayOrigin.x, overlayOrigin.y)
            } ?: PanelMorphBounds(
                destination.left + (destination.width - minOf(destination.width, 184f * density)) / 2,
                destination.top + destination.height - minOf(destination.height, 48f * density),
                minOf(destination.width, 184f * density), minOf(destination.height, 48f * density))
            val frame = PanelMorph.frame(source, destination, presentation.value, 28f * density)
            val shape = RoundedCornerShape((frame.cornerRadius / density).dp)
            // The body is measured at its final size while its surface morphs. Keep
            // that invisible geometry out of hit testing and accessibility until settled.
            val transitioning = presentation.value < 1f || closing
            Layout(modifier = Modifier.offset {
                IntOffset(frame.bounds.left.roundToInt(), frame.bounds.top.roundToInt())
            }.graphicsLayer {
                this.shape = shape
                clip = true
                shadowElevation = (3f + 9f * presentation.value) * density
                alpha = if (overlayReady) PanelMorph.surfaceAlpha(presentation.value) else 0f
            }.background(C.Panel).border(.5.dp, C.Line.copy(alpha = .25f), shape)
                .then(if (transitioning) Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            .changes.forEach { it.consume() }
                    }
                }.clearAndSetSemantics { } else Modifier)
                .semantics { dismiss { requestDismiss(); true } }, content = {
                val padding = if (layout.centeredDetails) Modifier else Modifier.padding(systemPadding)
                CompositionLocalProvider(LocalContentColor provides C.Ink) {
                    Column(Modifier.fillMaxSize().graphicsLayer { alpha = PanelMorph.contentAlpha(presentation.value) }
                        .then(padding).consumeWindowInsets(safeInsets)) { body(drag, contentHeight) }
                }
            }) { measurables, constraints ->
                val contentWidth = destination.width.roundToInt().coerceAtLeast(0)
                val contentHeightPixels = destination.height.roundToInt().coerceAtLeast(0)
                val placeable = measurables.single().measure(Constraints.fixed(contentWidth, contentHeightPixels))
                layout(frame.bounds.width.roundToInt().coerceIn(0, constraints.maxWidth),
                    frame.bounds.height.roundToInt().coerceIn(0, constraints.maxHeight)) {
                    placeable.place(0, 0)
                }
            }
        }
    }
}
