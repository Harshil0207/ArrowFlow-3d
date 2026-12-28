package dev.arrowflow.engine

import dev.arrowflow.domain.*

/** Hand-set tiles. The glyph specifies both a complete local path and its rotation. */
internal object Layout {
    private val shapes=listOf(
        "r d l u" to listOf(-2 to 0,2 to 0),
        "R D L U" to listOf(-1 to -2,-1 to 0,2 to 0),
        "e s w n" to listOf(2 to -2,-2 to -2,-2 to 0,2 to 0),
        "E S W N" to listOf(-2 to 2,0 to 2,0 to 0,2 to 0),
        "> v < ^" to listOf(-2 to -2,1 to -2,1 to -1,-2 to -1,-2 to 0,2 to 0),
        "6 2 4 8" to listOf(-2 to -2,2 to -2,2 to -1,-1 to -1,-1 to 0,2 to 0),
        "a b c f" to listOf(-2 to 2,-2 to -2,0 to -2,0 to 0,2 to 0),
        // Long switchback and double spiral stay within a single tile.
        "g h i j" to listOf(-2 to -2,-2 to 2,2 to 2,2 to 1,-1 to 1,-1 to 0,2 to 0),
        "G H I Q" to listOf(1 to -1,0 to -1,0 to -2,-2 to -2,-2 to 2,2 to 2,2 to 1,-1 to 1,-1 to 0,2 to 0),
        // Double-width bridge. Reserve the adjacent tail tile with a dot.
        "J K M T" to listOf(-7 to 2,-4 to 2,-4 to -1,-6 to -1,-6 to -2,1 to -2,1 to -1,-2 to -1,-2 to 0,2 to 0),
        "A B C F" to listOf(-2 to -2,2 to -2,2 to -1,-1 to -1,-1 to 2,0 to 2,0 to 0,2 to 0)
    )
    private val tiles=buildMap<Char,List<Pair<Int,Int>>> {
        for ((set,base) in shapes) {
            var points=base
            for (glyph in set.replace(" ","")) {
                put(glyph,points)
                points=points.map { (x,y) -> -y to x }
            }
        }
    }
    fun board(pitch: Int, drawing: String): GameBoard {
        require(pitch in 5..9)
        val rows=drawing.split('/')
        val arrows=mutableListOf<Arrow>()
        for ((y,row) in rows.withIndex()) for ((x,glyph) in row.withIndex()) {
            if (glyph=='.') continue
            val path=requireNotNull(tiles[glyph]) { "Unknown glyph $glyph" }.map { (dx,dy) ->
                Cell(2+x*pitch+dx,2+y*pitch+dy)
            }
            val direction=Segment(path[path.lastIndex-1],path.last()).direction
            arrows.add(Arrow(arrows.size+1,path,direction))
        }
        return GameBoard(5+(rows.maxOf { it.length }-1)*pitch,5+(rows.size-1)*pitch,1,arrows)
    }
}

