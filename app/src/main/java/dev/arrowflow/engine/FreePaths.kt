package dev.arrowflow.engine

import dev.arrowflow.domain.*
import java.util.Random
import kotlin.math.abs

/** Different routes, identical exit dependencies. Coordinates are integer grid points. */
object FreePaths {
    private fun route(vararg xy:Int)=xy.toList().chunked(2).map { Cell(it[0],it[1]) }
    private fun outline(piece:Piece,seed:Long):List<Cell> = when(piece) {
        Piece.Heart -> route(5,-1,5,-3,4,-3,4,-4,1,-4,1,-3,0,-3,0,-2,-1,-2,-1,-4,-4,-4,-4,-3,-5,-3,-5,0,-4,0,-4,1,-3,1,-3,2,-2,2,-2,3,-1,3,-1,4,0,4,0,5,1,5,1,3,2,3,2,2,3,2,3,1,4,1,4,0,6,0)
        Piece.Star -> route(4,-1,5,-1,5,-2,2,-2,2,-3,1,-3,1,-5,0,-5,0,-3,-1,-3,-1,-2,-5,-2,-5,-1,-4,-1,-4,0,-3,0,-3,1,-2,1,-2,3,-3,3,-3,5,-2,5,-2,4,-1,4,-1,3,1,3,1,4,2,4,2,5,4,5,4,3,3,3,3,1,4,1,4,0,6,0)
        Piece.Diamond -> route(4,-1,4,-2,3,-2,3,-3,2,-3,2,-4,1,-4,1,-5,-1,-5,-1,-4,-2,-4,-2,-3,-3,-3,-3,-2,-4,-2,-4,-1,-5,-1,-5,1,-4,1,-4,2,-3,2,-3,3,-2,3,-2,4,-1,4,-1,5,1,5,1,4,2,4,2,3,3,3,3,2,4,2,4,0,6,0)
        Piece.Circle -> route(5,-2,5,-3,3,-3,3,-5,-3,-5,-3,-3,-5,-3,-5,3,-3,3,-3,5,3,5,3,3,5,3,5,0,6,0)
        Piece.Bolt -> route(3,-5,0,-5,0,-3,-2,-3,-2,-1,-4,-1,-4,1,0,1,0,3,-2,3,-2,5,1,5,1,3,3,3,3,0,6,0)
        Piece.Curve -> route(-5,3,-5,-3,-1,-3,-1,3,3,3,3,0,6,0)
        Piece.Comet -> route(-5,-5,1,-5,1,-3,4,-3,4,-1,2,-1,2,1,-3,1,-3,3,4,3,4,0,6,0)
        Piece.Spiral -> route(0,0,0,-1,-2,-1,-2,1,2,1,2,-3,-4,-3,-4,3,4,3,4,0,6,0)
        Piece.Zigzag -> route(-5,4,-5,-4,-3,-4,-3,4,-1,4,-1,-4,1,-4,1,4,3,4,3,0,6,0)
        Piece.Art -> {
            val random=Random(seed)
            buildList {
                var y=2+random.nextInt(4)
                for(x in -5..3 step 2) {
                    add(Cell(x,y))
                    y=if(x==3) 0 else (if(y>0) -1 else 1)*(1+random.nextInt(5))
                    add(Cell(x,y))
                }
                add(Cell(6,0))
            }
        }
        Piece.Classic -> route(-5,3,-2,3,-2,-4,2,-4,2,0,6,0)
    }

    fun preview(piece:Piece)=GameBoard(13,13,1,listOf(Arrow(1,
        outline(piece,107).map { Cell(it.x+6,it.y+6) },Direction.RIGHT)))

    private fun Direction.vector()=when(this) {
        Direction.UP -> Cell(0,-1)
        Direction.DOWN -> Cell(0,1)
        Direction.LEFT -> Cell(-1,0)
        Direction.RIGHT -> Cell(1,0)
        else -> error("Planar arrows only")
    }

