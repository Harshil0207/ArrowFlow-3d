package dev.arrowflow.renderer

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import dev.arrowflow.domain.*
import dev.arrowflow.feature.PlayFrame
import dev.arrowflow.feature.LocalEffects
import dev.arrowflow.engine.Special
import dev.arrowflow.engine.reverseExit
import dev.arrowflow.input.LineMap
import kotlin.math.*

private class Trace(val arrow:Arrow,map:LineMap,backward:Boolean=false) {
    val line=Path()
    val horizontal=when(arrow.direction){Direction.LEFT-> -1; Direction.RIGHT->1;else->0}
    val vertical=when(arrow.direction){Direction.UP-> -1; Direction.DOWN->1;else->0}
    val tipX=map.x(arrow.path.last())
    val tipY=map.y(arrow.path.last())
    val measure:PathMeasure
    val length:Float
    init {
        val route=map.routes.getValue(arrow.id)
        val points=if(!backward) route
            else FloatArray(route.size) { route[route.size-2-it/2*2+it%2] }
        line.moveTo(points[0],points[1])
        for(i in 2 until points.size step 2) line.lineTo(points[i],points[i+1])
        measure=PathMeasure(line,false)
        length=measure.length
    }
}

/** Reuse the same measured centreline for the solid stroke and escape. */
internal class Ink(private val map:LineMap) {
    // Project the grid once, independently of which arrows are still on the board.
    private val stride = if (map.step >= 16f * map.density) 1 else map.gridStride
    private val spacing = stride * map.step
    private val dots = run {
        val columns = 0 until map.board.width step stride
        val rows = 0 until map.board.height step stride
        val points = FloatArray(columns.count() * rows.count() * 2)
        var i = 0
        for (y in rows) for (x in columns) {
            val mask=map.silhouette
            if(mask!=null && mask[y*mask.size/(map.board.height+1)][x*mask.first().length/(map.board.width+1)]=='.') continue
            val cell = Cell(x,y)
            points[i++] = map.x(cell)
            points[i++] = map.y(cell)
        }
        if(i==points.size) points else points.copyOf(i)
    }
    private val traces=map.board.arrows.associate { it.id to Trace(it,map) }
    private val reversed=mutableMapOf<Int,Trace>()
    private fun reverse(path:Trace)=reversed.getOrPut(path.arrow.id) { Trace(path.arrow.reverseExit(),map,true) }
    private fun outlet(path:Trace):Float = when(path.arrow.direction) {
        Direction.LEFT -> path.tipX-map.x(Cell(0,0))
        Direction.RIGHT -> map.x(Cell(map.board.width-1,0))-path.tipX
        Direction.UP -> path.tipY-map.y(Cell(0,0))
        else -> map.y(Cell(0,map.board.height-1))-path.tipY
    }+map.step
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap=Paint.Cap.ROUND
        strokeJoin=Paint.Join.ROUND
    }
    private val head=Path()
    private val moving=Path()

    fun draw(canvas:Canvas,frame:PlayFrame?,ink:Int,blue:Int,guides:Boolean=false,hintPhase:Float=1f) {
        val token=frame?.action
        val t=frame?.fraction ?: 0f
        paint.style=Paint.Style.STROKE
        if (frame != null) {
            paint.color = 0xff091941.toInt()
            paint.alpha = (spacing / map.density * 7f).toInt().coerceIn(55,155)
            paint.strokeWidth = min(spacing * .15f, 2.7f * map.density)
            canvas.drawPoints(dots, paint)
        }
        if(guides && frame!=null) {
            paint.color=0xffdce3f1.toInt()
            paint.strokeWidth=map.pen
            for((id,base) in traces) {
                val path=if(id in frame.flipped) reverse(base) else base
                if(id in frame.removed || frame.action?.id==id) continue
                val distance=max(map.width,map.height).toFloat()
                canvas.drawLine(path.tipX,path.tipY,path.tipX+path.horizontal*distance,
                    path.tipY+path.vertical*distance,paint)
            }
        }
        for((id,base) in traces) {
            val path=if(frame!=null && id in frame.flipped) reverse(base) else base
            if(frame!=null && id in frame.removed) continue
            val active=token?.id==id || token?.escape?.partner==id
            val rules=frame?.specials
            val kind=rules?.marked?.get(id)
            val gated=rules?.gates?.get(id)?.any { it !in frame.removed }==true
            if(active && token?.escape!=null) continue // painted only on the window layer
            val blocked=token?.blocker!=null && (active || token.blocker==id)
            val highlighted=frame?.pressed==id || frame?.hint==id || active
            paint.color=when {
                blocked->0xffff4035.toInt()
                highlighted->blue
                kind!=null && (rules.gates[id]==null || gated)->kind.tint
                else->ink
            }
            if(blocked && active) {
                canvas.save()
                canvas.translate(sin(t*6f*PI.toFloat())*(1-t)*map.pen*1.6f,0f)
            }
            if(blocked && active || frame?.hint==id && hintPhase<1f) {
                val phase=if(blocked) t else (hintPhase*2f)%1f
                val color=paint.color
                paint.style=Paint.Style.STROKE
                paint.strokeWidth=map.pen*.72f
                paint.alpha=(175f*(1f-phase)).toInt()
                canvas.drawCircle(path.tipX,path.tipY,map.head*(.83f+phase*1.45f),paint)
                paint.color=color
            }
            arrow(canvas,path,0f,highlighted)
            if(kind==Special.Double && frame.hint!=id) arrow(canvas,if(path===base) reverse(base) else base,0f,false)
            if(gated || kind==Special.Portal || kind==Special.Link || kind==Special.Rotate) {
                paint.style=Paint.Style.STROKE
                paint.strokeWidth=map.pen*.8f
                canvas.drawCircle(path.tipX,path.tipY,map.head*.83f,paint)
                if(kind==Special.Portal) {
                    val gap=outlet(path)
                    canvas.drawCircle(path.tipX+gap*path.horizontal,path.tipY+gap*path.vertical,map.head*.83f,paint)
                }
            }
            if(blocked && active) canvas.restore()
        }
    }

    fun escape(canvas:Canvas,frame:PlayFrame,blue:Int,bounds:FlightBounds) {
        val action=requireNotNull(frame.action)
        val base=traces.getValue(action.id)
        fly(canvas,frame,blue,bounds,if(action.escape?.reversed==true) reverse(base) else base)
        action.escape?.partner?.let { fly(canvas,frame,blue,bounds,traces.getValue(it)) }
    }

    private fun fly(canvas:Canvas,frame:PlayFrame,blue:Int,bounds:FlightBounds,path:Trace) {
        val exit=bounds.exit(path.arrow.direction,path.tipX,path.tipY,map.head*2)
        val jump=if(frame.specials?.marked?.get(path.arrow.id)==Special.Portal) outlet(path) else 0f
        val distance=travel(frame.fraction,path.length,max(0f,exit-jump))
        canvas.save()
        canvas.translate(bounds.left,bounds.top)
        canvas.scale(bounds.scale,bounds.scale)
        val burst=(frame.fraction*2.6f).coerceAtMost(1f)
        if(burst<1f) {
            paint.style=Paint.Style.FILL
            paint.color=if(frame.remaining==1) 0xffffac00.toInt() else blue
            paint.alpha=(185*(1f-burst)).toInt()
            for(i in 0..5) {
                val angle=i*PI.toFloat()/3f
                val r=map.head*(.65f+burst*1.65f)
                canvas.drawCircle(path.tipX+cos(angle)*r,path.tipY+sin(angle)*r,map.pen*.55f,paint)
            }
        }
        // A gold pulse follows the last route all the way offscreen.
        if(frame.remaining==1 && frame.fraction<1f && jump==0f) {
            val pulse=sin(PI.toFloat()*frame.fraction)
            paint.color=0xffffad00.toInt()
            canvas.save()
            val x=path.tipX+path.horizontal*distance
            val y=path.tipY+path.vertical*distance
            paint.style=Paint.Style.STROKE
            paint.strokeWidth=map.pen*.65f
            paint.alpha=(180*pulse).toInt()
            canvas.drawCircle(x,y,map.head*(1f+1.6f*pulse),paint)
            canvas.restore()
        }
        paint.color=if(frame.remaining==1) 0xffed9200.toInt() else blue
        if(jump>0f) {
            paint.style=Paint.Style.STROKE
            paint.strokeWidth=map.pen
            moving.rewind()
            if(distance<path.length) path.measure.getSegment(distance,path.length,moving,true)
            canvas.drawPath(moving,paint)
            canvas.translate(jump*path.horizontal,jump*path.vertical)
        }
        arrow(canvas,path,distance,true,jump>0f)
        canvas.restore()
    }

    private fun arrow(canvas:Canvas,path:Trace,distance:Float,highlighted:Boolean,portal:Boolean=false) {
        val dx=path.horizontal
        val dy=path.vertical
        val x=path.tipX+distance*dx
        val y=path.tipY+distance*dy
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=map.pen*if(highlighted) 1.38f else 1f
        if(portal) canvas.drawLine(x-dx*min(distance,path.length),y-dy*min(distance,path.length),x,y,paint)
        else if(distance<=0f) canvas.drawPath(path.line,paint)
        else {
            moving.rewind()
            if(distance<path.length) path.measure.getSegment(distance,path.length,moving,true)
            else moving.moveTo(path.tipX+(distance-path.length)*dx,path.tipY+(distance-path.length)*dy)
            moving.lineTo(x,y)
            canvas.drawPath(moving,paint)
        }
        paint.style=Paint.Style.FILL
        val h=map.head
        val side=h*.52f
        head.rewind()
        head.moveTo(x+dx*h*.46f,y+dy*h*.46f)
        head.lineTo(x-dx*h*.54f-dy*side,y-dy*h*.54f+dx*side)
        head.lineTo(x-dx*h*.54f+dy*side,y-dy*h*.54f-dx*side)
        head.close()
        canvas.drawPath(head,paint)
    }
}

