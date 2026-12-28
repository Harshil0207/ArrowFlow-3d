package dev.arrowflow.data

import dev.arrowflow.domain.*
import dev.arrowflow.engine.*

// Stable order, generated from the solver scores in levels/campaign-report.tsv.
// The level identity and geometry stay intact, only Survival's play order changes.
internal object SurvivalOrder {
    private val order by lazy {
        requireNotNull(javaClass.getResourceAsStream("/arrowflow/survival.af"))
            .bufferedReader().use { it.readText() }.trim().split(',').map(String::toInt).also {
                require(it.sorted()==(1..CHAPTER_SIZE).toList())
            }
    }
    fun level(stage:Int)=order.getOrNull(stage-1) ?: stage
}

internal fun tutorialBoard() = GameBoard(10,6,1,listOf(
    Arrow(1,listOf(Cell(0,3),Cell(2,3)),Direction.RIGHT),
    Arrow(2,listOf(Cell(5,5),Cell(5,1)),Direction.UP)
))

class Campaign(private val artistic:Boolean=true,private val woven:Boolean=artistic,private val silhouettes:Boolean=woven,private val source: ()->String = {
    requireNotNull(Campaign::class.java.getResourceAsStream("/arrowflow/campaign.af"))
        .bufferedReader().use { it.readText() }
}) : LevelRepository, LevelLoader {
    override val count=Int.MAX_VALUE
    private val entries by lazy {
        val rows=source().lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split('|').also { fields -> require(fields.size==4) } }.toList()
        require(rows.map { it[0].toInt() }==(1..CHAPTER_SIZE).toList()) { "Missing, duplicate or unordered ID" }
        rows
    }
    private val cache=object: LinkedHashMap<Int,LevelDefinition>(32,.75f,true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int,LevelDefinition>?) = size>24
    }
    @Synchronized override fun find(number: Int): LevelDefinition? {
        if (number !in 1..count) return null
        return cache.getOrPut(number) {
            if (silhouettes && silhouetteLevel(number)) return@getOrPut Woven.silhouette(number)
            if (woven && number in 1..99) {
                val title=if(number%10==0) MilestoneBoards.name(number) else entries[number-1][1]
                return@getOrPut Woven.create(number,title)
            }
            if (artistic && number%10==0) return@getOrPut MilestoneBoards.create(number)
            if (number>CHAPTER_SIZE) return@getOrPut Weave.campaign(number)
            val (_,title,pitch,drawing)=entries[number-1]
            val board=if (number==1) tutorialBoard()
                else Layout.board(pitch.toInt(),drawing)
            val level=GameLevel(number,board,campaignBand(number))
            val evaluation=LevelAnalysis.evaluate(level)
            LevelDefinition("flow-$number",level,title,evaluation.solution)
        }
    }
    override fun byId(id: String): LevelDefinition? {
        val number=id.removePrefix("flow-").toIntOrNull() ?: return null
        return if (id=="flow-$number") find(number) else null
    }
    override fun load(number: Int)=find(number)?.level
}

// Kept only for resuming an attempt started before the difficulty update.
internal object LegacyLayouts {
    val layout6 by lazy { Campaign(silhouettes=false) }
    val layout5 by lazy { Campaign(woven=false) }
    private val fourthBook by lazy {
        Campaign(false) { requireNotNull(Campaign::class.java.getResourceAsStream("/arrowflow/layout4.af"))
            .bufferedReader().use { it.readText() } }
    }
    fun layout4(number:Int)=if(number%10==0) MilestoneBoards.create(number,layout4=true) else requireNotNull(fourthBook.find(number))
    private val secondBook by lazy {
        Campaign(false) { requireNotNull(Campaign::class.java.getResourceAsStream("/arrowflow/phase13.af"))
            .bufferedReader().use { it.readText() } }
    }
    fun phase13(number:Int)=if(number%10==0) MilestoneBoards.create(number,previous=true) else previous(number)
    fun previous(number:Int)=requireNotNull(secondBook.find(number))
    private val book by lazy {
        Campaign(false) { requireNotNull(Campaign::class.java.getResourceAsStream("/arrowflow/legacy.af"))
            .bufferedReader().use { it.readText() } }
    }
    fun load(number:Int,day:Long?=null,slot:Int=1):LevelDefinition = when {
        day!=null -> LegacyWeave.daily(day,challenges[slot-1])
        number>CHAPTER_SIZE -> LegacyWeave.campaign(number)
        else -> requireNotNull(book.find(number))
    }
}