package com.proscreenrecorder.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Recording(
    val name: String,
    /** The copy in app-private storage, or null while the video lives only in the Gallery. */
    val file: File?,
    val gallery: Uri?,
    val uri: Uri,
    val durationMs: Long,
    val resolution: String,
    val sizeBytes: Long,
    val thumbnail: Bitmap?,
    val modified: Long,
) {
    val savedInApp get() = file != null
    val key get() = file?.path ?: gallery.toString()
}

/**
 * A recording is one video file in one place: the Gallery (Movies/ProScreenRecorder) after
 * recording, or app-private storage after "Save in App". Moving means copy, verify, then delete the
 * source. Builds up to 0.4.0-test.2 kept both; such pairs are listed once and left as they are.
 */
class Library(private val context: Context) {
    private val dir = File(context.filesDir, "recordings").apply { mkdirs() }
    private val resolver get() = context.contentResolver
    private val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    private val folder = "${Environment.DIRECTORY_MOVIES}/ProScreenRecorder"

    fun newFile(): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return generateSequence(1) { it + 1 }
            .map { File(dir, if (it == 1) "PSR_$stamp.mp4" else "PSR_${stamp}_$it.mp4") }
            .first { !it.exists() }
    }

    fun freeBytes(): Long = dir.usableSpace

    private data class Item(val uri: Uri, val name: String, val size: Long, val modified: Long)

    /** This app's own videos in the Gallery; needs no permission. */
    private fun galleryItems(): List<Item> {
        val columns = arrayOf(
            MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.SIZE, MediaStore.Video.Media.DATE_MODIFIED,
        )
        return resolver.query(collection, columns, "${MediaStore.Video.Media.RELATIVE_PATH} = ?", arrayOf("$folder/"), null)
            ?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(Item(ContentUris.withAppendedId(collection, c.getLong(0)), c.getString(1) ?: "video.mp4",
                            c.getLong(2), c.getLong(3) * 1000))
                    }
                }
            }.orEmpty()
    }

    /** Reads metadata from disk; call off the main thread. */
    fun list(): List<Recording> {
        val gallery = galleryItems().toMutableList()
        val private = dir.listFiles { f -> f.extension == "mp4" }.orEmpty().mapNotNull { file ->
            val twin = gallery.firstOrNull { it.name == file.name && it.size == file.length() }
            twin?.let { gallery.remove(it) }
            read(file.name, file, twin?.uri, Uri.fromFile(file), file.length(), file.lastModified())
        }
        return (private + gallery.mapNotNull { read(it.name, null, it.uri, it.uri, it.size, it.modified) })
            .sortedByDescending { it.modified }
    }

    private fun read(name: String, file: File?, gallery: Uri?, uri: Uri, size: Long, modified: Long): Recording? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            fun meta(key: Int) = r.extractMetadata(key)
            Recording(
                name, file, gallery, uri,
                meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0,
                "${meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)}x" +
                    meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT),
                size,
                r.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 240, 240),
                modified,
            )
        } catch (_: RuntimeException) {
            null // unfinished or damaged file
        } finally {
            r.release()
        }
    }

    /** Moves a private recording to the Gallery. The private file is deleted only after a full copy. */
    fun moveToGallery(file: File) {
        val twin = galleryItems().firstOrNull { it.name == file.name && it.size == file.length() }
        if (twin == null || !resolver.openInputStream(twin.uri)!!.use { digest(it) }.contentEquals(file.inputStream().use { digest(it) })) {
            // The copy needs its own space; without it the video simply stays in the app.
            check(dir.usableSpace > file.length() + SPARE) { "Not enough free space for a second copy" }
            copyToGallery(file)
        }
        check(file.delete()) { "The video is in the Gallery, but the app copy could not be removed" }
    }

    private fun copyToGallery(file: File) {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, folder)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(collection, values))
        try {
            val copied = resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            check(copied == file.length()) { "Incomplete copy" }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) == 1) { "The Gallery did not accept the video" }
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    /** "Save in App": moves a Gallery video into app-private storage. */
    fun saveInApp(recording: Recording) {
        val source = checkNotNull(recording.gallery)
        check(dir.usableSpace > recording.sizeBytes + SPARE) { "Not enough free space to move this video" }
        val target = free(recording.name)
        val part = File(dir, target.name + ".part")
        try {
            val hash = MessageDigest.getInstance("SHA-256")
            val copied = DigestInputStream(resolver.openInputStream(source)!!, hash).use { input ->
                FileOutputStream(part).use { out -> input.copyTo(out).also { out.fd.sync() } }
            }
            check(copied == recording.sizeBytes && part.inputStream().use { digest(it) }.contentEquals(hash.digest())) {
                "The copy did not match the original"
            }
            check(part.renameTo(target)) { "Could not store the video in the app" }
            target.setLastModified(recording.modified)
            if (resolver.delete(source, null, null) != 1) {
                target.delete()
                error("Could not remove the video from the Gallery, so it was left there")
            }
        } finally {
            part.delete()
        }
    }

    fun rename(recording: Recording, typed: String) {
        val name = requireNotNull(Names.fileName(typed)) { "Enter a name" }
        if (name == recording.name) return
        check(list().none { it.key != recording.key && it.name.equals(name, ignoreCase = true) }) {
            "Another recording already has that name"
        }
        recording.gallery?.let { uri ->
            val values = ContentValues().apply { put(MediaStore.Video.Media.DISPLAY_NAME, name) }
            check(resolver.update(uri, values, null, null) == 1) { "The Gallery refused the new name" }
        }
        recording.file?.let { check(it.renameTo(File(dir, name))) { "Could not rename the video" } }
    }

    /** Removes the recording from wherever it is. Only called after the user confirmed. */
    fun delete(recording: Recording) {
        recording.gallery?.let { check(resolver.delete(it, null, null) == 1) { "Could not delete the Gallery video" } }
        recording.file?.let { check(it.delete()) { "Could not delete the video" } }
    }

    fun share(recording: Recording) {
        val uri = recording.file
            ?.let { FileProvider.getUriForFile(context, "${context.packageName}.files", it) }
            ?: checkNotNull(recording.gallery)
        val send = Intent(Intent.ACTION_SEND)
            .setType("video/mp4")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share recording"))
    }

    private fun free(name: String): File {
        val base = name.removeSuffix(".mp4")
        return generateSequence(1) { it + 1 }
            .map { File(dir, if (it == 1) "$base.mp4" else "$base ($it).mp4") }
            .first { !it.exists() }
    }

    private fun digest(input: InputStream): ByteArray {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(1 shl 16)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return hash.digest()
            hash.update(buffer, 0, n)
        }
    }

    private companion object {
        const val SPARE = 200_000_000L
    }
}
