package com.dv.adm.coui.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.dv.adm.coui.download.DownloadDirs
import com.dv.adm.coui.i18n.LocalI18n
import com.dv.adm.coui.settings.SettingsStore
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Create
import io.github.suqi8.coui.kmp.icon.extended.Folder
import io.github.suqi8.coui.kmp.icon.extended.HorizontalSplit
import io.github.suqi8.coui.kmp.icon.extended.Layers
import io.github.suqi8.coui.kmp.icon.extended.Refresh
import io.github.suqi8.coui.kmp.icon.extended.Report
import io.github.suqi8.coui.kmp.icon.extended.Scan
import io.github.suqi8.coui.kmp.icon.extended.Stopwatch
import io.github.suqi8.coui.kmp.icon.extended.Trim
import io.github.suqi8.coui.kmp.icon.extended.Tune
import io.github.prism.ui.PrismListGroup
import io.github.prism.ui.PrismListRow
import io.github.prism.ui.PrismModalSheet

/**
 * 「下载中」这一页：从设置里搬出来的一组下载引擎参数。
 *
 * 目录、并发、线程、限速、分片、错误重试都在这里，底栏第三格进来改；设置页只留
 * 通知 / 选项 / 界面 / 应用这些跟 App 本身有关的东西。
 */
@Composable
fun DownloadSettingsScreen(onTab: (Int) -> Unit) {
    val i = LocalI18n.current
    val context = LocalContext.current
    val engine by SettingsStore.state.collectAsState()
    var showFolderPicker by remember { mutableStateOf(false) }
    var pendingFolder by remember { mutableStateOf<String?>(null) }
    val storagePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) pendingFolder?.let { path ->
            SettingsStore.update { it.copy(downloadFolder = path) }
        }
        pendingFolder = null
    }
    var minThread by rememberSaveable { mutableIntStateOf(128) }
    var maxErrors by rememberSaveable { mutableIntStateOf(5) }
    var pauseAfter by rememberSaveable { mutableIntStateOf(10) }
    var autoResume by rememberSaveable { mutableStateOf(true) }
    var createEmpty by rememberSaveable { mutableStateOf(true) }
    var smartDownload by rememberSaveable { mutableStateOf(true) }

    RootPage(
        title = i.t("Engine"),
        subtitle = i.t("Engine settings"),
        tab = TAB_DOWNLOADING,
        onTab = onTab,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .verticalScroll(rememberScrollState())
                .padding(bottom = padding.calculateBottomPadding()),
        ) {
            Spacer(Modifier.height(4.dp))
            PrismListGroup {
                PrefArrow(
                    title = i.t("Folder for files"),
                    icon = COUIIcons.Folder,
                    summary = DownloadDirs.current(context),
                    onClick = { showFolderPicker = true },
                )
                PrefStepper(
                    title = i.t("Simultaneous downloads"),
                    icon = COUIIcons.Layers,
                    value = engine.simultaneous,
                    valueText = "${engine.simultaneous}",
                    range = 1..8,
                    onValueChange = { value ->
                        SettingsStore.update { it.copy(simultaneous = value) }
                    },
                )
                PrefStepper(
                    title = i.t("Threads per download"),
                    icon = COUIIcons.HorizontalSplit,
                    value = engine.threads,
                    valueText = "${engine.threads}",
                    range = 1..16,
                    onValueChange = { value ->
                        SettingsStore.update { it.copy(threads = value) }
                    },
                )
                PrefStepper(
                    title = i.t("Download speed"),
                    icon = COUIIcons.Tune,
                    value = engine.speedLimitMbps,
                    valueText = if (engine.speedLimitMbps == 0) {
                        i.t("Unlimited")
                    } else {
                        "${engine.speedLimitMbps} MB/s"
                    },
                    range = 0..20,
                    onValueChange = { value ->
                        SettingsStore.update { it.copy(speedLimitMbps = value) }
                    },
                    presets = listOf(0, 1, 2, 3, 5, 8, 10, 15, 20),
                    presetLabel = { value ->
                        if (value == 0) i.t("Unlimited") else "$value MB/s"
                    },
                )
                PrefStepper(
                    title = i.t("Minimum size of thread"),
                    icon = COUIIcons.Trim,
                    value = minThread,
                    valueText = i.f("%d kbyte", minThread),
                    range = 16..1024,
                    step = 16,
                    onValueChange = { minThread = it },
                    presets = listOf(16, 32, 64, 128, 256, 512, 1024),
                    presetLabel = { value -> i.f("%d kbyte", value) },
                )
                PrefStepper(
                    title = i.t("Maximum number of errors"),
                    icon = COUIIcons.Report,
                    value = maxErrors,
                    valueText = i.f("%d errors", maxErrors),
                    range = 1..20,
                    onValueChange = { maxErrors = it },
                )
                PrefStepper(
                    title = i.t("Pause after error"),
                    icon = COUIIcons.Stopwatch,
                    value = pauseAfter,
                    valueText = i.f("%d sec.", pauseAfter),
                    range = 0..60,
                    onValueChange = { pauseAfter = it },
                    presets = listOf(0, 5, 10, 15, 30, 60),
                    presetLabel = { value -> i.f("%d sec.", value) },
                )
                PrefSwitch(
                    title = i.t("Auto-resume"),
                    icon = COUIIcons.Refresh,
                    summary = i.t("after error occurs and break connection"),
                    checked = autoResume,
                    onCheckedChange = { autoResume = it },
                )
                PrefSwitch(
                    title = i.t("Create empty file"),
                    icon = COUIIcons.Create,
                    summary = i.t("to accelerate downloading"),
                    checked = createEmpty,
                    onCheckedChange = { createEmpty = it },
                )
                PrefSwitch(
                    title = i.t("Smart download"),
                    icon = COUIIcons.Scan,
                    summary = i.t("Multi-threading · automatic retry"),
                    checked = smartDownload,
                    onCheckedChange = { smartDownload = it },
                    last = true,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showFolderPicker) {
        val options = DownloadDirs.choices(context)
        PrismModalSheet(onDismissRequest = { showFolderPicker = false }) {
            SheetTitle(i.t("Folder for files"), DownloadDirs.current(context))
            PrismListGroup {
                options.forEachIndexed { index, (label, path) ->
                    PrismListRow(
                        title = label,
                        subtitle = path,
                        showDivider = index != options.lastIndex,
                        onClick = {
                            showFolderPicker = false
                            val publicFolder = DownloadDirs.isPublicPath(context, path)
                            val needsPermission = publicFolder &&
                                Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                                ) != PackageManager.PERMISSION_GRANTED
                            if (needsPermission) {
                                pendingFolder = path
                                storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            } else {
                                SettingsStore.update { it.copy(downloadFolder = path) }
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
