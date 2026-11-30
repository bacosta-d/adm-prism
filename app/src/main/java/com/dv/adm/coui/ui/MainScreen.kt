package com.dv.adm.coui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dv.adm.coui.i18n.I18n
import com.dv.adm.coui.i18n.LocalI18n
import com.dv.adm.coui.model.DownloadItem
import com.dv.adm.coui.model.DownloadStatus
import com.dv.adm.coui.model.formatDuration
import com.dv.adm.coui.model.formatSize
import com.dv.adm.coui.model.formatSpeed
import com.dv.adm.coui.settings.SettingsStore
import io.github.prism.ui.ListInset
import io.github.prism.ui.LocalPrismColors
import io.github.prism.ui.LocalPrismSurface
import io.github.prism.ui.PrismEmptyState
import io.github.prism.ui.PrismHairline
import io.github.prism.ui.PrismPressSurface
import io.github.prism.ui.PrismSectionHeader
import io.github.prism.ui.PrismGlyphs
import io.github.prism.ui.PrismType
import io.github.prism.ui.floating
import io.github.prism.ui.listRowShape
import io.github.prism.ui.squircle
import io.github.prism.ui.tabular
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Add
import io.github.suqi8.coui.kmp.icon.extended.Copy
import io.github.suqi8.coui.kmp.icon.extended.Delete
import io.github.suqi8.coui.kmp.icon.extended.Folder
import io.github.suqi8.coui.kmp.icon.extended.More
import io.github.suqi8.coui.kmp.icon.extended.Ok
import io.github.suqi8.coui.kmp.icon.extended.Refresh
import io.github.suqi8.coui.kmp.icon.extended.SelectAll
import io.github.suqi8.coui.kmp.icon.extended.Share

/**
 * 下载列表这一页。
 *
 * 顶部不再是那条独立的工具栏：标题在左，选项（添加 / 搜索 / 更多）就在标题栏右侧，
 * 下面一个分段控件切标签，底部是 下载 / 浏览器 / 设置 的悬浮 dock。
 */
