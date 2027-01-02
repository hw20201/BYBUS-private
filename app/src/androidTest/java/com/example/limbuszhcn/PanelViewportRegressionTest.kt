package com.example.limbuszhcn

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.*
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.example.limbuszhcn.container.ContainerStatus
import com.example.limbuszhcn.migration.MigrationScreen
import com.example.limbuszhcn.migration.MigrationState
import com.example.limbuszhcn.selfupdate.AppUpdateState
import com.example.limbuszhcn.stamina.StaminaProvider
import com.example.limbuszhcn.stamina.StaminaReminders
import com.example.limbuszhcn.translation.SourceState
import com.example.limbuszhcn.translation.TranslationSource
import com.example.limbuszhcn.translation.TranslationSources
import com.example.limbuszhcn.ui.theme.LimbusZhCNTheme
import com.example.limbuszhcn.update.AuroraGameCheck
import com.example.limbuszhcn.update.GameChannelCheck
import com.example.limbuszhcn.update.GameInstallReview
import com.example.limbuszhcn.update.GameMirror
import com.example.limbuszhcn.update.GameOffer
import com.example.limbuszhcn.update.PlayPart
import com.example.limbuszhcn.update.PlayPatchBase
import com.example.limbuszhcn.update.PlayPlan
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real panel viewports, with no game host, network calls or persisted first-visit prompts. */
@RunWith(AndroidJUnit4::class)
class PanelViewportRegressionTest {
    @get:Rule val compose = createComposeRule()

    private fun panelOutput(name: String): File? =
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { output ->
            val directory = File(output, "panel-screenshots")
            check(directory.isDirectory || directory.mkdirs())
            File(directory, name)
        }

    // Save the very frame being asserted. Gradle pulls this directory off the
    // emulator before uninstalling the app. No storage permission is needed.
    private fun SemanticsNodeInteraction.screenshot(name: String): PixelMap {
        val image = captureToImage()
        panelOutput("$name.png")?.outputStream()?.use {
            check(image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        return image.toPixelMap()
    }

    @Test fun migrationImportAndExportKeepTheWholeLastParagraphReachable() {
        var refreshes = 0
        showCompactPanel("migration") {
            MigrationScreen(MigrationState(), onBack = {}, onRefresh = { refreshes++ }, onMigrate = {},
                onSelectFile = {}, onOpenLegacy = {}, onFinish = {}, quick = true, embedded = true)
        }

        val refresh = compose.onNodeWithContentDescription("重新检测")
        val tabs = compose.onNodeWithContentDescription("迁移方向：迁出").getBoundsInRoot()
        val icon = refresh.getBoundsInRoot()
        val close = compose.onNodeWithContentDescription("关闭面板").getBoundsInRoot()
        assertTrue("Refresh must share the fixed header and leave the tabs their full row",
            icon.right <= close.left && icon.top < close.bottom && icon.bottom > close.top &&
                icon.width >= 48.dp && icon.bottom <= tabs.top)
        val card = compose.onNodeWithTag("migration-full-game-card").getUnclippedBoundsInRoot()
        val heading = compose.onNodeWithText("完整游戏", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Tabs and the highlighted card need separate, full-height rows",
            tabs.height >= 48.dp && card.top >= tabs.bottom + 12.dp && heading.top >= card.top + 19.dp)
        compose.onNodeWithTag(PanelHost).screenshot("migration-import")
        refresh.assertIsEnabled().performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, refreshes) }
        assertFullText(compose.onNodeWithText("完整游戏", useUnmergedTree = true), MigrationViewport)
        compose.onNodeWithTag(MigrationViewport).performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNodeWithText("仅资源", useUnmergedTree = true).performScrollTo()
        assertFullText(compose.onNodeWithText("仅资源", useUnmergedTree = true), MigrationViewport)
        scrollToEdge(MigrationViewport, end = true)
        assertEquals(icon, refresh.getBoundsInRoot())
        assertFullText(compose.onNodeWithText(MigrationTail, useUnmergedTree = true), MigrationViewport)
        assertViewportHasSafeBottomEdge()

        scrollToEdge(MigrationViewport, end = false)
        compose.onNodeWithContentDescription("迁移方向：迁出").performClick()
        compose.waitForIdle()
        assertFullText(compose.onNodeWithText("完整游戏", useUnmergedTree = true), MigrationViewport)
        scrollToEdge(MigrationViewport, end = true)
        assertFullText(compose.onNodeWithText(MigrationTail, useUnmergedTree = true), MigrationViewport)
        assertViewportHasSafeBottomEdge()
    }

    @Test fun pendingMigrationRetainsTheHeaderAndDisablesRefreshDuringInspection() {
        var state by mutableStateOf(MigrationState(pending = true, hasLegacy = true))
        showCompactPanel("migration") {
            MigrationScreen(state, onBack = {}, onRefresh = { state = state.copy(busy = true) },
                onMigrate = {}, onSelectFile = {}, onOpenLegacy = {}, onFinish = {},
                quick = true, embedded = true)
        }
        val refresh = compose.onNodeWithContentDescription("重新检测")
        val title = compose.onNodeWithContentDescription("关闭面板").getBoundsInRoot()
        val icon = refresh.getBoundsInRoot()
        assertTrue(icon.right <= title.left && icon.top < title.bottom && icon.bottom > title.top)
        compose.onNodeWithContentDescription("迁移方向：迁出").assertDoesNotExist()
        refresh.performTouchInput { click() }
        refresh.assertIsNotEnabled()
        assertEquals(icon, refresh.getBoundsInRoot())
        compose.onNodeWithText("正在检测").assertIsDisplayed()
    }

