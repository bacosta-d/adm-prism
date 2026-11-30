package com.dv.adm.coui.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.dv.adm.coui.model.DownloadItem
import com.dv.adm.coui.model.DownloadStatus
import com.dv.adm.coui.model.kindForName
import java.io.File

/** Shared entry point for VIEW intents, the browser and the editor. */
object DownloadIntents {
    private val urlPattern = Regex("""https?://[^\s"'<>，。；、）】]+""", RegexOption.IGNORE_CASE)
    private val bareHostPattern = Regex("""www\.[^\s"'<>，。；、）】]+""", RegexOption.IGNORE_CASE)

    /**
     * Pulls the first URL out of a VIEW uri, shared text, HTML text or clip data.
     *
     * Text is often a sentence around the link ("看看这个 http://… 谢谢"), so the raw string is
     * scanned for an http(s) URL instead of being compared as a whole. Bare `www.` links are
     * upgraded to https.
     */
    fun extractUrl(intent: Intent?): String? {
        if (intent == null) return null
        android.util.Log.i(
            "ADMIntent",
            "extract: action=${intent.action} data=${intent.data} type=${intent.type} " +
                "clip=${intent.clipData?.itemCount ?: 0} extras=${intent.extras?.keySet()}",
        )
        val candidates = mutableListOf<String>()
        intent.dataString?.let(candidates::add)
        intent.getStringExtra(Intent.EXTRA_TEXT)?.let(candidates::add)
        intent.getStringExtra(Intent.EXTRA_HTML_TEXT)?.let(candidates::add)
        intent.clipData?.let { clip ->
            for (index in 0 until clip.itemCount) {
                clip.getItemAt(index).uri?.let { candidates.add(it.toString()) }
                clip.getItemAt(index).text?.toString()?.let { candidates.add(it) }
            }
        }
        if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            intent.getStringArrayListExtra(Intent.EXTRA_TEXT)?.forEach(candidates::add)
        }
        candidates.forEach { raw ->
            android.util.Log.i("ADMIntent", "candidate=${raw.take(200)}")
            val direct = raw.trim()
            if (direct.startsWith("http://", true) || direct.startsWith("https://", true)) {
                return clean(direct)
            }
            urlPattern.find(raw)?.value?.let { return clean(it) }
            bareHostPattern.find(raw)?.value?.let { return clean("https://$it") }
        }
        android.util.Log.w("ADMIntent", "no url found in ${candidates.size} candidates")
        return null
    }

    private fun clean(url: String): String {
        var value = url.trim().trimEnd(
            '.', ',', ';', ':', ')', ']', '}', '"', '\'',
            '，', '。', '；', '：', '）', '】', '》',
        )
        if (value.startsWith("HTTP", ignoreCase = true)) {
            value = value.substring(0, 4).lowercase() + value.substring(4)
        }
        return value
    }

    /** URL handed over from an intent; consumed by the editor screen. */
    private var pendingUrl: String? = null

    fun prefill(url: String) {
        pendingUrl = url
    }

    fun consumePending(): String? = pendingUrl.also { pendingUrl = null }

    fun add(context: Context, rawUrl: String): Boolean {
        val url = rawUrl.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false

        val items = DownloadStore.items.value
        val existing = items.firstOrNull { it.url == url }
        if (existing != null && existing.status != DownloadStatus.Finished) {
            // Retrying a failed/paused link should resume it instead of being dropped.
            if (existing.status != DownloadStatus.Downloading &&
                existing.status != DownloadStatus.Queued
            ) {
                DownloadStore.restart(context, existing.id)
            }
            return false
        }

        val directory = DownloadStore.downloadDir()
        var name = com.dv.adm.coui.model.fileNameFromUrl(url)
        var destination = File(directory, name)
        val activeStatuses = setOf(
            DownloadStatus.Downloading,
            DownloadStatus.Queued,
            DownloadStatus.Stopped,
        )
        if (items.any { it.path == destination.absolutePath && it.status in activeStatuses }) {
            return false
        }
        // A finished file or an old failed task with the same name must not block a new download.
        if (destination.exists() || items.any { it.path == destination.absolutePath }) {
            name = uniqueName(directory, name)
            destination = File(directory, name)
        }

        val id = System.currentTimeMillis()
        DownloadStore.add(
            DownloadItem(
                id = id,
                name = name,
                url = url,
                path = destination.absolutePath,
                sizeBytes = 0L,
                downloadedBytes = 0L,
                status = DownloadStatus.Queued,
                kind = kindForName(name),
                addedAt = id,
            ),
        )
        DownloadStore.startDownload(context, id)
        return true
    }

    private fun uniqueName(directory: File, name: String): String {
        val base = name.substringBeforeLast('.', name)
        val extension = name.substringAfterLast('.', "")
        var index = 1
        while (index < 1000) {
            val candidate = if (extension.isBlank()) "$base ($index)" else "$base ($index).$extension"
            if (!File(directory, candidate).exists()) return candidate
            index++
        }
        return "$base-${System.currentTimeMillis()}"
    }
}
