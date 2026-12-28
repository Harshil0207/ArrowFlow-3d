package dev.arrowflow.engine

import dev.arrowflow.domain.*
import java.util.Random
import kotlin.math.*

/** Interpolate between authored checkpoints. Keep the densest layout zoomable. */
data class DifficultyTarget(val count:Int, val depth:Int, val starts:Int, val bends:Double) {
    companion object {
        private val anchors=listOf(
            1 to DifficultyTarget(2,2,1,0.0), 2 to DifficultyTarget(4,2,2,.5),
            3 to DifficultyTarget(4,2,2,.5), 4 to DifficultyTarget(7,4,2,1.3),
            5 to DifficultyTarget(9,5,2,1.5), 6 to DifficultyTarget(10,6,2,1.65),
            7 to DifficultyTarget(12,7,2,1.75), 8 to DifficultyTarget(13,8,2,1.85),
            9 to DifficultyTarget(14,8,2,1.95), 10 to DifficultyTarget(15,9,2,2.0),
            11 to DifficultyTarget(16,9,2,2.05), 20 to DifficultyTarget(20,11,2,2.25),
            29 to DifficultyTarget(34,19,1,3.0),
            30 to DifficultyTarget(35,19,2,3.05), 40 to DifficultyTarget(39,21,2,3.2),
            50 to DifficultyTarget(42,22,2,3.3), 60 to DifficultyTarget(45,23,2,3.4),
            70 to DifficultyTarget(47,24,3,3.5), 90 to DifficultyTarget(59,33,2,4.1),
            100 to DifficultyTarget(65,38,2,4.4), 200 to DifficultyTarget(96,61,2,5.1),
            300 to DifficultyTarget(126,86,2,5.8), 400 to DifficultyTarget(150,108,1,6.3),
            600 to DifficultyTarget(180,138,1,6.8)
        )
        fun campaign(number:Int):DifficultyTarget {
            require(number>0)
            val i=anchors.indexOfFirst { it.first>=number }
            if(i<0) return anchors.last().second
            val (end,b)=anchors[i]
            if(end==number) return b
            val (start,a)=anchors[i-1]
            val t=(number-start).toDouble()/(end-start)
            fun mix(x:Int,y:Int)=(x+(y-x)*t).roundToInt()
            return DifficultyTarget(mix(a.count,b.count),mix(a.depth,b.depth),mix(a.starts,b.starts),
                a.bends+(b.bends-a.bends)*t)
        }
        fun daily(goal:DailyGoal)=DifficultyTarget(goal.arrows,
            (goal.arrows*(.34+.028*goal.slot)).roundToInt(),when(goal.slot){ in 1..3->3; in 4..7->2; else->1 },
            1.35+.36*(goal.slot-1))
    }
}

object Weave {
    fun campaign(number:Int):LevelDefinition {
        val chapter=chapterOf(number)
        val target=DifficultyTarget.campaign(number)
        val width=sqrt(target.count*.72).roundToInt()
        val seed=number*1000003L
        val diagram=diagram(seed,width,target)
        return build(number,seed,diagram,Difficulty.MASTER,"flow-$number",
            "${chapterName(chapter)} · ${number-chapterStart(chapter)+1}",target)
    }

    fun daily(day:Long,goal:DailyGoal):LevelDefinition {
        val target=DifficultyTarget.daily(goal)
        val seed=day*31+goal.slot
        return build(100+goal.slot,seed,diagram(seed,goal.width,target),goal.difficulty,
            "daily-$day-${goal.slot}","Challenge ${goal.slot}",target)
    }

    private fun build(number:Int,seed:Long,diagram:String,band:Difficulty,id:String,title:String,
                      target:DifficultyTarget):LevelDefinition {
        val level=GameLevel(number,Layout.board(5,diagram),band)
        val result=LevelAnalysis.evaluate(level)
        val r=result.rating
        check(r.count==target.count && r.choices==target.starts && r.depth==target.depth)
        return LevelDefinition(id,level,title,result.solution,seed=seed)
    }

