package jp.trap.rucq.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlin.math.max

/** 子を左（centered なら中央）から詰め、幅を超えたら折り返す。 */
@Composable
fun FlowLayout(spacing: Dp, modifier: Modifier = Modifier, centered: Boolean = false, content: @Composable () -> Unit) {
    Layout(content, modifier, FlowPolicy(spacing, centered))
}

private class FlowRow(val indices: IntRange, val width: Int, val height: Int)

/** 子のサイズ列を幅 width で折り返した行に分ける。 */
private fun wrap(sizes: List<Pair<Int, Int>>, width: Int, gap: Int): List<FlowRow> {
    val rows = mutableListOf<FlowRow>()
    var start = 0
    var x = 0
    var rowH = 0
    sizes.forEachIndexed { i, (w, h) ->
        if (i > start && x + gap + w > width) {
            rows += FlowRow(start until i, x, rowH)
            start = i; x = 0; rowH = 0
        }
        x += (if (i > start) gap else 0) + w
        rowH = max(rowH, h)
    }
    if (start < sizes.size) rows += FlowRow(start until sizes.size, x, rowH)
    return rows
}

private fun List<FlowRow>.totalHeight(gap: Int) = sumOf { it.height } + gap * max(size - 1, 0)

private class FlowPolicy(val spacing: Dp, val centered: Boolean) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val gap = spacing.roundToPx()
        val placeables = measurables.map { it.measure(Constraints()) }
        val width = constraints.maxWidth
        val rows = wrap(placeables.map { it.width to it.height }, width, gap)
        val layoutWidth = if (constraints.hasBoundedWidth) width else rows.maxOfOrNull { it.width } ?: 0
        return layout(layoutWidth, rows.totalHeight(gap).coerceIn(constraints.minHeight, constraints.maxHeight)) {
            var y = 0
            rows.forEach { row ->
                var px = if (centered) (layoutWidth - row.width) / 2 else 0
                row.indices.forEach { i ->
                    placeables[i].place(px, y)
                    px += placeables[i].width + gap
                }
                y += row.height + gap
            }
        }
    }

    private fun IntrinsicMeasureScope.intrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int {
        val sizes = measurables.map { val w = it.maxIntrinsicWidth(Constraints.Infinity); w to it.maxIntrinsicHeight(w) }
        return wrap(sizes, width, spacing.roundToPx()).totalHeight(spacing.roundToPx())
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) =
        intrinsicHeight(measurables, width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) =
        intrinsicHeight(measurables, width)
}
