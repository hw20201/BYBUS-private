package com.example.limbuszhcn


import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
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
import com.example.limbuszhcn.ui.theme.LauncherColors as C
internal val LocalPanelEffectsEnabled = staticCompositionLocalOf { true }
internal val LocalMigrationAction = staticCompositionLocalOf<MutableState<(@Composable () -> Unit)?>?> { null }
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
    val closing = panelMorph.closing
    val migrationAction = remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    var settled by remember { mutableStateOf(false) }
    val presentation = panelMorph.presentation
    var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
    var overlayReady by remember { mutableStateOf(false) }
    val requestDismiss: () -> Unit = remember(panelMorph) { panelMorph::returnToCapsule }
    androidx.activity.compose.BackHandler(enabled = !closing, onBack = onBack ?: requestDismiss)
    val sourceReady = sourceBounds?.let { it.width > 0f && it.height > 0f } != true || panelMorph.source != null
    val readyToAnimate = overlayReady && sourceReady
    LaunchedEffect(closing, readyToAnimate, presentation) {
        if (!readyToAnimate || panelMorph.sliding) return@LaunchedEffect
        panelMorph.ownsSource = true
        settled = false
        // This effect owns the job. Capture velocity before cancellation for a smooth quick reversal.
        presentation.animateTo(if (closing) 0f else 1f,
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = if (closing) 760f else 520f,
                visibilityThreshold = .003f),
            initialVelocity = if (closing) panelMorph.exitVelocity else presentation.velocity)
        if (closing) {
            panelMorph.ownsSource = false
            currentDismiss()
        } else settled = true
    }
    DisposableEffect(panelMorph) {
        onDispose { panelMorph.ownsSource = false }
    }
    val body: @Composable (DetailPanelDrag, Dp) -> Unit = { drag, contentHeight ->
      val dragging by remember(drag) { derivedStateOf { drag.offset > 0f } }
      val compact = layout.compactHeight || contentHeight < 480.dp
      val settleDrag: (Float) -> Unit = remember(drag, contentHeight) { settle@{ velocity ->
          if (panelMorph.closing) return@settle
          if (DetailPanelDragPolicy.dismiss(drag.offset / density, contentHeight.value, velocity / density)) {
              drag.stop()
              panelMorph.slideDown(velocity)
          } else drag.rebound(velocity)
      } }
      val bodyDrag = remember(drag, settleDrag) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                if (!panelMorph.closing && source == NestedScrollSource.Drag && available.y < 0 && drag.offset > 0)
                    Offset(0f, drag.drag(available.y)) else Offset.Zero

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (!panelMorph.closing && source == NestedScrollSource.Drag && available.y > 0)
                    Offset(0f, drag.drag(available.y)) else Offset.Zero

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drag.offset == 0f) return Velocity.Zero
                settleDrag(available.y)
                return Velocity(0f, available.y)
            }
        }
      }
        Column(Modifier.fillMaxWidth().height(contentHeight)) {
            Column(Modifier.fillMaxWidth().draggable(rememberDraggableState { if (!panelMorph.closing) drag.drag(it) },
                Orientation.Vertical, startDragImmediately = dragging,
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
                if (page == "migration") migrationAction.value?.invoke()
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
                    LocalDetailDismiss provides requestDismiss, LocalMigrationAction provides migrationAction) {
                    pageStates.SaveableStateProvider(active) {
                        val viewport = Modifier.fillMaxSize().background(C.Panel)
                            .then(if(active=="portal" || active=="feedback") Modifier.imePadding() else Modifier)
                        if (active == "migration") {
                            // Migration owns its scrolling; give it the actual remaining viewport.
                            Column(viewport) {
                                if (compact) navigation(active)
                                Box(Modifier.weight(1f).fillMaxWidth().padding(layout.detailPadding.dp)
                                    .testTag("migration-detail-viewport")) { content(active) }
                                if (compact) footer(active)
                            }
                        } else {
                            val translation = active == "translation"
                            PanelScrollRegion(viewport, viewportModifier = Modifier.testTag("detail-scroll-viewport"),
                                progressiveBlur = translation, footerInset = layout.detailPadding.dp,
                                glassFooter = if (translation) { { footer(active) } } else null) {
                                // A short window must keep the body reachable even with tall actions.
                                if (compact) navigation(active)
                                Column(Modifier.fillMaxWidth().padding(start = layout.detailPadding.dp,
                                    top = layout.detailPadding.dp, end = layout.detailPadding.dp,
                                    bottom = layout.detailPadding.dp + 8.dp)) { content(active) }
                                if (compact && !translation) footer(active)
                            }
                        }
                    }
                }
            }
            if (!compact && page != "translation") footer(page)
        }
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { coordinates ->
        overlayOrigin = coordinates.positionInRoot()
        overlayReady = true
    }.then(if (closing) Modifier.clearAndSetSemantics { } else Modifier.semantics { paneTitle = "详情面板" })) {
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
            val measuredContentHeight = minOf(panelHeight, (maxHeight - safeTop - safeBottom -
                if (layout.centeredDetails) 32.dp else 0.dp).coerceAtLeast(0.dp))
            val closingContentHeight = remember(closing) { measuredContentHeight }
            val contentHeight = if (closing) closingContentHeight else measuredContentHeight
            val centerShift = if (layout.centeredDetails) (safeTop - safeBottom) / 2 else 0.dp
            val surfaceHeight = contentHeight + if (layout.centeredDetails) 0.dp else safeBottom
            val travel = (DetailPanelDragPolicy.travel(maxHeight.value, surfaceHeight.value, layout.centeredDetails) - centerShift.value) * density
            val drag = remember(contentHeight, density, travel) {
                DetailPanelDrag(scope, travel)
            }
            LaunchedEffect(page, drag) { if (!closing) drag.reset() }
            LaunchedEffect(closing, drag) {
                if (closing) drag.stop()
                if (panelMorph.sliding) {
                    drag.slideOut(panelMorph.exitVelocity)
                    panelMorph.ownsSource = false
                    currentDismiss()
                }
            }
            Box(Modifier.matchParentSize().drawBehind {
                drawRect(Color.Black.copy(alpha = .24f * drag.scrimFraction * presentation.value))
            }.then(if (closing) Modifier else Modifier.pointerInput(requestDismiss) {
                detectTapGestures { requestDismiss() }
            }))
            val availableWidth = (maxWidth - systemPadding.calculateStartPadding(direction) -
                systemPadding.calculateEndPadding(direction) - 48.dp).coerceAtLeast(0.dp)
            val targetWidth = if (layout.centeredDetails) minOf(layout.panelWidth.dp, availableWidth) else maxWidth
            val targetLeft = if (layout.centeredDetails) (maxWidth - targetWidth) / 2 +
                (systemPadding.calculateLeftPadding(direction) - systemPadding.calculateRightPadding(direction)) / 2 else 0.dp
            val targetTop = if (layout.centeredDetails) (maxHeight - surfaceHeight) / 2 + centerShift
                else maxHeight - surfaceHeight
            val latestDestination = PanelMorphBounds(targetLeft.value * density, targetTop.value * density,
                targetWidth.value * density, surfaceHeight.value * density)
            val closingDestination = remember(closing) { latestDestination }
            val destination = if (closing) closingDestination else latestDestination
            val source = sourceBounds?.takeIf { it.width > 0f && it.height > 0f }?.let { bounds ->
                PanelMorphBounds(bounds.left, bounds.top, bounds.width, bounds.height)
                    .relativeTo(overlayOrigin.x, overlayOrigin.y)
            } ?: PanelMorphBounds(
                destination.left + (destination.width - minOf(destination.width, 184f * density)) / 2,
                destination.top + destination.height - minOf(destination.height, 48f * density),
                minOf(destination.width, 184f * density), minOf(destination.height, 48f * density))
            // The body is measured at its final size while its surface morphs. Keep
            // that invisible geometry out of hit testing and accessibility until settled.
            val input = when {
                closing -> Modifier.clearAndSetSemantics { }
                !settled -> Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            .changes.forEach { it.consume() }
                    }
                }.clearAndSetSemantics { }
                else -> Modifier.semantics { dismiss { requestDismiss(); true } }
            }
            val dragging by remember(drag) { derivedStateOf { drag.offset > 0f } }
            PanelMorphSurface(source, destination, panelMorph,
                modifier = Modifier.testTag("detail-morph-shell").then(input),
                // A tap during rebound must still arrive at the exact home position.
                dragOffset = { drag.offset * presentation.value.coerceIn(0f, 1f) }) {
                val padding = if (layout.centeredDetails) Modifier else Modifier.padding(systemPadding)
                CompositionLocalProvider(LocalContentColor provides C.Ink,
                    LocalPanelEffectsEnabled provides (settled && !closing && !dragging)) {
                    Column(Modifier.fillMaxSize().then(padding).consumeWindowInsets(safeInsets)) { body(drag, contentHeight) }
                }
            }
        }
    }
}
