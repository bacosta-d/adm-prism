package com.dv.adm.coui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.dv.adm.coui.download.DownloadIntents
import com.dv.adm.coui.download.DownloadStore
import com.dv.adm.coui.download.FileOpener
import com.dv.adm.coui.download.FloatingWindowService
import com.dv.adm.coui.i18n.I18n
import com.dv.adm.coui.i18n.LocalI18n
import com.dv.adm.coui.i18n.resolveLanguage
import com.dv.adm.coui.model.DownloadStatus
import com.dv.adm.coui.model.FileKind
import com.dv.adm.coui.model.SortMode
import com.dv.adm.coui.model.TimeFilter
import com.dv.adm.coui.settings.SettingsStore
import com.dv.adm.coui.ui.EditorScreen
import com.dv.adm.coui.ui.EditorTarget
import com.dv.adm.coui.ui.DownloadSettingsScreen
import com.dv.adm.coui.ui.FilterScreen
import com.dv.adm.coui.ui.MainScreen
import com.dv.adm.coui.ui.PropScreen
import com.dv.adm.coui.ui.SettingsScreen
import com.dv.adm.coui.ui.SiteScreen
import com.dv.adm.coui.ui.TAB_DOWNLOADING
import com.dv.adm.coui.ui.TAB_DOWNLOADS
import com.dv.adm.coui.ui.TAB_SETTINGS
import io.github.prism.ui.PrismPalettes
import io.github.prism.ui.PrismTheme
import java.util.Calendar

/** 压在主页面之上的二级页面；三个根页面（下载 / 浏览器 / 设置）由底栏切换。 */
private sealed interface Screen {
    data object Sites : Screen
    data object Filter : Screen
    data class Prop(val id: Long) : Screen
}