    // Compact classic layout. Keep IDs and exit directions so saved moves replay.
    private fun fork(board:GameBoard):GameBoard {
        val paths=listOf(
            route(4,1,2,1,2,0),
            route(9,2,10,2,10,0),
            route(0,4,2,4,2,2),
            route(7,3,7,4,4,4),
            route(1,5,1,6,4,6),
            route(5,5,6,5,6,6),
            route(11,4,11,5,8,5,8,6),
            route(3,7,3,8,2,8),
            route(6,8,4,8),
            route(10,7,10,8,7,8),
            route(4,9,4,10,5,10),
            route(6,12,6,10,7,10),
            route(8,9,8,10,9,10)
        )
        // Half-steps give neighbouring heads clearance in the collision model.
        return GameBoard(25,25,1,board.arrows.mapIndexed { i,a ->
            a.copy(path=paths[i].map { Cell(it.x*2,it.y*2) })
        })
    }
    /** Reflect individual Classic tails about their exit lanes. Each path
     * stays in its own tile and keeps the tip used by the controller. */
    fun campaign(level:GameLevel):GameBoard {
        if(level.number%10==0 || Woven.matches(level)) return level.board
        if(level.number<11) return design(level,Piece.Classic)
        val random=Random(level.number*73856093L)
        val board=level.board
        val reflected=board.copy(arrows=board.arrows.map { arrow ->
            if(!random.nextBoolean()) return@map arrow
            val tip=arrow.path.last()
            val vertical=arrow.direction==Direction.UP || arrow.direction==Direction.DOWN
            arrow.copy(path=arrow.path.map { p ->
                if(vertical) p.copy(x=2*tip.x-p.x) else p.copy(y=2*tip.y-p.y)
            })
        })
        val budget=when(level.difficulty) {
            Difficulty.EASY -> 2
            Difficulty.NORMAL -> 4
            Difficulty.INTERMEDIATE -> 7
            else -> 10
        }
        val candidate=weave(reflected,level.number,budget)
        val inspected=ArrowEngine.inspect(level.copy(board=candidate))
        return if(inspected.issues.isEmpty() &&
            inspected.graph.blockers==ArrowEngine.dependencies(board).blockers) candidate else board
    }
    fun design(level:GameLevel,piece:Piece):GameBoard {
        val board=level.board
        if(board.depth!=1 || Woven.matches(level)) return board
        val graph=ArrowEngine.dependencies(board).blockers
        val result=if(piece==Piece.Classic) {
            if(level.number==1) return board
            if(level.number==8 && board.arrows.size==13 && board.width==15 && board.height==25)
                fork(board)
            else weave(board,level.number,when(level.difficulty) {
                Difficulty.BEGINNER, Difficulty.EASY -> 2
                else -> 14
            })
        } else {
            val tutorial=level.number==1
            val pitch=if(tutorial) 5 else (5..9).first { p ->
                board.arrows.all { a ->
                    val t=a.path.last()
                    val v=a.direction.vector()
                    (t.x-2*v.x-2)%p==0 && (t.y-2*v.y-2)%p==0
                }
            }
            val arrows=board.arrows.map { a ->
                val t=a.path.last()
                val v=a.direction.vector()
                val x=if(tutorial) a.id-1 else (t.x-2*v.x-2)/pitch
                val y=if(tutorial) 0 else (t.y-2*v.y-2)/pitch
                // Hand-authored bridges also occupy the previous tile. Stretch
                // the back half so perpendicular rays still meet that arrow.
                val bridge=a.path.any { (t.x-it.x)*v.x+(t.y-it.y)*v.y>4 } && !tutorial
                val path=outline(piece,level.number*10007L+a.id).map {
                    val along=if(bridge && it.x<0) it.x*3-3 else it.x
                    Cell(x*13+6+v.x*along-v.y*it.y,y*13+6+v.y*along+abs(v.x)*it.y)
                }
                a.copy(path=path)
            }
            GameBoard(if(tutorial) 26 else ((board.width-5)/pitch+1)*13,
                if(tutorial) 13 else ((board.height-5)/pitch+1)*13,1,arrows)
        }
        val evaluation=LevelAnalysis.evaluate(level.copy(board=result))
        return if(evaluation.graph.blockers==graph) result else board
    }

    // Thread tails through unused cells, never adding a new blocker to a ray.
    private fun weave(board:GameBoard,number:Int,extensions:Int):GameBoard {
        val rng=Random(number.toLong())
        val reserved=mutableSetOf<Cell>()
        for(a in board.arrows) {
            for((p,q) in a.path.zipWithNext()) {
                val dx=q.x.compareTo(p.x)
                val dy=q.y.compareTo(p.y)
                for(k in 0..abs(q.x-p.x)+abs(q.y-p.y)) reserved.add(Cell(p.x+k*dx,p.y+k*dy))
            }
            val v=a.direction.vector()
            var p=a.path.last()
            while(board.contains(p)) {
                reserved.add(p)
                p=Cell(p.x+v.x,p.y+v.y)
            }
        }
        val paths=board.arrows.associate { it.id to it.path.toMutableList() }
        val directions=listOf(Cell(1,0),Cell(0,1),Cell(-1,0),Cell(0,-1))
        repeat(extensions) {
            for(path in paths.values) {
                val a=path[0]
                val b=path[1]
                val options=directions.map { Cell(a.x+it.x,a.y+it.y) }.filter { p ->
                    board.contains(p) && p !in reserved
                }
                if(options.isEmpty()) continue
                val straight=options.firstOrNull { (it.x==a.x && a.x==b.x)||(it.y==a.y && a.y==b.y) }
                val p=if(straight!=null && rng.nextBoolean()) straight else options[rng.nextInt(options.size)]
                reserved.add(p)
                if(p==straight) path[0]=p else path.add(0,p)
            }
        }
        return board.copy(arrows=board.arrows.map { it.copy(path=paths.getValue(it.id)) })
    }
}
