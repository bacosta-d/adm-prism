package com.dv.adm.coui.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dv.adm.coui.download.FloatingWindowService
import com.dv.adm.coui.i18n.LocalI18n
import com.dv.adm.coui.settings.SettingsStore
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Messages
import io.github.suqi8.coui.kmp.icon.extended.MoreCircle
import io.github.suqi8.coui.kmp.icon.extended.Show
import io.github.suqi8.coui.kmp.icon.extended.Alarm
import io.github.suqi8.coui.kmp.icon.extended.VolumeUp
import io.github.suqi8.coui.kmp.icon.extended.Background
import io.github.suqi8.coui.kmp.icon.extended.Carrier
import io.github.suqi8.coui.kmp.icon.extended.GridView
import io.github.suqi8.coui.kmp.icon.extended.Pin
import io.github.suqi8.coui.kmp.icon.extended.Close2
import io.github.suqi8.coui.kmp.icon.extended.ListView
import io.github.suqi8.coui.kmp.icon.extended.Theme
import io.github.suqi8.coui.kmp.icon.extended.Translate
import io.github.suqi8.coui.kmp.icon.extended.AddCircle
import io.github.suqi8.coui.kmp.icon.extended.VerticalSplit
import io.github.suqi8.coui.kmp.icon.extended.Unlock
import io.github.suqi8.coui.kmp.icon.extended.Info

/**
 * 设置页：prism 的分段卡片，一行一件事。
 *
 * 这一页是三个根页面之一，所以左上角没有返回箭头——回下载列表点底栏。
 */
