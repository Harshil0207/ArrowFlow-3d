package dev.arrowflow.feature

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
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import dev.arrowflow.domain.*

@Composable private fun Page(title:String,back:()->Unit,content:@Composable ColumnScope.()->Unit) {
    Surface(Modifier.fillMaxSize(),color=Color(0xfff7f9fd)) {
        Box(Modifier.safeDrawingPadding(),contentAlignment=Alignment.TopCenter) {
            Column(Modifier.widthIn(max=570.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)) {
                TextButton(back) { Text("‹  Levels") }
                Text(title,style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
                content()
            }
        }
    }
}

@Composable private fun ItemArt(item:Item) {
    Canvas(Modifier.size(44.dp)) {
        scale(size.width/40,Offset.Zero) {
            drawCircle(Color(0xffeef3ff),20f,Offset(20f,20f))
            when(item) {
                Item.Shield -> {
                    val shield=Path().apply {
                        moveTo(20f,5f);lineTo(32f,10f);quadraticTo(33f,27f,20f,34f)
                        quadraticTo(7f,27f,8f,10f);close()
                    }
                    drawPath(shield,Brush.linearGradient(listOf(Color(0xff62d5ff),Color(0xff224aca))))
                    drawLine(Color.White,Offset(14f,18f),Offset(18f,22f),2.5f,StrokeCap.Round)
                    drawLine(Color.White,Offset(18f,22f),Offset(26f,14f),2.5f,StrokeCap.Round)
                }
                Item.Hint -> {
                    drawLine(Color(0xff55729d),Offset(20f,23f),Offset(20f,30f),8f,StrokeCap.Round)
                    drawCircle(Color(0xffffbb19),11f,Offset(20f,16f))
                    drawCircle(Color(0xffffec98),4f,Offset(16f,12f))
                }
                Item.Eraser -> rotate(30f,Offset(20f,20f)) {
                    drawLine(Color(0xffff83ab),Offset(20f,12f),Offset(20f,28f),16f,StrokeCap.Round)
                    drawLine(Color(0xff436cf0),Offset(12f,20f),Offset(28f,20f),10f)
                }
                Item.Revive -> {
                    drawPath(Path().apply {
                        moveTo(20f,33f);cubicTo(-9f,10f,13f,2f,20f,12f)
                        cubicTo(27f,2f,49f,10f,20f,33f)
                    },Color(0xffff425b))
                    drawLine(Color.White,Offset(15f,19f),Offset(25f,19f),3f)
                    drawLine(Color.White,Offset(20f,14f),Offset(20f,24f),3f)
                }
            }
        }
    }
}

@Composable internal fun Offer(item:Item,w:Wallet,buy:(Item)->Unit) {
    Surface(shape=RoundedCornerShape(18.dp),color=Color.White) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                ItemArt(item)
                Column(Modifier.weight(1f)) {
                    Text(item.title,fontWeight=FontWeight.Bold)
                    Text("${w.stock(item)} owned",style=MaterialTheme.typography.bodySmall)
                }
                Button({ buy(item) },enabled=w.balance>=item.price,contentPadding=PaddingValues(horizontal=12.dp)) {
                    Text("${item.price} coins")
                }
            }
            Text(item.description,Modifier.padding(top=6.dp),style=MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable fun Shop(w:Wallet,buy:(Item)->Unit,back:()->Unit) {
    Page("Shop",back) {
        Banner(2,"COIN BALANCE","${w.balance} coins","Earn coins from puzzles and daily rewards.")
        VideoOffer(w,AdBonus.Hint)
        Item.entries.forEach { Offer(it,w,buy) }
        Text("Purchases",style=MaterialTheme.typography.titleMedium)
        val history=w.ledger.asReversed().filter { it.coins<0 }
        if(history.isEmpty()) Text("No purchases yet.")
        history.take(15).forEach {
            Text("${java.time.LocalDate.ofEpochDay(it.day)}   ${it.key.substringAfter("Shop ").substringBefore(" #")}   ${it.coins} coins")
        }
    }
}

@Composable fun Modes(w:Wallet,back:()->Unit,open:(Mode)->Unit) {
    Page("Game modes",back) {
        OutlinedButton(back,Modifier.fillMaxWidth()) { Text("Classic · Chapter levels") }
        Mode.entries.forEach { mode ->
            val s=w.stats(mode)
            val accent=when(mode) {
                Mode.Zen->Color(0xff007467)
                Mode.Sprint->Color(0xff204fc6)
                Mode.Survival->Color(0xffa93159)
            }
            Surface(shape=RoundedCornerShape(22.dp),color=lerp(Color.White,accent,.075f)) {
                Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                    Text(mode.title,style=MaterialTheme.typography.titleLarge,color=accent,fontWeight=FontWeight.Bold)
                    Text("Level ${s.stage} · ${mode.detail}")
                    Text("${s.clears} cleared · ${s.moves} moves · ${s.errors} errors · ${s.hints} hints",
                        style=MaterialTheme.typography.bodySmall)
                    if(mode==Mode.Survival) Text("Best run · ${s.bestRun} puzzles    ♥ ${s.hearts}",color=accent)
                    if(mode==Mode.Sprint && s.times.isNotEmpty()) {
                        Text("Personal bests",fontWeight=FontWeight.Bold)
                        s.times.toSortedMap(reverseOrder()).entries.take(3).forEach { (stage,time) ->
                            Text("Level $stage   ${clockText(time)}")
                        }
                    }
                    Button({open(mode)},colors=ButtonDefaults.buttonColors(containerColor=accent)) {
                        Text(if(s.hearts==0) "New run" else if(s.attempt!=null) "Resume ${mode.title}" else "Start ${mode.title}")
                    }
                }
            }
        }
    }
}

@Composable internal fun WeekCalendar(index:Int,claimed:Boolean) {
    Column(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
        week.forEachIndexed { i,gift ->
            val active=index==i
            val size=if(LocalEffects.current.reduced) 1f else androidx.compose.animation.core.animateFloatAsState(if(active)1f else .9f,label="Gift").value
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text("Day ${i+1}",Modifier.weight(1f),color=if(active)MaterialTheme.colorScheme.primary else Color.DarkGray)
                Text(gift.label,Modifier.graphicsLayer { scaleX=size;scaleY=size },fontWeight=if(active)FontWeight.Bold else FontWeight.Normal)
                Text(if(i<index || active&&claimed)"  ✓" else if(active)"  ●" else "    ",color=MaterialTheme.colorScheme.primary)
            }
        }
    }
}