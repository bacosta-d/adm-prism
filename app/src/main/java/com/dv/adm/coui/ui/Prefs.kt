package com.dv.adm.coui.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.prism.ui.ListInset
import io.github.prism.ui.LocalPrismColors
import io.github.prism.ui.LocalPrismSurface
import io.github.prism.ui.PrismGlyphs
import io.github.prism.ui.PrismHairline
import io.github.prism.ui.PrismListGroup
import io.github.prism.ui.PrismListRow
import io.github.prism.ui.PrismMetrics
import io.github.prism.ui.PrismModalSheet
import io.github.prism.ui.PrismPressSurface
import io.github.prism.ui.PrismSectionHeader
import io.github.prism.ui.PrismTheme
import io.github.prism.ui.PrismToggleRow
import io.github.prism.ui.PrismType
import io.github.prism.ui.squircle
import io.github.prism.ui.tabular

/**
 * prism 的一张分组卡：段标题 + 一叠行。
 *
 * 行与行之间的发丝线由每一行自己的 [PrismListRow.showDivider] 画，所以同一组里
 * 最后一行传 `last = true`，别让两条线叠在一起。
 */
@Composable
fun PrefGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    PrismSectionHeader(title = title)
    PrismListGroup(content = content)
    Spacer(Modifier.height(8.dp))
}

/** 开关行。 */
@Composable
fun PrefSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    summary: String? = null,
    icon: ImageVector? = null,
    last: Boolean = false,
) {
    PrismToggleRow(
        title = title,
        checked = checked,
        onCheckedChange = onCheckedChange,
        subtitle = summary,
        leading = icon?.let { { RowIcon(it) } },
        showDivider = !last,
    )
}

/** 打开另一页的行。 */
@Composable
fun PrefArrow(
    title: String,
    summary: String? = null,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    last: Boolean = false,
) {
    val colors = LocalPrismColors.current
    PrismListRow(
        title = title,
        subtitle = summary,
        leading = icon?.let { { RowIcon(it) } },
        showDivider = !last,
        onClick = onClick,
        trailing = {
            PrismGlyphs.Chevron(color = colors.onSurfaceVariant, size = 16.dp)
        },
    )
}