@Composable
fun SettingsScreen(
    themeMode: Int,
    onThemeModeChange: (Int) -> Unit,
    onTab: (Int) -> Unit,
) {
    val i = LocalI18n.current
    val context = LocalContext.current
    val overlayLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val granted = Settings.canDrawOverlays(context)
        SettingsStore.update { it.copy(floatingWindow = granted) }
        if (granted) FloatingWindowService.start(context)
    }
    val engine by SettingsStore.state.collectAsState()
    var notifications by rememberSaveable { mutableStateOf(true) }
    var popupMessages by rememberSaveable { mutableStateOf(true) }
    var serviceIcon by rememberSaveable { mutableStateOf(true) }
    var vibration by rememberSaveable { mutableStateOf(true) }
    var sounds by rememberSaveable { mutableStateOf(false) }

    var autoStart by rememberSaveable { mutableStateOf(true) }
    var onlyWifi by rememberSaveable { mutableStateOf(false) }
    var rememberFolder by rememberSaveable { mutableStateOf(true) }
    var exitAfterFinish by rememberSaveable { mutableStateOf(false) }

    var keepScreenOn by rememberSaveable { mutableStateOf(false) }
    var floatingButton by rememberSaveable { mutableStateOf(true) }
    var showAbout by remember { mutableStateOf(false) }

    RootPage(
        title = i.t("Settings"),
        subtitle = "ADM · prism",
        tab = TAB_SETTINGS,
        onTab = onTab,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .verticalScroll(rememberScrollState())
                .padding(bottom = padding.calculateBottomPadding()),
        ) {
            PrefGroup(i.t("Notifications")) {
                PrefSwitch(
                    title = i.t("Notifications"),
                    icon = COUIIcons.Messages,
                    checked = notifications,
                    onCheckedChange = { notifications = it },
                )
                PrefSwitch(
                    title = i.t("Pop-up messages"),
                    icon = COUIIcons.MoreCircle,
                    summary = i.t("after finishing"),
                    checked = popupMessages,
                    onCheckedChange = { popupMessages = it },
                )
                PrefSwitch(
                    title = i.t("Service icon"),
                    icon = COUIIcons.Show,
                    summary = i.t("in Notification Bar"),
                    checked = serviceIcon,
                    onCheckedChange = { serviceIcon = it },
                )
                PrefSwitch(
                    title = i.t("Vibration"),
                    icon = COUIIcons.Alarm,
                    checked = vibration,
                    onCheckedChange = { vibration = it },
                )
                PrefSwitch(
                    title = i.t("Sounds"),
                    icon = COUIIcons.VolumeUp,
                    checked = sounds,
                    onCheckedChange = { sounds = it },
                    last = true,
                )
            }

            PrefGroup(i.t("Options")) {
                PrefSwitch(
                    title = i.t("Auto-start service"),
                    icon = COUIIcons.Background,
                    summary = i.t("after turning on phone"),
                    checked = autoStart,
                    onCheckedChange = { autoStart = it },
                )
                PrefSwitch(
                    title = i.t("Only via Wi-Fi"),
                    icon = COUIIcons.Carrier,
                    summary = i.t("ignore mobile internet"),
                    checked = onlyWifi,
                    onCheckedChange = { onlyWifi = it },
                )
                PrefSwitch(
                    title = i.t("Remember this folder"),
                    icon = COUIIcons.Pin,
                    checked = rememberFolder,
                    onCheckedChange = { rememberFolder = it },
                )
                PrefSwitch(
                    title = i.t("Exit after finishing"),
                    icon = COUIIcons.Close2,
                    checked = exitAfterFinish,
                    onCheckedChange = { exitAfterFinish = it },
                )
                PrefSwitch(
                    title = i.t("Single list"),
                    icon = COUIIcons.ListView,
                    summary = i.t("one card; off splits into in-progress and finished"),
                    checked = engine.singleList,
                    onCheckedChange = { checked ->
                        SettingsStore.update { it.copy(singleList = checked) }
                    },
                    last = true,
                )
            }

            PrefGroup(i.t("Interface")) {
                PrefAccent(
                    title = i.t("Accent color"),
                    icon = COUIIcons.Theme,
                    selected = engine.accent,
                    onSelect = { key -> SettingsStore.update { it.copy(accent = key) } },
                )
                PrefChoice(
                    title = i.t("Theme"),
                    icon = COUIIcons.Background,
                    value = listOf(i.t("System"), i.t("Light"), i.t("Dark"))[themeMode.coerceIn(0, 2)],
                    options = listOf(i.t("System"), i.t("Light"), i.t("Dark")),
                    selectedIndex = themeMode,
                    onSelectIndex = onThemeModeChange,
                )
                PrefChoice(
                    title = i.t("Language"),
                    icon = COUIIcons.Translate,
                    value = listOf(i.t("System"), "English", "中文")[
                        when (engine.language) {
                            "en" -> 1
                            "zh" -> 2
                            else -> 0
                        },
                    ],
                    options = listOf(i.t("System"), "English", "中文"),
                    selectedIndex = when (engine.language) {
                        "en" -> 1
                        "zh" -> 2
                        else -> 0
                    },
                    onSelectIndex = { index ->
                        SettingsStore.update {
                            it.copy(
                                language = when (index) {
                                    1 -> "en"
                                    2 -> "zh"
                                    else -> "system"
                                },
                            )
                        }
                    },
                )
                PrefSwitch(
                    title = i.t("Floating button"),
                    icon = COUIIcons.AddCircle,
                    summary = if (floatingButton) i.t("in right-bottom corner") else i.t("hidden"),
                    checked = floatingButton,
                    onCheckedChange = { floatingButton = it },
                )
                PrefSwitch(
                    title = i.t("Floating window"),
                    icon = COUIIcons.VerticalSplit,
                    summary = if (Settings.canDrawOverlays(context)) {
                        i.t("Show downloads over all windows")
                    } else {
                        i.t("Overlay permission is required")
                    },
                    checked = engine.floatingWindow && Settings.canDrawOverlays(context),
                    onCheckedChange = { checked ->
                        if (checked) {
                            if (Settings.canDrawOverlays(context)) {
                                SettingsStore.update { it.copy(floatingWindow = true) }
                                FloatingWindowService.start(context)
                            } else {
                                runCatching {
                                    overlayLauncher.launch(
                                        Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${context.packageName}"),
                                        ),
                                    )
                                }
                            }
                        } else {
                            SettingsStore.update { it.copy(floatingWindow = false) }
                            FloatingWindowService.stop(context)
                        }
                    },
                )
                PrefSwitch(
                    title = i.t("Keep the Screen On"),
                    icon = COUIIcons.Unlock,
                    checked = keepScreenOn,
                    onCheckedChange = { keepScreenOn = it },
                    last = true,
                )
            }

            PrefGroup(i.t("App")) {
                PrefArrow(
                    title = i.t("About"),
                    icon = COUIIcons.Info,
                    summary = i.t("Version 9.0 · prism"),
                    onClick = { showAbout = true },
                    last = true,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showAbout) {
        AlertChoice(
            title = "ADM",
            message = i.t("An interface-only migration of Advanced Download Manager 9.0 to the prism design system."),
            actions = listOf(i.t("Close") to {}),
            onDismiss = { showAbout = false },
        )
    }
}