    // Each tile points through earlier tiles only. Try different row directions and
    // column joins in tile space, then validate the winning geometry with the solver.
    internal fun diagram(seed:Long,width:Int,target:DifficultyTarget):String {
        val rng=Random(seed xor (seed shl 21) xor (seed ushr 13))
        val n=target.count
        val h=(n+width-1)/width
        require(target.starts<=width && n>=width)
        val dirs=IntArray(width*h)
        val column=IntArray(width)
        var best=Int.MAX_VALUE
        var winner=IntArray(0)
        val mirror=rng.nextBoolean()
        val flip=rng.nextBoolean()
        // Budget the exact number of horizontal links beyond the mandatory
        // vertical join per row. A join at the previous deepest endpoint
        // increases peak depth by one. Other verticals cannot exceed that.
        val extra=target.depth-(width-target.starts+h)
        val slots=n-width-h+1
        require(extra in 0..slots)
        for(trial in 0..39) {
            val exact=trial>=32
            var links=extra
            var free=slots
            column.fill(0)
            dirs.fill(-1)
            var peak=0
            var edges=0
            var reverse=mirror
            val verticalChance=rng.nextDouble()*.48
            for(row in 0 until h) {
                val size=min(width,n-row*width)
                // Occasionally meet in the middle from opposite edges. Each branch
                // only sees its own previously placed tiles on its horizontal ray.
                val split=when {
                    exact || size<3 -> size
                    row==0 && target.starts>1 -> 1+rng.nextInt(size-1)
                    row>0 && rng.nextDouble()<.32 -> 1+rng.nextInt(size-1)
                    else -> size
                }
                val quota=if(!exact || row==0) 0 else {
                    val capacity=size-1
                    val low=max(0,links-(free-capacity))
                    val high=min(capacity,links)
                    val take=low+rng.nextInt(high-low+1)
                    links-=take
                    free-=capacity
                    take
                }
                var horizontal=quota
                var across=0
                for(j in 0 until size) {
                    val second=j>=split
                    val offset=if(second) size-1-(j-split) else j
                    val x=if(reverse) width-1-offset else offset
                    val lane=if(second) j-split else j
                    if(lane==0) across=0
                    val index=row*width+x
                    val vertical=if(row==0) {
                        val firstStarts=if(split==size) target.starts else min(split,target.starts-1)
                        lane < (if(second) target.starts-firstStarts else firstStarts)
                    } else if(exact) {
                        // Finish the row at peak depth for the next join.
                        val extend=j>0 && horizontal>0 && (j==size-1 ||
                            (horizontal>1 && rng.nextInt(size-j-1)<horizontal-1))
                        if(extend) horizontal--
                        !extend
                    } else lane==0 || rng.nextDouble()<verticalChance
                    val d=if(vertical) column[x]+1 else across+1
                    dirs[index]=if(vertical) 3 else if(reverse xor second) 0 else 2
                    edges+=if(vertical) row else lane
                    column[x]=max(column[x],d)
                    across=max(across,d)
                    peak=max(peak,d)
                }
                if (if(exact) row==0 || quota>0 else rng.nextDouble()<.78) reverse=!reverse
            }
            // Prefer closely matched critical paths and well-connected lanes.
            val cost=abs(peak-target.depth)*10000-edges
            if(peak==target.depth && cost<best) {
                best=cost
                winner=dirs.copyOf()
            }
        }
        check(winner.isNotEmpty()) { "No exact layout for $seed $target" }
        return decorate(winner,width,target,rng,flip,mirror)
    }

    internal fun decorate(winner:IntArray,width:Int,target:DifficultyTarget,rng:Random,
                          flip:Boolean=false,mirror:Boolean?=null):String {
        val h=winner.size/width
        val n=target.count
        // Each string lists rotations in right, down, left, up order.
        val motifs=listOf("rdlu","RDLU","eswn","abcf",">v<^","ghij","ABCF","GHIQ")
        val turns=intArrayOf(0,1,2,3,4,5,6,8)
        val indices=winner.indices.filter { winner[it]>=0 }.toMutableList()
        java.util.Collections.shuffle(indices,rng)
        val output=CharArray(width*h){'.'}
        var remaining=(n*target.bends).roundToInt()
        for((k,index) in indices.withIndex()) {
            val mean=remaining.toDouble()/(n-k)
            val goal=if(k==n-1) mean else mean+rng.nextDouble()*2.6-1.3
            val motif=turns.indices.minBy { abs(turns[it]-goal) }
            remaining-=turns[motif]
            val row=index/width
            val dest=if(flip) (h-1-row)*width+index%width else index
            val direction=when {
                mirror!=null && row==0 && index%width==(if(mirror) width-1 else 0) && rng.nextBoolean() -> if(mirror) 0 else 2
                flip && winner[index]==3 -> 1
                else -> winner[index]
            }
            val set=when {
                motif==2 && rng.nextBoolean() -> "ESWN"
                motif==4 && rng.nextBoolean() -> "6248"
                else -> motifs[motif]
            }
            output[dest]=set[direction]
        }
        return output.concatToString().chunked(width).joinToString("/")
    }
}