package com.dv.adm.coui.download

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import java.io.File

/**
 * MediaStore sink for downloads that must land in a public collection
 * (`Download/`, `Movies/`, `Music/`, …) and be visible in file managers.
 *
 * On API 29+ rows are inserted as PENDING, written through the returned file descriptor, then
 * published. On API 26–28 MediaStore is not writable for these collections, so the file is written
 * to the app directory and copied into the public folder using the legacy WRITE_EXTERNAL_STORAGE
 * permission.
 */
class MediaStoreSink private constructor(
    private val context: Context,
    val uri: Uri,
    val displayPath: String,
    private val legacyTarget: File?,
    private val pfd: ParcelFileDescriptor?,
    private val isPending: Boolean,
) {
    /** Raw file to write into: the descriptor's file for MediaStore, the temp file for legacy. */
    fun writeTarget(workDir: File, fileName: String): File =
        if (legacyTarget != null) File(workDir, fileName) else {
            File(workDir, fileName)
        }

    fun openOutput(): ParcelFileDescriptor? = pfd

    /** Moves the finished temporary file into its final place. */
    fun publish(tempFile: File) {
        val legacyTarget = this.legacyTarget
        if (legacyTarget != null) {
            val target = legacyTarget ?: return
            target.parentFile?.mkdirs()
            tempFile.copyTo(target, overwrite = true)
            tempFile.delete()
            return
        }
        if (isPending) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            runCatching { context.contentResolver.update(uri, values, null, null) }
        }
    }

    fun abort() {
        pfd?.let { runCatching { it.close() } }
        val target = legacyTarget
        if (target != null) {
            runCatching { target.delete() }
        } else {
            runCatching { context.contentResolver.delete(uri, null, null) }
        }
    }

    companion object {
        /** Public collections a download may target, keyed by the folder name used in Settings. */
        val PUBLIC_FOLDERS = listOf(
            "Download" to Environment.DIRECTORY_DOWNLOADS,
            "Movies" to Environment.DIRECTORY_MOVIES,
            "Music" to Environment.DIRECTORY_MUSIC,
            "Pictures" to Environment.DIRECTORY_PICTURES,
            "Documents" to Environment.DIRECTORY_DOCUMENTS,
        )

        fun isPublic(context: Context, path: String): Boolean =
            runCatching {
                val publicRoot = Environment.getExternalStoragePublicDirectory("").absolutePath
                path.startsWith(publicRoot) &&
                    !path.startsWith(context.getExternalFilesDir(null)?.absolutePath ?: "\u0000")
            }.getOrDefault(false)

        private fun collectionFor(directory: String): Uri =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                when (directory) {
                    Environment.DIRECTORY_DOWNLOADS -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
                    else -> MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
            } else {
                MediaStore.Files.getContentUri("external")
            }

        private fun mimeOf(fileName: String): String {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "mp4" -> "video/mp4"
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "mp3" -> "audio/mpeg"
                "flac" -> "audio/flac"
                "m4a" -> "audio/mp4"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "pdf" -> "application/pdf"
                "zip" -> "application/zip"
                "apk" -> "application/vnd.android.package-archive"
                else -> "application/octet-stream"
            }
        }

        /**
         * Creates an entry for [fileName] inside [folderPath] (an absolute public path such as
         * `/storage/emulated/0/Download/`). Returns null when MediaStore refuses, so callers can
         * fall back to app-directory storage.
         */
        /** Deletes a previously written public file (and its MediaStore row). */
        fun deletePublic(context: Context, path: String): Boolean {
            val file = File(path)
            val parent = file.parentFile?.absolutePath ?: return false
            val relative = parent.trimEnd('/').removePrefix("/storage/emulated/0").trim('/') + "/"
            val collection = collectionFor(relative.substringBefore('/'))
            val selection = "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND " +
                "${MediaStore.MediaColumns.RELATIVE_PATH}=?"
            val deleted = runCatching {
                context.contentResolver.delete(collection, selection, arrayOf(file.name, relative))
            }.getOrDefault(0)
            val removed = runCatching { file.delete() }.getOrDefault(false)
            return deleted > 0 || removed
        }

        fun create(context: Context, folderPath: String, fileName: String): MediaStoreSink? {
            val folder = File(folderPath)
            val publicRoot = Environment.getExternalStoragePublicDirectory("").absolutePath
                .trimEnd('/')
                .removePrefix("/storage/emulated/0")
            var relative = folder.absolutePath.trimEnd('/').removePrefix("/storage/emulated/0")
                .removePrefix(publicRoot)
                .trim('/')
            if (relative.isBlank()) {
                relative = Environment.DIRECTORY_DOWNLOADS
            }
            val directory = relative.substringBefore('/')
            val displayPath = "…/" + relative.removePrefix(directory).trim('/').let {
                if (it.isBlank()) "$directory/$fileName" else "$directory/$it/$fileName"
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // A previous attempt (paused, killed) may have left a pending or completed row.
                runCatching {
                    context.contentResolver.delete(
                        collectionFor(directory),
                        "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND " +
                            "${MediaStore.MediaColumns.RELATIVE_PATH}=?",
                        arrayOf(fileName, relative.trimEnd('/') + "/"),
                    )
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(fileName))
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = runCatching {
                    context.contentResolver.insert(collectionFor(directory), values)
                }.getOrNull() ?: return null
                // "rwt" truncates any file MediaStore reused for this name; "rw" would leave
                // trailing bytes from an older, larger file with the same display name.
                val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "rwt") }
                    .getOrNull() ?: run {
                        runCatching { context.contentResolver.delete(uri, null, null) }
                        return null
                    }
                return MediaStoreSink(context, uri, displayPath, null, pfd, isPending = true)
            }

            // API 26–28: write to the app directory first, then copy into the public folder.
            @Suppress("DEPRECATION")
            if (context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                return null
            }
            val target = File(folder, fileName)
            return MediaStoreSink(context, Uri.fromFile(target), displayPath, target, null, false)
        }
    }
}
