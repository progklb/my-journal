package app.myjournal.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Weekly photos live in `files/snaps/` as downscaled JPEGs (longest side
 * 1600px), so a year of snaps stays small enough for Android Auto Backup.
 * The journal only stores the file name.
 */
class SnapStore(private val context: Context) {
    val dir = File(context.filesDir, "snaps").apply { mkdirs() }

    /** Where the camera writes before we copy and shrink the photo. */
    fun captureUri(): Uri {
        val f = File(File(context.cacheDir, "camera").apply { mkdirs() }, "capture.jpg")
        f.delete()
        return FileProvider.getUriForFile(context, context.packageName + ".files", f)
    }

    /** Copies [uri] into the snaps folder, upright and downscaled. Returns the new file name. */
    fun importImage(uri: Uri, weekKey: String): String {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "That file isn't a picture we can read." }

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val raw = cr.openInputStream(uri).use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IllegalArgumentException("That picture couldn't be decoded.")

        val rotation = runCatching { cr.openInputStream(uri)!!.use(::exifRotation) }.getOrDefault(0)
        val scale = minOf(1f, MAX_SIDE.toFloat() / max(raw.width, raw.height))
        val m = Matrix().apply { postScale(scale, scale); postRotate(rotation.toFloat()) }
        val bmp = if (scale < 1f || rotation != 0) Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true) else raw

        // A fresh name each time so a replaced photo never shows a cached copy.
        val name = "$weekKey-${java.lang.Long.toString(System.currentTimeMillis(), 36)}.jpg"
        FileOutputStream(File(dir, name)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        if (bmp !== raw) bmp.recycle()
        raw.recycle()
        return name
    }

    private fun exifRotation(input: InputStream): Int = when (
        ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    ) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
    }

    private fun evict(name: String) = cache.snapshot().keys.filter { it.startsWith("$name@") }.forEach { cache.remove(it) }

    fun delete(name: String) {
        evict(name)
        File(dir, name).delete()
    }

    /** Removes photo files no longer referenced by the journal. */
    fun prune(keep: Set<String>) {
        dir.listFiles()?.forEach { if (it.name !in keep) { evict(it.name); it.delete() } }
    }

    /** Decodes a snap for display, sized for [maxSide] pixels. Null if the file is missing. */
    fun load(name: String, maxSide: Int): Bitmap? {
        val key = "$name@$maxSide"
        cache.get(key)?.let { return it }
        val f = File(dir, name)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        cache.put(key, bmp)
        return bmp
    }

    /** A titled grid of square-cropped photos, each with its week's date underneath. */
    fun collage(title: String, items: List<Pair<LocalDate, String>>, bg: Int, ink: Int, accent: Int): Bitmap {
        require(items.isNotEmpty()) { "there are no snaps that year" }
        val cols = ceil(sqrt(items.size.toDouble())).toInt().coerceAtMost(8)
        val rows = (items.size + cols - 1) / cols
        val cell = if (cols <= 3) 640 else 360
        val gap = 24
        val label = 48
        val head = 150
        val out = Bitmap.createBitmap(gap + cols * (cell + gap), head + rows * (cell + label + gap) + gap, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(bg)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 64f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
        // One narrow column still has to fit the title.
        while (text.measureText(title) > out.width - 2 * gap && text.textSize > 20f) text.textSize -= 2f
        c.drawText(title, gap.toFloat(), 92f, text)
        c.drawRect(gap.toFloat(), 112f, out.width * 0.5f, 120f, Paint().apply { color = accent })
        text.textSize = 28f
        val photo = Paint(Paint.FILTER_BITMAP_FLAG)
        val fmt = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
        items.forEachIndexed { i, (day, file) ->
            val x = gap + (i % cols) * (cell + gap)
            val y = head + (i / cols) * (cell + label + gap)
            val dst = Rect(x, y, x + cell, y + cell)
            val b = load(file, cell)
            if (b != null) {
                val side = minOf(b.width, b.height)
                val l = (b.width - side) / 2
                val t = (b.height - side) / 2
                c.drawBitmap(b, Rect(l, t, l + side, t + side), dst, photo)
            }
            c.drawText(day.format(fmt), x.toFloat(), (y + cell + 34).toFloat(), text)
        }
        return out
    }

    // ---- zip backup ------------------------------------------------------

    /** Writes `gj.json` plus every referenced photo under `snaps/`. */
    fun writeZip(out: OutputStream, json: String, files: Collection<String>) {
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("gj.json"))
            z.write(json.toByteArray(Charsets.UTF_8))
            z.closeEntry()
            files.forEach { name ->
                val f = File(dir, name)
                if (!f.exists()) return@forEach
                z.putNextEntry(ZipEntry("snaps/$name"))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
        }
    }

    class ZipContents(val json: String, val photos: Map<String, ByteArray>)

    /**
     * Reads a backup zip. Only `gj.json` and `snaps/<safe name>.jpg` entries
     * are taken; anything else (including path tricks) is ignored.
     */
    fun readZip(bytes: ByteArray): ZipContents {
        var json: String? = null
        val photos = HashMap<String, ByteArray>()
        var total = 0L
        ZipInputStream(bytes.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val data = z.readBytes()
                total += data.size
                require(total < 500L * 1024 * 1024) { "That backup is too big to import." }
                val n = e.name
                when {
                    n == "gj.json" -> json = String(data, Charsets.UTF_8)
                    n.startsWith("snaps/") && Snap.FILE.matches(n.removePrefix("snaps/")) -> photos[n.removePrefix("snaps/")] = data
                }
            }
        }
        return ZipContents(json ?: throw IllegalArgumentException("That zip has no gj.json inside."), photos)
    }

    fun writePhotos(photos: Map<String, ByteArray>) {
        photos.forEach { (name, data) -> File(dir, name).writeBytes(data) }
    }

    companion object {
        const val MAX_SIDE = 1600
        private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap) = value.byteCount
        }

        fun isZip(bytes: ByteArray) = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
    }
}
