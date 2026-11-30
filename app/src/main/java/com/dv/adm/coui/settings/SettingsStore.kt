package com.dv.adm.coui.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EngineSettings(
    val threads: Int = 8,
    val speedLimitMbps: Int = 0,
    val simultaneous: Int = 3,
    /** Absolute download folder shown in Settings; the single source of truth for new tasks. */
    val downloadFolder: String = "",
    val language: String = "system",
    /** prism 调色板的种子：blue / purple / pink / green。 */
    val accent: String = "blue",
    val floatingWindow: Boolean = false,
    /** 下载列表是否合成一张卡；默认关，按「进行中 / 已完成」分两段。 */
    val singleList: Boolean = false,
)

/** Persisted settings that the download engine actually consumes. */
object SettingsStore {
    private const val PREFS = "adm_settings"
    private const val KEY_THREADS = "threads"
    private const val KEY_SPEED = "speed_limit_mbps"
    private const val KEY_SIMULTANEOUS = "simultaneous"
    private const val KEY_FOLDER = "download_folder"
    private const val KEY_LANGUAGE = "language"
    private const val KEY_ACCENT = "accent"
    private const val KEY_FLOATING = "floating_window"
    private const val KEY_SINGLE_LIST = "single_list"

    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(EngineSettings())
    val state: StateFlow<EngineSettings> = _state.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = EngineSettings(
            threads = prefs.getInt(KEY_THREADS, 8).coerceIn(1, 16),
            speedLimitMbps = prefs.getInt(KEY_SPEED, 0).coerceIn(0, 20),
            simultaneous = prefs.getInt(KEY_SIMULTANEOUS, 3).coerceIn(1, 8),
            downloadFolder = prefs.getString(KEY_FOLDER, "") ?: "",
            language = prefs.getString(KEY_LANGUAGE, "system") ?: "system",
            accent = prefs.getString(KEY_ACCENT, "blue") ?: "blue",
            floatingWindow = prefs.getBoolean(KEY_FLOATING, false),
            singleList = prefs.getBoolean(KEY_SINGLE_LIST, false),
        )
    }

    fun update(transform: (EngineSettings) -> EngineSettings) {
        val next = transform(_state.value).let {
            it.copy(
                threads = it.threads.coerceIn(1, 16),
                speedLimitMbps = it.speedLimitMbps.coerceIn(0, 20),
                simultaneous = it.simultaneous.coerceIn(1, 8),
                language = it.language.takeIf { lang -> lang in setOf("system", "en", "zh") } ?: "system",
                accent = it.accent.takeIf { accent -> accent in setOf("blue", "purple", "pink", "green") }
                    ?: "blue",
            )
        }
        _state.value = next
        if (::prefs.isInitialized) {
            prefs.edit()
                .putInt(KEY_THREADS, next.threads)
                .putInt(KEY_SPEED, next.speedLimitMbps)
                .putInt(KEY_SIMULTANEOUS, next.simultaneous)
                .putString(KEY_FOLDER, next.downloadFolder)
                .putString(KEY_LANGUAGE, next.language)
                .putString(KEY_ACCENT, next.accent)
                .putBoolean(KEY_FLOATING, next.floatingWindow)
                .putBoolean(KEY_SINGLE_LIST, next.singleList)
                .apply()
        }
    }
}
