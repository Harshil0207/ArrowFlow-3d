package dev.arrowflow.feature

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import dev.arrowflow.core.*
import dev.arrowflow.domain.*
import java.time.LocalDate

private val mint=Color(0xffd5f6ed)
internal fun accent(chapter:Int):Color {
    val hues=listOf(224f,195f,269f,20f,165f,347f)
    return Color.hsv((hues[(chapter-1)%6]+(chapter-1)/6*7f)%360f,.88f,.58f)
}

@Composable internal fun Banner(chapter:Int,eyebrow:String,title:String,detail:String,
                                action:String?=null,click:()->Unit={}) {
    val palette=MaterialTheme.colorScheme
    val tone=if(palette.background.luminance()>.5f) accent(chapter) else palette.primary
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Text(eyebrow,color=tone,style=MaterialTheme.typography.labelMedium,letterSpacing=1.2.sp)
        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,
            itemVerticalAlignment=Alignment.CenterVertically,verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Column(Modifier.padding(end=10.dp)) {
                Text(title,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                Text(detail,style=MaterialTheme.typography.bodyMedium,color=palette.onSurfaceVariant)
            }
            if(action!=null) Button(click,Modifier.heightIn(min=48.dp)) {
                Text(action,style=MaterialTheme.typography.labelLarge)
            }
        }
        HorizontalDivider(Modifier.padding(top=12.dp),color=palette.onSurface.copy(alpha=.09f))
    }
}

