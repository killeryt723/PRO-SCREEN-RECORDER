package com.proscreenrecorder.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Recording(
    val file: File,
    val durationMs: Long,
    val resolution: String,
    val sizeBytes: Long,
    val thumbnail: Bitmap?,
)

/** App-private recordings; the Gallery copy is a separate file. */
class Library(private val context: Context) {
    private val dir = File(context.filesDir, "recordings").apply { mkdirs() }

    fun newFile(): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return generateSequence(1) { it + 1 }
            .map { File(dir, if (it == 1) "PSR_$stamp.mp4" else "PSR_${stamp}_$it.mp4") }
            .first { !it.exists() }
    }

    fun freeBytes(): Long = dir.usableSpace

    /** Reads metadata from disk; call off the main thread. */
    fun list(): List<Recording> = dir.listFiles { f -> f.extension == "mp4" }.orEmpty()
        .sortedByDescending { it.lastModified() }
        .mapNotNull { read(it) }

    private fun read(file: File): Recording? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.absolutePath)
            fun meta(key: Int) = r.extractMetadata(key)
            Recording(
                file,
                meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0,
                "${meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)}x" +
                    meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT),
                file.length(),
                r.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 240, 240),
            )
        } catch (_: RuntimeException) {
            null // unfinished or damaged file
        } finally {
            r.release()
        }
    }

    fun exportToGallery(file: File) {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ProScreenRecorder")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = checkNotNull(resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values))
        try {
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    fun share(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("video/mp4")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share recording"))
    }
}