    @Test fun translationCenterKeepsFirstCoverageAndLastTextWholeAtLargeFontScale() {
        val selected = TranslationSources.OFFICIAL
        var checks = 0
        val state = LauncherUiState(container = ContainerStatus(true, true, ""), sources = SourceState(
            sources = listOf(selected) + (1..3).map { index ->
                TranslationSource("local-viewport-$index", "自定义汉化源 $index")
            }, message = TranslationTail, officialDownloadTimes = mapOf(1L to 1L)))
        showCompactPanel("translation", footer = { {
            TranslationUpdateControls(state, { checks++ })
        } }) {
            TranslationSourcesPane(state, TranslationActions(), onAi = {})
        }

        val first = compose.onAllNodesWithText(selected.name, useUnmergedTree = true).onFirst()
        assertFullText(first, DetailViewport)
        for (label in listOf("汉化覆盖", "导入汉化包", "AI 翻译", "导出汉化包", "卸载汉化文件", TranslationTail)) {
            val text = compose.onNodeWithText(label, useUnmergedTree = true)
            text.performScrollTo()
            val viewport = compose.onNodeWithTag(DetailViewport).getBoundsInRoot()
            val bounds = text.getUnclippedBoundsInRoot()
            val delta = ((bounds.top + bounds.bottom) - (viewport.top + viewport.bottom)) / 2f
            scrollBy(DetailViewport, with(compose.density) { delta.toPx() })
            assertFullText(text, DetailViewport)
        }
        scrollToEdge(DetailViewport, end = true)
        assertFullText(compose.onNodeWithText(UpdateAction, useUnmergedTree = true), DetailViewport)
        val tail = compose.onNodeWithText(TranslationTail, useUnmergedTree = true).getBoundsInRoot()
        assertTrue("Last paragraph must clear the floating button",
            tail.bottom < compose.onNodeWithText(UpdateAction).getBoundsInRoot().top)
        compose.onNodeWithText(UpdateAction).assertIsEnabled().performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, checks) }
        scrollToEdge(DetailViewport, end = false)
        assertFullText(first, DetailViewport)
    }

    @Test fun translationUpdateStaysAboveTheBottomInsetOnTallPanels() {
        val state = LauncherUiState(container = ContainerStatus(true, true, ""))
        var checks = 0
        showCompactPanel("translation", height = 640.dp, footer = { {
            TranslationUpdateControls(state, { checks++ })
        } }) {
            TranslationSourcesPane(state, TranslationActions(), onAi = {})
        }
        val button = compose.onNodeWithText(UpdateAction)
        val initial = button.getBoundsInRoot()
        compose.onNodeWithTag(PanelHost).screenshot("translation-start")
        scrollToEdge(DetailViewport, end = true)
        compose.onNodeWithTag(PanelHost).screenshot("translation-end")
        assertFullText(compose.onNodeWithText("卸载汉化文件", useUnmergedTree = true), DetailViewport)
        assertFullText(compose.onNodeWithText(UpdateAction, useUnmergedTree = true), MorphShell)
        assertEquals(initial, button.getBoundsInRoot())
        val viewport = compose.onNodeWithTag(DetailViewport).getBoundsInRoot()
        val last = compose.onNodeWithText("卸载汉化文件", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("Scroll layer must extend behind the glass", viewport.bottom > initial.bottom)
        assertTrue("Last action must scroll clear of the glass", last.bottom < initial.top)
        button.assertIsEnabled().performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, checks) }
    }

    @Test fun shortTranslationWindowScrollsTheActionIntoViewWithoutCoveringTheLastRow() {
        val state = LauncherUiState(container = ContainerStatus(true, true, ""))
        var checks = 0
        showCompactPanel("translation", height = 340.dp, footer = { {
            TranslationUpdateControls(state, { checks++ })
        } }) {
            TranslationSourcesPane(state, TranslationActions(), onAi = {})
        }
        val button = compose.onNodeWithText(UpdateAction)
        button.assertIsNotDisplayed()
        scrollToEdge(DetailViewport, end = true)
        assertFullText(compose.onNodeWithText(UpdateAction, useUnmergedTree = true), DetailViewport)
        val last = compose.onNodeWithText("卸载汉化文件", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(last.bottom < button.getBoundsInRoot().top)
        button.assertIsEnabled().performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, checks) }
    }

    @Test fun translationFeedbackResizesTheGlassAndKeepsRetryReachable() {
        var state by mutableStateOf(LauncherUiState(container = ContainerStatus(true, true, ""),
            stage = "检查汉化包更新", busy = true, message = "正在检查汉化包",
            workProgress = WorkProgress(1, 2)))
        var retries = 0
        showCompactPanel("translation", footer = { {
            TranslationUpdateControls(state) { retries++ }
        } }) {
            TranslationSourcesPane(state, TranslationActions(), onAi = {})
        }
        compose.onNodeWithContentDescription("汉化更新进度").assertIsDisplayed()
        compose.onNodeWithText(UpdateAction).assertDoesNotExist()
        val glass = compose.onNodeWithContentDescription("汉化更新操作")
        val before = glass.getBoundsInRoot()
        val failure = "未能连接汉化源，请检查网络后重试。".repeat(4)
        compose.runOnIdle { state = state.copy(busy = false, failed = true, message = failure) }
        scrollToEdge(DetailViewport, end = true)
        compose.onNodeWithText(failure, useUnmergedTree = true).assertIsDisplayed()
        val after = glass.getBoundsInRoot()
        assertTrue("Feedback must grow upward", after.bottom == before.bottom && after.top < before.top)
        compose.onNodeWithTag(PanelHost).screenshot("translation-retry")
        val last = compose.onNodeWithText("卸载汉化文件", useUnmergedTree = true)
        assertFullText(last, DetailViewport)
        assertTrue(last.getBoundsInRoot().bottom < after.top)
        assertFullText(compose.onNodeWithText(UpdateAction, useUnmergedTree = true), DetailViewport)
        compose.onNodeWithText(UpdateAction).assertIsEnabled().performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, retries) }
    }

    @Test fun applicationUpdateKeepsCancelVisibleAboveScrollingNotes() {
        var cancelled = 0
        val state = AppUpdateState(1L, busy = true, progress = 46, message = "正在下载更新，请保持网络连接。".repeat(8))
        showCompactPanel("app-update", footer = { {
            AppUpdateControls(state, LauncherUiState(), {}, {}, { cancelled++ })
        } }) {
            Box(Modifier.height(820.dp))
            Text("更新说明末行")
        }
        val cancel = compose.onNodeWithContentDescription("取消更新")
        val initial = cancel.getBoundsInRoot()
        val glass = compose.onNodeWithContentDescription("应用更新操作")
        val viewport = compose.onNodeWithTag(DetailViewport).getBoundsInRoot()
        assertTrue("The list extends behind the action", glass.getBoundsInRoot().bottom < viewport.bottom)
        scrollToEdge(DetailViewport, end = true)
        assertEquals(initial, cancel.getBoundsInRoot())
        assertTrue(compose.onNodeWithText("更新说明末行").getBoundsInRoot().bottom < glass.getBoundsInRoot().top)
        compose.onNodeWithText("46%", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("应用更新进度").assertIsDisplayed()
        compose.onNodeWithTag(PanelHost).screenshot("app-update")
        cancel.assertIsDisplayed().performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, cancelled) }
    }

    private fun staminaTestApp(): Context {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext
        instrumentation.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.POST_NOTIFICATIONS)
        compose.waitUntil(5_000) {
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
                app.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        }
        return app
    }

    private fun pendingStaminaAlarm(app: Context, due: Long): PendingIntent? =
        PendingIntent.getBroadcast(app, 0, StaminaReminders.alarmIntent(app, due),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE)

    private fun assertStaminaChannel(app: Context) {
        val channel = requireNotNull(app.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(StaminaReminders.CHANNEL_ID))
        assertEquals("体力满通知", channel.name.toString())
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.importance)
    }

    @Test @SdkSuppress(minSdkVersion = 33)
    fun staminaPermissionDenialLeavesRemindersOffAndOffersSettings() {
        // Revoking the app's runtime permission would kill the instrumentation
        // process. Inject a denial for this panel without changing other tests.
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val denied = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun checkSelfPermission(permission: String): Int =
                if (permission == Manifest.permission.POST_NOTIFICATIONS) PackageManager.PERMISSION_DENIED
                else super.checkSelfPermission(permission)
        }
        var requested: String? = null
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>,
                    input: I, options: ActivityOptionsCompat?) {
                    requested = input as? String
                    dispatchResult(requestCode, Activity.RESULT_CANCELED, null)
                }
            }
        }
        assertFalse(StaminaReminders.snapshot(app).enabled)
        try {
            showCompactPanel("stamina", height = 580.dp) {
                CompositionLocalProvider(LocalContext provides denied, LocalActivityResultRegistryOwner provides owner) {
                    StaminaReminderPane()
                }
            }
            compose.waitUntil(5_000) { compose.onAllNodesWithText("开启提醒").fetchSemanticsNodes().isNotEmpty() }
            val toggle = compose.onNodeWithText("开启提醒")
            compose.onNodeWithText("打开通知设置").assertDoesNotExist()
            toggle.assertIsOff().performClick()
            compose.runOnIdle { assertEquals(Manifest.permission.POST_NOTIFICATIONS, requested) }
            compose.onNodeWithText("打开通知设置").performScrollTo().assertIsDisplayed().assertIsEnabled()
            toggle.assertIsOff()
            compose.onNodeWithText("手动校准").assertDoesNotExist()
            assertFalse(StaminaReminders.snapshot(app).enabled)
        } finally {
            StaminaReminders.setEnabled(app, false)
        }
    }

    @Test @SdkSuppress(minSdkVersion = 33)
    fun staminaReminderCanBeCalibratedAndCancelledWithoutDisablingIt() {
        val app = staminaTestApp()
        val lesson = GuideBook.find(GuideBook.detail("stamina"))
        assertEquals("stamina", GuideRoutes.panels[lesson.key])
        assertEquals(lesson.steps.size, GuideDestinations.steps(lesson.key).size)
        fun awaitText(text: String) = compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().size == 1
        }

        // The disposable CI installation starts with reminders off.
        assertFalse(StaminaReminders.snapshot(app).enabled)
        try {
            showCompactPanel("stamina", height = 580.dp) { page ->
                LauncherDetails(page, LauncherUiState(), onGameStore = {}, onAppUpdate = {}, onTranslation = {},
                    onExport = {}, onSettings = {}, onMigration = {}, onRepair = {}, onClearData = {},
                    onGoogleSettings = {}, onRefresh = {}, onAbout = {})
            }
            awaitText("开启提醒")
            val toggle = compose.onNodeWithText("开启提醒")
            toggle.assertIsOff().performClick()
            awaitText("手动校准")
            toggle.assertIsOn()
            assertStaminaChannel(app)
            compose.onNodeWithText("手动校准").performScrollTo().assertIsEnabled().performClick()
            val fields = compose.onAllNodes(hasSetTextAction())
            val save = compose.onNodeWithText("保存")
            fields.assertCountEquals(3)
            fields[0].performTextReplacement("120")
            fields[1].performTextReplacement("120")
            save.assertIsNotEnabled()
            fields[0].performTextReplacement("118")
            fields[2].performTextReplacement("361")
            save.assertIsNotEnabled()
            fields[2].performTextReplacement("90")
            val before = System.currentTimeMillis()
            save.assertIsEnabled().performClick()
            awaitText("118 / 120")
            val scheduled = StaminaReminders.snapshot(app)
            assertTrue(scheduled.manual)
            // Two points to go, with 90 seconds left to the first one.
            val due = requireNotNull(scheduled.dueAtMillis)
            assertTrue(due in (before + 450_000)..(System.currentTimeMillis() + 450_000))
            assertTrue(pendingStaminaAlarm(app, due) != null)
            compose.onNodeWithText("取消本次提醒").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag(PanelHost).screenshot("stamina-reminder")
            compose.onNodeWithText("取消本次提醒").performClick()
            awaitText("暂无提醒")
            toggle.assertIsOn()
            assertTrue(StaminaReminders.snapshot(app).dueAtMillis == null)
            assertTrue(pendingStaminaAlarm(app, due) == null)
            toggle.performScrollTo().performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("手动校准").fetchSemanticsNodes().isEmpty() }
            toggle.assertIsOff()
            assertFalse(StaminaReminders.snapshot(app).enabled)
        } finally {
            StaminaReminders.setEnabled(app, false)
        }
    }

    @Test @SdkSuppress(minSdkVersion = 33)
    fun staminaGameReportsReplaceRestoreAndClearThePendingReminder() {
        val app = staminaTestApp()
        fun report(current: Int) {
            assertTrue(StaminaProvider.report(app, app.packageName, current, 120))
        }
        fun snapshot() = StaminaReminders.snapshot(app)
        assertFalse(snapshot().enabled)
        try {
            StaminaReminders.ensureChannel(app)
            StaminaReminders.setEnabled(app, true)
            val before = System.currentTimeMillis()
            report(118)
            val first = snapshot()
            assertFalse(first.manual)
            assertEquals(118, first.current)
            assertEquals(120, first.maximum)
            val firstDue = requireNotNull(first.dueAtMillis)
            assertTrue(firstDue in (before + 720_000)..(System.currentTimeMillis() + 720_000))
            assertTrue(pendingStaminaAlarm(app, firstDue) != null)
            report(118)
            assertEquals(first, snapshot())
            report(98)
            val spent = snapshot()
            val spentDue = requireNotNull(spent.dueAtMillis)
            assertTrue(spentDue > firstDue)
            assertTrue(pendingStaminaAlarm(app, firstDue) == null)
            assertTrue(pendingStaminaAlarm(app, spentDue) != null)
            StaminaReminders.restore(app)
            assertEquals(spent, snapshot())
            report(120)
            assertTrue(snapshot().dueAtMillis == null)
            assertTrue(pendingStaminaAlarm(app, spentDue) == null)
            StaminaReminders.setEnabled(app, false)
            report(90)
            assertFalse(snapshot().enabled)
            assertTrue(snapshot().dueAtMillis == null)
        } finally {
            StaminaReminders.setEnabled(app, false)
        }
    }

    @Test @SdkSuppress(minSdkVersion = 33)
    fun staminaAlarmPostsOnceAndIgnoresReplacedCancelledAndDisabledReminders() {
        val app = staminaTestApp()
        val manager = app.getSystemService(NotificationManager::class.java)
        fun notices() = manager.activeNotifications.filter { it.notification.channelId == StaminaReminders.CHANNEL_ID }
        fun schedule(seconds: Int): Long {
            assertTrue(StaminaReminders.scheduleManual(app, 119, 120, seconds))
            return requireNotNull(StaminaReminders.snapshot(app).dueAtMillis)
        }
        fun replayExpired(due: Long) {
            compose.waitUntil(5_000) { System.currentTimeMillis() >= due }
            // Wait for the manifest receiver (including goAsync) before checking for side effects.
            val finished = CountDownLatch(1)
            app.sendOrderedBroadcast(StaminaReminders.alarmIntent(app, due), null, object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = finished.countDown()
            }, null, 0, null, null)
            assertTrue("Alarm receiver did not complete", finished.await(5, TimeUnit.SECONDS))
            assertTrue(notices().isEmpty())
        }

        assertFalse(StaminaReminders.snapshot(app).enabled)
        try {
            StaminaReminders.ensureChannel(app)
            StaminaReminders.setEnabled(app, true)
            assertStaminaChannel(app)
            val replaced = schedule(1)
            val replacement = schedule(300)
            assertTrue(pendingStaminaAlarm(app, replaced) == null)
            assertTrue(pendingStaminaAlarm(app, replacement) != null)
            replayExpired(replaced)
            assertEquals(replacement, StaminaReminders.snapshot(app).dueAtMillis)

            val cancelled = schedule(1)
            StaminaReminders.cancel(app)
            assertTrue(pendingStaminaAlarm(app, cancelled) == null)
            replayExpired(cancelled)
            assertTrue(StaminaReminders.snapshot(app).enabled)
            assertTrue(StaminaReminders.snapshot(app).dueAtMillis == null)

            // Simulate the loss of system alarms at reboot while keeping app data.
            val due = schedule(5)
            val pending = requireNotNull(pendingStaminaAlarm(app, due))
            app.getSystemService(AlarmManager::class.java).cancel(pending)
            pending.cancel()
            assertTrue(pendingStaminaAlarm(app, due) == null)
            StaminaReminders.restore(app)
            assertTrue(System.currentTimeMillis() < due)
            assertTrue(pendingStaminaAlarm(app, due) != null)
            assertTrue(notices().isEmpty())
            // Android can batch inexact alarms. Only a real AlarmManager delivery
            // can satisfy this check on the foreground, awake CI emulator.
            compose.waitUntil(45_000) { notices().size == 1 && StaminaReminders.snapshot(app).dueAtMillis == null }
            assertTrue(System.currentTimeMillis() >= due)
            assertTrue(StaminaReminders.snapshot(app).enabled)
            val posted = notices().single()
            assertTrue(posted.postTime >= due)
            assertTrue(posted.notification.smallIcon != null)
            val open = requireNotNull(posted.notification.contentIntent)
            assertTrue(open.isActivity && open.isImmutable)
            assertEquals(app.packageName, open.creatorPackage)
            panelOutput("stamina-delivery.txt")?.writeText("alarm\n")
            manager.cancel(posted.tag, posted.id)
            compose.waitUntil(5_000) { notices().isEmpty() }
            replayExpired(due)

            val disabled = schedule(1)
            StaminaReminders.setEnabled(app, false)
            assertTrue(pendingStaminaAlarm(app, disabled) == null)
            replayExpired(disabled)
            assertFalse(StaminaReminders.snapshot(app).enabled)
            assertTrue(StaminaReminders.snapshot(app).dueAtMillis == null)
        } finally {
            StaminaReminders.setEnabled(app, false)
            notices().forEach { manager.cancel(it.tag, it.id) }
        }
    }

    @Test fun firstInstallChecksInLauncherAndRetriesWithoutOpeningAStore() {
        val offer = GameOffer(517, "1.122.1", 1_561_594_846, true)
        var state by mutableStateOf(LauncherUiState(container = ContainerStatus(true, false, "")))
        var checks = 0
        var requested: GameOffer? = null
        fun external(): Unit = error("Unexpected store, file picker, or system install")
        showCompactPanel("updates", height = 580.dp) {
            GameUpdatesPane(state, ::external, { external() }, { external() }, ::external, ::external,
                ::external, ::external, onCheckIndependent = {
                    checks++
                    state = if (checks == 1) state.copy(onlineIssue = "下载源暂不可用")
                    else state.copy(onlineIssue = null, onlineGame = GameChannelCheck(offer, offer))
                }, onDownloadIndependent = { requested = it })
        }
        compose.onNodeWithText("下载源暂不可用").assertExists()
        compose.onNodeWithText("检查 Google Play 更新").assertDoesNotExist()
        compose.onNodeWithText("重新检查").performScrollTo().performClick()
        compose.onNodeWithText("可安装 1.122.1").assertExists()
        compose.runOnIdle { assertEquals(2, checks); assertTrue(requested == null) }
        compose.onNodeWithText("完整下载 · ", substring = true).performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(offer, requested); assertFalse(state.independent) }
    }

    @Test fun followingDesktopCanDownloadAndDeclineOrConfirmTheIndependentUpdate() {
        val offer = GameOffer(517, "1.122.1", 1_561_594_846, true)
        var state by mutableStateOf(LauncherUiState(installedVersion = 511, installedVersionName = "1.121.1",
            desktopVersion = 511, desktopName = "1.121.1", canResumeGame = true,
            container = ContainerStatus(true, true, "", importedVersionCode = 511, importSource = "installed"),
            onlineGame = GameChannelCheck(offer, offer)))
        var confirmed = 0
        fun external(): Unit = error("Unexpected store, file picker, or mode switch")
        showCompactPanel("updates", height = 580.dp) {
            GameUpdatesPane(state, ::external, { external() }, { external() }, ::external, ::external,
                onInstall = { confirmed++ }, onCancel = { state = state.copy(gameInstallReview = null) },
                onChangeMode = { external() }, onImportPrivate = ::external, onCheckIndependent = ::external,
                onDownloadIndependent = {
                    assertEquals(offer, it)
                    state = state.copy(gameInstallReview = GameInstallReview(it.name, it.code, 3, it.size, true))
                })
        }
        compose.onNodeWithText("1.121.1 → 1.122.1").assertExists()
        compose.onNodeWithText("检查 Google Play 更新").assertDoesNotExist()
        val download = compose.onNodeWithText("完整下载 · ", substring = true)
        download.performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(PanelHost).screenshot("game-direct-update")
        download.performClick()
        download.assertDoesNotExist()
        compose.onNodeWithText("取消导入").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(0, confirmed); assertTrue(state.canResumeGame && !state.independent) }
        download.performScrollTo().performClick()
        compose.onNodeWithText("退出游戏并更新独立副本").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, confirmed) }
    }

    @Test fun playUpdatesAreManualAndAnUnknownGameSessionRequiresExplicitExit() {
        val names = listOf("base", "UnityDataAssetPack", "config.arm64_v8a")
        val files = names.map { File("snapshot/$it.apk").toPath() }
        val parts = names.mapIndexed { index, name ->
            PlayPart(name, "https://play.googleapis.com/test", 100_000_000L, "a".repeat(64), 25_000_000L,
                PlayPatchBase(files[index], "b".repeat(40), if (index == 1) 2 else 3))
        }
        val offer = GameOffer(517, "1.122.1", parts.sumOf { it.size }, true, GameMirror.AuroraPlay, play = PlayPlan(514, parts))
        val container = ContainerStatus(true, true, "", importedVersionCode = 514, importSource = "independent")
        var state by mutableStateOf(LauncherUiState(installedVersion = 514, installedVersionName = "1.122.0",
            independent = true, container = container, onlineIssue = "其他下载源暂不可用"))
        var checks = 0
        var confirmed = 0
        fun external(): Unit = error("Unexpected store, file picker, or system install")
        showCompactPanel("updates", height = 580.dp) {
            GameUpdatesPane(state, ::external, { external() }, { external() }, ::external, ::external,
                onInstall = { confirmed++ },
                onCancel = { state = state.copy(gameInstallReview = null, auroraReview = null) },
                onCheckIndependent = ::external,
                onCheckAurora = {
                    checks++
                    state = if (checks == 1) state.copy(auroraIssue = "Google Play 暂不可用")
                        else state.copy(auroraIssue = null,
                            auroraGame = AuroraGameCheck(state.downloadTarget, files, GameChannelCheck(offer, offer)))
                },
                onDownloadIndependent = {
                    assertTrue(it === offer)
                    state = state.copy(gameInstallReview = GameInstallReview(it.name, it.code, 3, it.size, true),
                        auroraReview = requireNotNull(state.auroraGame))
                })
        }
        compose.runOnIdle { assertEquals(0, checks) }
        val check = compose.onNodeWithText("检查 Google Play 更新")
        val download = compose.onNodeWithText("下载并更新独立副本")
        download.assertDoesNotExist()
        check.performScrollTo().performClick()
        compose.onNodeWithText("Google Play 暂不可用").assertExists()
        check.performScrollTo().performClick()
        val size = android.text.format.Formatter.formatFileSize(InstrumentationRegistry.getInstrumentation().targetContext,
            offer.downloadBytes)
        compose.onNodeWithText("增量更新 · 预计下载 $size").assertExists()
        download.performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(PanelHost).screenshot("game-play-update")
        download.performClick()
        download.assertDoesNotExist()
        compose.onNodeWithText("交给系统安装").assertDoesNotExist()
        compose.onNodeWithText("取消导入").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(0, confirmed); assertEquals(2, checks); assertFalse(state.canResumeGame) }
        download.performScrollTo().performClick()
        compose.onNodeWithText("退出游戏并更新独立副本").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, confirmed) }
    }

    @Test fun projectActionStaysFixedAndReleasesItsSpaceWhenRemoved() {
        var selected by mutableStateOf(false)
        showCompactPanel("project", footer = {
            if (selected) null else ({
                UpdateActionCard(null, Glyph.Translation, busy = false, description = "选择汉化源",
                    progressDescription = "", action = "使用此汉化源", onAction = { selected = true })
            })
        }) {
            Box(Modifier.height(820.dp))
            Text("项目说明末行")
        }
        val action = compose.onNodeWithText("使用此汉化源")
        val initial = action.getBoundsInRoot()
        scrollToEdge(DetailViewport, end = true)
        assertEquals(initial, action.getBoundsInRoot())
        val last = compose.onNodeWithText("项目说明末行")
        val before = last.getBoundsInRoot().bottom
        assertTrue(before < initial.top)
        action.performTouchInput { click() }
        action.assertDoesNotExist()
        scrollToEdge(DetailViewport, end = true)
        assertTrue("Remove the entire footer reservation", last.getBoundsInRoot().bottom > before + 48.dp)
    }

    @Test fun migrationCardsKeepSideRoomForTheirShadowsInsideTheScrollLayer() {
        showCompactPanel("migration") {
            MigrationScreen(MigrationState(), onBack = {}, onRefresh = {}, onMigrate = {},
                onSelectFile = {}, onOpenLegacy = {}, onFinish = {}, quick = true, embedded = true)
        }
        val viewport = compose.onNodeWithTag(MigrationViewport).getBoundsInRoot()
        val card = compose.onNodeWithTag("migration-full-game-card").getBoundsInRoot()
        assertTrue("Card must leave shadow room on the left: ${card.left - viewport.left}",
            card.left >= viewport.left + 12.dp)
        assertTrue("Card must leave shadow room on the right: ${viewport.right - card.right}",
            card.right <= viewport.right - 12.dp)
    }

    @Test
    fun floatingPanelSitsInsideTheHostWithMarginsOnEverySide() {
        showCompactPanel("migration") { Text("浮空面板") }
        val host = compose.onNodeWithTag(PanelHost).getBoundsInRoot()
        val shell = compose.onNodeWithTag(MorphShell).getBoundsInRoot()
        assertTrue("Left margin: ${shell.left - host.left}", shell.left > host.left + 8.dp)
        assertTrue("Right margin: ${host.right - shell.right}", shell.right < host.right - 8.dp)
        assertTrue("Top margin: ${shell.top - host.top}", shell.top > host.top + 8.dp)
        assertTrue("Bottom margin: ${host.bottom - shell.bottom}", shell.bottom < host.bottom - 8.dp)
    }

    @Test
    fun holdingThePanelInADragKeepsTheHeaderFade() {
        showCompactPanel("tools") {
            Canvas(Modifier.fillMaxWidth().height(900.dp)) { drawRect(Color.Black) }
        }
        val viewport = compose.onNodeWithTag(DetailViewport)
        val density = compose.density
        val top = with(density) { 8.dp.roundToPx() }
        val body = with(density) { 64.dp.roundToPx() }
        fun assertFade(name: String) {
            val pixels = viewport.screenshot(name)
            val x = pixels.width / 2
            val fade = pixels[x, top].red
            val clear = pixels[x, body].red
            assertTrue("Expected the top fade over black content, got $fade vs $clear", fade > clear + .08f)
            assertTrue("Expected clear content below the fade, got $clear", clear < .05f)
        }
        // Clear the panel's content padding, then check the same fade during a held drag.
        scrollBy(DetailViewport, with(density) { 100.dp.toPx() })
        assertFade("header-rest")
        val initial = viewport.getBoundsInRoot()
        val handle = compose.onNodeWithContentDescription("下拉关闭面板")
        handle.performTouchInput {
            down(center)
            moveBy(Offset(0f, 32.dp.toPx()), delayMillis = 100L)
        }
        compose.waitForIdle()
        assertTrue("Panel must actually move", viewport.getBoundsInRoot().top > initial.top)
        assertFade("header-drag")
        handle.performTouchInput { up() }
    }

    @Test fun headerFadesInFromOnePixelAndClearsAtTheOrigin() {
        compose.setContent {
            PanelScrollRegion(Modifier.requiredSize(240.dp, 300.dp),
                viewportModifier = Modifier.testTag(DetailViewport), background = Color.White,
                contentPadding = PaddingValues(0.dp)) {
                Canvas(Modifier.fillMaxWidth().height(720.dp)) { drawRect(Color.Black) }
            }
        }
        val viewport = compose.onNodeWithTag(DetailViewport)
        fun PixelMap.sample(y: Int): Float {
            // Interpolate between pixel centres, including at fractional densities.
            val position = with(compose.density) { y.dp.toPx() } - .5f
            val row = position.toInt()
            val a = this[width / 2, row].red
            val b = this[width / 2, row + 1].red
            return a + (position - row) * (b - a)
        }
        val ramp = with(compose.density) { 8.dp.toPx() }
        assertTrue(viewport.screenshot("fade-start").sample(2) < .01f)
        scrollBy(DetailViewport, 1f)
        assertTrue("No opaque first-frame scrim", viewport.screenshot("fade-first-pixel").sample(2) < .1f)
        scrollBy(DetailViewport, ramp / 2 - 1f)
        assertEquals(.50f, viewport.screenshot("fade-half").sample(2), .05f)
        scrollBy(DetailViewport, ramp / 2)
        val pixels = viewport.screenshot("fade-full")
        assertEquals(1f, pixels.sample(2), .03f)
        // FlowCat's FloatingHeader: an opaque lead-in hides the viewport's top
        // clip, then eight easeInOut steps stretch the fade across 48dp.
        assertEquals(1f, pixels.sample(10), .03f)
        assertEquals(.87f, pixels.sample(20), .05f)
        assertEquals(.76f, pixels.sample(24), .05f)
        assertEquals(.50f, pixels.sample(32), .05f)
        assertEquals(.24f, pixels.sample(40), .05f)
        assertEquals(.06f, pixels.sample(48), .05f)
        assertTrue(pixels.sample(60) < .01f)
        scrollToEdge(DetailViewport, end = false)
        assertTrue(viewport.screenshot("fade-return").sample(2) < .01f)
    }

    @Test
    @SdkSuppress(minSdkVersion = 33)
    fun translationGlassRefractsOnlyTheScrollingStripeInsideTheButton() {
        val state = LauncherUiState(container = ContainerStatus(true, true, ""))
        compose.setContent {
            LimbusZhCNTheme {
                PanelScrollRegion(Modifier.requiredSize(300.dp, 316.dp),
                    viewportModifier = Modifier.testTag(DetailViewport), background = Color.White,
                    contentPadding = PaddingValues(0.dp), footerInset = 24.dp,
                    glassFooter = { TranslationUpdateControls(state) {} }) {
                    Canvas(Modifier.fillMaxWidth().height(720.dp)) {
                        drawRect(Color.White)
                        drawRect(Color.Black, Offset(0f, 360.dp.toPx()), Size(size.width, 7.dp.toPx()))
                    }
                }
            }
        }
        val viewport = compose.onNodeWithTag(DetailViewport)
        val button = compose.onNodeWithContentDescription("汉化更新操作")
        val initial = button.getBoundsInRoot()
        val top = initial.top - viewport.getBoundsInRoot().top
        val density = compose.density
        // Put the stripe 9dp below the measured rim. At 4dp only a working
        // lens can see it. An unfiltered control column stays in the gutter.
        scrollBy(DetailViewport, with(density) { (360.dp - top - 9.dp).toPx() })
        val stripe = viewport.screenshot("button-stripe")
        scrollBy(DetailViewport, with(density) { 48.dp.toPx() })
        val clear = viewport.screenshot("button-clear")
        assertEquals(initial, button.getBoundsInRoot())
        val rim = with(density) { (top + 4.dp).roundToPx() }
        val gutter = with(density) { 8.dp.roundToPx() }
        val line = with(density) { (top + 12.dp).roundToPx() }
        assertTrue("Stripe must cross the gutter", clear[gutter, line].red - stripe[gutter, line].red > .8f)
        assertEquals("No refraction outside the button", clear[gutter, rim].red, stripe[gutter, rim].red, .03f)
        val x = stripe.width / 2
        val contrast = clear[x, rim].red - stripe[x, rim].red
        assertTrue("Expected the stripe through the glass rim, contrast=$contrast", contrast > .12f)
    }

    @Test
    @SdkSuppress(minSdkVersion = 33)
    fun glassDoesNotStretchTheFirstRowOrFoldEitherButtonRim() {
        compose.setContent {
            val effect = with(LocalDensity.current) {
                rememberPanelEffect(IntSize(300.dp.roundToPx(), 300.dp.roundToPx()),
                    IntSize(240.dp.roundToPx(), 56.dp.roundToPx()), topProgress = 0f)
            }
            Canvas(Modifier.requiredSize(300.dp, 300.dp).testTag("row-probe").graphicsLayer {
                renderEffect = effect
            }) {
                drawRect(Color.White)
                drawRect(Color.Black, size = Size(100.dp.toPx(), 1.dp.toPx()))
                drawRect(Color.Black, Offset(0f, 249.dp.toPx()), Size(100.dp.toPx(), 1.dp.toPx()))
                // Identical inward ramps at the scroll edge and both edges of the button.
                // Reusing a row stretches its colour into a band, reversing rows folds the ramp.
                repeat(24) { row ->
                    val gray = row / 24f
                    for (y in listOf(row, 236 + row, 291 - row)) {
                        // Share pixel boundaries so antialiasing cannot leave white seams.
                        val top = y.dp.roundToPx().toFloat()
                        val bottom = (y + 1).dp.roundToPx().toFloat()
                        drawRect(Color(gray, gray, gray), Offset(100.dp.toPx(), top),
                            Size(200.dp.toPx(), bottom - top))
                    }
                }
            }
        }
        val pixels = compose.onNodeWithTag("row-probe").screenshot("rows-full")
        fun value(x: Int, y: Int) = pixels[x * pixels.width / 300, y * pixels.height / 300].red
        val firstRow = value(50, 2)
        assertTrue("The first row must not streak down the viewport: $firstRow", firstRow > .88f)
        // Integrate the blurred stroke across the upper half. Counting all non-white
        // pixels would confuse legitimate blur with a stretched, opaque rule.
        val ink = (236 * pixels.height / 300 until 264 * pixels.height / 300).sumOf { y ->
            1.0 - pixels[75 * pixels.width / 300, y].red
        } * 300 / pixels.height
        assertTrue("Refracted 1dp rule has the ink of a ${ink}dp rule", ink in .5..2.1)
        // The top of the viewport is no longer filtered: only the floating button is.
        assertEquals(2 / 24f, value(150, 2), .03f)
        // Both button rims bend inward; rows progress toward the middle.
        val upper = value(150, 238)
        val lower = value(150, 289)
        assertTrue("Inward bend at both button edges: $upper, $lower", upper > .2f && lower > .2f)
        for ((near, far) in listOf(237 to 243, 290 to 284)) {
            val delta = value(150, far) - value(150, near)
            assertTrue("Rows must progress inward from $near to $far: $delta", delta > .09f)
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 33)
    fun glassBlursAndRefractsOnlyInsideTheFloatingButton() {
        compose.setContent {
            val density = LocalDensity.current
            val effect = with(density) {
                rememberPanelEffect(IntSize(300.dp.roundToPx(), 300.dp.roundToPx()),
                    IntSize(240.dp.roundToPx(), 56.dp.roundToPx()), topProgress = 0f)
            }
            Canvas(Modifier.requiredSize(300.dp, 300.dp).testTag("glass-probe").graphicsLayer {
                renderEffect = effect
            }) {
                drawRect(Color.White)
                drawRect(Color.Black, size = Size(size.width / 2, 100.dp.toPx()))
                // A black block deep inside the pill: both the frosted backdrop
                // and the bent sample at the rim stay dark, while the gutter outside
                // the pill stays white and untouched.
                drawRect(Color.Black, Offset(30.dp.toPx(), 240.dp.toPx()), Size(240.dp.toPx(), 40.dp.toPx()))
            }
        }
        val pixels = compose.onNodeWithTag("glass-probe").screenshot("glass-contrast")
        fun value(x: Int, y: Int) = pixels[x * pixels.width / 300, y * pixels.height / 300].red
        // Above the floating bar nothing is filtered: the black half keeps a hard edge.
        assertEquals(0f, value(149, 2), .02f)
        assertTrue("Content above the bar must stay sharp: ${value(151, 2)}", value(151, 2) > .98f)
        val rim = value(180, 240)
        val outside = value(298, 240)
        assertTrue("Lens should bend the black block inward at the rim: $rim vs $outside",
            rim < .4f && outside > .9f)
    }

    @Test
    @SdkSuppress(minSdkVersion = 33)
    fun topBlurDissolvesContentBeforeTheBodyStarts() {
        compose.setContent {
            val effect = with(LocalDensity.current) {
                rememberPanelEffect(IntSize(300.dp.roundToPx(), 300.dp.roundToPx()),
                    IntSize(0, 0), topProgress = 1f)
            }
            Canvas(Modifier.requiredSize(300.dp, 300.dp).testTag("top-probe").graphicsLayer {
                renderEffect = effect
            }) {
                drawRect(Color.White)
                drawRect(Color.Black, size = Size(150.dp.toPx(), size.height))
            }
        }
        val pixels = compose.onNodeWithTag("top-probe").screenshot("top-blur")
        fun value(x: Int, y: Int) = pixels[x * pixels.width / 300, y * pixels.height / 300].red
        val top = value(149, 4)
        val middle = value(149, 28)
        val body = value(149, 64)
        assertTrue("Top must be blurred: $top", top > .2f)
        assertTrue("Blur must weaken downward: $top vs $middle", middle < top)
        assertTrue("Body must be sharp: $body", body < .02f)
        assertEquals(1f, value(151, 64), .02f)
    }

    @Test fun floatingGlassFaceHasNoDarkInnerBandOrBrightRectangle() {
        compose.setContent {
            LimbusZhCNTheme {
                Box(Modifier.requiredSize(240.dp, 96.dp).background(Color.White)) {
                    Box(Modifier.fillMaxSize().padding(16.dp).testTag("glass-face").glassFinish())
                }
            }
        }
        val pixels = compose.onNodeWithTag("glass-face").screenshot("glass-face")
        val x = pixels.width / 2
        var prior = pixels[x, 2].red
        for (y in 3 until pixels.height - 2) {
            val value = pixels[x, y].red
            assertTrue("Glass face jumped at $y: $prior -> $value", kotlin.math.abs(value - prior) < .04f)
            assertTrue("Glass face darkened inside its rim at $y: $value", value > .9f)
            prior = value
        }
    }

    @Test fun shellClipsTouchToMovingRoundedBoundsWithoutReflowingText() {
        val transition = PanelMorphTransition().apply { ownsSource = true }
        var inside = 0
        var outside = 0
        var measures = 0
        val layouts = mutableListOf<TextLayoutResult>()
        compose.setContent {
            LimbusZhCNTheme {
                val density = LocalDensity.current.density
                Box(Modifier.requiredSize(320.dp, 400.dp).testTag(PanelHost)) {
                    Box(Modifier.fillMaxSize().clickable { outside++ })
                    PanelMorphSurface(
                        PanelMorphBounds(40f * density, 120f * density, 120f * density, 60f * density),
                        PanelMorphBounds(0f, 0f, 320f * density, 400f * density),
                        transition, Modifier.testTag(MorphShell).layout { measurable, constraints ->
                            measures++
                            val page = measurable.measure(constraints)
                            layout(page.width, page.height) { page.place(0, 0) }
                        }.clickable { inside++ }
                    ) {
                        Box(Modifier.fillMaxSize().clickable { inside++ }) {
                            Text("正文排版检查，面板收缩时这一行和下一行的换行位置应保持稳定。",
                                onTextLayout = { layouts.add(it) })
                        }
                    }
                }
            }
        }
        fun progress(value: Float) {
            runBlocking { transition.presentation.snapTo(value) }
            compose.waitForIdle()
        }
        progress(1f)
        val initial = compose.runOnIdle { layouts.last() }
        val initialMeasures = compose.runOnIdle { measures }
        progress(.5f)
        compose.runOnIdle { assertEquals("Layer motion must not remeasure the shell", initialMeasures, measures) }
        val host = compose.onNodeWithTag(PanelHost)
        val shell = compose.onNodeWithTag(MorphShell).getBoundsInRoot()
        val root = host.getUnclippedBoundsInRoot()
        assertEquals(20f, (shell.left - root.left).value, 1f)
        assertEquals(60f, (shell.top - root.top).value, 1f)
        assertEquals(220f, shell.width.value, 1f)
        assertEquals(230f, shell.height.value, 1f)
        // Inside the fixed-size page but outside the shell, inside a cut corner, then inside the shell.
        host.performTouchInput { click(Offset(280.dp.toPx(), 260.dp.toPx())) }
        host.performTouchInput { click(Offset(22.dp.toPx(), 62.dp.toPx())) }
        host.performTouchInput { click(Offset(130.dp.toPx(), 175.dp.toPx())) }
        compose.runOnIdle {
            assertEquals(2, outside)
            assertEquals(1, inside)
        }
        progress(0f)
        compose.runOnIdle {
            assertTrue(initial.lineCount > 1)
            for (layout in layouts) {
                assertEquals(initial.size, layout.size)
                assertEquals(initial.lineCount, layout.lineCount)
                repeat(initial.lineCount) { assertEquals(initial.getLineEnd(it), layout.getLineEnd(it)) }
            }
        }
    }

    @Test fun closingKeepsTheMovingShellUntilItsCapsuleEndpoint() {
        val transition = morphTransition()
        var dismissed = false
        showCompactPanel("migration", transition, onDismiss = { dismissed = true }) {
            Text("关闭动画回归检查")
        }
        compose.runOnIdle {
            assertEquals(1f, transition.presentation.value, .001f)
            assertTrue(transition.ownsSource)
        }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("关闭面板").performClick()
        assertCloseCompletes(transition) { dismissed }
    }

    @Test fun closingReleasesTheScrimAndInteractivePageBeforeTheAnimationEnds() {
        val transition = morphTransition()
        var home = 0
        var page = 0
        showCompactPanel("migration", transition, onHome = { home++ }) {
            Box(Modifier.fillMaxSize().clickable { page++ })
        }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("关闭面板").performClick()
        compose.mainClock.advanceTimeBy(48)
        val host = compose.onNodeWithTag(PanelHost)
        host.performTouchInput {
            down(Offset(4.dp.toPx(), 4.dp.toPx()))
            up()
            down(Offset(150.dp.toPx(), 300.dp.toPx()))
            up()
        }
        compose.runOnIdle {
            assertTrue(transition.closing && transition.ownsSource)
            assertEquals(0, page)
            assertEquals("The home screen should receive both new touches", 2, home)
        }
    }

    @Test fun downwardReleaseSlidesOffscreenWithoutReturningToTheCapsule() {
        val transition = morphTransition()
        var dismissed = false
        var home = 0
        showCompactPanel("migration", transition, onDismiss = { dismissed = true }, onHome = { home++ }) {
            Box(Modifier.fillMaxSize().clickable { error("Closing panel intercepted a home touch") })
        }
        val shell = compose.onNodeWithTag(MorphShell, useUnmergedTree = true)
        val initial = shell.getBoundsInRoot()
        val handle = compose.onNodeWithContentDescription("下拉关闭面板")
        handle.performTouchInput {
            swipe(center, center + Offset(0f, 44.dp.toPx()), durationMillis = 300)
        }
        compose.waitForIdle()
        assertEquals("Short pulls must rebound", initial, shell.getBoundsInRoot())
        compose.runOnIdle { assertFalse(transition.closing) }
        compose.mainClock.autoAdvance = false
        handle.performTouchInput {
            swipe(center, center + Offset(0f, 144.dp.toPx()), durationMillis = 280)
        }
        compose.mainClock.advanceTimeBy(48)
        var top = shell.getBoundsInRoot().top
        assertTrue("Pull should move the whole panel down", top > initial.top)
        compose.onNodeWithTag(PanelHost).performTouchInput {
            down(Offset(150.dp.toPx(), 360.dp.toPx()))
            up()
        }
        compose.runOnIdle {
            assertTrue(transition.sliding && transition.closing)
            assertEquals("Slide must release home immediately", 1, home)
        }
        var frames = 0
        while (!compose.runOnIdle { dismissed } && frames++ < 50) {
            compose.mainClock.advanceTimeByFrame()
            compose.runOnIdle {
                assertTrue(transition.sliding && transition.closing)
                assertEquals(1f, transition.presentation.value, .001f)
            }
            if (!compose.runOnIdle { dismissed }) {
                val now = shell.getBoundsInRoot()
                assertTrue("A downward release must never travel upward", now.top >= top)
                top = now.top
            }
        }
        assertTrue("Slide must finish without a second close animation", dismissed)
    }

    @Test fun closingDuringEntryReversesWithoutResettingTheShell() {
        val transition = morphTransition()
        var dismissed = false
        showCompactPanel("migration", transition, autoAdvance = false,
            onDismiss = { dismissed = true }) { Text("快速收回回归检查") }
        compose.mainClock.advanceTimeBy(96)
        val progressBefore = compose.runOnIdle { transition.presentation.value }
        assertTrue("Fixture must interrupt a running entry animation", progressBefore > 0f && progressBefore < 1f)
        val shellBefore = compose.onNodeWithTag(MorphShell, useUnmergedTree = true).getBoundsInRoot()
        // click() adds a move event one frame later, advancing even a paused Compose clock.
        val timeBefore = compose.mainClock.currentTime
        compose.onNodeWithTag(PanelHost).performTouchInput {
            down(Offset(4f, 4f))
            up()
        }
        assertEquals(timeBefore, compose.mainClock.currentTime)
        val progressAfter = compose.runOnIdle { transition.presentation.value }
        val shellAfter = compose.onNodeWithTag(MorphShell, useUnmergedTree = true).getBoundsInRoot()
        assertEquals("Dismiss must reverse from the current progress", progressBefore, progressAfter, .001f)
        assertEquals("Dismiss must not jump the moving shell height", shellBefore.height.value, shellAfter.height.value, .5f)
        assertCloseCompletes(transition) { dismissed }
    }

    private fun showCompactPanel(
        page: String,
        panelMorph: PanelMorphTransition = PanelMorphTransition(),
        autoAdvance: Boolean = true,
        onDismiss: () -> Unit = {},
        onHome: (() -> Unit)? = null,
        height: Dp = 480.dp,
        footer: (String) -> (@Composable () -> Unit)? = { null },
        content: @Composable (String) -> Unit
    ) {
        compose.mainClock.autoAdvance = autoAdvance
        var visible by mutableStateOf(true)
        compose.setContent {
            LimbusZhCNTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density.density, 1.5f),
                    LocalFirstVisits provides null
                ) {
                    Box(Modifier.requiredSize(320.dp, height).testTag(PanelHost)) {
                        if (onHome != null) Box(Modifier.fillMaxSize().clickable(onClick = onHome))
                        if (visible) LauncherDetailSurface(LauncherLayout.calculate(320f, height.value, 1.5f),
                            page, onDismiss = { visible = false; onDismiss() },
                            sourceBounds = if (panelMorph.source == null) null else with(density) {
                                Rect(18.dp.toPx(), 320.dp.toPx(), 166.dp.toPx(), 368.dp.toPx())
                            },
                            panelMorph = panelMorph, footer = footer, content = content)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun morphTransition() = PanelMorphTransition().apply {
        source = PanelMorphSource("数据迁移", Glyph.Folder, 16f, 20f)
    }

    private fun assertCloseCompletes(transition: PanelMorphTransition, dismissed: () -> Boolean) {
        var sawIntermediateFrame = false
        var frames = 0
        while (!compose.runOnIdle(dismissed) && frames++ < 120) {
            compose.mainClock.advanceTimeByFrame()
            compose.runOnIdle {
                val progress = transition.presentation.value
                if (progress > 0f && progress < 1f) {
                    sawIntermediateFrame = true
                    assertTrue("Source handoff must wait for the actual capsule endpoint", transition.ownsSource)
                    assertFalse("Dismiss callback ran during the moving shell animation", dismissed())
                }
            }
            if (!compose.runOnIdle(dismissed)) {
                compose.onNodeWithTag(MorphShell, useUnmergedTree = true).assertExists()
            }
        }
        assertTrue("The test must observe the intermediate close animation", sawIntermediateFrame)
        compose.runOnIdle {
            assertTrue("Close must complete within the virtual clock budget", dismissed())
            assertEquals(0f, transition.presentation.value, .001f)
            assertFalse("The original capsule must regain ownership at the endpoint", transition.ownsSource)
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag(MorphShell, useUnmergedTree = true).assertDoesNotExist()
    }

    private fun scrollBy(viewport: String, delta: Float) {
        compose.onNodeWithTag(viewport).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, delta) }
        compose.waitForIdle()
    }

    private fun scrollToEdge(viewport: String, end: Boolean) {
        scrollBy(viewport, if (end) 100_000f else -100_000f)
        val range = compose.onNodeWithTag(viewport).fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue("Fixture must exercise a genuinely scrollable $viewport", range.maxValue() > 0f)
        assertEquals("Scroll must reach the real content endpoint",
            if (end) range.maxValue() else 0f, range.value(), 1f)
    }

    private fun assertFullText(text: SemanticsNodeInteraction, viewport: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        // Compose 1.6 rebuilds the semantics MultiParagraph with the maximum
        // constraint width. Compare the actual lines with the measured text node.
        val label = layout.layoutInput.text.text
        val sizing = "$label in $viewport: ${layout.size}, paragraph width ${layout.multiParagraph.width}"
        assertTrue(sizing, layout.lineCount > 0)
        assertEquals(sizing, label.length, layout.getLineEnd(layout.lineCount - 1))
        repeat(layout.lineCount) { line ->
            val left = layout.getLineLeft(line)
            val right = layout.getLineRight(line)
            val top = layout.getLineTop(line)
            val bottom = layout.getLineBottom(line)
            val details = "$sizing line $line spans ($left, $top) to ($right, $bottom)"
            assertFalse(details, layout.isLineEllipsized(line))
            assertTrue(details, left >= -1f && right <= layout.size.width + 1f)
            assertTrue(details, top >= -1f && bottom <= layout.size.height + 1f)
        }
        val visible = text.fetchSemanticsNode().boundsInRoot
        val whole = text.getUnclippedBoundsInRoot()
        val wholeWidth = with(compose.density) { whole.width.toPx() }
        val wholeHeight = with(compose.density) { whole.height.toPx() }
        val tolerance = 1.5f
        assertTrue("Ancestor clipped text width: $visible versus $whole", visible.width + tolerance >= wholeWidth)
        assertTrue("Ancestor clipped text height: $visible versus $whole", visible.height + tolerance >= wholeHeight)
        assertTrue("Some laid-out glyph columns are missing", visible.width + tolerance >= layout.size.width)
        assertTrue("Some laid-out text lines are missing", visible.height + tolerance >= layout.size.height)
        val window = compose.onNodeWithTag(viewport).fetchSemanticsNode().boundsInRoot
        assertTrue("Whole text must fit horizontally inside $viewport",
            visible.left >= window.left - tolerance && visible.right <= window.right + tolerance)
        assertTrue("Whole text must fit vertically inside $viewport",
            visible.top >= window.top - tolerance && visible.bottom <= window.bottom + tolerance)
    }

    private fun assertViewportHasSafeBottomEdge() {
        val scroll = compose.onNodeWithTag(MigrationViewport).fetchSemanticsNode().boundsInRoot
        val panel = compose.onNodeWithTag("migration-detail-viewport").fetchSemanticsNode().boundsInRoot
        val gutter = with(compose.density) { 8.dp.toPx() }
        assertTrue("Scrolling content needs a permanent bottom gutter above the rounded panel edge",
            scroll.bottom <= panel.bottom - gutter + 1.5f)
    }

    private companion object {
        const val MigrationViewport = "migration-scroll-viewport"
        const val DetailViewport = "detail-scroll-viewport"
        const val PanelHost = "compact-panel-host"
        const val MorphShell = "detail-morph-shell"
        const val MigrationTail = "完整游戏包可直接迁入 归途巴士。只有资源包时，先准备游戏程序。汉化源和账号需另行设置。"
        const val UpdateAction = "检查汉化更新"
        const val TranslationTail = "面板底部完整性检查：导入、切换与更新均可在此完成，请确认这一段说明的最后一行完整显示。"
    }
}
