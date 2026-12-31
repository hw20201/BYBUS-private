package com.example.limbuszhcn

import android.animation.ValueAnimator
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.*
import androidx.core.graphics.PathParser
import com.example.limbuszhcn.ui.theme.CraftEase
import com.example.limbuszhcn.ui.theme.LauncherColors as C
import kotlinx.coroutines.flow.first
import kotlin.math.sin

private object TicketLetters {
    private val lettering=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize=75f
        typeface=android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD)
    }
    val star=requireNotNull(PathParser.createPathFromPathData("M0 -13 Q1 -2 12 0 Q1 2 0 13 Q-1 2 -12 0 Q-1 -2 0 -13Z"))
    val forms="归途巴士".map { character->Path().also { lettering.getTextPath(character.toString(),0,1,0f,72f,it) } }.toTypedArray()
    val left=floatArrayOf(0f,79f,158f,237f)
}

@Composable internal fun BybusSignature(modifier:Modifier,still:Boolean=false,waitForTicket:Boolean=false,
    reverse:Boolean=false,onReplay:()->Unit={}) {
    val light=!reverse && C.Background.luminance()>.5f
    val ink=if(light)0xff163c34.toInt() else 0xfff4ebd5.toInt()
    val edge=if(light)0xff326253.toInt() else 0xfffffbec.toInt()
    val foil=if(light)0xffb97832.toInt() else 0xffedbb6c.toInt()
    val glint=if(light)0xffedbe76.toInt() else 0xfffffeef.toInt()
    val intro=LocalHomeFx.current
    val motion=remember{Animatable(if(still)1f else 0f)}
    val source=remember{MutableInteractionSource()}
    val pressed by source.collectIsPressedAsState()
    val scale=animateFloatAsState(if(pressed).967f else 1f,
        spring(dampingRatio=.78f,stiffness=630f),label="字标按压")
    var replay by remember{mutableIntStateOf(0)}
    val skipped=waitForTicket && replay==0 && intro?.introSkipped==true
    LaunchedEffect(replay,still,skipped) {
        if(still || !ValueAnimator.areAnimatorsEnabled())motion.snapTo(1f)
        else if(skipped) {
            // Do not start a delayed shine after a skip. An already active
            // signature finishes without jumping back to an unlit first frame.
            if(motion.value<=0f)motion.snapTo(1f)
            else motion.animateTo(1f,tween(minOf(150,((1f-motion.value)*1140).toInt().coerceAtLeast(1)),easing=CraftEase))
        } else {
            if(replay==0&&waitForTicket&&intro!=null)snapshotFlow {intro.progress()}.first{it>=.76f}
            motion.snapTo(0f)
            motion.animateTo(1f,tween(1140,easing=LinearEasing))
        }
    }
    Canvas(modifier.semantics{contentDescription="归途巴士"}.clickable(
        interactionSource=source,indication=null,enabled=!still,
        onClickLabel="重播字标动效",role=Role.Button){replay++;onReplay()}
        .graphicsLayer{scaleX=scale.value;scaleY=scale.value}.drawWithCache {
            val master=TicketLetters
            val ratio=minOf(size.width/356f,size.height/92f)
            val pen=Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
            val paper=LinearGradient(0f,0f,0f,85f,edge,ink,Shader.TileMode.CLAMP)
            val reflection=LinearGradient(0f,0f,85f,23f,intArrayOf(ink,edge,foil,glint,foil,edge,ink),
                floatArrayOf(0f,.25f,.425f,.51f,.555f,.76f,1f),Shader.TileMode.CLAMP)
            val shift=Matrix()
            onDrawBehind {
                val t=motion.value
                val canvas=drawContext.canvas.nativeCanvas
                canvas.save()
                canvas.translate(9.5f*ratio,(size.height-92f*ratio)*.5f+1f*ratio)
                canvas.scale(ratio,ratio)
                val sweep=((t-.19f)/.68f).coerceIn(0f,1f)
                for(i in master.forms.indices) {
                    val progress=CraftEase.transform(((t-i*.043f)/.38f).coerceIn(0f,1f))
                    val x=master.left[i]
                    val rest=t<=0f||t>=1f
                    canvas.save()
                    canvas.translate(x,if(rest)0f else (1-progress)*3.9f)
                    if(!rest) {
                        canvas.scale(1f,.89f+progress*.11f,30f,74f)
                        pen.alpha=(205f+50f*progress).toInt()
                    }else pen.alpha=255
                    if(sweep>0f&&sweep<1f) {
                        shift.setTranslate(-112f+436f*sweep-x,0f)
                        reflection.setLocalMatrix(shift)
                        pen.shader=reflection
                    }else pen.shader=paper
                    canvas.drawPath(master.forms[i],pen)
                    canvas.restore()
                }
                val starTime=((t-.63f)/.37f).coerceIn(0f,1f)
                val pulse=sin(starTime*3.1415927f)
                canvas.translate(334f,15f)
                canvas.rotate(180f*CraftEase.transform(starTime))
                canvas.scale(1f+.23f*pulse,1f+.23f*pulse)
                pen.shader=null
                pen.color=foil
                canvas.drawPath(master.star,pen)
                canvas.restore()
            }
        }){}
}
