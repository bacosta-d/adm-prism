package com.dv.adm.coui.model

import java.util.Locale
import kotlin.math.max

enum class FileKind(val label: String) {
    Video("Video"),
    Music("Music"),
    Image("Images"),
    Document("Documents"),
    Archive("Archives"),
    Program("Programs"),
    Other("Others"),
}

enum class DownloadStatus(val label: String) {
    Downloading("Downloading"),
    Queued("In queue"),
    Stopped("Stopped"),
    Finished("Finished"),
    Error("Error"),
    Creating("Creating file"),
}

data class DownloadItem(
    val id: Long,
    val name: String,
    val url: String,
    val path: String,
    val sizeBytes: Long,
    val downloadedBytes: Long,
    val status: DownloadStatus,
    val kind: FileKind,
    val speedBps: Long = 0L,
    val addedAt: Long = System.currentTimeMillis(),
    val message: String? = null,
    /** 0..1 progress of every download connection (thread), as ADM's segmented bar shows. */
    val slots: List<Float> = emptyList(),
) {
    val progress: Float
        get() = if (sizeBytes <= 0L) 0f else (downloadedBytes.toFloat() / sizeBytes).coerceIn(0f, 1f)

    val remainingBytes: Long
        get() = max(0L, sizeBytes - downloadedBytes)

    val etaSeconds: Long?
        get() = if (status == DownloadStatus.Downloading && speedBps > 0L) remainingBytes / speedBps else null
}

enum class SortMode(val label: String) {
    Date("Date"),
    Name("Name"),
    Size("Size"),
    Status("Status"),
}

enum class TimeFilter(val label: String) {
    All("All time"),
    Today("Today"),
    Yesterday("Yesterday"),
    Week("Week"),
    Month("Month"),
    Year("Year"),
}

enum class Tab(val label: String) {
    All("All"),
    Downloading("Downloading"),
    Queue("Queue"),
    Finished("Finished"),
}

fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = -1
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return if (value >= 100) {
        String.format(Locale.US, "%.0f %s", value, units[unit])
    } else {
        String.format(Locale.US, "%.1f %s", value, units[unit])
    }
}

fun formatSpeed(bytesPerSecond: Long): String =
    if (bytesPerSecond <= 0L) "0 KB/s" else "${formatSize(bytesPerSecond)}/s"

fun formatDuration(seconds: Long?): String {
    if (seconds == null) return "--:--"
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

fun formatEta(seconds: Long?): String = if (seconds == null) "" else "left ${formatDuration(seconds)}"

/** Best-effort file name from a URL: strips query/fragment and percent-decodes the last segment. */
fun fileNameFromUrl(url: String): String {
    val path = runCatching { android.net.Uri.parse(url).path }.getOrNull().orEmpty()
    val last = path.substringAfterLast('/').substringBefore('?').substringBefore('#')
    val decoded = runCatching { android.net.Uri.decode(last) }.getOrDefault(last).trim()
    return decoded.ifBlank { "download.bin" }
}

fun kindForName(name: String): FileKind {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "mp4", "mkv", "avi", "mov", "webm", "ts", "flv", "m4v" -> FileKind.Video
        "mp3", "flac", "wav", "m4a", "ogg", "aac", "opus" -> FileKind.Music
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic" -> FileKind.Image
        "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso", "zst" -> FileKind.Archive
        "apk", "exe", "msi", "dmg", "deb", "rpm", "jar", "aab" -> FileKind.Program
        "pdf", "doc", "docx", "txt", "md", "xls", "xlsx", "ppt", "pptx", "csv" -> FileKind.Document
        else -> FileKind.Other
    }
}

private const val KB = 1024L
private const val MB = 1024L * KB
