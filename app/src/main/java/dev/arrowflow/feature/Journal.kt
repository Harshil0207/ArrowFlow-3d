package dev.arrowflow.feature

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.SoundEffectConstants
import androidx.compose.animation.AnimatedVisibility
import android.view.View
import dev.arrowflow.domain.Record
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.arrowflow.domain.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable fun rememberClock(): State<Long> {
    val value = remember { mutableLongStateOf(System.currentTimeMillis()) }
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(Unit) {
        val job = scope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                value.longValue = now
                delay(60_000L - Math.floorMod(now,60_000L))
            }
        }
        onPauseOrDispose { job.cancel() }
    }
    return value
}

@Composable fun TrackPlaytime(active: Boolean, save: (Long)->Unit) {
    if (!active) return
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(Unit) {
        var start = SystemClock.elapsedRealtime()
        fun checkpoint() {
            val now = SystemClock.elapsedRealtime()
            if (now>start) save(now-start)
            start=now
        }
        val job = scope.launch { while (true) { delay(15000); checkpoint() } }
        onPauseOrDispose { job.cancel(); checkpoint() }
    }
}

internal val achievementTitles = milestones(emptyMap()).keys + "Ten in a row"

internal fun View.gameFeedback(cue: Cue?,click:Boolean=true) {
    val haptic = when (cue) {
        Cue.INVALID,Cue.SHIELD -> HapticFeedbackConstants.LONG_PRESS
        Cue.PRESS -> if(android.os.Build.VERSION.SDK_INT>=30) HapticFeedbackConstants.GESTURE_START else HapticFeedbackConstants.VIRTUAL_KEY
        Cue.HINT, Cue.ARM, Cue.REVIVE, null -> HapticFeedbackConstants.KEYBOARD_TAP
        else -> return
    }
    performHapticFeedback(haptic)
    if (click && (cue == null || cue == Cue.HINT)) playSoundEffect(SoundEffectConstants.CLICK)
}

private fun Int.units(noun: String) = "$this $noun" + if (this == 1) "" else "s"
internal fun Record.summary() = listOf(mistakes.units("error"),hints.units("hint"),undos.units("undo")).joinToString()
internal fun List<Award>.totalLabel() = listOfNotNull(
    sumOf { it.coins }.takeIf { it != 0 }?.units("coin"),
    mapNotNull { it.extra }.firstOrNull(),
    sumOf { it.hints }.takeIf { it > 0 }?.units("hint")
).joinToString("  +", prefix=if(sumOf { it.coins }<0) "" else "+")

private fun Award.label() = when {
    key.startsWith("Weekly ") -> "Weekly mission · "+key.split(" ")[1]
    key.startsWith("Badge ") -> key.substringAfter("Badge ")+" badge"
    key.startsWith("Shop ") -> key.substringBefore(" #")
    key.startsWith("Video ") -> "Rewarded ad"
    key.startsWith("Ad ") -> "Bonus hint"
    key.startsWith("Login ") -> "Daily login"
    key.startsWith("Daily ") -> "Challenge "+key.substringAfter('/',"1")
    else -> key
}

@Composable fun RewardNotice(wallet: Wallet, onBoard: Boolean) {
    val view = LocalView.current
    val feedback=LocalFeedback.current
    var seen by remember { mutableIntStateOf(wallet.ledger.size) }
    var message by remember { mutableStateOf("") }
    LaunchedEffect(wallet.ledger.size) {
        val added = wallet.ledger.drop(seen)
        seen = wallet.ledger.size
        if (added.isNotEmpty()) {
            message = added.totalLabel()+" · "+added.joinToString { it.label() }
            feedback(view,null)
            delay(2400)
            message = ""
        }
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(bottom=if (onBoard) 68.dp else 0.dp),
        contentAlignment=Alignment.BottomCenter) {
        val notice: @Composable ()->Unit = {
            Snackbar(Modifier.padding(16.dp).semantics { liveRegion=LiveRegionMode.Polite }) { Text(message) }
        }
        if(LocalEffects.current.reduced) {
            if(message.isNotEmpty()) notice()
        } else AnimatedVisibility(message.isNotEmpty()) { notice() }
    }
}

@Composable private fun Heading(name: String) {
    HorizontalDivider(Modifier.padding(top=20.dp,bottom=12.dp))
    Text(name,Modifier.semantics { heading() },style=MaterialTheme.typography.titleLarge)
}

