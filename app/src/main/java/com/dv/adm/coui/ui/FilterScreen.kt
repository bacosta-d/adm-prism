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
import com.dv.adm.coui.model.FileKind
import com.dv.adm.coui.model.SortMode
import com.dv.adm.coui.model.TimeFilter

/** 分类与排序：类型多选、排序方式、升降序、时间范围。 */
@Composable
fun FilterScreen(
    categories: Set<FileKind>,
    onCategoriesChange: (Set<FileKind>) -> Unit,
    sortMode: SortMode,
    onSortModeChange: (SortMode) -> Unit,
    ascending: Boolean,
    onAscendingChange: (Boolean) -> Unit,
    timeFilter: TimeFilter,
    onTimeFilterChange: (TimeFilter) -> Unit,
    onBack: () -> Unit,
) {
    val i = LocalI18n.current
    DetailPage(
        title = i.t("Category & sorting"),
        subtitle = i.t("List filter"),
        onBack = onBack,
        actions = {
            BarText(i.t("Reset")) {
                onCategoriesChange(emptySet())
                onSortModeChange(SortMode.Date)
                onAscendingChange(false)
                onTimeFilterChange(TimeFilter.All)
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .verticalScroll(rememberScrollState())
                .padding(bottom = padding.calculateBottomPadding()),
        ) {
            PrefGroup(i.t("Category")) {
                FileKind.entries.forEachIndexed { index, kind ->
                    PrefCheck(
                        title = i.t(kind.label),
                        checked = categories.isEmpty() || kind in categories,
                        onCheckedChange = { checked ->
                            val next: MutableSet<FileKind> =
                                if (categories.isEmpty()) FileKind.entries.toMutableSet() else categories.toMutableSet()
                            if (checked) next.add(kind) else next.remove(kind)
                            onCategoriesChange(
                                if (next.size == FileKind.entries.size) emptySet() else next,
                            )
                        },
                        last = index == FileKind.entries.lastIndex,
                    )
                }
            }

            PrefGroup(i.t("Sorting")) {
                PrefChoice(
                    title = i.t("Sort by"),
                    value = i.t(SortMode.entries[sortMode.ordinal].label),
                    options = SortMode.entries.map { i.t(it.label) },
                    selectedIndex = sortMode.ordinal,
                    onSelectIndex = { onSortModeChange(SortMode.entries[it]) },
                )
                PrefSwitch(
                    title = i.t("Ascending order"),
                    summary = if (ascending) {
                        i.t("A → Z, small → large, old → new")
                    } else {
                        i.t("Z → A, large → small, new → old")
                    },
                    checked = ascending,
                    onCheckedChange = onAscendingChange,
                    last = true,
                )
            }

            PrefGroup(i.t("Time")) {
                PrefChoice(
                    title = i.t("Period"),
                    value = i.t(TimeFilter.entries[timeFilter.ordinal].label),
                    options = TimeFilter.entries.map { i.t(it.label) },
                    selectedIndex = timeFilter.ordinal,
                    onSelectIndex = { onTimeFilterChange(TimeFilter.entries[it]) },
                    last = true,
                )
            }

            PrefNote(i.t("Categories combine with the All tab: no selection shows every file type."))
            Spacer(Modifier.height(16.dp))
        }
    }
}
