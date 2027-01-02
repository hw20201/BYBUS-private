package com.example.limbuszhcn

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.limbuszhcn.mods.QuickModHeader
import com.example.limbuszhcn.selfupdate.AppUpdateState
import com.example.limbuszhcn.tracking.ProjectTrackingState
import com.example.limbuszhcn.ui.theme.LimbusZhCNTheme
import org.junit.*
import org.junit.Assert.*

class FirstVisitDeviceTest {
    @get:Rule val ui=createComposeRule()
    private fun wait(tag:String){
        try {
            ui.waitUntil(9000){ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
        } catch(e:androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError("Missing $tag. ",e)
        }
        ui.onNodeWithTag(tag).assertIsDisplayed()
    }
    @Composable private fun Home(state:LauncherUiState=LauncherUiState(),ack:(LaunchProblem)->Unit={}) {
        LauncherScreen(state,ProjectTrackingState(),AppUpdateState(108),visible=true,
            onCheckAppUpdate={},onDownloadAppUpdate={},onInstallAppUpdate={},onCancelAppUpdate={},onOpenAppRelease={},
            onLaunch={error("Unexpected start")},onRefresh={},onUpdate={},onInstallGame={},
            onCancelGameInstall={},onMigration={},onExport={},onSettings={},onGoogleSettings={},
            onRefreshProject={},onSelectProjectSource={},onOpenLink={},onAcknowledgeProblem=ack)
    }
    @Test fun firstOpenAndReopeningThePanelNeverStartATutorial() {
        ui.setContent { LimbusZhCNTheme { Home() } }
        repeat(2) {
            ui.onNodeWithText("设置与工具").performClick()
            ui.mainClock.advanceTimeBy(2500)
            ui.onNodeWithText("维护与关于").assertExists()
            ui.onNode(hasContentDescription("新手教程", substring = true)).assertDoesNotExist()
            ui.onNodeWithText("跳过引导").assertDoesNotExist()
            ui.onNodeWithContentDescription("关闭面板").performClick()
            ui.mainClock.advanceTimeBy(1000)
        }
    }
    @Test fun failureWinsOverWelcomeAndOrdinaryFailuresDoNotPopUp(){
        val original=LaunchProblems.failed(44,1,java.io.IOException("https://example.invalid/secret"))!!
        var state by mutableStateOf(LauncherUiState(failed=true,launchProblem=original))
        var ack=0
        ui.setContent {LimbusZhCNTheme {Home(state) {
            assertEquals(original,it);ack++;state=state.copy(launchProblem=null)
        }}}
        wait("launch-issue")
        ui.onNodeWithContentDescription("跳过开屏动画").assertDoesNotExist()
        ui.mainClock.advanceTimeBy(4500)
        ui.onNodeWithText("跳过引导").assertDoesNotExist()
        ui.onNodeWithText("secret",substring=true).assertDoesNotExist()
        ui.onNodeWithText("关闭").performClick()
        ui.waitForIdle()
        ui.onNodeWithText("跳过引导").assertDoesNotExist()
        ui.runOnIdle { assertEquals(1,ack)
            state=state.copy(message="Unrelated export failed",failed=true) }
        ui.mainClock.advanceTimeBy(500)
        ui.onNodeWithTag("launch-issue").assertDoesNotExist()
    }
    @Test fun compactImportAndSwitchNeverDisplaceTheModHeading(){
        var width by mutableIntStateOf(320)
        var scale by mutableFloatStateOf(1f)
        var music by mutableStateOf(false)
        ui.setContent { LimbusZhCNTheme {
            val local=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(local.density,scale)){
                Column(Modifier.widthIn(max=width.dp).fillMaxWidth().verticalScroll(rememberScrollState())){
                    QuickModHeader(music,!music,false,{error("No import")}){Switch(true,{})}
                }
            }
        }}
        for(w in listOf(264,296,332,360,420))for(font in listOf(1f,1.45f,1.85f))for(song in listOf(false,true)){
            ui.runOnIdle {width=w;scale=font;music=song}
            val results=mutableListOf<TextLayoutResult>()
            val title=ui.onNodeWithTag("quick-mod-title",useUnmergedTree=true)
            title.assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult){it(results)}
            assertTrue("No label at $w / $font",results.size==1)
            assertFalse("Overflow at $w / $font / $song",results.single().hasVisualOverflow)
            ui.onNodeWithTag(if(song)"guide-music" else "guide-mods").assertDoesNotExist()
            if(!song)ui.onNode(hasContentDescription("导入 Mod") or hasText("导入")).assertIsDisplayed()
        }
    }
    @Test fun recoveryButtonsDispatchOnlyOneRequestedAction(){
        var ticket by mutableIntStateOf(0)
        var action=""
        var dismissed=0
        ui.setContent {LimbusZhCNTheme {
            if(ticket>0)LaunchProblemDialog(LaunchProblems.failed(ticket.toLong(),2,Exception())!!,
                close={dismissed++;ticket=0},retry={action="重试启动"},repair={action="修复"},feedback={action="反馈"})
        }}
        for((i,label) in listOf("重试启动","修复","反馈","关闭").withIndex()){
            ui.runOnIdle{ticket=i+1;action=""}
            wait("launch-issue")
            ui.onNodeWithText(label).performClick()
            ui.runOnIdle{assertEquals(if(label=="关闭")"" else label,action);assertEquals(i+1,dismissed)}
        }
    }
}
