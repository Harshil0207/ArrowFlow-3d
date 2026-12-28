package dev.arrowflow.engine

import dev.arrowflow.domain.*
import java.util.Random

/** Peel a row or column from a free edge. Every exit crosses only earlier
 * tiles. Prefer long dependency chains while varying which edge opens. */
internal object LegacyWeave {
    fun campaign(number:Int):LevelDefinition {
        val chapter=chapterOf(number)
        val tier=(number-chapterStart(chapter))/25
        val step=((chapter-2)*4+tier).coerceAtMost(8)
        val width=if(step<3) 6 else if(step<7) 7 else 8
        val height=when(step) { 0->9; 1->10; 2->11; 3->10; 4->11; 5->12; 6->13; 7->12; else->13 }
        val seed=number*1000003L
        return build(number,seed,width,height,Difficulty.MASTER,"flow-$number",
            "${chapterName(chapter)} · ${number-chapterStart(chapter)+1}",minOf(15,step+4+(chapter-4).coerceAtLeast(0)))
    }

    fun daily(day:Long,goal:DailyGoal):LevelDefinition = build(100+goal.slot,
        day*31+goal.slot,goal.width,goal.height,goal.difficulty,"daily-$day-${goal.slot}",
        "Challenge ${goal.slot}",goal.slot/2)

    private fun build(number:Int,seed:Long,w:Int,h:Int,band:Difficulty,id:String,title:String,tier:Int):LevelDefinition {
        val rng=Random(seed)
        val dx=intArrayOf(1,0,-1,0)
        val dy=intArrayOf(0,1,0,-1)
        val motifs=when {
            tier<2 -> listOf("rdlu","RDLU","ESWN","eswn")
            tier<4 -> listOf("RDLU","eswn","ESWN","abcf",">v<^")
            else -> listOf("abcf",">v<^","6248","ABCF","ESWN","ABCF")
        }
        val size=w*h
        val minimum=size*(35+tier*3)/100
        repeat(5) { attempt ->
            val depth=IntArray(size)
            val glyphs=CharArray(size)
            for (turn in 0 until size) {
                var chosen=-1
                var heading=0
                var best=-1.0
                var span=0
                if (attempt==4) {
                    // A mirrored serpentine always has a legal next exit.
                    val reverse=seed and 1L!=0L
                    val up=seed and 2L!=0L
                    val y=if(up) h-1-turn/w else turn/w
                    val right=(turn/w%2==1) xor reverse
                    chosen=y*w+if(right) w-1-turn%w else turn%w
                    heading=if(turn%w==0) (if(up) 1 else 3) else if(right) 0 else 2
                } else for (i in depth.indices) if(depth[i]==0) for (d in 0..3) {
                    var x=i%w+dx[d]
                    var y=i/w+dy[d]
                    var prior=0
                    while(x in 0 until w && y in 0 until h) {
                        val k=depth[y*w+x]
                        if(k==0) { prior=-1; break }
                        prior=maxOf(prior,k)
                        x+=dx[d]
                        y+=dy[d]
                    }
                    if(prior<0) continue
                    val score=prior+rng.nextDouble()*(3.7-tier.coerceAtMost(12)*.16)
                    if(score>best) {
                        best=score
                        chosen=i
                        heading=d
                        span=prior+1
                    }
                }
                depth[chosen]=span
                glyphs[chosen]=motifs[rng.nextInt(motifs.size)][heading]
            }
            val board=Layout.board(5,glyphs.concatToString().chunked(w).joinToString("/"))
            val level=GameLevel(number,board,band)
            val result=LevelAnalysis.evaluate(level,LevelRules(depth=1..size,minBlocked=0))
            if(result.rating.depth>=minimum && result.rating.choices<=4)
                return LevelDefinition(id,level,title,result.solution,seed=seed)
        }
        error("Invalid path motif")
    }
}
