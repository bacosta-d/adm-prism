package com.dv.adm.coui.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.prism.ui.LocalPrismColors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Per-connection (per-thread) download progress, mirroring ADM's `item_down` bar.
 *
 * ADM splits the file into equal slots — one per download thread — and paints each slot up to the
 * bytes that its thread has finished, so a running download looks like several filling bars
 * ("分片进度"). [slotProgress] holds the progress of every connection in 0..1; the bar shows that
 * many slots, each clamped to its own fill level. Without connections the overall [progress] is
 * drawn as a single continuous bar.
 */
@Composable
fun SegmentedProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    slotProgress: List<Float>? = null,
    height: Dp = 5.dp,
    gap: Dp = 1.5.dp,
    trackColor: Color = LocalPrismColors.current.onSurfaceVariant.copy(alpha = 0.18f),
    doneColor: Color = LocalPrismColors.current.primary.copy(alpha = 0.55f),
    activeColor: Color = LocalPrismColors.current.primary,
    animated: Boolean = true,
) {
    val slots = slotProgress?.takeIf { it.isNotEmpty() }
    val count = max(1, slots?.size ?: 1)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val gapPx = if (count > 1) gap.toPx() else 0f
        val slotWidth = (size.width - gapPx * (count - 1)) / count
        if (slotWidth <= 0f) return@Canvas
        val radius = CornerRadius(height.toPx() / 2f)

        fun fill(index: Int, fraction: Float, color: Color) {
            val left = index * (slotWidth + gapPx)
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(left, 0f),
                size = Size(slotWidth, size.height),
                cornerRadius = radius,
            )
            val filled = (slotWidth * fraction.coerceIn(0f, 1f))
            if (filled > 0f) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, 0f),
                    size = Size(min(filled, slotWidth), size.height),
                    cornerRadius = radius,
                )
            }
        }

        if (slots == null) {
            fill(0, progress, if (animated) activeColor else doneColor)
        } else {
            slots.forEachIndexed { index, value ->
                val complete = value >= 0.999f
                fill(
                    index = index,
                    fraction = value,
                    color = when {
                        complete -> doneColor
                        animated -> activeColor
                        else -> doneColor
                    },
                )
            }
        }
    }
}

/**
 * Turns a slot-fill map into an evenly spread list, so sparse updates still look like ADM's
 * per-thread bars. Values are index-aligned; missing slots are treated as empty.
 */
fun slotProgressOf(slots: Int, fillOf: (Int) -> Float): List<Float> {
    val count = max(1, slots)
    return List(count) { index -> fillOf(index).coerceIn(0f, 1f) }
}

internal fun Float.toSlotIndex(slots: Int): Int =
    (coerceIn(0f, 1f) * max(1, slots)).roundToInt()
