package dev.arrowflow.feature

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import dev.arrowflow.domain.*

@Composable internal fun HomeHeader(chapter:Int,cleared:Int,total:Int,target:Int,
    settings:()->Unit,journal:()->Unit,play:()->Unit,route:(String)->Unit,wallet:Wallet,day:Long) {
    val palette=MaterialTheme.colorScheme
    val tone=accent(chapter)
    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,
        itemVerticalAlignment=Alignment.CenterVertically) {
        Text("ArrowFlow 3D",fontSize=22.sp,letterSpacing=(-.7).sp,fontWeight=FontWeight.Black)
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            TextButton(journal,contentPadding=PaddingValues(horizontal=6.dp)) {
                val ready=androidx.compose.runtime.remember(wallet.ledger,wallet.ratings,wallet.modes,day) {
                    Goal.entries.count { it.ready(wallet,day) } + if(day>wallet.lastLogin) 1 else 0
                }
                BadgedBox(badge={ if(ready>0) Badge { Text(ready.toString()) } }) {
                    Symbol(3,Color(0xffe89109))
                }
                Spacer(Modifier.width(12.dp))
                Text("Rewards",fontSize=14.sp,fontWeight=FontWeight.Bold)
            }
            Surface(settings,Modifier.size(48.dp).semantics { contentDescription="Settings" },
                shape=CircleShape,color=palette.surfaceVariant) {
                Box(contentAlignment=Alignment.Center) { Symbol(4,palette.onBackground) }
            }
        }
    }
    Surface(shape=RoundedCornerShape(24.dp),color=Color(0xffeaf0ff)) {
        Box(Modifier.fillMaxWidth().heightIn(min=180.dp),contentAlignment=Alignment.CenterStart) {
            Canvas(Modifier.matchParentSize()) {
                drawRect(Brush.linearGradient(listOf(lerp(Color.White,tone,.055f),lerp(Color.White,tone,.18f))))
                val unit=minOf(size.width/320,size.height/160)
                translate(size.width-144*unit,size.height-142*unit) {
                    scale(unit,unit,Offset.Zero) { landscape((chapter-1)%6,tone) }
                }
            }
            Column(Modifier.fillMaxWidth(.60f).padding(start=18.dp,top=17.dp,bottom=17.dp)) {
                Text("CHAPTER ${chapter.toString().padStart(2,'0')}",color=tone,
                    fontWeight=FontWeight.Bold,letterSpacing=1.4.sp,style=MaterialTheme.typography.labelMedium)
                Text(chapterName(chapter),fontSize=27.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.6).sp)
                Spacer(Modifier.height(6.dp))
                Text("$cleared of $total cleared",style=MaterialTheme.typography.bodyMedium,color=palette.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress={cleared.toFloat()/total},modifier=Modifier.fillMaxWidth(.91f).height(6.dp),
                    color=palette.primary,trackColor=Color.White,gapSize=0.dp,drawStopIndicator={})
                Spacer(Modifier.height(16.dp))
                Button(play,Modifier.heightIn(min=48.dp),shape=RoundedCornerShape(15.dp),
                    contentPadding=PaddingValues(horizontal=14.dp,vertical=10.dp)) {
                    Canvas(Modifier.size(13.dp)) {
                        drawPath(Path().apply {moveTo(0f,0f);lineTo(size.width,center.y);lineTo(0f,size.height);close()},Color.White)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if(cleared==total) "Replay $target" else "Play level $target",fontSize=15.sp,fontWeight=FontWeight.Bold)
                }
            }
        }
    }
    val daily=challenges.count { wallet.has(it.key(day)) }
    FlowRow(Modifier.fillMaxWidth(),maxItemsInEachRow=2,horizontalArrangement=Arrangement.spacedBy(10.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp)) {
        val scale=LocalDensity.current.fontScale
        listOf(Triple("chapters","Chapters","View all"),Triple("days","Daily","$daily/${challenges.size}"),
            Triple("modes","Modes","3 more ways"),Triple("shop","Shop","${wallet.balance} coins")).forEachIndexed { i,(key,name,detail) ->
            val color=listOf(Color(0xff285ece),Color(0xff008266),Color(0xff6740bf),Color(0xff925400))[i]
            Surface({route(key)},Modifier.weight(1f).widthIn(min=(125*scale).dp),
                shape=RoundedCornerShape(18.dp),color=lerp(Color.White,color,.085f)) {
                Row(Modifier.padding(vertical=12.dp,horizontal=8.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.Center) {
                    Symbol(if(i==3) 5 else i,color)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(name,fontSize=15.sp,fontWeight=FontWeight.Bold)
                        Text(detail,color=palette.onSurfaceVariant,style=MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable private fun Symbol(index:Int,color:Color) {
    Canvas(Modifier.size(if(index==3) 20.dp else 24.dp)) {
        scale(size.width/24,Offset.Zero) {
            fun line(x:Float,y:Float,a:Float,b:Float)=drawLine(color,Offset(x,y),Offset(a,b),2.2f,StrokeCap.Round)
            when(index) {
                0 -> {
                    drawPath(Path().apply {
                        moveTo(1f,7f);lineTo(12f,1.5f);lineTo(23f,7f);lineTo(12f,12.5f);close()
                    },color)
                    for(y in listOf(12f,17f)) { line(2f,y,12f,y+5);line(12f,y+5,22f,y) }
                }
                1 -> {
                    drawRoundRect(color,Offset(3f,4.5f),Size(18f,17f),CornerRadius(4f),style=Stroke(2f))
                    line(3f,9f,21f,9f);line(8f,2f,8f,6f);line(16f,2f,16f,6f)
                    line(8f,15f,11f,18f);line(11f,18f,16f,13f)
                }
                2 -> {
                    for(y in listOf(5f,12f,19f)) {
                        line(3f,y,21f,y)
                        drawCircle(color,3f,Offset(if(y==12f) 16f else 8f,y))
                    }
                }
                5 -> {
                    drawRoundRect(color,Offset(3f,7f),Size(18f,15f),CornerRadius(3f),style=Stroke(2f))
                    drawArc(color,180f,180f,false,Offset(8f,2f),Size(8f,10f),style=Stroke(2f))
                    drawCircle(Color(0xffffb11b),4f,Offset(12f,14f))
                }
                3 -> {
                    drawRoundRect(color,Offset(6f,3f),Size(12f,12f),CornerRadius(5f))
                    for(x in listOf(2f,14f)) drawRoundRect(color,Offset(x,4f),Size(8f,7f),CornerRadius(3f),style=Stroke(2f))
                    line(12f,13f,12f,20f);line(7f,21f,17f,21f)
                    drawCircle(Color(0xffffdf64),3f,Offset(12f,8f))
                }
                else -> {
                    drawCircle(color,7.5f,Offset(12f,12f),style=Stroke(2.4f))
                    drawCircle(color,2.8f,Offset(12f,12f),style=Stroke(2f))
                    repeat(8) { rotate(it*45f,Offset(12f,12f)) { line(12f,2f,12f,4f) } }
                }
            }
        }
    }
}