/** Screens requested from outside the composition (intents). */
private object Navigation {
    /** Set when a link arrived; the running composition opens the editor and clears it. */
    var openEditor: Boolean = false
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        DownloadStore.init(applicationContext)
        SettingsStore.init(applicationContext)
        handleIntent(intent)
        setContent {
            var themeMode by rememberSaveable { mutableStateOf(0) }
            val systemDark = isSystemInDarkTheme()
            val dark = when (themeMode) {
                1 -> false
                2 -> true
                else -> systemDark
            }
            val view = LocalView.current
            SideEffect {
                val window = (view.context as? Activity)?.window ?: return@SideEffect
                val bars = WindowCompat.getInsetsController(window, view)
                bars.isAppearanceLightStatusBars = !dark
                bars.isAppearanceLightNavigationBars = !dark
            }
            val notificationPermission = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
            ) { }
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            val engine by SettingsStore.state.collectAsState()
            val language = remember(engine.language) { resolveLanguage(engine.language) }
            val i18n = remember(language) { I18n(language) }
            val palette = when (engine.accent) {
                "purple" -> PrismPalettes.Purple
                "pink" -> PrismPalettes.Pink
                "green" -> PrismPalettes.Green
                else -> PrismPalettes.iOSBlue
            }
            PrismTheme(palette = palette, dark = dark) {
                CompositionLocalProvider(LocalI18n provides i18n) {
                    AdmApp(
                        themeMode = themeMode,
                        onThemeModeChange = { themeMode = it },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val settings = SettingsStore.state.value
        if (settings.floatingWindow) {
            if (android.provider.Settings.canDrawOverlays(this)) {
                FloatingWindowService.start(this)
            } else {
                SettingsStore.update { it.copy(floatingWindow = false) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        // recreate() would replay the same launch intent; clear it first.
        setIntent(Intent(Intent.ACTION_MAIN))
    }

    /**
     * ADM-style link interception: VIEW http(s) or SEND plain text.
     *
     * Like ADM's editor, an incoming URL always surfaces in the editor first — the user sees the
     * link, name and folder before starting, instead of it silently joining the list.
     */
    private fun handleIntent(intent: Intent?): Boolean {
        android.util.Log.i(
            "ADMIntent",
            "handle: action=${intent?.action} data=${intent?.data} type=${intent?.type} " +
                "component=${intent?.component} flags=${intent?.flags}",
        )
        // adm://download?url=… starts straight away; plain views still open the editor first.
        val data = intent?.data
        if (intent?.action == Intent.ACTION_VIEW && data?.scheme == "adm" && data.host == "download") {
            val target = data.getQueryParameter("url") ?: return false
            return DownloadIntents.add(this, target)
        }
        val url = DownloadIntents.extractUrl(intent)
        if (url == null) {
            android.util.Log.w("ADMIntent", "no url; intent ignored")
            if (intent?.action == Intent.ACTION_VIEW ||
                intent?.action == Intent.ACTION_SEND ||
                intent?.action == Intent.ACTION_SEND_MULTIPLE
            ) {
                Toast.makeText(
                    this,
                    I18n(resolveLanguage(SettingsStore.state.value.language)).t("No link found"),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            return false
        }
        android.util.Log.i("ADMIntent", "url=$url")
        DownloadIntents.prefill(url)
        Navigation.openEditor = true
        return true
    }
}

@Composable
private fun AdmApp(
    themeMode: Int,
    onThemeModeChange: (Int) -> Unit,
) {
    val context = LocalContext.current
    val downloads by DownloadStore.items.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(TAB_DOWNLOADS) }
    val stack = remember { mutableStateListOf<Screen>() }
    // 编辑器是底部面板，浮在当前页之上，所以不占 Screen 栈。
    var editor by remember { mutableStateOf<EditorTarget?>(null) }
    var categories by remember { mutableStateOf(emptySet<FileKind>()) }
    var sortMode by remember { mutableStateOf(SortMode.Date) }
    var ascending by remember { mutableStateOf(false) }
    var timeFilter by remember { mutableStateOf(TimeFilter.All) }

    fun back() {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) else tab = TAB_DOWNLOADS
    }

    BackHandler(enabled = stack.isNotEmpty() || tab != TAB_DOWNLOADS) { back() }

    LaunchedEffect(Unit) {
        // Picks up links delivered while the app was already running (onNewIntent).
        while (true) {
            kotlinx.coroutines.delay(200)
            if (Navigation.openEditor) {
                Navigation.openEditor = false
                val pending = DownloadIntents.consumePending()
                android.util.Log.i("ADMIntent", "open editor pending=$pending")
                stack.clear()
                tab = TAB_DOWNLOADS
                editor = EditorTarget(null, pending)
            }
        }
    }

    val sortedItems = remember(downloads, categories, sortMode, ascending, timeFilter) {
        val now = Calendar.getInstance()
        val startOfToday = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val day = 24L * 60 * 60 * 1000

        val filtered = downloads.filter { item ->
            (categories.isEmpty() || item.kind in categories) && when (timeFilter) {
                TimeFilter.All -> true
                TimeFilter.Today -> item.addedAt >= startOfToday
                TimeFilter.Yesterday -> item.addedAt in (startOfToday - day) until startOfToday
                TimeFilter.Week -> item.addedAt >= startOfToday - 7 * day
                TimeFilter.Month -> item.addedAt >= startOfToday - 30 * day
                TimeFilter.Year -> item.addedAt >= startOfToday - 365 * day
            }
        }
        val ordered = when (sortMode) {
            SortMode.Date -> filtered.sortedBy { it.addedAt }
            SortMode.Name -> filtered.sortedBy { it.name.lowercase() }
            SortMode.Size -> filtered.sortedBy { it.sizeBytes }
            SortMode.Status -> filtered.sortedBy { it.status.ordinal }
        }
        if (ascending) ordered else ordered.reversed()
    }

    when (val screen = stack.lastOrNull()) {
        null -> when (tab) {
            TAB_DOWNLOADING -> DownloadSettingsScreen(onTab = { tab = it })

            TAB_SETTINGS -> SettingsScreen(
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                onTab = { tab = it },
            )

            else -> MainScreen(
                items = sortedItems,
                onAdd = { editor = EditorTarget(null) },
                onOpenSettings = { tab = TAB_SETTINGS },
                onOpenDownloading = { tab = TAB_DOWNLOADING },
                onOpenSites = { stack.add(Screen.Sites) },
                onOpenFilter = { stack.add(Screen.Filter) },
                onOpenProperties = { stack.add(Screen.Prop(it)) },
                onPause = { id -> DownloadStore.stopDownload(context, id) },
                onResume = { id -> DownloadStore.resumeDownload(context, id) },
                onOpenFile = { id ->
                    val item = downloads.firstOrNull { it.id == id }
                    val opened = item != null && FileOpener.open(context, item)
                    if (!opened) {
                        Toast.makeText(
                            context,
                            I18n(resolveLanguage(SettingsStore.state.value.language))
                                .t("File not found or no app can open it"),
                            Toast.LENGTH_SHORT,
                        ).show()
                        if (item != null) stack.add(Screen.Prop(id))
                    }
                },
                onDelete = { ids, withFile ->
                    ids.forEach { DownloadStore.stopDownload(context, it) }
                    DownloadStore.remove(ids, withFile)
                },
                onRestart = { ids -> ids.forEach { DownloadStore.restart(context, it) } },
                onStartAll = { DownloadStore.startAll(context) },
                onStopAll = { DownloadStore.stopAll(context) },
                onClear = { status -> DownloadStore.clear(status) },
            )
        }

        Screen.Sites -> SiteScreen(onBack = { back() })

        Screen.Filter -> FilterScreen(
            categories = categories,
            onCategoriesChange = { categories = it },
            sortMode = sortMode,
            onSortModeChange = { sortMode = it },
            ascending = ascending,
            onAscendingChange = { ascending = it },
            timeFilter = timeFilter,
            onTimeFilterChange = { timeFilter = it },
            onBack = { back() },
        )

        is Screen.Prop -> PropScreen(
            item = downloads.firstOrNull { it.id == screen.id },
            onBack = { back() },
            onEdit = { editor = EditorTarget(it) },
        )
    }

    val target = editor
    if (target != null) {
        key(target.id, target.prefillUrl) {
            EditorScreen(
                existing = target.id?.let { id -> downloads.firstOrNull { it.id == id } },
                initialUrl = target.prefillUrl,
                onSave = { item ->
                    val existingId = target.id
                    if (existingId != null) {
                        DownloadStore.update(existingId) {
                            item.copy(
                                id = existingId,
                                downloadedBytes = it.downloadedBytes,
                                sizeBytes = it.sizeBytes,
                                status = DownloadStatus.Queued,
                            )
                        }
                    } else {
                        DownloadStore.add(item.copy(status = DownloadStatus.Queued))
                    }
                    DownloadStore.startDownload(context, item.id)
                    editor = null
                },
                onCancel = { editor = null },
                onOpenProperties = { id ->
                    editor = null
                    stack.add(Screen.Prop(id))
                },
            )
        }
    }

}
