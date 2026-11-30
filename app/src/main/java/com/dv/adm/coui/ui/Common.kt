package com.dv.adm.coui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dv.adm.coui.i18n.I18n
import com.dv.adm.coui.i18n.LocalI18n
import com.dv.adm.coui.model.FileKind
import io.github.prism.ui.LocalPrismColors
import io.github.prism.ui.LocalPrismSurface
import io.github.prism.ui.PrismCorners
import io.github.prism.ui.PrismDock
import io.github.prism.ui.PrismDockItem
import io.github.prism.ui.PrismGlyphs
import io.github.prism.ui.PrismHairline
import io.github.prism.ui.PrismListGroup
import io.github.prism.ui.PrismListRow
import io.github.prism.ui.PrismMetrics
import io.github.prism.ui.PrismModalSheet
import io.github.prism.ui.PrismPressSurface
import io.github.prism.ui.PrismScaffold
import io.github.prism.ui.PrismType
import io.github.prism.ui.floating
import io.github.prism.ui.prismColors
import io.github.prism.ui.squircle
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Download
import io.github.suqi8.coui.kmp.icon.extended.File
import io.github.suqi8.coui.kmp.icon.extended.Image
import io.github.suqi8.coui.kmp.icon.extended.Music
import io.github.suqi8.coui.kmp.icon.extended.Play
import io.github.suqi8.coui.kmp.icon.extended.Settings
import io.github.suqi8.coui.kmp.icon.extended.Tune
import io.github.suqi8.coui.kmp.icon.extended.Store

/** 底部标签：下载 / 下载中（引擎设置）/ 设置。 */
const val TAB_DOWNLOADS = 0
const val TAB_DOWNLOADING = 1
const val TAB_SETTINGS = 2

/** 那颗悬浮 dock 占掉的高度（8 上留白 + 62 本体 + 21 下留白）。 */
val RootDockSpace: Dp = PrismMetrics.dockHeight + PrismMetrics.dockEdgeMargin + 8.dp

/** 系统导航栏高度，页面底部要把这块让出来。 */
val navBarBottom: Dp
    @Composable get() = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

@Composable
private fun dockItems(i: I18n): List<PrismDockItem> {
    val colors = LocalPrismColors.current
    val ink = { selected: Boolean ->
        if (selected) colors.onSurface else colors.onSurfaceVariant
    }
    return listOf(
        PrismDockItem(i.t("Downloads")) { selected ->
            Icon(COUIIcons.Download, null, Modifier.size(24.dp), tint = ink(selected))
        },
        PrismDockItem(i.t("Engine")) { selected ->
            Icon(COUIIcons.Tune, null, Modifier.size(24.dp), tint = ink(selected))
        },
        PrismDockItem(i.t("Settings")) { selected ->
            Icon(COUIIcons.Settings, null, Modifier.size(24.dp), tint = ink(selected))
        },
    )
}

/**
 * 一个「根」页面：prism 的标题栏（标题在左、选项在右）+ 内容 + 悬浮 dock。
 *
 * 内容拿到的 [PaddingValues] 已经算好标题栏和 dock 的高度；列表直接把 top 当
 * contentPadding、bottom 当滚动余量，行就会从标题栏底下滚过去。
 */
@Composable
fun RootPage(
    title: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    tab: Int,
    onTab: (Int) -> Unit,
    floating: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val i = LocalI18n.current
    val bottom = RootDockSpace + navBarBottom
    Box(Modifier.fillMaxSize()) {
        PrismScaffold(
            title = title,
            subtitle = subtitle,
            leading = leading,
            actions = actions,
            titleStyle = PrismType.LargeTitle,
        ) { top ->
            content(PaddingValues(top = top.calculateTopPadding(), bottom = bottom))
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            floating()
            PrismDock(
                items = dockItems(i),
                selected = tab,
                onSelect = onTab,
                // 不透明的漂浮层：dock 会压在任何内容上（包括网页），半透明会让标签读不清。
                glass = false,
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
            )
        }
    }
}

/** 二级页面：左边一颗返回箭头，右边是这一页自己的选项。 */
@Composable
fun DetailPage(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    PrismScaffold(
        title = title,
        subtitle = subtitle,
        leading = { BackGlyph(onBack) },
        actions = actions,
    ) { top ->
        content(PaddingValues(top = top.calculateTopPadding(), bottom = navBarBottom + 16.dp))
    }
}

@Composable
private fun BackGlyph(onBack: () -> Unit) {
    val colors = LocalPrismColors.current
    Box(
        Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(colors.floating)
            .clickable(onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        PrismGlyphs.Chevron(color = colors.onSurface, size = 20.dp, pointingRight = false)
    }
}

/** 标题栏右侧的文字按钮（重置、编辑这类一次性的动作）。 */
@Composable
fun BarText(label: String, onClick: () -> Unit) {
    val colors = LocalPrismColors.current
    PrismPressSurface(
        shape = CircleShape,
        modifier = Modifier.height(PrismMetrics.buttonSection).widthIn(min = 56.dp),
        delay = false,
        onClick = onClick,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = PrismType.SubheadlineEmphasized,
                color = colors.primary,
                maxLines = 1,
            )
        }
    }
}

/** 标题栏右侧的一个字形按钮，和 [BarText] 同一档尺寸。 */
@Composable
fun BarIcon(
    vector: ImageVector,
    label: String,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    BarGlyph(label = label, onClick = onClick) {
        Icon(vector, label, Modifier.size(22.dp), tint = tint ?: LocalPrismColors.current.onSurface)
    }
}

