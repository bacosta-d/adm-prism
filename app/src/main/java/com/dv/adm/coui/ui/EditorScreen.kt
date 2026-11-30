package com.dv.adm.coui.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.dv.adm.coui.download.DownloadDirs
import com.dv.adm.coui.i18n.LocalI18n
import com.dv.adm.coui.model.DownloadItem
import com.dv.adm.coui.model.DownloadStatus
import com.dv.adm.coui.model.FileKind
import com.dv.adm.coui.model.fileNameFromUrl
import com.dv.adm.coui.model.kindForName
import com.dv.adm.coui.settings.SettingsStore
import io.github.prism.ui.PrismButton
import io.github.prism.ui.PrismListGroup
import io.github.prism.ui.PrismModalSheet
import io.github.prism.ui.PrismTonalButton

/** 编辑器打开的对象：null id 表示新建。 */
data class EditorTarget(val id: Long?, val prefillUrl: String? = null)

/**
 * 新建 / 编辑一条下载——和「选项」一样是底部面板，不再是一整页。
 *
 * 面板里就是：标题、链接与文件名、目录 / 类型 / 高级三行，最底下一对按钮。
 */
@Composable
fun EditorScreen(
    existing: DownloadItem?,
    initialUrl: String? = null,
    onSave: (DownloadItem) -> Unit,
    onCancel: () -> Unit,
    onOpenProperties: (Long) -> Unit,
) {
    val i = LocalI18n.current
    var link by rememberSaveable { mutableStateOf(existing?.url ?: initialUrl.orEmpty()) }
    var autoName by rememberSaveable {
        mutableStateOf(initialUrl?.let(::fileNameFromUrl).orEmpty())
    }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: autoName) }
    var nameManual by rememberSaveable { mutableStateOf(false) }
    var kindManual by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val engine by SettingsStore.state.collectAsState()
    // Settings owns the folder; recompute whenever the stored value changes.
    val defaultFolder = remember(engine.downloadFolder) { DownloadDirs.current(context) }
    var folder by rememberSaveable {
        mutableStateOf(existing?.path?.substringBeforeLast('/')?.plus('/') ?: defaultFolder)
    }
    var kindIndex by rememberSaveable {
        mutableStateOf(
            existing?.kind?.ordinal
                ?: kindForName(autoName).ordinal,
        )
    }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var path by rememberSaveable { mutableStateOf(existing?.path ?: "") }
    var userAgent by rememberSaveable { mutableStateOf("") }
    var checksum by rememberSaveable { mutableStateOf("") }
    val kind = FileKind.entries[kindIndex]

    // The name and type follow the URL until the user edits them by hand.
    LaunchedEffect(link) {
        val derived = fileNameFromUrl(link)
        if (!nameManual || name.isBlank() || name == autoName) {
            name = derived
            autoName = derived
        }
        if (!kindManual) {
            kindIndex = kindForName(derived).ordinal
        }
    }

    fun buildItem(): DownloadItem {
        val cleanName = name.ifBlank { fileNameFromUrl(link) }
        val resolvedKind = if (kindManual) kind else kindForName(cleanName)
        val fullPath = path.ifBlank { folder + cleanName }
        return (existing ?: DownloadItem(
            id = System.currentTimeMillis(),
            name = cleanName,
            url = link,
            path = fullPath,
            sizeBytes = 0L,
            downloadedBytes = 0L,
            status = DownloadStatus.Queued,
            kind = resolvedKind,
        )).copy(
            name = cleanName,
            url = link,
            path = fullPath,
            kind = resolvedKind,
            status = DownloadStatus.Queued,
            speedBps = 0L,
            sizeBytes = existing?.sizeBytes ?: 0L,
            downloadedBytes = existing?.downloadedBytes ?: 0L,
        )
    }

    PrismModalSheet(onDismissRequest = onCancel, skipPartiallyExpanded = true) {
        SheetTitle(
            text = i.t("Editor"),
            subtitle = if (existing == null) i.t("New download") else existing.name,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            PrismListGroup {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    FieldLabel(i.t("Link"))
                    PrismField(
                        value = link,
                        onValueChange = { link = it },
                        placeholder = "https://",
                        imeAction = ImeAction.Next,
                    )
                    Spacer(Modifier.height(12.dp))
                    FieldLabel(i.t("Name"))
                    PrismField(
                        value = name,
                        onValueChange = {
                            name = it
                            nameManual = it.isNotBlank()
                        },
                        placeholder = i.t("file name"),
                    )
                }
                PrefArrow(
                    title = i.t("Folder for files"),
                    summary = folder.trimEnd('/').substringAfterLast('/') + "/",
                    onClick = { folder = defaultFolder },
                )
                PrefArrow(
                    title = i.t("Type"),
                    summary = i.t(kind.label),
                    onClick = {
                        kindIndex = (kindIndex + 1) % FileKind.entries.size
                        kindManual = true
                    },
                )
                if (existing != null) {
                    PrefArrow(
                        title = i.t("Properties"),
                        summary = i.t("Size, times and the exact path"),
                        onClick = { onOpenProperties(existing.id) },
                    )
                }
                PrefSwitch(
                    title = i.t("Advanced (path, speed, etc.)"),
                    summary = i.t("Path, threads, UA, checksum"),
                    checked = advanced,
                    onCheckedChange = { advanced = it },
                    last = true,
                )
            }

            if (advanced) {
                PrismListGroup {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        FieldLabel(i.t("Path"))
                        PrismField(
                            value = path,
                            onValueChange = { path = it },
                            placeholder = i.t("full path"),
                        )
                        Spacer(Modifier.height(12.dp))
                        FieldLabel(i.t("User-Agent"))
                        PrismField(
                            value = userAgent,
                            onValueChange = { userAgent = it },
                            placeholder = i.t("custom User-Agent"),
                        )
                        Spacer(Modifier.height(12.dp))
                        FieldLabel(i.t("Checksum"))
                        PrismField(
                            value = checksum,
                            onValueChange = { checksum = it },
                            placeholder = "sha-256",
                        )
                    }
                }
                PrefNote(i.t("Threads and speed limit follow Settings → Downloading."))
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PrismTonalButton(text = i.t("Cancel"), onClick = onCancel)
            Spacer(Modifier.weight(1f))
            PrismButton(
                text = i.t("Start"),
                onClick = { onSave(buildItem()) },
                enabled = link.isNotBlank(),
            )
        }
    }
}
