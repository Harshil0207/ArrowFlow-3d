package dev.arrowflow.feature

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.arrowflow.domain.Award
import dev.arrowflow.domain.Record
import dev.arrowflow.domain.rules
import kotlin.math.*

@Composable internal fun VictoryCard(
    label:String, title:String, difficulty:String, objective:String?, result:Record,
    best:Record?, awards:List<Award>, next:(()->Unit)?, replay:()->Unit, leave:()->Unit
) {
    val reduced=LocalEffects.current.reduced
    val palette=MaterialTheme.colorScheme
    Dialog(onDismissRequest=leave, properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.padding(20.dp).widthIn(max=360.dp).fillMaxWidth(),
            shape=RoundedCornerShape(28.dp), color=Color.White, shadowElevation=10.dp) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp,16.dp,22.dp,10.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                StarCrown(rules.stars(result))
                Text("$label cleared",Modifier.semantics { heading() },fontSize=26.sp,
                    fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                Text("$title · $difficulty",Modifier.padding(top=4.dp),color=palette.onSurfaceVariant,
                    textAlign=TextAlign.Center,style=MaterialTheme.typography.bodyMedium)
                if(objective!=null) Text(objective,Modifier.padding(top=6.dp),textAlign=TextAlign.Center,
                    color=palette.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(18.dp))
                Surface(shape=RoundedCornerShape(16.dp),color=Color(0xfff2f6fc)) {
                    Row(Modifier.fillMaxWidth().padding(vertical=12.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        listOf("Errors" to result.mistakes,"Hints" to result.hints,"Undos" to result.undos)
                            .forEachIndexed { index,(name,value) ->
                                if(index>0) VerticalDivider(Modifier.height(28.dp),color=Color(0xffdbe4f0))
                                Column(Modifier.weight(1f).semantics(mergeDescendants=true) {},
                                    horizontalAlignment=Alignment.CenterHorizontally) {
                                    Text("$value",fontWeight=FontWeight.Bold,fontSize=20.sp)
                                    Text(name,color=palette.onSurfaceVariant,style=MaterialTheme.typography.labelMedium)
                                }
                            }
                    }
                }
                if(best!=null && best!=result) Text("Best · "+best.summary(),Modifier.padding(top=10.dp),
                    color=palette.onSurfaceVariant,style=MaterialTheme.typography.bodySmall,textAlign=TextAlign.Center)
                if(awards.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    val pop=remember(awards.size) { Animatable(.72f) }
                    LaunchedEffect(pop,reduced) { if(reduced) pop.snapTo(1f) else pop.animateTo(1f,spring(dampingRatio=.52f)) }
                    Surface(Modifier.graphicsLayer { scaleX=pop.value;scaleY=pop.value },shape=RoundedCornerShape(50),color=Color(0xfffff5d5)) {
                        Row(Modifier.padding(horizontal=14.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
                            Canvas(Modifier.size(21.dp)) {
                                drawCircle(Color(0xffdf8700))
                                drawCircle(Color(0xffffdb3b),size.width*.45f,center-Offset(0f,size.height*.04f))
                                drawCircle(Color(0xffffb100),size.width*.33f)
                                drawLine(Color(0xffffed91),center.copy(y=size.height*.34f),
                                    center.copy(y=size.height*.63f),size.width*.13f,StrokeCap.Round)
                            }
                            Spacer(Modifier.width(7.dp))
                            Text(awards.totalLabel(),color=Color(0xff805000),fontWeight=FontWeight.Bold)
                        }
                    }
                    awards.filter { it.key in achievementTitles }.forEach {
                        Text("Unlocked · ${it.key}",Modifier.padding(top=6.dp),color=palette.primary,
                            textAlign=TextAlign.Center,style=MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Button(next ?: replay,Modifier.fillMaxWidth().heightIn(min=54.dp),
                    enabled=next==null || best!=null,shape=RoundedCornerShape(16.dp)) {
                    Text(if(next==null) "Play again" else "Next level",fontWeight=FontWeight.Bold,fontSize=17.sp)
                    if(next!=null) {
                        Spacer(Modifier.width(10.dp))
                        Canvas(Modifier.size(18.dp)) {
                            val end=Offset(size.width*.9f,center.y)
                            drawLine(Color.White,Offset(size.width*.1f,center.y),end,2.dp.toPx(),StrokeCap.Round)
                            for(y in listOf(.18f,.82f)) drawLine(Color.White,Offset(center.x,size.height*y),end,2.dp.toPx(),StrokeCap.Round)
                        }
                    }
                }
                Row(Modifier.padding(top=6.dp),verticalAlignment=Alignment.CenterVertically) {
                    TextButton(leave,Modifier.weight(1f)) {
                        Text(if(objective==null) "Levels" else "Challenges",color=palette.onSurfaceVariant)
                    }
                    if(next!=null) {
                        VerticalDivider(Modifier.height(18.dp),color=palette.surfaceVariant)
                        TextButton(replay,Modifier.weight(1f)) { Text("Replay",color=palette.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

@Composable private fun StarCrown(count:Int) {
    val time=remember(count) { Animatable(0f) }
    val reduced=LocalEffects.current.reduced
    LaunchedEffect(count,reduced) {
        if(reduced || coroutineContext[MotionDurationScale]?.scaleFactor==0f) time.snapTo(1f)
        else time.animateTo(1f,tween(1150,easing=LinearEasing))
    }
    Canvas(Modifier.fillMaxWidth().height(108.dp).clearAndSetSemantics {
        contentDescription="$count of 3 stars"
    }) {
        val unit=min(size.width/300f,size.height/108f)
        val elapsed=time.value*1150f
        for(i in 0..2) {
            val middle=i==1
            val earned=i<count
            val t=if(earned) ((elapsed-i*165)/600f).coerceIn(0f,1f) else 1f
            val ease=1f-(1f-t).pow(3)
            val scale=.18f+.82f*ease+.16f*sin(t*PI.toFloat()).pow(3)
            val origin=center+Offset((i-1)*82f,(if(middle) -6f else 10f)+16f*(1f-ease))*unit
            if(earned && t>0f && t<1f) {
                val radius=(24f+30f*t)*unit
                repeat(10) { j ->
                    val angle=j*PI.toFloat()/5f
                    val ray=Offset(cos(angle),sin(angle))
                    drawLine(Color(0xffffb000).copy(alpha=sin(t*PI.toFloat()).coerceIn(0f,1f)),
                        origin+ray*radius,origin+ray*(radius+7f*unit),2.4f*unit,StrokeCap.Round)
                }
            }
            star(origin,(if(middle) 46f else 35f)*unit*scale,
                (1f-ease)*1.46f,(i-1)*.22f,earned)
        }
        val reveal=((elapsed-330f)/500f).coerceIn(0f,1f)
        for(side in listOf(-1,1)) {
            for((x,y,r) in listOf(Triple(61f,-31f,6f),Triple(119f,-12f,4f),Triple(48f,28f,3f))) {
                val c=center+Offset(x*side,y)*unit
                val radius=r*unit*reveal
                val path=Path()
                repeat(8) { j ->
                    val a=j*PI/4
                    val length=if(j%2==0) radius else radius*.31f
                    val p=c+Offset(cos(a).toFloat(),sin(a).toFloat())*length
                    if(j==0) path.moveTo(p.x,p.y) else path.lineTo(p.x,p.y)
                }
                path.close()
                drawPath(path,Color(0xffffb600))
            }
        }
    }
}

// Project the front facets, bevel and extruded sides from a rotating star mesh.
private fun DrawScope.star(c:Offset,r:Float,yaw:Float,tilt:Float,earned:Boolean) {
    val cy=cos(yaw)
    val sy=sin(yaw)
    val ct=cos(tilt)
    val st=sin(tilt)
    fun project(x:Float,y:Float,z:Float):Offset {
        val u=x*cy+z*sy
        val v=y-z*.14f
        val perspective=4f/(4f-z*cy+x*sy)
        return c+Offset(u*ct-v*st,u*st+v*ct)*(r*perspective)
    }
    fun ring(radius:Float,z:Float)=Array(10) { i ->
        val a=(i-2.5)*PI/5
        val length=if(i%2==0) radius else radius*.51f
        project(cos(a).toFloat()*length,sin(a).toFloat()*length,z)
    }
    val back=ring(1f,-.20f)
    val edge=ring(1f,0f)
    val face=ring(.86f,.10f)
    val top=project(0f,0f,.24f)
    val path=Path()
    fun polygon(color:Color,points:Array<Offset>) {
        path.rewind()
        for((i,p) in points.withIndex()) if(i==0) path.moveTo(p.x,p.y) else path.lineTo(p.x,p.y)
        path.close()
        drawPath(path,color)
    }
    val wall=if(earned) Color(0xffd77a00) else Color(0xffbccadd)
    val rim=if(earned) Color(0xffffbb00) else Color(0xffd4dfed)
    polygon(wall,back)
    for(i in edge.indices) {
        val j=(i+1)%10
        polygon(wall,arrayOf(back[i],back[j],edge[j],edge[i]))
    }
    polygon(rim,edge)
    for(i in edge.indices) {
        val j=(i+1)%10
        val light=(.5f-(edge[i].y+edge[j].y-2*c.y)/(3*r)).coerceIn(0f,1f)
        val bevel=if(earned) lerp(Color(0xffef9400),Color(0xfffff5a1),light) else rim
        polygon(bevel,arrayOf(edge[i],edge[j],face[j],face[i]))
        val color=if(earned) lerp(Color(0xffffac00),Color(0xffffed47),
            (light+if(i%2==0) .22f else -.12f).coerceIn(0f,1f)) else Color(0xffe8eff8)
        polygon(color,arrayOf(face[i],face[j],top))
    }
}