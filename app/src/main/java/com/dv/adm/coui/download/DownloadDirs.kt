package com.dv.adm.coui.download

import android.content.Context
import android.os.Build
import android.os.Environment
import com.dv.adm.coui.settings.SettingsStore
import java.io.File

/**
 * Resolves where downloads are written.
 *
 * The folder chosen in Settings is the single source of truth: the editor pre-fills it, links
 * intercepted from other apps use it, and the download service falls back to it.
 *
 * Two kinds of targets are supported:
 *  - `public` — a path inside public shared storage (`/storage/emulated/0/Download/…`); finished
 *    files are published through MediaStore so they show up in file managers and other apps.
 *  - `app` — the app-specific external directory (`Android/data/<pkg>/files/…`), no permission
 *    required on any supported version.
 */
object DownloadDirs {

    private const val PUBLIC_PREFIX = "/storage/emulated/0/"

    /** Root of the app-specific external storage (`Android/data/<pkg>/files`). */
    fun appRoot(context: Context): File =
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.parentFile
            ?: context.filesDir

    private fun appDownloads(context: Context): File =
        File(appRoot(context), Environment.DIRECTORY_DOWNLOADS)

    /** Default download folder. */
    fun default(context: Context): String = File(appDownloads(context), "ADM").absolutePath + "/"

    private fun ensureDir(file: File): Boolean =
        file.isDirectory || runCatching { file.mkdirs() || file.isDirectory }.getOrDefault(false)

    /** Folder currently selected in Settings, absolute and created if needed. */
    fun current(context: Context): String {
        val stored = SettingsStore.state.value.downloadFolder.trim()
        if (stored.isBlank()) {
            val d = default(context)
            ensureDir(File(d))
            return d
        }

        val absolute = when {
            stored.startsWith("/") -> stored
            stored in listOf("ADM", "Download", "Documents", "Movies", "Music", "Pictures") ->
                if (stored == "ADM") {
                    File(appDownloads(context), "ADM").absolutePath + "/"
                } else {
                    PUBLIC_PREFIX + stored + "/"
                }
            else -> File(appRoot(context), stored).absolutePath + "/"
        }
        val file = File(absolute)
        if (ensureDir(file)) return absolute.trimEnd('/') + "/"

        val fallback = default(context)
        ensureDir(File(fallback))
        SettingsStore.update { it.copy(downloadFolder = fallback) }
        return fallback
    }

    fun isPublicPath(context: Context, path: String): Boolean =
        runCatching {
            if (!path.startsWith(PUBLIC_PREFIX)) {
                // Legacy stored value, e.g. "Download/x.bin": treat the well-known folders as public.
                val first = path.trimStart('/').substringBefore('/')
                return first in MediaStoreSink.PUBLIC_FOLDERS.map { it.first }
            }
            val appPath = appRoot(context).absolutePath
            !path.startsWith(appPath)
        }.getOrDefault(false)

    /** Converts a stored/settings path into an absolute file path for a new task. */
    fun resolvePath(context: Context, folder: String, fileName: String): String {
        val base = if (folder.startsWith("/")) folder else folder.trim('/').let {
            if (it in listOf("ADM")) File(appDownloads(context), it).absolutePath
            else if (it in MediaStoreSink.PUBLIC_FOLDERS.map { pair -> pair.first }) PUBLIC_PREFIX + it
            else File(appRoot(context), it).absolutePath
        }
        return File(base.trimEnd('/'), fileName).absolutePath
    }

    /** Candidate folders offered by the Settings picker: label to absolute path. */
    fun choices(context: Context): List<Pair<String, String>> {
        val root = appRoot(context).absolutePath
        return listOf(
            "ADM" to File(File(root, Environment.DIRECTORY_DOWNLOADS), "ADM").absolutePath + "/",
            "Download" to PUBLIC_PREFIX + Environment.DIRECTORY_DOWNLOADS + "/",
            "Documents" to PUBLIC_PREFIX + Environment.DIRECTORY_DOCUMENTS + "/",
            "Movies" to PUBLIC_PREFIX + Environment.DIRECTORY_MOVIES + "/",
            "Music" to PUBLIC_PREFIX + Environment.DIRECTORY_MUSIC + "/",
            "Pictures" to PUBLIC_PREFIX + Environment.DIRECTORY_PICTURES + "/",
        )
    }

    /** Whether the picker entry needs download permission before it can be used. */
    fun needsLegacyPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
}
