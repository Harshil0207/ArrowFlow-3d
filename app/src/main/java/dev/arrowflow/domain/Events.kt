package dev.arrowflow.domain

import java.time.LocalDate

data class EventStage internal constructor(
    val start:Long,val end:Long,val theme:String,val stage:Int,val goal:DailyGoal,val coins:Int
) {
    val weekend get()=stage==0
    val id="event-$start-$stage"
    val key=if(weekend) "Weekend $start" else "Festival $start/$stage"
    val bonus="Festival bonus $start"
    val title=if(weekend) "Weekend sprint" else "$theme · $stage"
    fun puzzle()=DailyPuzzle.create(1_000_000L+start*4+stage,goal.slot).copy(id=id,title=title)
}

fun events(day:Long):List<EventStage> {
    val date=LocalDate.ofEpochDay(day)
    val month=date.withDayOfMonth(1)
    val start=month.toEpochDay()
    val end=month.plusMonths(1).toEpochDay()
    val season=date.monthValue%12/3
    val theme=listOf("Frost trails","Spring bloom","Sun paths","Amber leaves")[season]
    val slots=listOf(listOf(2,5,9),listOf(1,6,8),listOf(3,5,10),listOf(2,6,7))[season]
    return buildList {
        slots.forEachIndexed { i,slot ->
            add(EventStage(start,end,theme,i+1,challenges[slot-1],30+30*i))
        }
        val saturday=monday(day)+5
        if(day>=saturday) add(EventStage(saturday,saturday+2,"Weekend",0,challenges[9],120))
    }
}

fun Wallet.finishEvent(stage:EventStage,result:Record,day:Long):Wallet {
    if(stage !in events(day) || !stage.goal.met(result) || ledger.any { it.day>day }) return this
    val paid=copy(eventSaves=eventSaves-stage.id).grant(stage.key,day,stage.coins)
    return if(!stage.weekend && events(day).filterNot { it.weekend }.all { paid.has(it.key) })
        paid.grant(stage.bonus,day,75,2) else paid
}

fun Wallet.saveEvent(attempt:Attempt,day:Long):Wallet {
    val active=events(day).map { it.id }
    if(attempt.puzzle !in active) return this
    return copy(eventSaves=eventSaves.filterKeys { it in active }+(attempt.puzzle to attempt))
}