@Composable fun Journal(w: Wallet, progress: CampaignProgress, now: Long,
                        claim: ()->Unit, play: ()->Unit, back: ()->Unit,collect:(Goal)->Unit={}) {
    val day = utcDay(now)
    val next = w.nextStreak(day)
    val dark = MaterialTheme.colorScheme.background.luminance()<0.4f
    val ink = if (dark) Color(0xfff6faff) else Color(0xff142233)
    val blue = if (dark) Color(0xff90baff) else Color(0xff1855df)
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background,contentColor=ink) {
        Box(Modifier.safeDrawingPadding(),contentAlignment=Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max=590.dp).fillMaxWidth(),contentPadding=PaddingValues(20.dp),
                verticalArrangement=Arrangement.spacedBy(10.dp)) {
                item {
                    TextButton(back) { Text("←  Levels") }
                    Banner(2,"PLAYER RECORD","Rewards","${w.ratings.size.units("level")}  ·  ${w.ratings.values.sum().units("star")}")
                    Spacer(Modifier.height(14.dp))
                    Text("${w.balance} coins    ${w.hints.units("hint")}    Classic · 3 lives",
                        style=MaterialTheme.typography.labelLarge,color=blue)

                }
                item { Heading("Today · "+LocalDate.ofEpochDay(day)) }
                item {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        for (offset in -6L..0L) {
                            val date = LocalDate.ofEpochDay(day+offset)
                            val collected = w.has("Login ${day+offset}")
                            val caption = if (collected) "Claimed" else if (offset == 0L) "Today" else "Missed"
                            Column(Modifier.weight(1f).clearAndSetSemantics {
                                contentDescription="$date, $caption"
                            },horizontalAlignment=Alignment.CenterHorizontally) {
                                Text(date.dayOfMonth.toString(),style=MaterialTheme.typography.labelLarge)
                                Text(if (collected) "✓" else if (offset==0L) "↓" else "·",
                                    color=blue,style=MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                    if (w.lastLogin < day-1 && w.streak>0) Text("Your last streak ended. Start again today.")
                }
                item {
                    Text("Resets at midnight UTC. Miss a day and the streak starts again.")
                    if (day>w.lastLogin) Button(claim,Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=blue,contentColor=if (dark) Color.Black else Color.White)) {
                        Text("Day ${(next-1)%7+1} · Claim ${week[(next-1)%7].label}")
                    } else Text("Claimed · ${w.streak} day streak",style=MaterialTheme.typography.labelLarge)
                    OutlinedButton(play,Modifier.fillMaxWidth()) {
                        Text("Daily puzzles · ${dev.arrowflow.domain.challenges.count { w.has(it.key(day)) }}/10 cleared")
                    }
                }
                item { Heading("Your record") }
                item {
                    Text("${progress.records.size.units("level")} cleared · ${w.ratings.values.sum().units("star")}")
                    Text("${w.dailyBest.size+w.challengeBest.size} daily challenges completed")
                    Text("Moves ${w.escapes+w.errors} · Blocked ${w.errors} · Hints used ${w.used}")
                    Text("Best run of ${w.longest.units("escape")} · ${w.playedMs/60000}m ${w.playedMs/1000%60}s played")
                    Text("First clear · 20 coins. Three stars · 15 more. No assists, errors or undos · 10 more. Silhouettes · 25 extra. Full chapter · 200.")
                    Text("Three stars for no mistakes or hints. Two for up to ${rules.twoStarLimit} combined. One for any other clear. Undo is free.")
                }
                item {
                    Heading("Weekly missions")
                    Text("Collect by Sunday, ${LocalDate.ofEpochDay(monday(day)+6)} · UTC",style=MaterialTheme.typography.bodySmall)
                }
                items(Goal.entries.filter { it.weekly }) { MissionRow(it,w,day,collect) }
                item { Heading("Seven-day gifts") }
                item { WeekCalendar((next-1)%7,w.lastLogin==day) }
                item { Heading("Achievements") }
                items(Goal.entries.filterNot { it.weekly }) { MissionRow(it,w,day,collect) }
                items(achievementTitles.toList()) { title ->
                    val unlocked = w.has(title)
                    val goal = when(title) {
                        "Ten in a row" -> "${w.longest.coerceAtMost(10)}/10 consecutive escapes"
                        "Perfect puzzle" -> "Clear a level without hints or errors"
                        "Hard puzzle" -> "Clear level 51 or higher"
                        "Full book" -> "${w.ratings.size.coerceAtMost(100)}/100 levels"
                        "Ten levels" -> "${w.ratings.size.coerceAtMost(10)}/10 levels"
                        else -> "Finish your first level"
                    }
                    Column {
                        Text(if (unlocked) "✓  $title" else title,style=MaterialTheme.typography.labelLarge,
                            color=if (unlocked) blue else ink)
                        Text(if (unlocked) "Unlocked" else "$goal · ${if(title=="Ten in a row")10 else rules.milestoneCoins} coins",
                            style=MaterialTheme.typography.bodyMedium)
                    }
                }
                if (progress.records.isNotEmpty()) item { Heading("Best results") }
                itemsIndexed(progress.records) { index,r ->
                    Text("${index+1}   "+"★".repeat(w.ratings[index+1] ?: rules.stars(r))+
                        "   "+r.summary())
                }
                item { Heading("Coin history") }
                if (w.ledger.isEmpty()) item { Text("Your first reward will appear here.") }
                items(w.ledger.asReversed()) { award ->
                    Text("${LocalDate.ofEpochDay(award.day)}   ${award.label()}   "+listOf(award).totalLabel())
                }
            }
        }
    }
}

@Composable private fun MissionRow(goal:Goal,w:Wallet,day:Long,collect:(Goal)->Unit) {
    val count=goal.progress(w,day)
    val paid=w.has(goal.key(day))
    val color=if(paid) Color(0xff00745f) else MaterialTheme.colorScheme.primary
    Surface(shape=androidx.compose.foundation.shape.RoundedCornerShape(16.dp),color=Color.White) {
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(goal.title,style=MaterialTheme.typography.titleMedium,color=Color(0xff142233))
            LinearProgressIndicator(progress={count.toFloat()/goal.target},modifier=Modifier.fillMaxWidth(),color=color)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Text("$count / ${goal.target}",style=MaterialTheme.typography.labelLarge)
                if(goal.ready(w,day)) Button({collect(goal)}) { Text("Collect ${goal.coins} coins") }
                else Text(if(paid)"✓ Collected" else "+${goal.coins} coins",color=color)
            }
        }
    }
}