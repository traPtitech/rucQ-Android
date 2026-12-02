package jp.trap.rucq.design.markdown

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import jp.trap.rucq.design.MDIIcon
import jp.trap.rucq.design.flatClickable
import jp.trap.rucq.design.mplus
import jp.trap.rucq.design.reddit

/** 行番号付きの Markdown 入力欄。右のボタンでプレビューと装飾記号の挿入をする。 */
@Composable
fun MarkdownEditor(text: String, onTextChange: (String) -> Unit, color: Color, modifier: Modifier = Modifier) {
    var isPreview by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(TextFieldValue(text)) }
    if (field.text != text) field = field.copy(text = text, selection = TextRange(text.length))
    val focus = remember { FocusRequester() }

    fun enclose(symbol: String) {
        val s = field.selection
        val start = s.min
        val end = s.max
        val t = field.text.substring(0, start) + symbol + field.text.substring(start, end) + symbol + field.text.substring(end)
        val cursor = if (s.collapsed) start + symbol.length else end + 2 * symbol.length
        field = TextFieldValue(t, TextRange(cursor))
        onTextChange(t)
        focus.requestFocus()
    }

    Row(modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (isPreview) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                MarkdownView(text, Modifier.padding(vertical = 4.dp))
            }
        } else {
            LineNumberedField(
                field,
                onChange = {
                    field = it
                    if (it.text != text) onTextChange(it.text)
                },
                color = color,
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            MDIIcon(
                if (isPreview) "square-edit-outline" else "eye",
                size = 22.dp,
                color = color,
                modifier = Modifier.testTag("previewToggle").flatClickable { isPreview = !isPreview },
            )
            if (!isPreview) {
                MDIIcon("format-bold", size = 22.dp, modifier = Modifier.flatClickable { enclose("**") })
                MDIIcon("format-italic", size = 22.dp, modifier = Modifier.flatClickable { enclose("*") })
                MDIIcon("format-strikethrough", size = 22.dp, modifier = Modifier.flatClickable { enclose("~~") })
            }
        }
    }
}

private const val GUTTER_WIDTH = 26

@Composable
private fun LineNumberedField(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, color: Color, modifier: Modifier) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val measurer = rememberTextMeasurer()
    val numberStyle = reddit(13).copy(color = color)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val viewport = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                textStyle = mplus(15).copy(color = Color.Black),
                cursorBrush = SolidColor(color),
                onTextLayout = { layout = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = viewport)
                    .testTag("eventDescription")
                    .drawBehind {
                        val x = GUTTER_WIDTH.dp.toPx() + 0.5f
                        drawLine(color, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
                        val l = layout ?: return@drawBehind
                        val starts = listOf(0) + value.text.indices.filter { value.text[it] == '\n' }.map { it + 1 }
                        starts.forEachIndexed { i, offset ->
                            val y = l.getLineTop(l.getLineForOffset(offset))
                            val label = measurer.measure("${i + 1}", numberStyle)
                            drawText(label, topLeft = Offset(GUTTER_WIDTH.dp.toPx() - 8.dp.toPx() - label.size.width, y + 1.dp.toPx()))
                        }
                    }
                    .padding(start = (GUTTER_WIDTH + 10).dp, bottom = 16.dp),
            )
        }
    }
}
