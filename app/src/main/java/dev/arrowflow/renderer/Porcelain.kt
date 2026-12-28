package dev.arrowflow.renderer

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.Random
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream

/** Deterministic opaque RGB8 micro-grain. No Android bitmap dependency in the exporter. */
internal val porcelain by lazy {
    val file = ByteArrayOutputStream()
    val png = DataOutputStream(file)
    png.writeLong(0x89504e470d0a1a0aUL.toLong())
    fun chunk(name: String, payload: ByteArray) {
        val tag = name.toByteArray()
        png.writeInt(payload.size)
        png.write(tag)
        png.write(payload)
        png.writeInt(CRC32().apply { update(tag); update(payload) }.value.toInt())
    }
    chunk("IHDR",byteArrayOf(0,0,0,64,0,0,0,64,8,0,0,0,0))
    val compressed = ByteArrayOutputStream()
    val rng = Random(314159)
    DeflaterOutputStream(compressed).use { stream ->
        repeat(64) {
            stream.write(0)
            repeat(64) {
                val value = 246 + rng.nextInt(10)
                stream.write(value)
            }
        }
    }
    chunk("IDAT",compressed.toByteArray())
    chunk("IEND",byteArrayOf())
    file.toByteArray()
}
