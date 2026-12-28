package dev.arrowflow.engine

import dev.arrowflow.domain.*

/** Full-grid paths authored offline by tools/weave.cjs. Decode only the requested level. */
internal object Woven {
    private val records by lazy {
        requireNotNull(javaClass.getResourceAsStream("/arrowflow/woven.af"))
            .bufferedReader().useLines { lines -> lines.associateBy { it.substringBefore('|').toInt() } }
    }

    private val silhouettes by lazy {
        requireNotNull(javaClass.getResourceAsStream("/arrowflow/silhouettes.af"))
            .bufferedReader().useLines { lines -> lines.associateBy { it.split('|',limit=4)[2].toInt() } }
    }

    fun matches(level:GameLevel):Boolean {
        if(level.number in 1..99)
            return level.board.arrows.size == records.getValue(level.number).count { it=='|' }-4
        // Full-grid routes are stored at double pitch. Older tile boards can share a count.
        return silhouetteLevel(level.number) &&
            level.board.arrows.all { a -> a.path.all { it.x%2==0 && it.y%2==0 } }
    }

    fun mask(n:Int)=silhouettes.getValue(n).substringAfter('|').substringBefore('|').split('/')

    fun silhouette(n:Int):LevelDefinition {
        val row=silhouettes.getValue(n)
        return decode(n,row.substringBefore('|'),row.substringAfter('|').substringAfter('|'))
    }

    fun create(n:Int,title:String)=decode(n,title,records.getValue(n))

    private fun decode(n:Int,title:String,row:String):LevelDefinition {
        val fields=row.split('|')
        check(fields[0].toInt()==n)
        val arrows=fields.drop(5).mapIndexed { index, route ->
            val path=route.split(';').map { Cell(2*it.substringBefore(',').toInt(),2*it.substringAfter(',').toInt()) }
            Arrow(index+1,path,requireNotNull(directionOf(path[path.lastIndex-1],path.last())))
        }
        // Leave a full cell between neighboring tips. The engine uses closed half-cell head bounds.
        val board=GameBoard(2*fields[1].toInt()-1,2*fields[2].toInt()-1,1,arrows)
        val level=GameLevel(n,board,if(n<=100) campaignBand(n) else Difficulty.MASTER)
        val result=LevelAnalysis.evaluate(level)
        check(result.rating.depth==fields[3].toInt() && result.rating.choices==fields[4].toInt())
        return LevelDefinition("flow-$n",level,title,result.solution)
    }
}