package dev.arrowflow.feature

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import dev.arrowflow.domain.*

@Composable fun ChapterList(progress:CampaignProgress,back:()->Unit,select:(Int)->Unit) {
    val current=chapterOf(progress.unlocked)
    Surface(Modifier.fillMaxSize(),color=Color(0xfff4f7fc)) {
        Box(Modifier.safeDrawingPadding(),contentAlignment=Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max=560.dp).fillMaxWidth(),
                contentPadding=PaddingValues(18.dp,12.dp,18.dp,24.dp),
                verticalArrangement=Arrangement.spacedBy(16.dp)) {
                item {
                    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                        Surface(back,Modifier.align(Alignment.CenterStart).size(48.dp).semantics { contentDescription="Back" },
                            color=Color.White,shape=CircleShape,shadowElevation=1.dp) {
                            Canvas(Modifier.padding(14.dp)) {
                                for(y in listOf(.13f,.87f)) drawLine(Color(0xff182448),
                                    Offset(size.width*.68f,size.height*y),Offset(size.width*.32f,center.y),
                                    2.4.dp.toPx(),StrokeCap.Round)
                            }
                        }
                        Text("Chapters",Modifier.semantics { heading() },style=MaterialTheme.typography.titleLarge)
                    }
                }
                item {
                    val start=chapterStart(current)
                    val count=progress.unlocked-start
                    val tone=MaterialTheme.colorScheme.primary
                    Surface(shape=RoundedCornerShape(26.dp),color=Color.White,shadowElevation=2.dp) {
                        Column {
                            ChapterScene(current,true)
                            Column(Modifier.padding(20.dp,16.dp,20.dp,20.dp)) {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Text("$count of $CHAPTER_SIZE cleared",Modifier.weight(1f),
                                        style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.Medium)
                                    Text("${count*100/CHAPTER_SIZE}%",color=tone,fontWeight=FontWeight.Bold)
                                }
                                Spacer(Modifier.height(9.dp))
                                LinearProgressIndicator(progress={count.toFloat()/CHAPTER_SIZE},
                                    modifier=Modifier.fillMaxWidth().height(8.dp),color=tone,
                                    trackColor=Color(0xffe6edf9),gapSize=0.dp,drawStopIndicator={})
                                Spacer(Modifier.height(18.dp))
                                Button({select(current)},Modifier.fillMaxWidth().heightIn(min=52.dp),
                                    shape=RoundedCornerShape(16.dp)) {
                                    Text("Levels $start–${start+CHAPTER_SIZE-1}",fontWeight=FontWeight.Bold,fontSize=17.sp)
                                    Spacer(Modifier.width(10.dp))
                                    Canvas(Modifier.size(16.dp)) {
                                        val end=Offset(size.width,center.y)
                                        drawLine(Color.White,Offset(0f,center.y),end,2.dp.toPx(),StrokeCap.Round)
                                        for(y in listOf(.12f,.88f)) drawLine(Color.White,Offset(center.x,size.height*y),end,2.dp.toPx(),StrokeCap.Round)
                                    }
                                }
                            }
                        }
                    }
                }
                item { Text("Up next",Modifier.padding(top=6.dp).semantics { heading() },fontWeight=FontWeight.Bold,fontSize=20.sp) }
                items(2) { i -> ChapterScene(current+i+1,false) }
                if(current>1) {
                    item { Text("Completed",Modifier.semantics { heading() },fontWeight=FontWeight.Bold,fontSize=20.sp) }
                    items(current-1) { index ->
                        val chapter=current-1-index
                        val start=chapterStart(chapter)
                        Surface({select(chapter)},shape=RoundedCornerShape(18.dp),color=Color.White) {
                            Row(Modifier.fillMaxWidth().padding(18.dp),verticalAlignment=Alignment.CenterVertically) {
                                Text("✓",color=Color(0xff08765c),fontWeight=FontWeight.Bold)
                                Column(Modifier.padding(start=12.dp).weight(1f)) {
                                    Text(chapterName(chapter),fontWeight=FontWeight.Bold)
                                    Text("Levels $start–${start+CHAPTER_SIZE-1}",style=MaterialTheme.typography.bodyMedium)
                                }
                                Text("Replay",color=MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun ChapterScene(chapter:Int,active:Boolean) {
    val ink=accent(chapter)
    val sky=lerp(Color.White,ink,.12f)
    Surface(shape=if(active) RectangleShape else RoundedCornerShape(22.dp),color=sky) {
        Box(Modifier.fillMaxWidth().heightIn(min=if(active) 146.dp else 134.dp),
            contentAlignment=Alignment.CenterStart) {
            Canvas(Modifier.matchParentSize()) {
                drawRect(Brush.horizontalGradient(listOf(lerp(Color.White,ink,.065f),sky,lerp(Color.White,ink,.22f))))
                val unit=minOf(size.width/340,size.height/142)
                translate(size.width-144*unit,size.height-142*unit) {
                    scale(unit,unit,Offset.Zero) { landscape((chapter-1)%6,ink) }
                }
            }
            Column(Modifier.fillMaxWidth(.64f).padding(start=20.dp,top=18.dp,bottom=18.dp)) {
                Text("CHAPTER ${chapter.toString().padStart(2,'0')}",color=ink,
                    style=MaterialTheme.typography.labelMedium,letterSpacing=1.4.sp,fontWeight=FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(chapterName(chapter),fontSize=if(active) 29.sp else 23.sp,
                    fontWeight=FontWeight.Bold,letterSpacing=(-.6).sp)
                Spacer(Modifier.height(10.dp))
                if(active) Text("Current chapter",color=ink,style=MaterialTheme.typography.labelLarge)
                else Row(verticalAlignment=Alignment.CenterVertically) {
                    Canvas(Modifier.size(16.dp)) {
                        val u=size.width/16
                        drawArc(ink,180f,180f,false,Offset(4*u,2*u),Size(8*u,10*u),style=Stroke(1.7f*u))
                        drawRoundRect(ink,Offset(2*u,6*u),Size(12*u,9*u),CornerRadius(2*u))
                        drawCircle(Color.White,1.25f*u,Offset(8*u,10*u))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Locked · Clear level ${chapterStart(chapter)-1}",fontSize=13.sp,color=ink)
                }
            }
        }
    }
}

internal fun DrawScope.landscape(kind:Int,ink:Color) {
    fun tint(value:Float)=lerp(Color.White,ink,value)
    fun fill(color:Color,vararg xy:Float) {
        val p=Path()
        p.moveTo(xy[0],xy[1])
        for(i in 2 until xy.size step 2) p.lineTo(xy[i],xy[i+1])
        p.close()
        drawPath(p,color)
    }
    drawCircle(Color.White.copy(.65f),43f,Offset(84f,72f))
    for((x,y) in listOf(20f to 41f,119f to 23f,51f to 18f,132f to 61f)) {
        drawLine(Color.White,Offset(x-4,y),Offset(x+4,y),2f,StrokeCap.Round)
        drawLine(Color.White,Offset(x,y-4),Offset(x,y+4),2f,StrokeCap.Round)
    }
    when(kind%3) {
        0 -> {
            fun tile(x:Float,y:Float,w:Float,depth:Float,t:Float) {
                fill(tint(t),x-w,y,x,y+w*.49f,x,y+w*.49f+depth,x-w,y+depth)
                fill(tint(t+.19f),x+w,y,x,y+w*.49f,x,y+w*.49f+depth,x+w,y+depth)
                fill(tint(t-.29f),x-w,y,x,y-w*.49f,x+w,y,x,y+w*.49f)
                drawLine(Color.White,Offset(x-w,y),Offset(x,y+w*.49f),1.4f)
                drawLine(Color.White,Offset(x+w,y),Offset(x,y+w*.49f),1.4f)
            }
            tile(82f,111f,66f,44f,.68f)
            tile(82f,93f,58f,13f,.49f)
            tile(82f,77f,53f,12f,.32f)
            val arrow=Path().apply { moveTo(54f,79f);lineTo(76f,90f);lineTo(99f,78f);lineTo(79f,68f) }
            drawPath(arrow,ink,style=Stroke(6f,cap=StrokeCap.Round,join=StrokeJoin.Round))
            fill(ink,66f,62f,75f,76f,92f,66f)
            tile(48f,51f,12f,12f,.45f)
            tile(118f,41f,16f,16f,.59f)
        }
        1 -> {
            drawCircle(Color(0xffffd577),15f,Offset(63f,57f))
            for(i in 0..3) {
                val y=74f+i*17
                val p=Path().apply {
                    moveTo(-12f,150f)
                    cubicTo(28f,y-18,59f,y+43,100f,y-5)
                    quadraticTo(124f,y-35,165f,y-24)
                    lineTo(165f,150f)
                    close()
                }
                drawPath(p,tint(.3f+i*.18f))
                drawPath(p,Color.White.copy(.8f),style=Stroke(1.5f))
            }
            fill(Color.White,76f,90f,76f,46f,53f,86f)
            fill(tint(.68f),79f,88f,79f,54f,96f,84f)
            fill(ink,49f,89f,96f,92f,83f,99f,58f,98f)
        }
        else -> {
            fun peak(x:Float,y:Float,w:Float) {
                fill(tint(.51f),x-w,148f,x,y,x+w,148f)
                fill(tint(.78f),x+6,148f,x,y,x+w,148f)
                fill(Color.White,x-w*.34f,y+(148-y)*.34f,x,y,x+w*.31f,y+(148-y)*.31f,
                    x+5,y+19,x-2,y+28,x-7,y+20)
            }
            peak(119f,64f,55f)
            peak(77f,37f,66f)
            peak(42f,84f,43f)
            fill(tint(.92f),18f,148f,63f,127f,94f,136f,149f,103f,149f,148f)
        }
    }
}