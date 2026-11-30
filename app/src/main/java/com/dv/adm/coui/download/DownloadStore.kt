package com.dv.adm.coui.download

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.dv.adm.coui.model.DownloadItem
import com.dv.adm.coui.model.DownloadStatus
import com.dv.adm.coui.model.FileKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * In-process task store with SharedPreferences persistence.
 *
 * Progress updates are kept in memory only; status transitions and task metadata are persisted,
 * so a process restart keeps the list and resumes from the bytes already written to disk.
 */
object DownloadStore {
    private const val PREFS = "adm_downloads"
    private const val KEY_TASKS = "tasks"

    private lateinit var appContext: Context
    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()

    private val prefs get() = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        _items.value = load()
    }

    /** Working folder for chunk files; kept in app storage so resumes survive restarts. */
    fun workDir(): File = File(appContext.filesDir, "work").apply { mkdirs() }

    /** Downloads folder chosen in Settings (see [DownloadDirs]). */
    fun downloadDir(): File = File(DownloadDirs.current(appContext)).apply { mkdirs() }

    fun find(id: Long): DownloadItem? = _items.value.firstOrNull { it.id == id }

    fun add(item: DownloadItem) {
        _items.value = listOf(item) + _items.value.filterNot { it.id == item.id }
        persist()
    }

    fun update(id: Long, persist: Boolean = true, transform: (DownloadItem) -> DownloadItem) {
        var changed = false
        val next = _items.value.map {
            if (it.id == id) {
                changed = true
                transform(it)
            } else {
                it
            }
        }
        if (changed) {
            _items.value = next
            if (persist) persist()
        }
    }

    fun remove(ids: Set<Long>, withFile: Boolean) {
        val removed = _items.value.filter { it.id in ids }
        if (withFile) {
            removed.forEach { item -> deleteFiles(item.path) }
        }
        _items.value = _items.value.filterNot { it.id in ids }
        persist()
    }

    fun clear(status: DownloadStatus?) {
        if (status == null) {
            _items.value = emptyList()
        } else {
            _items.value = _items.value.filterNot { it.status == status }
        }
        persist()
    }

    fun move(ids: Set<Long>, direction: Int) {
        val list = _items.value.toMutableList()
        val indices = ids.mapNotNull { id -> list.indexOfFirst { it.id == id } }.sorted()
        val ordered = if (direction < 0) indices else indices.reversed()
        ordered.forEach { i ->
            val j = i + direction
            if (j in list.indices && list[j].id !in ids) {
                val tmp = list[i]
                list[i] = list[j]
                list[j] = tmp
            }
        }
        _items.value = list
        persist()
    }

    fun startDownload(context: Context, id: Long) {
        runCatching {
            ContextCompat.startForegroundService(context, DownloadService.startIntent(context, id))
        }.onFailure { error ->
            update(id) {
                it.copy(
                    status = DownloadStatus.Error,
                    speedBps = 0L,
                    message = error.message ?: "unable to start download service",
                )
            }
        }
    }

    fun stopDownload(context: Context, id: Long) {
        val item = find(id) ?: return
        if (item.status == DownloadStatus.Downloading || item.status == DownloadStatus.Queued) {
            DownloadService.stop(context, id)
            update(id) {
                it.copy(status = DownloadStatus.Stopped, speedBps = 0L, slots = emptyList())
            }
        }
    }

    /** Resumes a paused/failed task; the service flips it to Downloading once a slot is free. */
    fun resumeDownload(context: Context, id: Long) {
        val item = find(id) ?: return
        if (item.status != DownloadStatus.Stopped && item.status != DownloadStatus.Error) return
        update(id) {
            it.copy(status = DownloadStatus.Queued, speedBps = 0L, message = null)
        }
        startDownload(context, id)
    }

    fun restart(context: Context, id: Long) {
        val item = find(id) ?: return
        deleteFiles(item.path)
        update(id) {
            it.copy(
                status = DownloadStatus.Downloading,
                downloadedBytes = 0L,
                speedBps = 0L,
                sizeBytes = 0L,
                message = null,
            )
        }
        startDownload(context, id)
    }

    fun startAll(context: Context) {
        _items.value
            .filter { it.status == DownloadStatus.Queued || it.status == DownloadStatus.Stopped || it.status == DownloadStatus.Error }
            .forEach { startDownload(context, it.id) }
    }

    fun stopAll(context: Context) {
        DownloadService.stopAll(context)
        _items.value = _items.value.map {
            if (it.status == DownloadStatus.Downloading) it.copy(status = DownloadStatus.Stopped, speedBps = 0L) else it
        }
        persist()
    }

    private fun deleteFiles(path: String) {
        runCatching {
            val file = File(path)
            if (DownloadDirs.isPublicPath(appContext, path)) {
                MediaStoreSink.deletePublic(appContext, path)
            }
            file.delete()
            for (index in 0..1023) {
                val part = File("$path.part$index")
                if (part.exists()) part.delete()
            }
            // Chunk files of public targets live in the app work directory.
            File(workDir(), file.name).delete()
        }
    }

    fun persist() {
        if (!::appContext.isInitialized) return
        val array = JSONArray()
        _items.value.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("url", item.url)
                    put("path", item.path)
                    put("size", item.sizeBytes)
                    put("downloaded", item.downloadedBytes)
                    put("status", item.status.name)
                    put("kind", item.kind.name)
                    put("speed", item.speedBps)
                    put("added", item.addedAt)
                    put("message", item.message ?: JSONObject.NULL)
                    put("slots", org.json.JSONArray(item.slots))
                },
            )
        }
        prefs.edit().putString(KEY_TASKS, array.toString()).apply()
    }

    private fun load(): List<DownloadItem> {
        val raw = prefs.getString(KEY_TASKS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val status = runCatching {
                        DownloadStatus.valueOf(obj.getString("status"))
                    }.getOrDefault(DownloadStatus.Stopped)
                    add(
                        DownloadItem(
                            id = obj.getLong("id"),
                            name = obj.getString("name"),
                            url = obj.getString("url"),
                            path = obj.getString("path"),
                            sizeBytes = obj.getLong("size"),
                            downloadedBytes = obj.getLong("downloaded"),
                            // A task that was running when the process died restarts as paused.
                            status = if (status == DownloadStatus.Downloading) DownloadStatus.Stopped else status,
                            kind = runCatching { FileKind.valueOf(obj.getString("kind")) }
                                .getOrDefault(FileKind.Other),
                            speedBps = 0L,
                            addedAt = obj.optLong("added", System.currentTimeMillis()),
                            message = obj.optString("message").takeIf { it.isNotBlank() && it != "null" },
                            slots = runCatching {
                                val array = obj.optJSONArray("slots") ?: return@runCatching emptyList<Float>()
                                List(array.length()) { array.getDouble(it).toFloat() }
                            }.getOrDefault(emptyList()),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
