package dev.arrowflow.renderer

import dev.arrowflow.domain.*
import dev.arrowflow.engine.ArrowEngine
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class Finish(val rgb: V, val metal: Float, val rough: Float) {
    PORCELAIN(V(.82f,.865f,.89f),.04f,.52f),
    AVAILABLE(V(.025f,.045f,.077f),.38f,.26f),
    BLOCKED(V(.065f,.075f,.10f),.23f,.39f),
    SELECTED(V(.025f,.16f,.9f),.25f,.23f),
    ESCAPING(V(.012f,.46f,.37f),.32f,.26f)
}

data class Part(val id: Int?, val mesh: Mesh, val finish: Finish)
class BoardScene(val board: GameBoard, val parts: List<Part>)

/** Keep one adapter per board owner. Only geometry changes invalidate CPU meshes. */
class SceneAdapter(private val piece:Piece=Piece.Classic) {
    private var dimensions = Triple(0,0,0)
    private var slab: Mesh? = null
    private val cache = mutableMapOf<Arrow,Mesh>()
    @Synchronized fun snapshot(board: GameBoard, selected: Int? = null, initialMoves: Set<Int>? = null): BoardScene {
        val size = Triple(board.width, board.height, board.depth)
        if (size != dimensions) {
            cache.clear()
            slab = boardMesh(board)
            dimensions = size
        }
        val active = board.arrows.filter { it.state != ArrowState.REMOVED }
        val keys = active.map { it.copy(state = ArrowState.RESTING, path = it.path.toList()) }
        cache.keys.retainAll(keys.toSet())
        val free = initialMoves ?: ArrowEngine.dependencies(board).available.toSet()
        val parts = mutableListOf(Part(null,requireNotNull(slab),Finish.PORCELAIN))
        active.forEachIndexed { i, a ->
            val finish = when {
                a.state == ArrowState.MOVING -> Finish.ESCAPING
                a.id == selected -> Finish.SELECTED
                a.id in free -> Finish.AVAILABLE
                else -> Finish.BLOCKED
            }
            parts.add(Part(a.id,cache.getOrPut(keys[i]) { arrowMesh(board,a,piece) },finish))
        }
        return BoardScene(board,parts)
    }
}

/** glTF 2.0 binary with indexed triangles, explicit normals and shared linear PBR materials. */
fun BoardScene.glb(vertexColors: Boolean = false): ByteBuffer {
    val bytes = ((porcelain.size+3) and -4) + parts.sumOf {
        val extra = if (it.id == null) 8 else if (vertexColors) 4 else 0
        it.mesh.vertices.size*(24+extra) + it.mesh.indices.size*4
    }
    val bin = ByteBuffer.allocate(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val views = mutableListOf<String>()
    val accessors = mutableListOf<String>()
    fun view(start: Int) {
        views += """{"buffer":0,"byteOffset":$start,"byteLength":${bin.position()-start}}"""
    }
    fun vectors(values: List<V>, positions: Boolean): Int {
        val offset = bin.position()
        values.forEach { bin.putFloat(it.x).putFloat(it.y).putFloat(it.z) }
        view(offset)
        val bounds = if (!positions) "" else
            ""","min":[${values.minOf { it.x }},${values.minOf { it.y }},${values.minOf { it.z }}],"max":[${values.maxOf { it.x }},${values.maxOf { it.y }},${values.maxOf { it.z }}]"""
        accessors += """{"bufferView":${views.lastIndex},"componentType":5126,"count":${values.size},"type":"VEC3"$bounds}"""
        return accessors.lastIndex
    }
    bin.put(porcelain)
    view(0)
    while (bin.position()%4 != 0) bin.put(0.toByte())
    val meshes = parts.map { part ->
        val mesh = part.mesh
        val p = vectors(mesh.vertices,true)
        val n = vectors(mesh.normals,false)
        val uv = if (part.id == null) {
            val offset = bin.position()
            mesh.vertices.forEach { bin.putFloat(it.x*.5f).putFloat(it.y*.5f) }
            view(offset)
            accessors += """{"bufferView":${views.lastIndex},"componentType":5126,"count":${mesh.vertices.size},"type":"VEC2"}"""
            ""","TEXCOORD_0":${accessors.lastIndex}"""
        } else if (vertexColors) {
            val offset = bin.position()
            repeat(mesh.vertices.size) { bin.putInt(-1) }
            view(offset)
            accessors += """{"bufferView":${views.lastIndex},"componentType":5121,"normalized":true,"count":${mesh.vertices.size},"type":"VEC4"}"""
            ""","COLOR_0":${accessors.lastIndex}"""
        } else ""
        val start = bin.position()
        mesh.indices.forEach { bin.putInt(it) }
        view(start)
        accessors += """{"bufferView":${views.lastIndex},"componentType":5125,"count":${mesh.indices.size},"type":"SCALAR"}"""
        """{"primitives":[{"attributes":{"POSITION":$p,"NORMAL":$n$uv},"indices":${accessors.lastIndex},"material":${part.finish.ordinal}}]}"""
    }
    val nodes = parts.mapIndexed { i, p ->
        val label = p.id?.let { "Arrow_$it" } ?: "Board"
        """{"name":"$label","mesh":$i}"""
    }
    val materials = Finish.entries.map {
        val texture = if (it == Finish.PORCELAIN) """"baseColorTexture":{"index":0},""" else ""
        """{"name":"${it.name}","pbrMetallicRoughness":{$texture"baseColorFactor":[${it.rgb.values().joinToString()},1],"roughnessFactor":${it.rough},"metallicFactor":${it.metal}}}"""
    }
    val json = """{"asset":{"version":"2.0","generator":"ArrowFlow"},"images":[{"bufferView":0,"mimeType":"image/png"}],"textures":[{"source":0}],"scene":0,"scenes":[{"nodes":${parts.indices.toList()}}],"nodes":$nodes,"meshes":$meshes,"materials":$materials,"buffers":[{"byteLength":$bytes}],"bufferViews":$views,"accessors":$accessors}"""
    val header = json.padEnd((json.length+3) and -4).toByteArray()
    val length = 28 + header.size + bytes
    return ByteBuffer.allocateDirect(length).order(ByteOrder.LITTLE_ENDIAN).apply {
        putInt(0x46546c67).putInt(2).putInt(length)
        putInt(header.size).putInt(0x4e4f534a).put(header)
        putInt(bytes).putInt(0x004e4942).put(bin.array())
        flip()
    }
}