@Composable
fun MainScreen(
    items: List<DownloadItem>,
    onAdd: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDownloading: () -> Unit,
    onOpenSites: () -> Unit,
    onOpenFilter: () -> Unit,
    onOpenProperties: (Long) -> Unit,
    onOpenFile: (Long) -> Unit,
    onPause: (Long) -> Unit,
    onResume: (Long) -> Unit,
    onDelete: (Set<Long>, Boolean) -> Unit,
    onRestart: (Set<Long>) -> Unit,
    onStartAll: () -> Unit,
    onStopAll: () -> Unit,
    onClear: (DownloadStatus?) -> Unit,
) {
    val i = LocalI18n.current
    val context = LocalContext.current
    val engine by SettingsStore.state.collectAsState()
    var query by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<Long>() }

    val visible = items.filter { item ->
        query.isBlank() || item.name.contains(query, ignoreCase = true) ||
            item.url.contains(query, ignoreCase = true)
    }

    val activeCount = items.count { it.status == DownloadStatus.Downloading }
    val totalSpeed = items.filter { it.status == DownloadStatus.Downloading }.sumOf { it.speedBps }
    val subtitle = if (activeCount == 0) {
        i.t("No active downloads")
    } else {
        i.f("%d downloading · %s", activeCount, formatSpeed(totalSpeed))
    }

    RootPage(
        title = if (selected.isEmpty()) "ADM" else i.f("%d selected", selected.size),
        subtitle = if (selected.isEmpty()) subtitle else null,
        leading = if (selected.isEmpty()) {
            null
        } else {
            {
                val colors = LocalPrismColors.current
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(colors.floating)
                        .clickableNoRipple { selected.clear() },
                    contentAlignment = Alignment.Center,
                ) {
                    PrismGlyphs.Close(color = colors.onSurface, size = 16.dp)
                }
            }
        },
        actions = {
            if (selected.isEmpty()) {
                BarActionGroup {
                    BarGlyph(i.t("Search"), onClick = { showSearch = !showSearch }) {
                        PrismGlyphs.Search(color = LocalPrismColors.current.onSurface, size = 20.dp)
                    }
                    BarIcon(COUIIcons.More, i.t("More")) { showMenu = true }
                }
                BarCircleIcon(COUIIcons.Add, i.t("Add download"), onClick = onAdd)
            } else {
                BarActionGroup {
                    BarIcon(COUIIcons.SelectAll, i.t("Select all")) {
                        selected.clear()
                        selected.addAll(visible.map { it.id })
                    }
                    BarIcon(COUIIcons.More, i.t("More")) { showMenu = true }
                }
            }
        },
        tab = TAB_DOWNLOADS,
        onTab = { index ->
            when (index) {
                TAB_DOWNLOADING -> onOpenDownloading()
                TAB_SETTINGS -> onOpenSettings()
            }
        },
        floating = {
            if (selected.isNotEmpty()) {
                SelectionBar(
                    onDelete = { confirmDelete = true },
                    onRestart = {
                        onRestart(selected.toSet())
                        selected.clear()
                    },
                    onShare = {
                        DownloadActions.share(context, visible.filter { it.id in selected })
                        selected.clear()
                    },
                    onCopy = {
                        DownloadActions.copyLinks(context, visible.filter { it.id in selected })
                        selected.clear()
                    },
                    onFolder = {
                        visible.firstOrNull { it.id in selected }?.let {
                            DownloadActions.openFolder(context, it)
                        }
                        selected.clear()
                    },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            if (showSearch) {
                Box(Modifier.padding(horizontal = ListInset.margin(), vertical = 8.dp)) {
                    PrismSearchRow(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = i.t("Search"),
                    )
                }
            }

            if (visible.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(bottom = padding.calculateBottomPadding()),
                    contentAlignment = Alignment.Center,
                ) {
                    PrismEmptyState(
                        title = if (query.isBlank()) i.t("List is empty") else i.t("Nothing found"),
                        message = i.t("Tap + to add a download"),
                    )
                }
            } else {
                // 单列表关掉时按「进行中 / 已完成」分成两段，每段各自一张卡。
                val sections: List<Pair<String, List<DownloadItem>>> = if (engine.singleList) {
                    listOf("" to visible)
                } else {
                    listOf(
                        i.t("Downloading") to visible.filter { it.status != DownloadStatus.Finished },
                        i.t("Completed") to visible.filter { it.status == DownloadStatus.Finished },
                    ).filter { it.second.isNotEmpty() }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = ListInset.margin(),
                        end = ListInset.margin(),
                        top = 12.dp,
                        bottom = padding.calculateBottomPadding() + 12.dp,
                    ),
                ) {
                    sections.forEach { (sectionTitle, rows) ->
                        if (sectionTitle.isNotEmpty()) {
                            item(key = "header-$sectionTitle") {
                                PrismSectionHeader(title = sectionTitle)
                            }
                        }
                        itemsIndexed(rows, key = { _, item -> item.id }) { index, item ->
                            DownloadRow(
                                item = item,
                                selected = item.id in selected,
                                first = index == 0,
                                last = index == rows.lastIndex,
                                onClick = {
                                    if (selected.isEmpty()) {
                                        when (item.status) {
                                            DownloadStatus.Finished -> onOpenFile(item.id)
                                            DownloadStatus.Downloading,
                                            DownloadStatus.Queued -> onPause(item.id)
                                            DownloadStatus.Stopped -> onResume(item.id)
                                            else -> onOpenProperties(item.id)
                                        }
                                    } else {
                                        if (item.id in selected) selected.remove(item.id) else selected.add(item.id)
                                    }
                                },
                                onLongClick = {
                                    if (item.id in selected) selected.remove(item.id) else selected.add(item.id)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMenu) {
        ListDialog(
            title = i.t("Options"),
            entries = listOf(
                i.t("Start all") to onStartAll,
                i.t("Stop all") to onStopAll,
                i.t("Clear successful") to { onClear(DownloadStatus.Finished) },
                i.t("Clear failed") to { onClear(DownloadStatus.Error) },
                i.t("Category & sorting") to onOpenFilter,
                i.t("Site manager") to onOpenSites,
            ),
            onDismiss = { showMenu = false },
        )
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = i.t("Delete download?"),
            message = i.t("The download will be removed from the list. You can also delete the file from the folder."),
            confirmText = i.t("Delete"),
            dismissText = i.t("Cancel"),
            extraText = i.t("With file"),
            onExtra = {
                onDelete(selected.toSet(), true)
                selected.clear()
            },
            onConfirm = {
                onDelete(selected.toSet(), false)
                selected.clear()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/**
 * 列表里的一行：和参考图一样是「一张卡里的多行」——首行圆上角、末行圆下角，
 * 中间方角，行间一条从文字起点开始画的发丝线。
 */
@Composable
private fun DownloadRow(
    item: DownloadItem,
    selected: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val i = LocalI18n.current
    val colors = LocalPrismColors.current
    val level = LocalPrismSurface.current.next
    val fill = level.colorOf(colors)
    PrismPressSurface(
        shape = listRowShape(first = first, last = last),
        modifier = Modifier.fillMaxWidth(),
        fill = fill,
        delay = false,
        onClick = onClick,
        onLongClick = onLongClick,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selected) SelectionMark() else KindIcon(item.kind, size = 38)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = PrismType.BodyEmphasized,
                        color = if (selected) colors.primary else colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subline(item, i),
                        style = PrismType.Footnote.tabular(),
                        color = if (item.status == DownloadStatus.Error) {
                            colors.destructive
                        } else {
                            colors.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (item.status == DownloadStatus.Finished) {
                    // 已完成就是一颗勾，不再用文字占位。
                    Box(
                        Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        PrismGlyphs.Check(color = colors.onPrimary, size = 13.dp)
                    }
                } else {
                    Text(
                        text = statusText(item, i),
                        style = PrismType.Footnote.tabular(),
                        color = when (item.status) {
                            DownloadStatus.Downloading -> colors.primary
                            DownloadStatus.Error -> colors.destructive
                            else -> colors.onSurfaceVariant
                        },
                        maxLines = 1,
                    )
                }
            }
            val active = item.status == DownloadStatus.Downloading ||
                item.status == DownloadStatus.Queued ||
                item.status == DownloadStatus.Creating
            if (item.status != DownloadStatus.Finished) {
                SegmentedProgressBar(
                    progress = item.progress,
                    slotProgress = item.slots.takeIf { fills ->
                        fills.isNotEmpty() &&
                            item.status != DownloadStatus.Finished &&
                            fills.any { it < 0.999f }
                    },
                    animated = item.status == DownloadStatus.Downloading,
                    height = if (active) 3.dp else 2.dp,
                    trackColor = colors.onSurfaceVariant.copy(alpha = 0.18f),
                    doneColor = colors.primary.copy(alpha = 0.55f),
                    modifier = Modifier.padding(start = 66.dp, end = 12.dp, bottom = 10.dp),
                )
            }
            if (!last) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 66.dp, end = 0.dp),
                ) {
                    PrismHairline()
                }
            }
        }
    }
}

/** 第二行：大小；跑着的时候是速度 + 剩余时间。 */
private fun subline(item: DownloadItem, i: I18n): String {
    val size = when {
        item.sizeBytes > 0L -> i.f("%s of %s", formatSize(item.downloadedBytes), formatSize(item.sizeBytes))
        item.downloadedBytes > 0L -> formatSize(item.downloadedBytes)
        else -> ""
    }
    return when (item.status) {
        DownloadStatus.Downloading -> listOf(
            formatSpeed(item.speedBps),
            i.f("%s left", formatDuration(item.etaSeconds)),
            size,
        ).filter { it.isNotBlank() }.joinToString(" · ")
        DownloadStatus.Error -> item.message ?: i.t("unknown error")
        DownloadStatus.Stopped -> size
        else -> size
    }
}

/** 右侧那行状态：下载中只给百分比，完成 / 队列 / 暂停给短词。 */
private fun statusText(item: DownloadItem, i: I18n): String = when (item.status) {
    DownloadStatus.Downloading -> "${(item.progress * 100).toInt()}%"
    DownloadStatus.Finished -> i.t("Completed")
    DownloadStatus.Queued -> i.t("Queued")
    DownloadStatus.Stopped -> i.t("Paused")
    DownloadStatus.Error -> i.t("Error")
    DownloadStatus.Creating -> i.t("Creating")
}

@Composable
private fun SelectionMark() {
    val colors = LocalPrismColors.current
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(squircle(12.dp))
            .background(colors.primary),
        contentAlignment = Alignment.Center,
    ) {
        Icon(COUIIcons.Ok, "Selected", Modifier.size(20.dp), tint = colors.onPrimary)
    }
}

/** 选中多项时浮在 dock 上方的一排动作。 */
@Composable
private fun SelectionBar(
    onDelete: () -> Unit,
    onRestart: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onFolder: () -> Unit,
) {
    val i = LocalI18n.current
    val colors = LocalPrismColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ListInset.margin(), vertical = 8.dp)
            .clip(squircle(24.dp))
            .background(colors.floating)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SelectionAction(COUIIcons.Delete, i.t("Delete"), onDelete, Modifier.weight(1f))
        SelectionAction(COUIIcons.Refresh, i.t("Restart"), onRestart, Modifier.weight(1f))
        SelectionAction(COUIIcons.Share, i.t("Share"), onShare, Modifier.weight(1f))
        SelectionAction(COUIIcons.Copy, i.t("Copy link"), onCopy, Modifier.weight(1f))
        SelectionAction(COUIIcons.Folder, i.t("Open folder"), onFolder, Modifier.weight(1f))
    }
}

@Composable
private fun SelectionAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalPrismColors.current
    PrismPressSurface(
        shape = squircle(18.dp),
        modifier = modifier.height(56.dp),
        delay = false,
        onClick = onClick,
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(icon, label, Modifier.size(20.dp), tint = colors.onSurface)
            Spacer(Modifier.height(3.dp))
            Text(
                text = label,
                style = PrismType.Caption2,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** 搜索框：prism 的胶囊，一行输入。 */
@Composable
private fun PrismSearchRow(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
) {
    val colors = LocalPrismColors.current
    val level = LocalPrismSurface.current.next
    Box(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(squircle(22.dp))
            .background(level.colorOf(colors))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            io.github.prism.ui.PrismGlyphs.Search(color = colors.onSurfaceVariant, size = 18.dp)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(placeholder, style = PrismType.Body, color = colors.onSurfaceVariant, maxLines = 1)
                }
                androidx.compose.foundation.text.BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = PrismType.Body.copy(color = colors.onSurface),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (value.isNotEmpty()) {
                Box(
                    Modifier
                        .size(24.dp)
                        .clickableNoRipple { onValueChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    PrismGlyphs.Close(color = colors.onSurfaceVariant, size = 12.dp)
                }
            }
        }
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)
