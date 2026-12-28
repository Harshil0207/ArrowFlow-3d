package dev.arrowflow.renderer

import com.google.android.filament.*
import com.google.android.filament.VertexBuffer.VertexAttribute.*
import com.google.android.filament.VertexBuffer.AttributeType.*
import dev.arrowflow.feature.PlayFrame
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** One renderable per PBR finish. Each arrow owns a stable subrange in its batch. */
internal class ArrowBatch(snapshot: BoardScene, val parts: List<Part>) {
    val count = parts.sumOf { it.mesh.vertices.size }
    val indexCount = parts.sumOf { it.mesh.indices.size }
    val motions = parts.map { ArrowMotion(snapshot.board,it) }
    val offsets = IntArray(parts.size)
    private fun data(bytes: Int) = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
    val positions=data(count*12)
    val attributes=data(count*24)
    val colors=data(count*16)
    val indices=data(indexCount*4)
    init {
        parts.forEachIndexed { i, part ->
            val offset = positions.position()/12
            offsets[i] = offset
            part.mesh.indices.forEach { indices.putInt(it+offset) }
            for (v in part.mesh.vertices) {
                positions.putFloat(v.x).putFloat(v.y).putFloat(v.z)
                val c = part.finish.rgb
                colors.putFloat(c.x).putFloat(c.y).putFloat(c.z).putFloat(1f)
            }
            for (n in part.mesh.normals) {
                val w=sqrt(((1+n.z)*.5f).coerceAtLeast(0f))
                if (w<.0001f) attributes.putFloat(1f).putFloat(0f).putFloat(0f).putFloat(.0001f)
                else attributes.putFloat(-n.y/(2*w)).putFloat(n.x/(2*w)).putFloat(0f).putFloat(w)
                attributes.putFloat(0f).putFloat(0f)
            }
        }
        positions.flip()
        attributes.flip()
        colors.flip()
        indices.flip()
    }
}

internal class LiveArrow(private val engine: Engine, batch: ArrowBatch, entity: Int) {
    private val rm=engine.renderableManager
    private val handle=rm.getInstance(entity).also { require(it!=0) }
    private val motions=batch.motions
    private val offsets=batch.offsets
    private val vb=VertexBuffer.Builder().vertexCount(batch.count).bufferCount(3)
        .attribute(POSITION,0,FLOAT3,0,12).attribute(TANGENTS,1,FLOAT4,0,24)
        .attribute(COLOR,2,FLOAT4,0,16).attribute(UV0,1,FLOAT2,16,24)
        .attribute(UV1,1,FLOAT2,16,24).build(engine)
    private val ib=IndexBuffer.Builder().indexCount(batch.indexCount)
        .bufferType(IndexBuffer.Builder.IndexType.UINT).build(engine)
    private val changed=BooleanArray(motions.size)
    private val colors=Array(motions.size) { motions[it].part.finish.rgb }
    private val hidden=BooleanArray(motions.size)
    private val pool=ArrayDeque<ByteBuffer>()

    private fun data(bytes: Int): ByteBuffer {
        val buffer = pool.removeFirstOrNull()
        if (buffer != null && buffer.capacity() >= bytes) {
            buffer.clear()
            return buffer
        }
        return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
    }
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private fun upload(stream: Int, offset: Int, buffer: ByteBuffer) {
        buffer.flip()
        // Filament owns the source until the upload callback, even after endFrame.
        vb.setBufferAt(engine,stream,buffer,offset,buffer.remaining(),main,Runnable {
            if (pool.size<6 && buffer.capacity()<=262144) pool.addLast(buffer)
        })
    }

    init {
        vb.setBufferAt(engine,0,batch.positions.duplicate())
        vb.setBufferAt(engine,1,batch.attributes.duplicate())
        vb.setBufferAt(engine,2,batch.colors.duplicate())
        ib.setBuffer(engine,batch.indices.duplicate())
        rm.setGeometryAt(handle,0,RenderableManager.PrimitiveType.TRIANGLES,vb,ib,0,batch.indexCount)
        rm.getMaterialInstanceAt(handle,0).setParameter("baseColorFactor",1f,1f,1f,1f)
        rm.setCulling(handle,false)
    }

    fun update(frame: PlayFrame, previous: PlayFrame?) {
        val tick = frame.action != null && frame.action === previous?.action
        motions.forEachIndexed { i,motion ->
            val id=motion.part.id
            if (tick && id!=frame.action?.id && id!=frame.action?.blocker) return@forEachIndexed
            val pose=motion.pose(frame)
            val mesh=motion.part.mesh
            val count=mesh.vertices.size
            if (!pose.hidden && colors[i]!=pose.color) {
                val c=pose.color
                val buffer=data(count*16)
                repeat(count) { buffer.putFloat(c.x).putFloat(c.y).putFloat(c.z).putFloat(1f) }
                upload(2,offsets[i]*16,buffer)
                colors[i]=c
            }
            if (pose.hidden!=hidden[i] || pose.vertices!=null || changed[i]) {
                val buffer=data(count*12)
                if (pose.hidden) repeat(count*3) { buffer.putFloat(0f) }
                else (pose.vertices ?: mesh.vertices).forEach { buffer.putFloat(it.x).putFloat(it.y).putFloat(it.z) }
                upload(0,offsets[i]*12,buffer)
                changed[i]=pose.vertices!=null
                hidden[i]=pose.hidden
            }
        }
    }

    fun close() {
        pool.clear()
        engine.destroyVertexBuffer(vb)
        engine.destroyIndexBuffer(ib)
    }
}
