package dev.arrowflow.engine

import dev.arrowflow.domain.*
import java.util.Random

/** Sparse direction maps are authored offline. Each digit is one real arrow
 * tile in right/down/left/up order. Dots stay vacant, including during play. */
internal object MilestoneBoards {
    private val maps by lazy {
        requireNotNull(javaClass.getResourceAsStream("/arrowflow/milestones.af"))
            .bufferedReader().useLines { lines ->
                lines.filter { it.isNotBlank() }.associate { line ->
                    val (number,name,mask)=line.split('|')
                    number.toInt() to (name to mask.split('/'))
                }
            }
    }

    fun name(number:Int)=maps.getValue(number).first

    fun create(number:Int,previous:Boolean=false, layout4:Boolean=false):LevelDefinition {
        val key=if(number<=600) number else 600+(number/10)%10*10
        val (name,original)=maps.getValue(key)
        val rows=when {
            previous && number==10 -> ".1..2./122210/.1222./..33..".split('/')
            previous && number==20 -> "..01../.0013./121120/.0113./..12../..1...".split('/')
            (previous || layout4) && number==30 -> "...3.../..122../..132../..132../.11311./3222222/...1.../...2...".split('/')
            (previous || layout4) && number==40 -> "22....10/331..013/.300001./..1332../..1331../.32..22./..2..2..".split('/')
            (previous || layout4) && number==50 -> "...01../.12013./..001../.00003./2113132/..031../.00001./.00301./...3...".split('/')
            (previous || layout4) && number==60 -> "2......1/00....01/12.20.31/13233131/22232222/.300303./.323003./...00...".split('/')
            else -> original
        }
        val target=when {
            previous && number==10 -> DifficultyTarget(14,5,3,1.36)
            previous && number==20 -> DifficultyTarget(19,8,4,1.9)
            previous || layout4 -> when(number) {
                30 -> DifficultyTarget(24,11,3,2.23)
                40 -> DifficultyTarget(30,14,3,2.566666666666667)
                50 -> DifficultyTarget(36,17,3,2.9)
                60 -> DifficultyTarget(42,21,3,3.2)
                else -> DifficultyTarget.campaign(number)
            }
            else -> DifficultyTarget.campaign(number)
        }
        val width=rows.first().length
        check(rows.all { it.length==width })
        val directions=rows.joinToString("").map { if(it=='.') -1 else it.digitToInt(4) }.toIntArray()
        check(directions.count { it>=0 }==target.count)
        val seed=number*1000003L
        val layout=Weave.decorate(directions,width,target,Random(seed))
        val level=GameLevel(number,Layout.board(5,layout),if(number<=CHAPTER_SIZE) campaignBand(number) else Difficulty.MASTER)
        val result=LevelAnalysis.evaluate(level)
        with(result.rating) {
            check(count==target.count && depth==target.depth && choices==target.starts)
        }
        return LevelDefinition("flow-$number",level,name,result.solution,seed=seed)
    }
}