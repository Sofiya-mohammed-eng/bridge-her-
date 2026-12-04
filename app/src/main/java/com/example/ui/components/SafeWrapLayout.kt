package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Robust, production-grade replacement for experimental FlowRow and FlowColumn using standard Compose [Layout].
 * Implements flow-like line wrapping behavior without relying on experimental APIs that risk NoSuchMethodError
 * crashes across differing Compose Foundation runtime versions.
 *
 * Supports:
 * - Wrapping overflowing elements onto subsequent rows
 * - Custom horizontal and vertical spacing
 * - Bounded and unbounded layout width constraints
 * - Empty child composables (clean zero measurement)
 * - RTL layout placement (via [Placeable.PlacementScope.placeRelative])
 * - Per-row vertical centering
 */
@Composable
fun SafeWrapLayout(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 0.dp,
    verticalSpacing: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        if (measurables.isEmpty()) {
            return@Layout layout(constraints.minWidth, constraints.minHeight) {}
        }
        val hSpacePx = horizontalSpacing.roundToPx()
        val vSpacePx = verticalSpacing.roundToPx()
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)

        val rows = mutableListOf<List<Placeable>>()
        val rowHeights = mutableListOf<Int>()
        val rowWidths = mutableListOf<Int>()

        var currentRow = mutableListOf<Placeable>()
        var currentRowWidth = 0
        var currentRowHeight = 0

        for (measurable in measurables) {
            val placeable = measurable.measure(childConstraints)
            val neededWidth = if (currentRow.isEmpty()) {
                placeable.width
            } else {
                currentRowWidth + hSpacePx + placeable.width
            }
            if (currentRow.isNotEmpty() && neededWidth > maxWidth) {
                rows.add(currentRow)
                rowHeights.add(currentRowHeight)
                rowWidths.add(currentRowWidth)
                currentRow = mutableListOf(placeable)
                currentRowWidth = placeable.width
                currentRowHeight = placeable.height
            } else {
                currentRow.add(placeable)
                currentRowWidth = neededWidth
                currentRowHeight = maxOf(currentRowHeight, placeable.height)
            }
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
            rowHeights.add(currentRowHeight)
            rowWidths.add(currentRowWidth)
        }

        val totalContentWidth = rowWidths.maxOrNull() ?: 0
        val totalContentHeight = rowHeights.sum() + (rows.size - 1).coerceAtLeast(0) * vSpacePx
        val layoutWidth = totalContentWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
        val layoutHeight = totalContentHeight.coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(layoutWidth, layoutHeight) {
            var y = 0
            for (rowIndex in rows.indices) {
                val row = rows[rowIndex]
                val rowH = rowHeights[rowIndex]
                var x = 0
                for (placeable in row) {
                    val yOffset = y + (rowH - placeable.height) / 2
                    placeable.placeRelative(x = x, y = yOffset)
                    x += placeable.width + hSpacePx
                }
                y += rowH + vSpacePx
            }
        }
    }
}
