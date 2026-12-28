package dev.arrowflow.domain

const val LEVEL_LIVES = 3

fun silhouetteLevel(number:Int) = number in 15..295 && number%10==5

fun campaignLayout(number:Int) = when {
    silhouetteLevel(number) -> 8
    number in 1..3 -> 7
    else -> 6
}

data class ClearedPath(val id:Int, val design:Piece)

/** A checkpoint is scoped to one campaign ID or dated challenge slot.
 * Only presented moves enter the ordered history. A blocked tap is final immediately. */
data class Attempt(
    val puzzle:String,
    val result:Record,
    val history:List<ClearedPath>,
    val hint:Int?,
    val paused:Boolean,
    val design:Piece,
    val layoutVersion:Int=campaignLayout(puzzle.removePrefix("flow-").toIntOrNull() ?: 0),
    val halfwaySeen:Boolean=false,
    val lives:Int=LEVEL_LIVES-result.mistakes,val erased:Set<Int> = emptySet(),
    val elapsed:Long=0,val bonus:Long=0,val chain:Int=0,val shield:Boolean=false,val advanced:Boolean=false
) {

    init {
        require(layoutVersion in 1..8)
        require(puzzle.matches(Regex("[A-Za-z0-9_-]{1,96}")))
        require(lives in 0..LEVEL_LIVES && elapsed>=0 && bonus>=0 && chain>=0)
        require(erased.all { id->history.any { it.id==id } })
        require(history.distinctBy { it.id }.size==history.size)
    }

    fun encode()=listOf(puzzle,result.mistakes,result.hints,result.undos,hint ?: "",
        paused,design.name,history.joinToString(",") { "${it.id}:${it.design.name}" },layoutVersion,halfwaySeen,lives,erased.joinToString(","),elapsed,bonus,chain,shield,advanced).joinToString("|")

    companion object {
        fun decode(value:String):Attempt {
            val f=value.split('|')
            require(f.size in 8..10 || f.size in 16..17)
            val history=if(f[7].isEmpty()) emptyList() else f[7].split(',').map {
                ClearedPath(it.substringBefore(':').toInt(),Piece.Classic)
            }
            return Attempt(f[0],Record(f[1].toInt(),f[2].toInt(),f[3].toInt()),history,
                f[4].takeIf(String::isNotEmpty)?.toInt(),f[5].toBooleanStrict(),Piece.Classic,f.getOrNull(8)?.toInt() ?: 1,
                f.getOrNull(9)?.toBooleanStrict() ?: false,
                f.getOrNull(10)?.toInt() ?: LEVEL_LIVES-f[1].toInt(),
                f.getOrNull(11).orEmpty().split(",").filter(String::isNotEmpty).map(String::toInt).toSet(),
                f.getOrNull(12)?.toLong() ?: 0,f.getOrNull(13)?.toLong() ?: 0,
                f.getOrNull(14)?.toInt() ?: 0,f.getOrNull(15)?.toBooleanStrict() ?: false,f.getOrNull(16)?.toBooleanStrict() ?: false)
        }
    }
}
