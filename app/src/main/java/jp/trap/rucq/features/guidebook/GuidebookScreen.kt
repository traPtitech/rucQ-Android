package jp.trap.rucq.features.guidebook

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import jp.trap.rucq.api.Camp
import jp.trap.rucq.design.RucQColor
import jp.trap.rucq.design.flatClickable
import jp.trap.rucq.design.markdown.MarkdownParser
import jp.trap.rucq.design.markdown.MarkdownView
import jp.trap.rucq.design.mplus
import kotlinx.coroutines.launch

@Composable
fun GuidebookScreen(camp: Camp) {
    val blocks = remember(camp.guidebook) { MarkdownParser.parse(camp.guidebook) }
    val headings = remember(blocks) { MarkdownParser.headings(blocks) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val centers = remember(blocks) { mutableMapOf<Int, Float>() }
    var markdownTop = 0f
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewportPx = with(density) { maxHeight.toPx() }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("目次", style = mplus(14, FontWeight.Bold), color = Color.Black)
                Box(Modifier.fillMaxWidth().height(1.dp).background(RucQColor.tocDivider))
                Column(Modifier.padding(start = 4.dp, top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    headings.forEach { h ->
                        Text(
                            MarkdownParser.inline(h.text).text,
                            style = mplus(if (h.level == 1) 14 else 13, if (h.level == 1) FontWeight.Medium else FontWeight.Normal),
                            color = if (h.level == 1) Color.Black else RucQColor.gray666,
                            modifier = Modifier
                                .padding(start = ((h.level - 1) * 12).dp)
                                .flatClickable {
                                    val c = centers[h.id] ?: return@flatClickable
                                    scope.launch { scroll.animateScrollTo((c - viewportPx / 2).toInt().coerceIn(0, scroll.maxValue)) }
                                },
                        )
                    }
                }
            }
            Spacer(Modifier.height(44.dp))
            MarkdownView(
                blocks,
                Modifier.onGloballyPositioned { markdownTop = it.positionInParent().y },
                headingModifier = { id ->
                    Modifier.onGloballyPositioned { centers[id] = markdownTop + it.positionInParent().y + it.size.height / 2f }
                },
            )
        }
    }
}