@Composable fun Levels(levels:List<Int>,current:Int,completed:Int,settings:()->Unit,journal:()->Unit,
                       open:(Int)->Unit,route:(String)->Unit={},wallet:Wallet=Wallet(),day:Long=0L) {
    val chapter=chapterOf(levels.first())
    val count=(completed-levels.first()+1).coerceIn(0,levels.size)
    val target=current.coerceIn(levels.first(),levels.last())
    val c=MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(),color=c.background,contentColor=c.onBackground) {
        BoxWithConstraints(Modifier.safeDrawingPadding(),contentAlignment=Alignment.TopCenter) {
            val width=minOf(maxWidth,620.dp)
            val gap=8.dp
            val cell=maxOf(48.dp,(LocalDensity.current.fontScale*39).dp)
            val columns=((width-24.dp)/(cell+gap)).toInt().coerceIn(1,6)
            Column(Modifier.width(width).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement=Arrangement.spacedBy(14.dp)) {
                HomeHeader(chapter,count,levels.size,target,settings,journal,{open(target)},route,wallet,day)
                Row(Modifier.fillMaxWidth().padding(top=4.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("Levels",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text("${levels.first()} – ${levels.last()}",style=MaterialTheme.typography.labelLarge,
                        color=c.onSurfaceVariant)
                }
                Column(verticalArrangement=Arrangement.spacedBy(gap)) {
                    levels.chunked(columns).forEach { row ->
                        Row(horizontalArrangement=Arrangement.spacedBy(gap)) {
                            for(level in row) {
                                val active=level==current
                                val cleared=level<=completed
                                Surface({ open(level) },Modifier.weight(1f).aspectRatio(1f).semantics {
                                    contentDescription="Level $level"
                                    stateDescription=(if(level%10==0) "Milestone, " else "")+
                                        if(cleared) "Completed" else if(active) "Current level" else "Locked"
                                },enabled=level<=current,shape=RoundedCornerShape(12.dp),
                                    color=when {active->accent(chapter);cleared->mint;else->c.surface},
                                    contentColor=when {active->Color.White;cleared->Color(0xff003b37);else->c.onSurfaceVariant},
                                    shadowElevation=if(active) 2.dp else 0.dp) {
                                    Box(contentAlignment=Alignment.Center) {
                                        Text(level.toString(),Modifier.clearAndSetSemantics {},
                                            style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold,
                                            maxLines=1,fontSize=if(level<1000) 16.sp else 12.sp)
                                        if(level%10==0) Text("✦",Modifier.align(Alignment.TopStart).padding(start=4.dp).clearAndSetSemantics {},
                                            fontSize=12.sp,lineHeight=15.sp,color=if(active) Color(0xffffdb55) else Color(0xffae6500))
                                        if(cleared) Text("✓",Modifier.align(Alignment.TopEnd).padding(end=5.dp),
                                            style=MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            repeat(columns-row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Page(back:()->Unit,content:LazyListScope.()->Unit) {
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding(),contentAlignment=Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max=620.dp).fillMaxWidth(),contentPadding=PaddingValues(16.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)) {
                item { TextButton(back) { Text("←  Back") } }
                content()
            }
        }
    }
}

@Composable fun EventList(day:Long,w:Wallet,back:()->Unit,play:(EventStage)->Unit) {
    val stages=remember(day) { events(day) }
    val first=stages.first()
    val count=stages.count { !it.weekend && w.has(it.key) }
    val tone=accent(LocalDate.ofEpochDay(day).monthValue%12/3+2)
    Page(back) {
        item {
            Banner(2,"SEASONAL CHALLENGES",first.theme,
                "Through ${LocalDate.ofEpochDay(first.end-1)} · UTC")
            Column(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                Text("$count of 3 cleared",fontWeight=FontWeight.Bold)
                LinearProgressIndicator(progress={count/3f},modifier=Modifier.fillMaxWidth(),color=tone)
                Text(if(w.has(first.bonus)) "Series bonus collected" else "Clear all three for 75 extra coins and 2 hints.",
                    style=MaterialTheme.typography.bodyMedium)
            }
        }
        items(stages,key={it.id}) { stage ->
            if(stage.weekend) Banner(3,"WEEKEND SPECIAL","Perfect run",
                "Through ${LocalDate.ofEpochDay(stage.end-1)} · UTC")
            val paid=w.has(stage.key)
            val resume=w.eventSaves[stage.id]?.history?.isNotEmpty()==true
            Surface({play(stage)},Modifier.fillMaxWidth().padding(vertical=4.dp),
                color=if(paid) mint else tone.copy(alpha=.07f),shape=RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(stage.title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                    Text(stage.goal.objective,style=MaterialTheme.typography.bodyMedium)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                        Text(if(paid) "Collected" else "+${stage.coins} coins",color=tone)
                        Text(if(resume) "Resume ›" else if(paid) "Replay ›" else "Play ›",color=tone,fontWeight=FontWeight.Bold)
                    }
                }
            }
        }
        if(stages.size==3) item { Text("Weekend special opens Saturday at 00:00 UTC.",style=MaterialTheme.typography.bodyMedium) }
    }
}

@Composable fun DailyList(day:Long,w:Wallet,back:()->Unit,eventsPage:()->Unit={},play:(Int)->Unit) {
    Page(back) {
        item { Banner(2,"DAILY CHALLENGES","${challenges.count { w.has(it.key(day)) }} / 10 cleared",
            "${LocalDate.ofEpochDay(day)} · Resets at midnight UTC") }
        item {
            val active=remember(day) { events(day) }
            Surface(eventsPage,Modifier.fillMaxWidth(),color=mint,shape=RoundedCornerShape(16.dp)) {
                Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Seasonal events",fontWeight=FontWeight.Bold)
                        Text(active.first().theme+if(active.last().weekend) " · Weekend special" else "",
                            style=MaterialTheme.typography.bodyMedium)
                    }
                    Text("${active.count { w.has(it.key) }}/${active.size}  ›",fontWeight=FontWeight.Bold)
                }
            }
        }
        items(challenges) { goal ->
            val claimed=w.has(goal.key(day))
            Surface({play(goal.slot)},Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp),shadowElevation=1.dp) {
                Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(goal.slot.toString().padStart(2,'0'),style=MaterialTheme.typography.headlineSmall,
                        fontWeight=FontWeight.Black,color=MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(horizontal=14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text(goal.difficulty.name.lowercase().replaceFirstChar { it.uppercase() },
                            style=MaterialTheme.typography.titleMedium)
                        Text(goal.objective,style=MaterialTheme.typography.bodyMedium)
                        Text(if(claimed) "✓ Claimed · Replay" else "${goal.coins()} coins + ${rules.dailyHints} hint",
                            style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                        w.best(day,goal)?.let { Text(it.summary(),style=MaterialTheme.typography.bodySmall) }
                    }
                    Text("›",style=MaterialTheme.typography.headlineMedium)
                }
            }
        }
    }
}
