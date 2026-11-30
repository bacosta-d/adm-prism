package com.dv.adm.coui.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.dv.adm.coui.model.DownloadStatus
import com.dv.adm.coui.model.fileNameFromUrl
import com.dv.adm.coui.model.formatSpeed
import com.dv.adm.coui.i18n.I18n
import com.dv.adm.coui.i18n.resolveLanguage
import com.dv.adm.coui.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

/**
 * Foreground download service with chunked multi-thread transfer, resume and speed limiting.
 *
 * The file is split into fixed 4 MiB chunks; each chunk is written to `<path>.partN`, so a
 * thread-count change between runs never invalidates the partial data. Chunks are merged in
 * order when every part is complete.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableMapOf<Long, Job>()
    private val activeSlots = mutableSetOf<Long>()
    private val sinks = mutableMapOf<Long, MediaStoreSink>()
    private val slotLock = Any()
    private var lastNotificationText = ""

    override fun onCreate() {
        super.onCreate()
        SettingsStore.init(applicationContext)
        DownloadStore.init(applicationContext)
        createChannel()
        scope.launch {
            DownloadStore.items.collect { updateNotification(it) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(
            NOTIFICATION_ID,
            buildNotification(I18n(resolveLanguage(SettingsStore.state.value.language)).t("Preparing download…")),
        )
        when (intent?.action) {
            ACTION_START -> intent.getLongExtra(EXTRA_ID, -1L).takeIf { it > 0 }?.let(::startTask)
            ACTION_STOP -> {
                val id = intent.getLongExtra(EXTRA_ID, -1L)
                jobs[id]?.cancel()
            }
            ACTION_STOP_ALL -> {
                jobs.values.forEach { it.cancel() }
                jobs.clear()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        jobs.values.forEach { it.cancel() }
        scope.cancel()
        super.onDestroy()
    }

    private fun startTask(id: Long) {
        if (jobs[id]?.isActive == true) return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            acquireSlot(id)
            try {
                DownloadStore.update(id) {
                    it.copy(status = DownloadStatus.Downloading, speedBps = 0L, message = null, slots = emptyList())
                }
                download(id)
            } catch (e: CancellationException) {
                sinks.remove(id)?.abort()
                DownloadStore.update(id) {
                    it.copy(status = DownloadStatus.Stopped, speedBps = 0L)
                }
                throw e
            } catch (e: Exception) {
                sinks.remove(id)?.abort()
                DownloadStore.update(id) {
                    it.copy(
                        status = DownloadStatus.Error,
                        speedBps = 0L,
                        message = e.message?.take(160) ?: "unknown error",
                    )
                }
            } finally {
                releaseSlot(id)
            }
        }
        jobs[id] = job
        job.invokeOnCompletion {
            jobs.remove(id)
            maybeStopForeground()
        }
        job.start()
    }

    private suspend fun acquireSlot(id: Long) {
        while (true) {
            val acquired = synchronized(slotLock) {
                val limit = SettingsStore.state.value.simultaneous
                if (activeSlots.size < limit) {
                    activeSlots.add(id)
                    true
                } else {
                    false
                }
            }
            if (acquired) return
            DownloadStore.update(id, persist = false) {
                it.copy(status = DownloadStatus.Queued, speedBps = 0L)
            }
            delay(250)
        }
    }

    private fun releaseSlot(id: Long) {
        synchronized(slotLock) { activeSlots.remove(id) }
    }

    private suspend fun download(id: Long) {
        var item = DownloadStore.find(id) ?: return
        // Probe first: Content-Disposition and the final URL after redirects often carry the real
        // file name, while the URL itself may end in something like `/export`.
        val probe = probe(item.url)
        val resolvedName = resolveFileName(item, probe)

        var requested = File(
            item.path.ifBlank { DownloadStore.downloadDir().resolve(resolvedName).absolutePath },
        )
        if (resolvedName != requested.name) {
            requested = File(requested.parentFile, resolvedName)
        }
        if (resolvedName != item.name || requested.absolutePath != item.path) {
            item = item.copy(name = resolvedName, path = requested.absolutePath)
            DownloadStore.update(id) { it.copy(name = resolvedName, path = requested.absolutePath) }
        }

        // Public targets (Download/, Movies/, …) are written through MediaStore; the app folder is
        // used directly. Chunk files always live next to the app so they survive restarts.
        val sink = if (DownloadDirs.isPublicPath(this, requested.absolutePath)) {
            MediaStoreSink.create(this, requested.parentFile?.absolutePath ?: "/", requested.name)
        } else {
            null
        }
        if (sink != null) sinks[id] = sink
        val workDir = if (sink != null) DownloadStore.workDir() else requested.parentFile ?: DownloadStore.workDir()
        workDir.mkdirs()
        val dest = if (sink != null) {
            File(workDir, requested.name)
        } else {
            requested
        }
        dest.parentFile?.mkdirs()
        val part = { index: Int -> File(dest.parentFile, "${dest.name}.part$index") }

        // Legacy single-stream file from older builds, or a pre-created empty file:
        // chunk offsets cannot be trusted, so start this file over.
        if (dest.exists() && !part(0).exists()) {
            dest.delete()
        }

        val total = probe.total
        val chunkCount = if (total > 0) {
            ((total + CHUNK_SIZE - 1) / CHUNK_SIZE).toInt()
        } else {
            1
        }
        // Drop stale parts beyond the current plan.
        var stale = chunkCount
        while (part(stale).exists()) {
            part(stale).delete()
            stale++
            if (stale > 4096) break
        }

        val threadCount = if (probe.ranges) SettingsStore.state.value.threads.coerceIn(1, 16) else 1
        val workers = min(threadCount, chunkCount).coerceAtLeast(1)

        DownloadStore.update(id) {
            it.copy(
                sizeBytes = if (total > 0) total else it.sizeBytes,
                status = DownloadStatus.Downloading,
                slots = slotFills(chunkCount, workers) { i ->
                    part(i).length() / chunkLength(i, total).coerceAtLeast(1L).toFloat()
                },
            )
        }

        val written = AtomicLong(0)
        val chunkWritten = Array(chunkCount) { AtomicLong(0) }
        for (i in 0 until chunkCount) {
            val expected = chunkLength(i, total)
            val length = part(i).length()
            written.addAndGet(if (expected > 0) length.coerceAtMost(expected) else length)
        }
        DownloadStore.update(id, persist = false) { it.copy(downloadedBytes = written.get()) }

        // Sliding 3 s window: the displayed speed is an average, not a 400 ms instantaneous
        // sample, so connection reconnects and scheduling jitter no longer cause wild swings.
        val samples = mutableListOf(System.currentTimeMillis() to written.get())
        val progressJob = scope.launch {
            var ticks = 0
            while (isActive) {
                delay(400)
                ticks++
                val nowBytes = written.get()
                val now = System.currentTimeMillis()
                samples.add(now to nowBytes)
                while (samples.size > 2 && now - samples.first().first > SPEED_WINDOW_MS) {
                    samples.removeAt(0)
                }
                val baseline = samples.first()
                val elapsed = (now - baseline.first).coerceAtLeast(1L)
                val speed = ((nowBytes - baseline.second) * 1000L / elapsed).coerceAtLeast(0L)
                val fills = slotFills(chunkCount, workers) { i ->
                    val expected = chunkLength(i, total)
                    if (expected > 0) {
                        (chunkWritten.getOrElse(i) { 0L }.toFloat() / expected).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                }
                DownloadStore.update(id, persist = false) {
                    it.copy(
                        downloadedBytes = nowBytes,
                        speedBps = speed,
                        slots = fills,
                    )
                }
                // Keep a coarse checkpoint on disk in case the process is killed.
                if (ticks % 12 == 0) DownloadStore.persist()
            }
        }

        try {
            val pacer = Pacer()
            coroutineScope {
                val next = AtomicInteger(0)
                val tasks = (0 until workers).map {
                    launch {
                        while (true) {
                            val index = next.getAndIncrement()
                            if (index >= chunkCount) break
                            downloadChunk(
                                url = item.url,
                                part = part(index),
                                start = index.toLong() * CHUNK_SIZE,
                                end = chunkEnd(index, total),
                                expected = chunkLength(index, total),
                                chunked = chunkCount > 1,
                                written = written,
                                chunkWritten = chunkWritten[index],
                                pacer = pacer,
                            )
                        }
                    }
                }
                tasks.joinAll()
            }
            progressJob.cancelAndJoin()

            merge(dest, part, chunkCount)
            if (sink != null) {
                publishToSink(sink, dest)
                sinks.remove(id)
            }
            val finalSize = if (sink != null) {
                requested.takeIf { it.exists() }?.length() ?: dest.length()
            } else {
                dest.length()
            }
            if (total > 0 && finalSize != total) {
                throw IOException("size mismatch after merge: $finalSize/$total")
            }
            DownloadStore.update(id) {
                it.copy(
                    status = DownloadStatus.Finished,
                    sizeBytes = finalSize,
                    downloadedBytes = finalSize,
                    speedBps = 0L,
                    message = null,
                    slots = List(workers) { 1f },
                )
            }
        } finally {
            progressJob.cancel()
        }
    }

    private fun probe(url: String): Probe {
        val connection = open(url)
        return try {
            connection.setRequestProperty("Range", "bytes=0-0")
            val code = connection.responseCode
            val finalUrl = connection.url?.toString()
            val disposition = connection.getHeaderField("Content-Disposition")
            val contentType = connection.contentType
            android.util.Log.i(
                "ADMDl",
                "probe code=$code final=$finalUrl disposition=$disposition type=$contentType",
            )
            if (code == 206) {
                val range = connection.getHeaderField("Content-Range") ?: ""
                val total = range.substringAfter('/', "").toLongOrNull() ?: -1L
                Probe(total, total > 0, finalUrl, disposition, contentType)
            } else if (code in 200..299) {
                Probe(connection.contentLengthLong, false, finalUrl, disposition, contentType)
            } else {
                throw IOException("HTTP $code ${connection.responseMessage ?: ""}".trim())
            }
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun downloadChunk(
        url: String,
        part: File,
        start: Long,
        end: Long,
        expected: Long,
        chunked: Boolean,
        written: AtomicLong,
        chunkWritten: AtomicLong,
        pacer: Pacer,
    ) {
        if (expected > 0 && part.length() >= expected) {
            if (part.length() > expected) {
                java.io.RandomAccessFile(part, "rw").use { it.setLength(expected) }
            }
            return
        }
        var offset = if (part.exists()) part.length() else 0L
        chunkWritten.set(offset)
        if (offset > 0 && (end < 0 || offset >= (end - start + 1))) {
            if (end < 0) {
                // Unknown total: a partial stream cannot be resumed safely.
                part.delete()
                written.addAndGet(-offset)
                offset = 0
            } else {
                return
            }
        }

        val connection = open(url)
        try {
            connection.setRequestProperty("Range", "bytes=${start + offset}-${if (end >= 0) end else ""}")
            val code = connection.responseCode
            if (code == 200 && (offset > 0 || start > 0 || chunked)) {
                throw IOException("server does not support range requests")
            }
            if (code !in 200..299) {
                throw IOException("HTTP $code ${connection.responseMessage ?: ""}".trim())
            }
            if (offset > 0 && code != 206) {
                throw IOException("range resume rejected (HTTP $code)")
            }
            if (offset == 0L && part.exists()) part.delete()

            BufferedInputStream(connection.inputStream, BUFFER_SIZE).use { input ->
                FileOutputStream(part, offset > 0).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    // Never trust the server to honour the range end: stop at the chunk boundary.
                    var remaining = if (expected > 0) expected - offset else Long.MAX_VALUE
                    while (remaining > 0) {
                        currentCoroutineContext().ensureActive()
                        val request = min(buffer.size.toLong(), remaining).toInt()
                        val read = input.read(buffer, 0, request)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written.addAndGet(read.toLong())
                        chunkWritten.addAndGet(read.toLong())
                        pacer.add(read)
                        remaining -= read
                        pacer.pace()
                    }
                    output.flush()
                }
            }
            if (expected > 0 && part.length() != expected) {
                throw IOException("incomplete chunk: ${part.length()}/$expected")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun publishToSink(sink: MediaStoreSink, file: File) {
        val out = sink.openOutput()
        if (out != null) {
            java.io.FileInputStream(file).use { input ->
                java.io.FileOutputStream(out.fileDescriptor).use { output ->
                    input.copyTo(output, BUFFER_SIZE)
                    output.flush()
                }
            }
            runCatching { out.close() }
            sink.publish(file)
            file.delete()
        } else {
            sink.publish(file)
        }
    }

    /**
     * Groups the fixed-size chunks into exactly [segments] bars, so the list shows one segment per
     * download connection (the thread count from Settings, capped by the file's chunk count).
     */
    private fun slotFills(chunkCount: Int, segments: Int, fillOf: (Int) -> Float): List<Float> {
        if (chunkCount <= 0) return emptyList()
        val bars = segments.coerceIn(1, chunkCount)
        return List(bars) { index ->
            val from = index * chunkCount / bars
            val to = ((index + 1) * chunkCount + bars - 1) / bars
            if (to <= from) {
                fillOf(from.coerceAtMost(chunkCount - 1)).coerceIn(0f, 1f)
            } else {
                (from until kotlin.math.min(to, chunkCount)).map { fillOf(it) }.average().toFloat().coerceIn(0f, 1f)
            }
        }
    }

    private fun merge(dest: File, part: (Int) -> File, chunkCount: Int) {
        FileOutputStream(dest, false).use { output ->
            for (i in 0 until chunkCount) {
                part(i).inputStream().use { it.copyTo(output, BUFFER_SIZE) }
            }
        }
        for (i in 0 until chunkCount) part(i).delete()
    }

    private fun chunkLength(index: Int, total: Long): Long {
        if (total <= 0) return -1L
        val start = index.toLong() * CHUNK_SIZE
        return min(CHUNK_SIZE, total - start)
    }

    private fun chunkEnd(index: Int, total: Long): Long {
        if (total <= 0) return -1L
        return min(total - 1, (index + 1).toLong() * CHUNK_SIZE - 1)
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", "ADM-COUI/9.0")
            setRequestProperty("Accept-Encoding", "identity")
        }

    private fun maybeStopForeground() {
        Handler(Looper.getMainLooper()).post {
            if (jobs.values.none { it.isActive }) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Download progress and completion"
                setShowBadge(false)
            },
        )
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("ADM")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun updateNotification(items: List<com.dv.adm.coui.model.DownloadItem>) {
        val active = items.filter { it.status == DownloadStatus.Downloading }
        if (active.isEmpty()) return
        val speed = active.sumOf { it.speedBps }
        val text = if (active.size == 1) {
            "${active.first().name} · ${formatSpeed(speed)}"
        } else {
            "${active.size} downloads · ${formatSpeed(speed)}"
        }
        if (text == lastNotificationText) return
        lastNotificationText = text
        runCatching {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, buildNotification(text))
        }
    }

    private data class Probe(
        val total: Long,
        val ranges: Boolean,
        val finalUrl: String?,
        val contentDisposition: String?,
        val contentType: String?,
    )

    /** Picks the best file name: Content-Disposition, then the redirected URL, then the old name. */
    private fun resolveFileName(
        item: com.dv.adm.coui.model.DownloadItem,
        probe: Probe,
    ): String {
        val fromHeader = probe.contentDisposition?.let(::nameFromDisposition)
        val fromFinalUrl = probe.finalUrl?.let(::fileNameFromUrl)
        android.util.Log.i(
            "ADMDl",
            "resolve item=${item.name} header=$fromHeader finalUrl=$fromFinalUrl",
        )
        var name = sanitizeFileName(fromHeader ?: fromFinalUrl ?: item.name)
        if (name.substringAfterLast('.', "").isBlank()) {
            val extension = extensionFromMime(probe.contentType)
                ?: extensionFromQuery(item.url)
            if (!extension.isNullOrBlank()) name = "$name.$extension"
        }
        val autoNamed = item.name == fileNameFromUrl(item.url) ||
            item.name.substringAfterLast('.', "").isBlank()
        return if (autoNamed) name else item.name
    }

    /** MIME → extension, including common types Android's MimeTypeMap misses. */
    private fun extensionFromMime(contentType: String?): String? {
        val mime = contentType?.substringBefore(';')?.trim()?.lowercase() ?: return null
        return when (mime) {
            "text/markdown", "text/x-markdown" -> "md"
            "application/json" -> "json"
            "text/csv" -> "csv"
            "application/xml", "text/xml" -> "xml"
            "application/vnd.android.package-archive" -> "apk"
            "application/zip" -> "zip"
            else -> android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        }
    }

    /** Some export endpoints put the real format in `?format=md|json|csv` with no header. */
    private fun extensionFromQuery(url: String): String? {
        val format = runCatching {
            android.net.Uri.parse(url).getQueryParameter("format")
        }.getOrNull()?.lowercase()
        return format?.takeIf { it.matches(Regex("[a-z0-9]{1,8}")) }
    }

    private fun nameFromDisposition(header: String): String? {
        val star = Regex("""filename\*\s*=\s*([^;]+)""", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.get(1)?.trim()?.trim('"')
        if (!star.isNullOrBlank()) {
            val parts = star.split('\'', limit = 3)
            val value = if (parts.size == 3) parts[2] else star
            return runCatching { java.net.URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
        }
        val plain = Regex("""filename\s*=\s*("([^"]*)"|[^;]+)""", RegexOption.IGNORE_CASE)
            .find(header) ?: return null
        val value = (plain.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }
            ?: plain.groupValues[1]).trim().trim('"')
        return runCatching { java.net.URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("""[\\/:*?"<>|\r\n]"""), "_")
            .trim()
            .trim('.')
        return cleaned.take(180).ifBlank { "download.bin" }
    }

    /** Token-bucket-ish pacing based on bytes written since this run started. */
    private class Pacer {
        private val start = System.currentTimeMillis()
        private val total = AtomicLong(0)

        fun add(bytes: Int) {
            total.addAndGet(bytes.toLong())
        }

        suspend fun pace() {
            val limit = SettingsStore.state.value.speedLimitMbps.toLong() * 1024L * 1024L
            if (limit <= 0L) return
            val expectedMs = total.get() * 1000L / limit
            val actualMs = System.currentTimeMillis() - start
            if (expectedMs > actualMs) delay(expectedMs - actualMs)
        }
    }

    companion object {
        private const val CHANNEL_ID = "adm_downloads"
        private const val NOTIFICATION_ID = 9100
        private const val ACTION_START = "com.dv.adm.coui.action.START"
        private const val ACTION_STOP = "com.dv.adm.coui.action.STOP"
        private const val ACTION_STOP_ALL = "com.dv.adm.coui.action.STOP_ALL"
        private const val EXTRA_ID = "task_id"
        private const val BUFFER_SIZE = 64 * 1024
        private const val CHUNK_SIZE = 4L * 1024 * 1024
        private const val SPEED_WINDOW_MS = 3_000L

        fun startIntent(context: Context, id: Long): Intent =
            Intent(context, DownloadService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_ID, id)

        fun stop(context: Context, id: Long) {
            runCatching {
                context.startService(
                    Intent(context, DownloadService::class.java)
                        .setAction(ACTION_STOP)
                        .putExtra(EXTRA_ID, id),
                )
            }
        }

        fun stopAll(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, DownloadService::class.java).setAction(ACTION_STOP_ALL),
                )
            }
        }
    }
}
