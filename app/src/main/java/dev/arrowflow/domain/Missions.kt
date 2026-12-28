package dev.arrowflow.domain

// Epoch day zero was Thursday. Weeks start Monday at midnight UTC.
fun monday(day:Long)=day-Math.floorMod(day+3,7L)

enum class Goal(val title:String,val target:Int,val coins:Int,val weekly:Boolean=true) {
    Trail("Clear 5 new Classic levels",5,50),
    Daily("Finish 7 daily puzzles",7,60),
    Return("Collect 4 daily gifts",4,40),
    Stars("Earn 100 Classic stars",100,100,false),
    Calm("Clear 10 Zen puzzles",10,50,false),
    Speed("Beat 5 Time Attack levels",5,75,false),
    Endurance("Survive 5 puzzles in one run",5,100,false);

    fun key(day:Long)=if(weekly)"Weekly $name ${monday(day)}" else "Badge $name"
    fun progress(w:Wallet,day:Long):Int {
        fun earned(prefix:String)=w.ledger.count { it.day in monday(day)..day && it.key.startsWith(prefix) }
        return when(this) {
            Trail->earned("Level ")
            Daily->earned("Daily ")
            Return->earned("Login ")
            Stars->w.ratings.values.sum()
            Calm->w.stats(Mode.Zen).clears
            Speed->w.stats(Mode.Sprint).times.size
            Endurance->w.stats(Mode.Survival).bestRun
        }.coerceAtMost(target)
    }
    fun ready(w:Wallet,day:Long)=!w.has(key(day)) && progress(w,day)==target &&
        (!weekly || w.ledger.none { it.day>day })
}

fun Wallet.collect(goal:Goal,displayDay:Long,now:Long):Wallet {
    if(goal.key(displayDay)!=goal.key(now) || !goal.ready(this,now)) return this
    return grant(goal.key(now),now,goal.coins)
}