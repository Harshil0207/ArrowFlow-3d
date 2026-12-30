package dev.arrowflow.domain

enum class AdBonus(val description:String) {
    Revive("1 heart"), Hint("1 hint")
}

fun Wallet.adAvailable(bonus:AdBonus,day:Long):Boolean =
    ledger.none { it.day>day } && ledger.count { it.day==day && it.key.startsWith("Video $bonus ") } < 5

// Serialize in the same DataStore edit as the inventory change.
fun Wallet.earnVideo(bonus:AdBonus,id:String,day:Long):Wallet {
    require(id.matches(Regex("[a-zA-Z0-9-]{1,64}")))
    if(AdBonus.entries.any { has("Video $it $id") }) return this
    val key="Video $bonus $id"
    return when(bonus) {
        AdBonus.Revive -> grant(key,day,0,item="1 revive").copy(revives=revives+1)
        AdBonus.Hint -> grant(key,day,0,1)
    }
}

class VideoTicket(val bonus:AdBonus,val id:String=java.util.UUID.randomUUID().toString()) {
    var earned=false
        private set
    var closed=false
        private set
    fun reward(send:(AdBonus,String)->Unit) {
        if(closed || earned) return
        earned=true
        send(bonus,id)
    }
    fun close(){ closed=true }
}