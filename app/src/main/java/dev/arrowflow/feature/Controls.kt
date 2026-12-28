package dev.arrowflow.feature

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import kotlinx.coroutines.delay
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.*


@Composable internal fun RoundControl(name:String,enabled:Boolean=true,badge:Int?=null,selected:Boolean=false,action:()->Unit) {

    val icon=Color(0xff32528a)
    val label=if(badge==null) name else "Hint · $badge"
    Box {
        Surface(action,Modifier.size(62.dp).semantics {
            if(name=="Undo" || badge!=null) text=AnnotatedString(label) else contentDescription=label
            if(name=="Ruler") stateDescription=if(selected) "Guides on" else "Guides off"
        },enabled=enabled,shape=CircleShape,shadowElevation=if(enabled) 4.dp else 1.dp,
            color=if(selected) Color(0xffdfedff) else Color.White) {
            Canvas(Modifier.padding(11.dp)) {
                val u=size.width/24
                scale(u,u,Offset.Zero) {
                    val edge=Stroke(.85f,cap=StrokeCap.Round,join=StrokeJoin.Round)
                    fun round(left:Float,top:Float,w:Float,h:Float,r:Float,fill:Color) {
                        drawRoundRect(fill,Offset(left,top),androidx.compose.ui.geometry.Size(w,h),
                            androidx.compose.ui.geometry.CornerRadius(r))
                    }
                    rotate(if(name=="Hint") 22f else 28f,Offset(12f,12f)) {
                        when(name) {
                            "Hint" -> {
                                round(9f,15f,6f,7.7f,2.8f,icon)
                                for(y in listOf(16f,18f,20f)) round(8.5f,y,7f,1.4f,.65f,Color(0xffb1d4ef))
                                val bulb=Path().apply {
                                    moveTo(8.6f,16f);cubicTo(8.6f,13f,5f,12f,5f,8f)
                                    cubicTo(5f,-1f,19f,-1f,19f,8f)
                                    cubicTo(19f,12f,15.4f,13f,15.4f,16f);close()
                                }
                                drawPath(bulb,Brush.linearGradient(listOf(Color(0xfffff493),Color(0xffffbe00),Color(0xffff8d00)),Offset(6f,2f),Offset(18f,16f)))
                                drawPath(bulb,Color(0xffe8a12b),style=edge)
                                drawArc(Color.White,193f,59f,false,Offset(7f,3f),androidx.compose.ui.geometry.Size(10f,10f),style=Stroke(1.3f,cap=StrokeCap.Round))
                            }
                            "Undo" -> {
                                round(6f,1f,12f,22f,3f,Color(0xff6466b5))
                                round(6.7f,1.7f,10.6f,20.6f,2.6f,Color(0xffffa8cb))
                                round(6.5f,8f,11f,8f,.5f,if(enabled) Color(0xff408bff) else Color(0xff9cabc5))
                                round(7.2f,8f,2f,8f,.4f,Color(0xffa2ceff))
                            }
                            "Ruler" -> {
                                round(6.6f,1f,10.8f,22f,2f,Color(0xff4942aa))
                                round(7.2f,1.6f,9f,20.5f,1.6f,Color(0xff9188ff))
                                round(8f,2f,4.5f,19.5f,1f,Color(0xffb2b5ff))
                                for(i in 0..7) drawLine(Color(0xff39358d),Offset(7.6f,4f+i*2f),Offset(if(i%2==0) 11f else 9.6f,4f+i*2f),.75f)
                                drawCircle(Color.White,1f,Offset(13f,19.5f))
                            }
                        }
                    }
                }
            }
        }
        if(badge!=null) Surface(Modifier.align(Alignment.TopEnd).sizeIn(minWidth=23.dp,minHeight=23.dp),
            shape=CircleShape,color=Color(0xff3388ed),contentColor=Color.White) {
            Box(contentAlignment=Alignment.Center) {
                Text(badge.toString(),Modifier.padding(horizontal=3.dp).clearAndSetSemantics {},
                    style=MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable internal fun Hearts(count:Int) {
    Row(Modifier.clearAndSetSemantics { liveRegion=LiveRegionMode.Polite; contentDescription=if(count==1) "1 life" else "$count lives" },
        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        val muted=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.25f)
        repeat(dev.arrowflow.domain.LEVEL_LIVES) { i ->
            val filled=i<count
            val amount=remember { Animatable(0f) }
            val reduced=LocalEffects.current.reduced
            LaunchedEffect(filled,reduced) {
                if(reduced) {
                    amount.snapTo(if(filled) 1f else 0f)
                    return@LaunchedEffect
                }
                if(filled && coroutineContext[MotionDurationScale]?.scaleFactor!=0f) delay(45L*i)
                amount.animateTo(if(filled) 1f else 0f,tween(if(filled) 280 else 210))
            }
            Canvas(Modifier.size(29.dp).graphicsLayer {
                val t=amount.value
                val pulse=4*t*(1-t)
                scaleX=1f+pulse*if(filled) .18f else -.32f
                scaleY=scaleX
                translationY=if(filled) -pulse*size.height*.1f else pulse*size.height*.15f
            }) {
                val s=size.width/24
                scale(s,s,Offset.Zero) {
                    drawPath(Path().apply {
                        moveTo(12f,22f);cubicTo(9f,19f,1f,14f,1f,8f)
                        cubicTo(1f,1f,9f,0f,12f,5f);cubicTo(15f,0f,23f,1f,23f,8f)
                        cubicTo(23f,14f,15f,19f,12f,22f)
                    },lerp(muted,Color(0xffff4044),amount.value))
                }
            }
        }
    }
}

@Composable internal fun ClearProgress(fraction:Float,run:Int) {
    val reduced=LocalEffects.current.reduced
    val fill=androidx.compose.animation.core.animateFloatAsState(fraction,tween(if(reduced) 0 else 260),label="Cleared arrows")
    val pulse=remember { Animatable(1f) }
    LaunchedEffect(run,reduced) {
        if(reduced) pulse.snapTo(1f) else if(run>=3) {
            pulse.snapTo(1.15f)
            pulse.animateTo(1f,tween(225))
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal=8.dp).heightIn(min=24.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Canvas(Modifier.weight(1f).height(5.dp).semantics {
            contentDescription="Level progress"
            progressBarRangeInfo=ProgressBarRangeInfo(fraction,0f..1f)
        }) {
            val radius=androidx.compose.ui.geometry.CornerRadius(size.height/2)
            drawRoundRect(Color(0xffe7edf7),cornerRadius=radius)
            drawRoundRect(Color(0xff2566db),size=size.copy(width=size.width*fill.value),cornerRadius=radius)
        }
        if(run>=3) Text("×$run",Modifier.graphicsLayer { scaleX=pulse.value; scaleY=pulse.value }
            .clearAndSetSemantics { contentDescription="$run correct moves in a row" },
            color=Color(0xff1554b9),style=MaterialTheme.typography.labelLarge)
        Text("${(fraction*100).toInt()}%",color=Color(0xff505c72),style=MaterialTheme.typography.labelMedium)
    }
}