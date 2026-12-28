package dev.arrowflow.feature

import android.graphics.Path
import android.graphics.PathMeasure
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/** Continue the system icon along its own bends while the home screen loads. */
@Composable internal fun LaunchReveal(fresh:Boolean,ready:Boolean,content:@Composable ()->Unit) {
    var showing by remember { mutableStateOf(fresh) }
    val clock=remember { Animatable(0f) }
    LaunchedEffect(ready) {
        if(!ready) return@LaunchedEffect
        if(showing && coroutineContext[MotionDurationScale]?.scaleFactor!=0f) {
            clock.animateTo(1f,tween(980,easing=LinearEasing))
        }
        showing=false
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        content()
        if(showing) {
            val route=remember { LaunchRoute() }
            val unit=LocalDensity.current.density
            Box(Modifier.matchParentSize().graphicsLayer {
                alpha=1f-FastOutSlowInEasing.transform(((clock.value-.72f)/.28f).coerceIn(0f,1f))
            }.background(MaterialTheme.colorScheme.background).clearAndSetSemantics {},
                contentAlignment=Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val t=clock.value
                    val glow=FastOutSlowInEasing.transform((t/.28f).coerceIn(0f,1f))
                    for(x in -5..5) for(y in -3..3) {
                        val fade=(1f-(x*x+y*y)/34f).coerceAtLeast(0f)
                        drawCircle(Color(0xffadc1e3),1.6f*unit,center+Offset(x*26f,y*26f)*unit,fade*glow)
                    }
                    val edge=size.width/(2*unit)+12f
                    fun flight(delay:Float,color:Int) {
                        val f=((t-delay)/.52f).coerceIn(0f,1f)
                        drawIntoCanvas {
                            route.paint(it.nativeCanvas,center,unit,edge,FastOutSlowInEasing.transform(f),color)
                        }
                    }
                    flight(.33f,0xff2264cd.toInt())
                    rotate(180f) { flight(.41f,0xff11b99c.toInt()) }
                }
                Text("ArrowFlow 3D",Modifier.graphicsLayer {
                    val t=clock.value
                    val rise=FastOutSlowInEasing.transform((t/.30f).coerceIn(0f,1f))
                    alpha=rise*(1f-((t-.60f)/.24f).coerceIn(0f,1f))
                    translationY=(110f+10f*(1f-rise))*unit
                },style=MaterialTheme.typography.displaySmall)
            }
        }
    }
}

private class LaunchRoute {
    // Same 288-unit coordinate system as launch_arrows.xml.
    private val path=Path().apply {
        moveTo(84f,148f)
        lineTo(108f,148f)
        quadTo(120f,148f,120f,136f)
        lineTo(120f,124f)
        quadTo(120f,112f,132f,112f)
        lineTo(183f,112f)
    }
    private val measure=PathMeasure(path,false)
    private val moving=Path()
    private val brush=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap=android.graphics.Paint.Cap.ROUND
        strokeWidth=13f
    }
    fun paint(canvas:android.graphics.Canvas,center:Offset,unit:Float,edge:Float,t:Float,color:Int) {
        if(t>=1f) return
        canvas.save()
        canvas.translate(center.x,center.y)
        canvas.scale(unit,unit)
        canvas.translate(-144f,-144f)
        val travel=(measure.length+edge-39f)*t
        moving.rewind()
        if(travel<measure.length) measure.getSegment(travel,measure.length,moving,true)
        else moving.moveTo(183f+travel-measure.length,112f)
        moving.lineTo(183f+travel,112f)
        brush.color=color
        brush.style=android.graphics.Paint.Style.STROKE
        canvas.drawPath(moving,brush)
        moving.rewind()
        moving.moveTo(178f+travel,93f)
        moving.lineTo(204f+travel,112f)
        moving.lineTo(178f+travel,131f)
        moving.close()
        brush.style=android.graphics.Paint.Style.FILL
        canvas.drawPath(moving,brush)
        canvas.restore()
    }
}