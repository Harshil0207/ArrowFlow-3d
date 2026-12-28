package dev.arrowflow.domain

import java.time.LocalDate
import dev.arrowflow.engine.Weave

data class RewardRules(
    val startingHints: Int = 3,
    val adHints: Int = 1,

    val calendar:List<Gift> = week,
    val clearCoins: Int = 20, val dailyCoins: Int = 40, val dailyHints: Int = 1,
    val milestoneCoins: Int = 15, val twoStarLimit: Int = 1
) {
    init {
        require(startingHints >= 0 && adHints > 0)
        require(calendar.size==7 && minOf(clearCoins,dailyCoins,dailyHints,milestoneCoins,twoStarLimit) >= 0)
    }
    fun stars(record: Record) = when (record.mistakes.toLong() + record.hints) {
        0L -> 3
        in 1L..twoStarLimit.toLong() -> 2
        else -> 1
    }
}

val rules = RewardRules()
fun utcDay(millis: Long) = Math.floorDiv(millis, 86_400_000L)
fun today() = utcDay(System.currentTimeMillis())

object DailyPuzzle {
    fun create(day: Long, slot:Int=1) = Weave.daily(day,challenges[slot-1])
}

data class Award(val key: String, val day: Long, val coins: Int, val hints: Int = 0,val extra:String?=null)

data class Wallet(
    val hints: Int = rules.startingHints,
    val lastLogin: Long = Long.MIN_VALUE, val streak: Int = 0,
    val escapes: Long = 0, val errors: Long = 0, val used: Long = 0,
    val run: Int = 0, val longest: Int = 0, val playedMs: Long = 0,
    val ledger: List<Award> = emptyList(), val ratings: Map<Int,Int> = emptyMap(),
    val dailyBest: Map<Long,Record> = emptyMap(),
    val challengeBest: Map<String,Record> = emptyMap(),
    val piece: Piece = Piece.Classic,
    val attempt: Attempt? = null,
    val shields:Int=0,val erasers:Int=0,val revives:Int=0,
    val modes:Map<Mode,ModeStats> = emptyMap(),val eventSaves:Map<String,Attempt> = emptyMap()
) {
    fun best(day:Long,goal:DailyGoal)=if(goal.slot==1) dailyBest[day] else challengeBest[goal.key(day)]
    fun choose(shape:Piece)=if(ratings.size>=shape.clears) copy(piece=shape) else this
    val balance get() = ledger.sumOf { it.coins.toLong() }
    fun has(key: String) = ledger.any { it.key == key }
    fun invalid() = copy(errors=errors+1,run=0)
    fun spendHint() = if (hints == 0) this else copy(hints = hints - 1, used = used + 1)
    internal fun grant(key: String, day: Long, coins: Int, extra: Int = 0, item:String?=null) =
        if (has(key)) this else copy(hints = hints + extra, ledger = ledger + Award(key, day, coins, extra,item))

    fun nextStreak(day: Long) = when {
        day <= lastLogin -> streak
        day == lastLogin + 1 -> streak + 1
        else -> 1
    }
    fun login(day: Long, policy: RewardRules = rules): Wallet {
        if (day <= lastLogin) return this
        val days = nextStreak(day)
        val gift=policy.calendar[(days-1)%7]
        return copy(lastLogin=day,streak=days,shields=shields+gift.shields,erasers=erasers+gift.erasers)
            .grant("Login $day",day,gift.coins,gift.hints,when { gift.shields>0->"1 shield";gift.erasers>0->"1 eraser";else->null })
    }
    fun success(day: Long, policy: RewardRules = rules): Wallet {
        val next = copy(escapes = escapes + 1, run = run + 1, longest = maxOf(longest,run + 1))
        return if (next.run == 10) next.grant("Ten in a row", day, 10) else next
    }
    fun finish(level: Int, result: Record, day: Long, daily: Boolean, policy: RewardRules = rules): Wallet {
        if (daily) {
            require(level in 101..110)
            val goal=challenges[level-101]
            if(!goal.met(result)) return this
            val previous = best(day,goal)
            val best = if (previous == null || result < previous) result else previous
            val key=goal.key(day)
            val next=if(goal.slot==1) copy(dailyBest=dailyBest+(day to best))
                else copy(challengeBest=challengeBest+(key to best))
            return next.grant(key,day,goal.coins(policy),policy.dailyHints)
        }
        require(level>0)
        val stars = policy.stars(result)
        var next = copy(ratings = ratings + (level to maxOf(ratings[level] ?: 0,stars)))
            .grant("Level $level",day,policy.clearCoins)
        if(stars==3) {
            next=next.grant("Three stars $level",day,15)
            if(result.undos==0) next=next.grant("Flawless $level",day,10)
        }
        if(silhouetteLevel(level) || level%10==0 || level==6) next=next.grant("Silhouette $level",day,25)
        if(level%CHAPTER_SIZE==0 && (level-CHAPTER_SIZE+1..level).all { it in next.ratings })
            next=next.grant("Chapter ${chapterOf(level)}",day,200)
        for ((title, met) in milestones(next.ratings)) {
            if (met) next = next.grant(title,day,policy.milestoneCoins)
        }
        return next
    }

    internal fun creditAd(receipt: String, day: Long, policy: RewardRules = rules): Wallet {
        require(receipt.isNotBlank())
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(receipt.toByteArray())
        val id = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
        return grant("Ad $id", day, 0, policy.adHints)
    }
}

class CollectAdReward(private val repository: ProgressionRepository, private val provider: RewardedAd?) {
    suspend operator fun invoke() {
        if (provider?.available != true) return
        val receipt = provider.show()?.takeIf { it.isNotBlank() } ?: return
        val day = today()
        repository.update { it.creditAd(receipt, day) }
    }
}

fun milestones(scores: Map<Int,Int>) = linkedMapOf(
    "First clear" to scores.isNotEmpty(), "Ten levels" to (scores.size >= 10),
    "Perfect puzzle" to (3 in scores.values), "Hard puzzle" to scores.keys.any { it >= 51 },
    "Full book" to (scores.size >= CHAPTER_SIZE)
)

interface ProgressionRepository : CampaignProgressRepository {
    val rewards: kotlinx.coroutines.flow.Flow<Wallet>
    suspend fun update(change: (Wallet)->Wallet)
    suspend fun finish(number: Int, record: Record, day: Long, daily: Boolean)
}

interface RewardedAd {
    val available: Boolean
    suspend fun show(): String? // Unique verified receipt, null on dismissal. No provider required.
}