/** 只读的一行：标题在左、值在右，没有箭头。 */
@Composable
fun PrefValue(
    title: String,
    value: String,
    summary: String? = null,
    last: Boolean = false,
) {
    val colors = LocalPrismColors.current
    PrismListRow(
        title = title,
        subtitle = summary,
        showDivider = !last,
        trailing = {
            Text(
                text = value,
                style = PrismType.Body,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

/** 选择行：右边是当前值和一个箭头，点开是一张选项清单。 */
@Composable
fun PrefChoice(
    title: String,
    value: String,
    options: List<String>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    icon: ImageVector? = null,
    last: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    val colors = LocalPrismColors.current
    PrismListRow(
        title = title,
        leading = icon?.let { { RowIcon(it) } },
        showDivider = !last,
        onClick = { open = true },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(value, style = PrismType.Body, color = colors.onSurfaceVariant, maxLines = 1)
                Spacer(Modifier.width(PrismMetrics.chevronInset))
                PrismGlyphs.Chevron(color = colors.onSurfaceVariant, size = 16.dp)
            }
        },
    )
    if (open) {
        PrismModalSheet(onDismissRequest = { open = false }, skipPartiallyExpanded = true) {
            SheetTitle(title)
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                PrismListGroup {
                    options.forEachIndexed { index, option ->
                        PrismListRow(
                            title = option,
                            showDivider = index != options.lastIndex,
                            onClick = {
                                open = false
                                onSelectIndex(index)
                            },
                            trailing = {
                                if (index == selectedIndex) {
                                    PrismGlyphs.Check(color = colors.primary, size = 18.dp)
                                }
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/**
 * 主题色：一行标题 + 右边四个色点，点哪个换哪套调色板。
 *
 * 色值和 prism 的四个种子一致（iOS 蓝、紫、粉、绿），选中那颗打勾。
 */
@Composable
fun PrefAccent(
    title: String,
    selected: String,
    onSelect: (String) -> Unit,
    icon: ImageVector? = null,
    last: Boolean = false,
) {
    val accents = listOf(
        "blue" to Color(0xFF007AFF),
        "purple" to Color(0xFFCB30E0),
        "pink" to Color(0xFFFF2D55),
        "green" to Color(0xFF34C759),
    )
    PrismListRow(
        title = title,
        leading = icon?.let { { RowIcon(it) } },
        showDivider = !last,
        trailing = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                accents.forEach { (key, color) ->
                    PrismPressSurface(
                        shape = CircleShape,
                        modifier = Modifier.size(30.dp),
                        delay = false,
                        onClick = { onSelect(key) },
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Box(
                                Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(color),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (key == selected) {
                                    PrismGlyphs.Check(color = Color.White, size = 14.dp)
                                }
                            }
                        }
                    }
                }
            }
        },
    )
}

/** 勾选行（多选，不动旁边别的东西）。 */
@Composable
fun PrefCheck(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    last: Boolean = false,
) {
    val colors = LocalPrismColors.current
    val level = LocalPrismSurface.current.next
    PrismListRow(
        title = title,
        subtitle = subtitle,
        showDivider = !last,
        onClick = { onCheckedChange(!checked) },
        trailing = {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (checked) colors.primary else level.colorOf(colors)),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) {
                    PrismGlyphs.Check(color = colors.onPrimary, size = 14.dp)
                }
            }
        },
    )
}

/**
 * 数字项：标题在左，右边一组「− 值 ＋」。
 *
 * 原来用滑杆，拖动时手指容易蹭到旁边、也没法精确停到某个值；换成三次点击的步进器后，
 * 一次一个刻度，边界处按钮自动变灰。给了 [presets] 时，点中间那个值会弹出清单，
 * 大跨度（限速、分片大小、暂停时间）不用一格一格点。
 */
@Composable
fun PrefStepper(
    title: String,
    value: Int,
    valueText: String,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    step: Int = 1,
    presets: List<Int>? = null,
    presetLabel: (Int) -> String = { it.toString() },
    icon: ImageVector? = null,
    last: Boolean = false,
) {
    val colors = LocalPrismColors.current
    var picker by remember { mutableStateOf(false) }
    PrismListRow(
        title = title,
        leading = icon?.let { { RowIcon(it) } },
        showDivider = !last,
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                StepButton(
                    enabled = value > range.first,
                    onClick = { onValueChange((value - step).coerceAtLeast(range.first)) },
                ) {
                    PrismGlyphs.Minus(color = LocalPrismColors.current.onSurface, size = 16.dp)
                }
                Box(
                    Modifier
                        .width(88.dp)
                        .clip(squircle(8.dp))
                        .then(
                            if (presets != null) {
                                Modifier.clickable { picker = true }
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = valueText,
                        style = PrismType.Body.tabular(),
                        color = colors.onSurface,
                        maxLines = 1,
                    )
                }
                StepButton(
                    enabled = value < range.last,
                    onClick = { onValueChange((value + step).coerceAtMost(range.last)) },
                ) {
                    PrismGlyphs.Plus(color = LocalPrismColors.current.onSurface, size = 16.dp)
                }
            }
        },
    )
    if (picker && presets != null) {
        PrismModalSheet(onDismissRequest = { picker = false }, skipPartiallyExpanded = true) {
            SheetTitle(title)
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                PrismListGroup {
                    presets.forEachIndexed { index, option ->
                        PrismListRow(
                            title = presetLabel(option),
                            showDivider = index != presets.lastIndex,
                            onClick = {
                                picker = false
                                onValueChange(option)
                            },
                            trailing = {
                                if (option == value) {
                                    PrismGlyphs.Check(color = colors.primary, size = 18.dp)
                                }
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** 设置行左侧那颗小图标，和文字同色。 */
@Composable
fun RowIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = LocalPrismColors.current.onSurface,
        modifier = Modifier.size(20.dp),
    )
}

/** 步进器上的一颗圆钮：34 dp 的按压区，字形由调用方给。 */
@Composable
private fun StepButton(
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = LocalPrismColors.current
    PrismPressSurface(
        shape = CircleShape,
        modifier = Modifier.size(34.dp),
        fill = colors.onSurface.copy(alpha = if (enabled) 0.08f else 0.04f),
        enabled = enabled,
        delay = false,
        onClick = onClick,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (enabled) 1f else 0.38f },
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

/** 分组底下的一行小字。 */
@Composable
fun PrefNote(text: String) {
    val colors = LocalPrismColors.current
    Text(
        text = text,
        style = PrismType.Footnote,
        color = colors.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
    )
}

/** 输入框：比所在层深一级的底，12 的圆角，没有边框。 */
@Composable
fun PrismField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: () -> Unit = {},
) {
    val colors = LocalPrismColors.current
    val level = LocalPrismSurface.current.next
    Box(
        modifier
            .fillMaxWidth()
            .clip(squircle(12.dp))
            .background(level.colorOf(colors))
            .padding(horizontal = 14.dp, vertical = 13.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = PrismType.Body,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = PrismType.Body.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = imeAction),
            keyboardActions = KeyboardActions(onDone = { onImeAction() }, onGo = { onImeAction() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 输入框上的一行标签。 */
@Composable
fun FieldLabel(text: String) {
    val colors = LocalPrismColors.current
    Text(
        text = text,
        style = PrismType.Footnote,
        color = colors.onSurfaceVariant,
        modifier = Modifier.padding(start = 2.dp, bottom = 6.dp),
    )
}