/** 同一个按钮，但内容自己画（prism 自绘的字形，不依赖图标包）。 */
@Composable
fun BarGlyph(
    label: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    PrismPressSurface(
        shape = CircleShape,
        modifier = Modifier.size(PrismMetrics.barButton),
        delay = false,
        onClick = onClick,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
    }
}

/**
 * 标题栏右侧的一组按钮：一颗胶囊底，里面并排放两三个字形按钮。
 *
 * 参考 FlClash 的配置页——按钮不再是浮在页面上的裸图标，而是一块可点的底。
 */
@Composable
fun BarActionGroup(content: @Composable RowScope.() -> Unit) {
    val colors = LocalPrismColors.current
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.floating)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** 单独一颗带底的圆形按钮（参考图里最右边那颗加号）。 */
@Composable
fun BarCircle(
    label: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = LocalPrismColors.current
    PrismPressSurface(
        shape = CircleShape,
        modifier = Modifier.size(PrismMetrics.barButton),
        fill = colors.floating,
        delay = false,
        onClick = onClick,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
    }
}

/** 带底的圆形图标按钮。 */
@Composable
fun BarCircleIcon(
    vector: ImageVector,
    label: String,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    BarCircle(label = label, onClick = onClick) {
        Icon(vector, label, Modifier.size(22.dp), tint = tint ?: LocalPrismColors.current.onSurface)
    }
}

/** 模态里的标题，比列表段的标题轻一点。 */
@Composable
fun SheetTitle(text: String, subtitle: String? = null) {
    val colors = LocalPrismColors.current
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp)) {
        Text(text = text, style = PrismType.Title3, color = colors.onSurface)
        if (subtitle != null) {
            Text(text = subtitle, style = PrismType.Footnote, color = colors.onSurfaceVariant)
        }
    }
}

/** 一个选项就一行、选中后关掉的扁平清单（原来的 ListDialog）。 */
@Composable
fun ListDialog(
    title: String,
    entries: List<Pair<String, () -> Unit>>,
    onDismiss: () -> Unit,
) {
    PrismModalSheet(onDismissRequest = onDismiss) {
        SheetTitle(title)
        PrismListGroup {
            entries.forEachIndexed { index, (label, action) ->
                PrismListRow(
                    title = label,
                    showDivider = index != entries.lastIndex,
                    onClick = {
                        onDismiss()
                        action()
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/**
 * prism 的 alert：标题、说明、发丝线，然后每个动作一行。
 *
 * 比 iOS 的横排多一步，是因为本机 ADM 的删除要「只删记录 / 连同文件」两个确认项。
 */
@Composable
fun AlertChoice(
    title: String,
    message: String? = null,
    actions: List<Pair<String, () -> Unit>>,
    destructive: Set<String> = emptySet(),
    onDismiss: () -> Unit,
) {
    val colors = LocalPrismColors.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    // 点卡片外面（那块变暗的底）也关掉，和系统弹窗一致。
                    detectTapGestures { onDismiss() }
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .padding(horizontal = 40.dp)
                    .fillMaxWidth()
                    .clip(squircle(PrismCorners.alert))
                    .background(colors.floating)
                    .pointerInput(Unit) {
                        // 卡片自己吃掉点击，免得点内容也把弹窗关了。
                        detectTapGestures { }
                    },
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(title, style = PrismType.Headline, color = colors.onSurface, textAlign = TextAlign.Center)
                    if (message != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            message,
                            style = PrismType.Subheadline,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                actions.forEach { (label, action) ->
                    PrismHairline()
                    PrismPressSurface(
                        shape = androidx.compose.ui.graphics.RectangleShape,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        delay = false,
                        onClick = {
                            onDismiss()
                            action()
                        },
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                label,
                                style = PrismType.Body,
                                color = when {
                                    label in destructive -> colors.destructive
                                    else -> colors.primary
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 两个动作的确认框，转发到 [AlertChoice]。 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    dismissText: String = "Cancel",
    extraText: String? = null,
    onExtra: (() -> Unit)? = null,
    destructive: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val actions = buildList {
        add(confirmText to onConfirm)
        if (extraText != null && onExtra != null) add(extraText to onExtra)
        add(dismissText to onDismiss)
    }
    AlertChoice(
        title = title,
        message = message,
        actions = actions,
        destructive = if (destructive) {
            buildSet {
                add(confirmText)
                if (extraText != null) add(extraText)
            }
        } else {
            emptySet()
        },
        onDismiss = onDismiss,
    )
}

data class KindVisual(val icon: ImageVector, val color: Color)

fun kindVisual(kind: FileKind): KindVisual = when (kind) {
    FileKind.Video -> KindVisual(COUIIcons.Play, Color(0xFF9C27B0))
    FileKind.Music -> KindVisual(COUIIcons.Music, Color(0xFF009688))
    FileKind.Image -> KindVisual(COUIIcons.Image, Color(0xFFEF6C00))
    FileKind.Document -> KindVisual(COUIIcons.File, Color(0xFFC2185B))
    FileKind.Archive -> KindVisual(COUIIcons.File, Color(0xFF906722))
    FileKind.Program -> KindVisual(COUIIcons.Store, Color(0xFF0288D1))
    FileKind.Other -> KindVisual(COUIIcons.Download, Color(0xFF757575))
}

/**
 * 文件类型的标记：只留字形，和正文同色。
 *
 * 原来按类型上色，一列下来五颜六色；现在统一成 `onSurface`，靠字形本身区分类型。
 */
@Composable
fun KindIcon(kind: FileKind, modifier: Modifier = Modifier, size: Int = 38) {
    val visual = kindVisual(kind)
    Box(modifier = modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = visual.icon,
            contentDescription = kind.label,
            tint = LocalPrismColors.current.onSurface,
            modifier = Modifier.size((size * 0.62f).dp),
        )
    }
}
