package com.dv.adm.coui.download

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import com.dv.adm.coui.i18n.I18n
import com.dv.adm.coui.i18n.resolveLanguage
import com.dv.adm.coui.settings.SettingsStore
import com.dv.adm.coui.model.DownloadItem
import java.io.File

/**
 * Opens a finished download with the app registered for its MIME type.
 *
 * App-private files are exposed through the app's FileProvider; files written to a public
 * collection are resolved back to their MediaStore content URI, so no storage permission is needed.
 */
object FileOpener {

    private val mimeOverrides = mapOf(
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "flac" to "audio/flac",
        "m4a" to "audio/mp4",
        "opus" to "audio/ogg",
        "apk" to "application/vnd.android.package-archive",
        "zip" to "application/zip",
        "7z" to "application/x-7z-compressed",
        "rar" to "application/vnd.rar",
        "pdf" to "application/pdf",
    )

    fun mimeOf(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return mimeOverrides[ext]
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }

    /** Content URI for an existing download (FileProvider or MediaStore), or null. */
    fun uriFor(context: Context, item: DownloadItem): Uri? {
        val file = File(item.path)
        if (!file.exists()) return null
        return if (DownloadDirs.isPublicPath(context, item.path)) {
            publicUri(context, file)
        } else {
            runCatching {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file,
                )
            }.getOrNull()
        }
    }

    /** Returns true when an activity was launched. */
    fun open(context: Context, item: DownloadItem): Boolean {
        val uri = uriFor(context, item) ?: return false

        // APK：先交给系统当前的「默认安装器」（可能是第三方安装器）；没有处理者再走
        // PackageInstaller 会话（系统自带安装器）。
        if (item.name.endsWith(".apk", ignoreCase = true)) {
            if (ApkInstaller.openWithDefaultInstaller(context, uri)) return true
            val i = I18n(resolveLanguage(SettingsStore.state.value.language))
            val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                context.packageManager.canRequestPackageInstalls()
            if (!allowed) {
                runCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}"),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                Toast.makeText(
                    context,
                    i.t("Allow ADM to install unknown apps"),
                    Toast.LENGTH_LONG,
                ).show()
                return true
            }
            if (ApkInstaller.install(context, uri, item.name)) return true
        }

        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeOf(item.name))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun publicUri(context: Context, file: File): Uri? {
        val name = file.name
        val relative = (file.parentFile?.absolutePath ?: return null)
            .removePrefix("/storage/emulated/0")
            .trim('/') + "/"
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Files.getContentUri("external")
        }
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?"
        } else {
            "${MediaStore.MediaColumns.DATA}=?"
        }
        val args = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(name, relative)
        } else {
            arrayOf(file.absolutePath)
        }
        return runCatching {
            context.contentResolver.query(collection, projection, selection, args, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    ContentUris.withAppendedId(collection, cursor.getLong(0))
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}
