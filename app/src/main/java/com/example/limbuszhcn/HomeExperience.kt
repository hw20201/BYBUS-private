package com.example.limbuszhcn

import android.animation.ValueAnimator
import android.content.SharedPreferences
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*

internal val LocalHomeFx = staticCompositionLocalOf<HomeFx?> { null }

@OptIn(ExperimentalFoundationApi::class)
internal class HomeFx(private val prefs: SharedPreferences, val close: () -> Unit,
    restoredStyle:BrandStyle?=null, restoredSilk:Silk?=null) {
    private fun next()=PassModel.nextStyle(BrandStyle.entries.firstOrNull {it.name==prefs.getString("last_intro",null)})
        .also {prefs.edit().putString("last_intro",it.name).apply()}
    var style by mutableStateOf(restoredStyle ?: next())
        private set
    var silk by mutableStateOf(restoredSilk ?: Silk.entries.random())
        private set
    val clock=Animatable(0f)
    val elapsed get()=if(startedReplay==replay)clock.value else 0f
    var landing by mutableStateOf<IntroLanding?>(null)
        private set
    val introSkipped get()=landing!=null
    fun revealRail()=landing?.rail(elapsed) ?: PassModel.railReveal(elapsed,style)
    fun revealMark()=landing?.mark(elapsed) ?: if(paperAtRest)1f else 0f
    var locked by mutableStateOf(false)
    private var profile=prefs.getString("ticket_profile",null)?:"original"
    var cruise by mutableStateOf(BuildConfig.CRUISE_AVAILABLE && prefs.getBoolean("ticket_cruise:$profile",false))
        private set
    fun useProfile(id:String?) {
        if(id.isNullOrBlank() || id==profile)return
        profile=id
        prefs.edit().putString("ticket_profile",id).apply()
        cruise=BuildConfig.CRUISE_AVAILABLE && prefs.getBoolean("ticket_cruise:$id",false)
    }
    fun chooseCruise(value:Boolean) {
        cruise=BuildConfig.CRUISE_AVAILABLE && value
        prefs.edit().putBoolean("ticket_cruise:$profile",cruise).apply()
    }
    var portrait by mutableStateOf(false)
        private set
    fun choosePortrait(on:Boolean) {
        portrait=false
        prefs.edit().remove("portrait").apply()
    }
    var replay by mutableIntStateOf(0)
    // A tap changes replay synchronously. Do not reuse the previous finished
    // clock while the new intro is still waiting for its first composition.
    private var startedReplay by mutableIntStateOf(-1)
    fun skipIntro(run:Int) {
        if(run!=replay || introSkipped || paperAtRest || locked)return
        landing=IntroLanding.at(style,elapsed)
    }
    suspend fun playIntro(){
        val end=style.duration.toFloat()
        if(style==BrandStyle.Still || !ValueAnimator.areAnimatorsEnabled()) {
            clock.snapTo(end)
            startedReplay=replay
            return
        }
        // Retarget the running clock in place. Reset only on a fresh launch or replay.
        if(startedReplay!=replay)clock.snapTo(0f)
        startedReplay=replay
        clock.animateTo(end,tween(landing?.duration ?: style.duration,easing=LinearEasing))
    }
    val paperAtRest by derivedStateOf { startedReplay==replay && clock.value>=style.duration }
    var home by mutableStateOf(true)
    fun progress()=if(style.duration==0)1f else landing?.progress(elapsed) ?: (elapsed/style.duration).coerceIn(0f,1f)
    fun preview(){
        close()
        landing=null
        style=next()
        silk=Silk.entries.filterNot {it==silk}.random()
        replay++
    }
}

/** Own the entire opening tap, even over the launch key and the replay mark.
 * The target leaves the hit-test tree as soon as the ticket has settled. */
@Composable internal fun BoxScope.IntroSkipTarget(fx:HomeFx) {
    if(!fx.home || fx.locked || fx.style==BrandStyle.Still ||
        fx.paperAtRest || !ValueAnimator.areAnimatorsEnabled())return
    val run=fx.replay
    Box(Modifier.matchParentSize().clickable(
        interactionSource=remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
        indication=null,role=Role.Button
    ) { fx.skipIntro(run) }.semantics {contentDescription="跳过开屏动画"})
}

@Composable internal fun HomeAnimations(fx: HomeFx) {
    LaunchedEffect(fx,fx.replay,fx.landing) { fx.playIntro() }
}
