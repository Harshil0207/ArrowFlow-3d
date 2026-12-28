package dev.arrowflow.domain

enum class Item(val title:String,val price:Int,val description:String) {
    Hint("Hint",30,"Highlight a safe exit"),
    Eraser("Eraser",80,"Remove any arrow in Classic"),
    Shield("Shield",60,"Protect one heart in Classic"),
    Revive("Revive",100,"Continue with a heart after defeat")
}

data class Gift(val coins:Int=0,val hints:Int=0,val shields:Int=0,val erasers:Int=0) {
    val label get()=listOfNotNull(
        if(coins>0) "$coins coins" else null,
        if(hints>0) "$hints hint"+(if(hints>1)"s" else "") else null,
        if(shields>0) "1 shield" else null,
        if(erasers>0) "1 eraser" else null
    ).joinToString(" + ")
}

val week=listOf(Gift(20),Gift(30),Gift(hints=2),Gift(50),Gift(shields=1),Gift(80),Gift(150,3,erasers=1))

fun Wallet.stock(item:Item)=when(item) {
    Item.Hint -> hints
    Item.Shield -> shields
    Item.Eraser -> erasers
    Item.Revive -> revives
}

// Compare the ledger revision inside the DataStore edit so double taps cannot pay twice.
fun Wallet.buy(item:Item,revision:Int,day:Long):Wallet {
    if(ledger.size!=revision || balance<item.price) return this
    val paid=copy(ledger=ledger+Award("Shop ${item.name} #$revision",day,-item.price))
    return when(item) {
        Item.Hint -> paid.copy(hints=hints+1)
        Item.Eraser -> paid.copy(erasers=erasers+1)
        Item.Shield -> paid.copy(shields=shields+1)
        Item.Revive -> paid.copy(revives=revives+1)
    }
}

enum class Mode(val title:String,val detail:String) {
    Zen("Zen","Unlimited hearts. Take as long as you like."),
    Sprint("Time Attack","Race the clock. Five clean escapes add 3 seconds. Finish in half the base time for 15 coins."),
    Survival("Survival","Three hearts for the whole run. Puzzles get harder as you advance.")
}

fun timeLimit(count:Int)=15000L+count*3000L
fun clockText(ms:Long):String {
    val seconds=(ms.coerceAtLeast(0)+999)/1000
    return "${seconds/60}:${(seconds%60).toString().padStart(2,'0')}"
}

data class ModeStats(
    val stage:Int=1,val hearts:Int=3,val clears:Int=0,val moves:Int=0,val errors:Int=0,
    val bestRun:Int=0,val times:Map<Int,Long> = emptyMap(),val attempt:Attempt?=null,
    val combo:Int=0,val hints:Int=0
) {
    init {
        require(stage>0 && hearts in 0..3 && minOf(clears,moves,errors,bestRun,combo,hints)>=0)
        require(times.all { it.key>0 && it.value>=0 })
    }
    fun encode()=listOf(stage,hearts,clears,moves,errors,bestRun,combo,hints,
        times.entries.joinToString(",") { "${it.key}:${it.value}" },attempt?.encode().orEmpty()).joinToString("~")
    companion object {
        fun decode(raw:String):ModeStats {
            val f=raw.split('~')
            require(f.size==10)
            val times=f[8].split(',').filter { it.isNotEmpty() }.associate {
                it.substringBefore(':').toInt() to it.substringAfter(':').toLong()
            }
            return ModeStats(f[0].toInt(),f[1].toInt(),f[2].toInt(),f[3].toInt(),f[4].toInt(),f[5].toInt(),
                times,f[9].takeIf { it.isNotEmpty() }?.let(Attempt::decode),f[6].toInt(),f[7].toInt())
        }
    }
}

fun Wallet.stats(mode:Mode)=modes[mode] ?: ModeStats()

fun Wallet.newSurvival():Wallet {
    val old=stats(Mode.Survival)
    if(old.hearts!=0) return this
    return copy(modes=modes+(Mode.Survival to old.copy(stage=1,hearts=3,attempt=null,combo=0)))
}

fun Wallet.modeMove(mode:Mode,a:Attempt,count:Int,day:Long,escape:Boolean=false,
                    invalid:Boolean=false,hint:Boolean=false,reset:Boolean=false):Wallet {
    val old=stats(mode)
    // Replay is only offered immediately after a timed clear. Keep its best and reward key.
    if(reset && mode==Mode.Sprint && old.attempt==null && old.stage>1 &&
        a.puzzle=="Sprint-${old.stage-1}" && a.history.isEmpty() && old.stage-1 in old.times) {
        return copy(modes=modes+(mode to old.copy(stage=old.stage-1,attempt=a,combo=0)))
    }
    if(a.puzzle!="${mode.name}-${old.stage}" || old.attempt==a) return this
    val cleared=escape && a.history.size==count
    val next=old.copy(
        stage=old.stage+if(cleared)1 else 0,
        hearts=if(mode==Mode.Survival)a.lives else 3,
        clears=old.clears+if(cleared && (mode!=Mode.Sprint || old.stage !in old.times))1 else 0,
        moves=old.moves+if(escape||invalid)1 else 0,
        errors=old.errors+if(invalid)1 else 0,
        combo=when { invalid||reset->0;escape->old.combo+1;else->old.combo },
        hints=old.hints+if(hint)1 else 0,
        bestRun=if(cleared)maxOf(old.stage,old.bestRun) else old.bestRun,
        times=if(cleared && mode==Mode.Sprint)old.times+(old.stage to minOf(a.elapsed,old.times[old.stage]?:Long.MAX_VALUE)) else old.times,
        attempt=if(cleared)null else a
    )
    val w=copy(modes=modes+(mode to next),hints=if(hint)(hints-1).coerceAtLeast(0) else hints)
    return if(cleared && mode==Mode.Sprint && a.elapsed<=timeLimit(count)/2)
        w.grant("Fast clear ${old.stage}",day,15) else w
}