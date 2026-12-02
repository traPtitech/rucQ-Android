package jp.trap.rucq.design.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import jp.trap.rucq.design.RucQColor
import jp.trap.rucq.design.code
import jp.trap.rucq.design.mplus
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.HardLineBreak
import org.commonmark.node.HtmlInline
import org.commonmark.node.Link
import org.commonmark.node.Node
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text as MdText
import org.commonmark.parser.Parser

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String, val id: Int) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class ListBlock(val ordered: Boolean, val items: List<String>) : MarkdownBlock
    data class CodeBlock(val text: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class Table(val header: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data object Rule : MarkdownBlock
}

object MarkdownParser {
    fun parse(source: String): List<MarkdownBlock> {
        val blocks = mutableListOf<MarkdownBlock>()
        val paragraph = mutableListOf<String>()
        val listItems = mutableListOf<String>()
        var listOrdered = false
        val quote = mutableListOf<String>()
        val table = mutableListOf<List<String>>()
        var inCode = false
        val code = mutableListOf<String>()
        var headingCount = 0

        fun flushParagraph() {
            if (paragraph.isNotEmpty()) { blocks += MarkdownBlock.Paragraph(paragraph.joinToString("\n")); paragraph.clear() }
        }
        fun flushList() {
            if (listItems.isNotEmpty()) { blocks += MarkdownBlock.ListBlock(listOrdered, listItems.toList()); listItems.clear() }
        }
        fun flushQuote() {
            if (quote.isNotEmpty()) { blocks += MarkdownBlock.Quote(quote.joinToString("\n")); quote.clear() }
        }
        fun flushTable() {
            if (table.isEmpty()) return
            if (table.size >= 2 && isTableSeparator(table[1])) {
                blocks += MarkdownBlock.Table(table[0], table.drop(2))
            } else {
                paragraph += table.map { "|" + it.joinToString("|") + "|" }
                flushParagraph()
            }
            table.clear()
        }
        fun flushAll() { flushParagraph(); flushList(); flushQuote(); flushTable() }

        for (line in source.replace("\r\n", "\n").split("\n")) {
            val trimmed = line.trim(' ', '\t')
            if (trimmed.startsWith("```")) {
                if (inCode) {
                    blocks += MarkdownBlock.CodeBlock(code.joinToString("\n")); code.clear(); inCode = false
                } else {
                    flushAll(); inCode = true
                }
                continue
            }
            if (inCode) { code += line; continue }
            if (trimmed.isEmpty()) { flushAll(); continue }
            if (trimmed.startsWith("|")) {
                if (table.isEmpty()) flushAll()
                table += tableCells(trimmed)
                continue
            }
            flushTable()
            val h = heading(trimmed)
            if (h != null) {
                flushAll()
                headingCount += 1
                blocks += MarkdownBlock.Heading(h.first, h.second, headingCount)
                continue
            }
            if (trimmed == "---" || trimmed == "***" || trimmed == "___") { flushAll(); blocks += MarkdownBlock.Rule; continue }
            if (trimmed.startsWith(">")) {
                flushParagraph(); flushList()
                quote += trimmed.drop(1).trim(' ', '\t')
                continue
            }
            val item = listItem(trimmed)
            if (item != null) {
                flushParagraph(); flushQuote()
                if (listItems.isNotEmpty() && listOrdered != item.first) flushList()
                listOrdered = item.first
                listItems += item.second
                continue
            }
            if (listItems.isNotEmpty() && line.startsWith("  ")) {
                listItems[listItems.lastIndex] = listItems.last() + "\n" + trimmed
                continue
            }
            flushList(); flushQuote()
            paragraph += trimmed
        }
        if (inCode) blocks += MarkdownBlock.CodeBlock(code.joinToString("\n"))
        flushAll()
        return blocks
    }

    private fun heading(s: String): Pair<Int, String>? {
        val level = s.takeWhile { it == '#' }.length
        if (level !in 1..6) return null
        val rest = s.drop(level)
        if (!rest.startsWith(" ")) return null
        return level to rest.trim(' ', '\t')
    }

    private fun tableCells(s: String): List<String> {
        var body = s.drop(1)
        if (body.endsWith("|")) body = body.dropLast(1)
        return body.split("|").map { it.trim(' ', '\t') }
    }

    private fun isTableSeparator(cells: List<String>): Boolean =
        cells.all { c -> c.isNotEmpty() && c.all { it == '-' || it == ':' } && c.contains('-') }

    private fun listItem(s: String): Pair<Boolean, String>? {
        for (marker in listOf("- ", "* ", "+ ")) if (s.startsWith(marker)) return false to s.drop(2)
        val dot = s.indexOf('.')
        if (dot > 0 && s.substring(0, dot).all { it.isDigit() } && s.drop(dot + 1).startsWith(" ")) {
            return true to s.drop(dot + 2)
        }
        return null
    }

    private val inlineParser: Parser = Parser.builder()
        .enabledBlockTypes(emptySet())
        .extensions(listOf(StrikethroughExtension.create()))
        .build()

    /** 強調・斜体・打ち消し・コード・リンクだけを解釈し、改行はそのまま残す。 */
    fun inline(s: String): AnnotatedString = buildAnnotatedString {
        fun walk(node: Node) {
            var child = node.firstChild
            while (child != null) {
                when (child) {
                    is MdText -> append(child.literal)
                    is SoftLineBreak, is HardLineBreak -> append("\n")
                    is HtmlInline -> append(child.literal)
                    is Code -> withStyle(code(13).toSpanStyle().copy(background = Color(0xFFF0F0F0))) { append(child.literal) }
                    is StrongEmphasis -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { walk(child) }
                    is Emphasis -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { walk(child) }
                    is Strikethrough -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { walk(child) }
                    is Link -> withLink(LinkAnnotation.Url(child.destination, TextLinkStyles(SpanStyle(color = RucQColor.link)))) { walk(child) }
                    else -> walk(child)
                }
                child = child.next
            }
        }
        walk(inlineParser.parse(s))
    }

    fun headings(blocks: List<MarkdownBlock>): List<MarkdownBlock.Heading> = blocks.filterIsInstance<MarkdownBlock.Heading>()
}

/** M PLUS 2 の行の高さ（ascent+descent）は 1.448em。iOS の lineSpacing はそこに足される。 */
private const val MPLUS_LINE = 1.448f

fun bodyStyle(size: Int, lineHeight: Float = 1.4f): TextStyle =
    mplus(size).copy(lineHeight = (size * (MPLUS_LINE + lineHeight - 1f)).sp)

@Composable
fun MarkdownView(
    source: String,
    modifier: Modifier = Modifier,
    bodySize: Int = 14,
    lineHeight: Float = 1.4f,
    headingModifier: (Int) -> Modifier = { Modifier },
) {
    val blocks = remember(source) { MarkdownParser.parse(source) }
    MarkdownView(blocks, modifier, bodySize, lineHeight, headingModifier)
}

@Composable
fun MarkdownView(
    blocks: List<MarkdownBlock>,
    modifier: Modifier = Modifier,
    bodySize: Int = 14,
    lineHeight: Float = 1.4f,
    headingModifier: (Int) -> Modifier = { Modifier },
) {
    val body = bodyStyle(bodySize, lineHeight).copy(color = Color.Black)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val size = listOf(30, 22, 18, 16, 14, 13)[block.level - 1]
                    Text(
                        MarkdownParser.inline(block.text),
                        style = mplus(size, FontWeight.Bold).copy(letterSpacing = 0.05.em, color = Color.Black),
                        modifier = headingModifier(block.id),
                    )
                }
                is MarkdownBlock.Paragraph -> Text(MarkdownParser.inline(block.text), style = body)
                is MarkdownBlock.ListBlock -> Column(Modifier.padding(start = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    block.items.forEachIndexed { i, item ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(if (block.ordered) "${i + 1}." else "•", style = body, modifier = Modifier.alignByBaseline())
                            Text(MarkdownParser.inline(item), style = body, modifier = Modifier.alignByBaseline())
                        }
                    }
                }
                is MarkdownBlock.CodeBlock -> Text(
                    block.text,
                    style = code(13),
                    color = Color(0xFFF0F0F0),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF222222))
                        .padding(12.dp),
                )
                is MarkdownBlock.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(Modifier.width(4.dp).fillMaxHeight().background(RucQColor.grayBorder))
                    Text(
                        MarkdownParser.inline(block.text),
                        style = mplus(bodySize).copy(color = Color(0xFF888888)),
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                is MarkdownBlock.Table -> {
                    val cols = maxOf(block.header.size, block.rows.maxOfOrNull { it.size } ?: 0)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))) {
                        TableRow(block.header, cols, true, RucQColor.primaryLight, body)
                        block.rows.forEachIndexed { i, row ->
                            TableRow(row, cols, false, Color(if (i % 2 == 0) 0xFFFAFAFA else 0xFFF0F0F0), body)
                        }
                    }
                }
                MarkdownBlock.Rule -> Box(
                    Modifier.padding(vertical = 4.dp).fillMaxWidth().height(1.dp).background(Color(0xFFCCCCCC)),
                )
            }
        }
    }
}

@Composable
private fun TableRow(cells: List<String>, cols: Int, bold: Boolean, background: Color, style: TextStyle) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        repeat(cols) { i ->
            Box(
                Modifier.weight(1f).fillMaxHeight().background(background).padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = if (bold) Alignment.Center else Alignment.CenterStart,
            ) {
                Text(
                    MarkdownParser.inline(cells.getOrElse(i) { "" }),
                    style = if (bold) style.copy(fontWeight = FontWeight.Bold) else style,
                    textAlign = if (bold) TextAlign.Center else TextAlign.Start,
                )
            }
        }
    }
}
