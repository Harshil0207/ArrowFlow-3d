package dev.arrowflow.domain

const val CHAPTER_SIZE = 100
fun chapterOf(level:Int) = (level-1)/CHAPTER_SIZE+1
fun chapterStart(chapter:Int) = (chapter-1)*CHAPTER_SIZE+1
fun chapterName(chapter:Int):String {
    val names=listOf("Porcelain","Blue tide","Violet peak","Solar flare","Jade garden","Coral reef")
    val cycle=(chapter-1)/names.size
    return names[(chapter-1)%names.size]+if(cycle==0) "" else " · ${cycle+1}"
}

enum class Piece(val clears:Int) {
    Classic(0), Heart(0), Diamond(1), Circle(3), Bolt(5), Curve(8), Star(12), Comet(20),
    Spiral(0), Zigzag(0), Art(0)
}

data class DailyGoal(val slot:Int, val width:Int, val height:Int, val difficulty:Difficulty,
                     val mistakes:Int?=null, val hints:Int?=null, val undos:Int?=null) {
    val arrows get()=width*height
    val objective get()=listOfNotNull("Clear $arrows arrows",
        mistakes?.let { when(it){0 -> "no errors"; 1 -> "≤ 1 error"; else -> "≤ $it errors"} },
        hints?.let { when(it){0 -> "no hints"; 1 -> "≤ 1 hint"; else -> "≤ $it hints"} },
        undos?.let { "no undo" }).joinToString(" · ")
    fun met(r:Record)=r.mistakes <= (mistakes ?: Int.MAX_VALUE) &&
        r.hints <= (hints ?: Int.MAX_VALUE) && r.undos <= (undos ?: Int.MAX_VALUE)
    fun coins(policy:RewardRules=rules)=policy.dailyCoins+5*(slot-1)
    fun key(day:Long)=if(slot==1) "Daily $day" else "Daily $day/$slot"
}

val challenges=listOf(
    DailyGoal(1,3,4,Difficulty.EASY),
    DailyGoal(2,3,5,Difficulty.EASY,mistakes=2),
    DailyGoal(3,4,4,Difficulty.NORMAL,hints=2),
    DailyGoal(4,4,5,Difficulty.NORMAL,mistakes=1),
    DailyGoal(5,4,6,Difficulty.INTERMEDIATE,hints=1),
    DailyGoal(6,5,5,Difficulty.INTERMEDIATE,undos=0),
    DailyGoal(7,5,6,Difficulty.HARD,mistakes=0),
    DailyGoal(8,5,7,Difficulty.HARD,hints=0),
    DailyGoal(9,5,8,Difficulty.EXPERT,mistakes=0,hints=1),
    DailyGoal(10,6,8,Difficulty.EXPERT,mistakes=0,hints=0,undos=0)
)