internal class FlightLayer {
    var origin by mutableStateOf<Offset?>(null)
    var zoom by mutableFloatStateOf(1f)
    var shift by mutableStateOf(Offset.Zero)
    var drawing by mutableStateOf<Ink?>(null)
}

@Composable internal fun FlightOverlay(layer:FlightLayer,modifier:Modifier,playback:Playback,frame:()->PlayFrame) {
    val blue=MaterialTheme.colorScheme.primary.toArgb()
    var root by remember { mutableStateOf(Offset.Zero) }
    Canvas(modifier.onGloballyPositioned { root=it.positionInRoot() }) {
        val state=frame()
        if(state.action?.escape==null) return@Canvas
        val ink=layer.drawing ?: return@Canvas
        val origin=(layer.origin ?: return@Canvas)-root+layer.shift
        val bounds=FlightBounds(origin.x,origin.y,layer.zoom,size.width,size.height)
        drawIntoCanvas { ink.escape(it.nativeCanvas,state,blue,bounds) }
        // The final frame contains a tail wholly beyond the screen edge.
        playback.submitted(state)
    }
}

@Composable internal fun InkBoard(map:LineMap,modifier:Modifier,playback:Playback?=null,
    layer:FlightLayer?=null,guides:Boolean=false,frame:()->PlayFrame?={null}) {
    val ink=0xff08133e.toInt()
    val blue=MaterialTheme.colorScheme.primary.toArgb()
    val drawing=remember(map) { Ink(map) }
    val reduced=LocalEffects.current.reduced
    val currentFrame by rememberUpdatedState(frame)
    val suggested by remember(map) { derivedStateOf { currentFrame()?.let { if(it.paused) null else it.hint } } }
    val pulse=remember(map) { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(map,suggested,reduced) {
        if(suggested!=null && !reduced) {
            pulse.snapTo(0f)
            pulse.animateTo(1f,androidx.compose.animation.core.tween(1050,easing=androidx.compose.animation.core.LinearEasing))
        } else pulse.snapTo(1f)
    }
    val entrance=remember(map) { androidx.compose.animation.core.Animatable(.45f) }
    LaunchedEffect(map,reduced) { if(reduced) entrance.snapTo(1f) else entrance.animateTo(1f,androidx.compose.animation.core.tween(300)) }
    if(layer!=null) DisposableEffect(layer,drawing) {
        layer.drawing=drawing
        onDispose { if(layer.drawing===drawing) layer.drawing=null }
    }
    Canvas(modifier.graphicsLayer { alpha=entrance.value }) {
        val state=frame()
        drawIntoCanvas { drawing.draw(it.nativeCanvas,state,ink,blue,guides,pulse.value) }
        if(state!=null && state.action?.escape==null) playback?.submitted(state)
    }
}
