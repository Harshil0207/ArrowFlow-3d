package dev.arrowflow.renderer

/** Flatten static parts by material while preserving separate editable GLB nodes.
 * Remap triangle corners into local unsigned-short pages on GLES 2. */
internal fun BoardScene.batches(): List<Part> = buildList {
    for ((finish,group) in parts.groupBy { it.finish }) {
        val vertices = ArrayList<V>()
        val normals = ArrayList<V>()
        val indices = ArrayList<Int>()
        fun flush() {
            if (indices.isEmpty()) return
            add(Part(null, Mesh(vertices.toList(), normals.toList(), indices.toIntArray()), finish))
            vertices.clear()
            normals.clear()
            indices.clear()
        }
        for (part in group) {
            val mesh = part.mesh
            val local = HashMap<Int,Int>()
            for (offset in mesh.indices.indices step 3) {
                if (vertices.size > 65532) {
                    flush()
                    local.clear()
                }
                for (j in offset..offset+2) {
                    val source = mesh.indices[j]
                    indices.add(local.getOrPut(source) {
                        vertices.add(mesh.vertices[source])
                        normals.add(mesh.normals[source])
                        vertices.lastIndex
                    })
                }
            }
        }
        flush()
    }
}