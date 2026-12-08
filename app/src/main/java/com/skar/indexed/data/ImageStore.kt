package com.skar.indexed.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

const val MAX_IMAGE_EDGE = 2048
private const val JPEG_QUALITY = 90

/** Largest power of two that still keeps the long edge at or above [maxEdge]. */
fun sampleSizeFor(width: Int, height: Int, maxEdge: Int = MAX_IMAGE_EDGE): Int {
    val long = max(width, height)
    var sample = 1
    while (long / (sample * 2) >= maxEdge) sample *= 2
    return sample
}

/** Size with the long edge capped at [maxEdge], keeping proportions. Never enlarges. */
fun targetSize(width: Int, height: Int, maxEdge: Int = MAX_IMAGE_EDGE): Pair<Int, Int> {
    val long = max(width, height)
    if (long <= maxEdge) return width to height
    val scale = maxEdge.toFloat() / long
    return max(1, (width * scale).roundToInt()) to max(1, (height * scale).roundToInt())
}

/** Picture files used by cards, kept in the app's private storage. */
class ImageStore(val dir: File) {

    fun file(name: String): File = File(dir, name)

    fun newName(): String = "${UUID.randomUUID()}.jpg"

    /** Copies a picture into the store, scaled down and turned upright. Returns its file name. */
    suspend fun importFrom(resolver: ContentResolver, uri: Uri): String = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // With inJustDecodeBounds the decoder returns null by design; only the sizes are filled in.
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds); Unit }
            ?: throw IOException("Can't open picture")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Not a picture")

        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight) }
        var bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IOException("Can't decode picture")

        val (tw, th) = targetSize(bitmap.width, bitmap.height)
        if (tw != bitmap.width || th != bitmap.height) {
            val scaled = Bitmap.createScaledBitmap(bitmap, tw, th, true)
            if (scaled !== bitmap) bitmap.recycle()
            bitmap = scaled
        }

        val orientation = try {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: IOException) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
        }
        if (!matrix.isIdentity) {
            val turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (turned !== bitmap) bitmap.recycle()
            bitmap = turned
        }

        dir.mkdirs()
        val name = newName()
        val out = file(name)
        try {
            out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        } catch (e: IOException) {
            out.delete()
            throw e
        } finally {
            bitmap.recycle()
        }
        name
    }

    /** Pixel size of a stored picture, without decoding it. */
    fun pixelSize(name: String): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file(name).path, o)
        return o.outWidth to o.outHeight
    }

    /**
     * Deletes stored pictures that no card uses. Files newer than [minAgeMs] are kept, so a picture
     * that was just added and not yet saved into its card is never lost. Returns how many were deleted.
     */
    fun sweep(referenced: Set<String>, minAgeMs: Long = 60 * 60 * 1000L, now: Long = System.currentTimeMillis()): Int {
        val files = dir.listFiles() ?: return 0
        var deleted = 0
        for (f in files) {
            if (f.isFile && f.name !in referenced && now - f.lastModified() >= minAgeMs && f.delete()) deleted++
        }
        return deleted
    }
}
