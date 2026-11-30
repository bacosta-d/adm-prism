package com.dv.adm.coui.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import com.dv.adm.coui.download.DownloadDirs
import com.dv.adm.coui.download.FileOpener
import com.dv.adm.coui.i18n.I18n
import com.dv.adm.coui.i18n.resolveLanguage
import com.dv.adm.coui.model.DownloadItem
import com.dv.adm.coui.model.DownloadStatus
import com.dv.adm.coui.settings.SettingsStore
import java.io.File

/** Share / copy-link / open-folder actions for the selection toolbar. */
object DownloadActions {

    private fun i18n(context: Context): I18n =
        I18n(resolveLanguage(SettingsStore.state.value.language))

    /**
     * Shares the downloaded files when every selected task is finished and still on disk;
     * otherwise falls back to sharing the download links.
     */
    fun share(context: Context, items: List<DownloadItem>) {
        if (items.isEmpty()) return
        val finished = items.filter { it.status == DownloadStatus.Finished }
        val uris = finished.mapNotNull { FileOpener.uriFor(context, it) }
        val shareFiles = finished.size == items.size && uris.size == items.size

        val intent = if (shareFiles) {
            if (uris.size == 1) {
                Intent(Intent.ACTION_SEND)
                    .setType(FileOpener.mimeOf(items.first().name))
                    .putExtra(Intent.EXTRA_STREAM, uris.first())
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE)
                    .setType("*/*")
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            }.apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri("downloads", uris.first()).apply {
                    uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                }
            }
        } else {
            Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, items.joinToString("\n") { it.url })
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        runCatching {
            context.startActivity(
                Intent.createChooser(intent, i18n(context).t("Share"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun copyLinks(context: Context, items: List<DownloadItem>) {
        if (items.isEmpty()) return
        val text = items.joinToString("\n") { it.url }
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("links", text))
        Toast.makeText(context, i18n(context).t("Links copied"), Toast.LENGTH_SHORT).show()
    }

    /**
     * Opens the folder containing the download. Public collections (Download/Movies/…) are shown
     * in the system file picker; app-private folders cannot be browsed by file managers on modern
     * Android, so their path is copied instead.
     */
    fun openFolder(context: Context, item: DownloadItem) {
        val folder = File(item.path).parentFile ?: return
        val i = i18n(context)
        if (!folder.exists()) {
            Toast.makeText(context, i.t("Folder not found"), Toast.LENGTH_SHORT).show()
            return
        }
        if (DownloadDirs.isPublicPath(context, item.path)) {
            val relative = folder.absolutePath
                .removePrefix("/storage/emulated/0")
                .trim('/')
            val documentId = "primary:" + relative
            val uri = DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                documentId,
            )
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val opened = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (opened) return
        }
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("folder", folder.absolutePath))
        Toast.makeText(context, i.t("Private folder; path copied"), Toast.LENGTH_LONG).show()
    }
}
