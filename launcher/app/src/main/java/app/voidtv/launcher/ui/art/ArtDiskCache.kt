package app.voidtv.launcher.ui.art

import android.graphics.Bitmap
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

/**
 * Tiny on-disk cache of rendered tile art (worker thread only). Format: magic, kind, w, h, deflated raw pixels.
 * Masks are ALPHA_8 (≈w·h bytes before compression); originals ARGB_8888. Bounded: cleared past [maxBytes].
 * Pure cache: any read problem just means "render again".
 */
internal class ArtDiskCache(private val dir: File, private val maxBytes: Long = 4L * 1024 * 1024) {

    fun read(pkg: String, key: String, stamp: Long): Art? {
        val f = file(pkg, key, stamp)
        if (!f.isFile) return null
        return try {
            DataInputStream(InflaterInputStream(f.inputStream().buffered())).use { input ->
                if (input.readInt() != MAGIC) return null
                val kind = input.readByte().toInt()
                if (kind == KIND_NONE) return Art.None
                val w = input.readInt(); val h = input.readInt()
                if (w !in 1..4096 || h !in 1..4096) return null
                val config = if (kind == KIND_MASK) Bitmap.Config.ALPHA_8 else Bitmap.Config.ARGB_8888
                val bpp = if (kind == KIND_MASK) 1 else 4
                val bytes = ByteArray(w * h * bpp).also { input.readFully(it) }
                val bmp = Bitmap.createBitmap(w, h, config).apply { copyPixelsFromBuffer(ByteBuffer.wrap(bytes)) }
                if (kind == KIND_MASK) Art.Mask(bmp) else Art.Full(bmp)
            }
        } catch (e: Exception) {
            f.delete(); null
        }
    }

    fun write(pkg: String, key: String, stamp: Long, art: Art) {
        try {
            if (!dir.isDirectory && !dir.mkdirs()) return
            deletePackageKey(pkg, key)
            if (dirSize() > maxBytes) dir.listFiles()?.forEach { it.delete() }
            val tmp = File(dir, "tmp-" + Thread.currentThread().id)
            DataOutputStream(DeflaterOutputStream(tmp.outputStream().buffered())).use { out ->
                out.writeInt(MAGIC)
                val bmp = when (art) { is Art.Mask -> art.bitmap; is Art.Full -> art.bitmap; Art.None -> null }
                if (bmp == null) { out.writeByte(KIND_NONE); return@use }
                out.writeByte(if (art is Art.Mask) KIND_MASK else KIND_FULL)
                out.writeInt(bmp.width); out.writeInt(bmp.height)
                val buf = ByteBuffer.allocate(bmp.byteCount)
                bmp.copyPixelsToBuffer(buf)
                out.write(buf.array(), 0, buf.position())
            }
            tmp.renameTo(file(pkg, key, stamp))
        } catch (e: Exception) {
            // Cache only: ignore.
        }
    }

    fun deletePackage(pkg: String) {
        val prefix = hash(pkg, 8) + "_"
        dir.listFiles()?.filter { it.name.startsWith(prefix) }?.forEach { it.delete() }
    }

    private fun deletePackageKey(pkg: String, key: String) {
        val prefix = hash(pkg, 8) + "_" + hash(key, 16) + "_"
        dir.listFiles()?.filter { it.name.startsWith(prefix) }?.forEach { it.delete() }
    }

    private fun dirSize(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    private fun file(pkg: String, key: String, stamp: Long) = File(dir, hash(pkg, 8) + "_" + hash(key, 16) + "_" + stamp)

    private fun hash(s: String, chars: Int): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(chars)

    private companion object {
        const val MAGIC = 0x564F4944 // "VOID"
        const val KIND_NONE = 0
        const val KIND_MASK = 1
        const val KIND_FULL = 2
    }
}
