package com.dv.adm.coui.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dv.adm.coui.i18n.LocalI18n
import com.dv.adm.coui.model.DownloadItem
import com.dv.adm.coui.model.DownloadStatus
import com.dv.adm.coui.model.formatSize
import com.dv.adm.coui.model.formatSpeed
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Edit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

private fun formatDate(timestamp: Long): String = dateFormat.format(Date(timestamp))

/** 一条下载的属性页：状态、地址、大小、时间。 */
@Composable
fun PropScreen(
    item: DownloadItem?,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
) {
    val i = LocalI18n.current
    DetailPage(
        title = i.t("Properties"),
        subtitle = item?.name ?: "",
        onBack = onBack,
        actions = {
            if (item != null) {
                BarCircleIcon(COUIIcons.Edit, i.t("Edit")) { onEdit(item.id) }
            }
        },
    ) { padding ->
        if (item == null) {
            Spacer(Modifier.height(padding.calculateTopPadding()))
            return@DetailPage
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .verticalScroll(rememberScrollState())
                .padding(bottom = padding.calculateBottomPadding()),
        ) {
            Spacer(Modifier.height(4.dp))
            PrefGroup(i.t("General")) {
                PrefValue(i.t("Status"), i.t(item.status.label))
                PrefValue(i.t("Name"), item.name)
                PrefValue(i.t("Type"), i.t(item.kind.label))
                PrefValue(i.t("Path"), item.path)
                PrefValue(i.t("Url"), item.url, last = true)
            }
            PrefGroup(i.t("Size")) {
                PrefValue(i.t("Size"), formatSize(item.sizeBytes))
                PrefValue(
                    i.t("Downloaded"),
                    "${formatSize(item.downloadedBytes)} (${(item.progress * 100).toInt()}%)",
                )
                PrefValue(i.t("Remaining"), formatSize(item.remainingBytes))
                PrefValue(
                    i.t("Speed"),
                    when (item.status) {
                        DownloadStatus.Downloading -> formatSpeed(item.speedBps)
                        DownloadStatus.Finished -> "—"
                        else -> "0 KB/s"
                    },
                )
                PrefValue(i.t("Creation time"), formatDate(item.addedAt))
                PrefValue(i.t("Starting time"), formatDate(item.addedAt + 3_000L))
                PrefValue(
                    i.t("Finishing time"),
                    if (item.status == DownloadStatus.Finished) formatDate(item.addedAt + 1000L * 60 * 42) else "—",
                    last = true,
                )
            }
            if (item.message != null) {
                PrefGroup(i.t("Message")) {
                    PrefValue(i.t("Message"), item.message!!, last = true)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
