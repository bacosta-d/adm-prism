package com.dv.adm.coui.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dv.adm.coui.i18n.LocalI18n
import io.github.prism.ui.ListInset
import io.github.prism.ui.PrismButton
import io.github.prism.ui.PrismListGroup
import io.github.prism.ui.PrismListRow
import io.github.prism.ui.PrismModalSheet
import io.github.prism.ui.PrismTonalButton
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Add
import io.github.suqi8.coui.kmp.icon.extended.Delete

private data class Site(
    val name: String,
    val host: String,
    val threads: Int = 8,
    val authorization: Boolean = false,
)

/** 站点管理：每个 host 一套线程数、User-Agent 和授权。 */
@Composable
fun SiteScreen(onBack: () -> Unit) {
    val i = LocalI18n.current
    val sites = remember {
        mutableStateListOf(
            Site("Ubuntu", "releases.ubuntu.com", 8),
            Site("Google", "dl.google.com", 16),
            Site("GitHub", "github.com", 4, authorization = true),
        )
    }
    var editing by remember { mutableStateOf<Site?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    DetailPage(
        title = i.t("Site manager"),
        subtitle = i.f("%d sites", sites.size),
        onBack = onBack,
        actions = {
            BarCircleIcon(COUIIcons.Add, i.t("Add site")) {
                editing = null
                showEditor = true
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = padding.calculateBottomPadding() + 16.dp),
            ) {
                item {
                    io.github.prism.ui.PrismSectionHeader(title = i.t("Sites"))
                }
                item {
                    // 和参考图一样：一整个卡片装下所有行，行间一条发丝线。
                    PrismListGroup {
                        sites.forEachIndexed { index, site ->
                            PrismListRow(
                                title = site.name,
                                subtitle = "${site.host} · ${site.threads} threads" +
                                    if (site.authorization) " · authorization" else "",
                                showDivider = index != sites.lastIndex,
                                onClick = {
                                    editing = site
                                    showEditor = true
                                },
                                trailing = {
                                    io.github.prism.ui.PrismGlyphs.Chevron(
                                        color = io.github.prism.ui.LocalPrismColors.current.onSurfaceVariant,
                                        size = 16.dp,
                                    )
                                },
                            )
                        }
                    }
                }
                item {
                    PrefNote(
                        i.t(
                            "Profiles store User-Agent, threads and authorization per host, " +
                                "matching ADM's site manager.",
                        ),
                    )
                }
            }
        }
    }

    if (showEditor) {
        val target = editing
        var name by remember(target) { mutableStateOf(target?.name ?: "") }
        var host by remember(target) { mutableStateOf(target?.host ?: "") }
        PrismModalSheet(onDismissRequest = { showEditor = false }) {
            SheetTitle(
                if (target == null) i.t("New site") else i.t("Edit site"),
                i.t("Per-host threads, User-Agent and authorization"),
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = ListInset.margin())) {
                FieldLabel(i.t("Name"))
                PrismField(value = name, onValueChange = { name = it }, placeholder = i.t("Name"))
                Spacer(Modifier.height(12.dp))
                FieldLabel(i.t("Host"))
                PrismField(value = host, onValueChange = { host = it }, placeholder = i.t("Host"))
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (target != null) {
                        PrismTonalButton(
                            text = i.t("Delete"),
                            onClick = {
                                sites.remove(target)
                                showEditor = false
                            },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    PrismTonalButton(text = i.t("Cancel"), onClick = { showEditor = false })
                    PrismButton(
                        text = i.t("Save"),
                        onClick = {
                            if (target == null) {
                                sites.add(Site(name.ifBlank { host }, host.ifBlank { "example.com" }))
                            } else {
                                val index = sites.indexOf(target)
                                if (index >= 0) sites[index] = target.copy(name = name, host = host)
                            }
                            showEditor = false
                        },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
