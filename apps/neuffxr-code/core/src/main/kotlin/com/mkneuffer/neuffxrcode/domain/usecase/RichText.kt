package com.mkneuffer.neuffxrcode.domain.usecase

/** A run of text in one style. */
data class Span(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false)

/** One piece of an agent's reply, in reading order. */
sealed interface Block {
    data class Paragraph(val spans: List<Span>) : Block
    data class Heading(val level: Int, val spans: List<Span>) : Block
    /** A list entry. [marker] is "•" or the entry's own number, such as "2.". */
    data class Item(val marker: String, val depth: Int, val spans: List<Span>) : Block
    data class Code(val text: String) : Block
    /** A table as rows of cells; the first row is its header. */
    data class Table(val rows: List<List<String>>) : Block
}

/**
 * Reads the Markdown agents write into blocks the app can draw. It covers what replies use in
 * practice: paragraphs, headings, lists, fenced code, tables, bold, italic and inline code.
 * Anything else is kept as plain text, so nothing an agent wrote is ever dropped.
 */
object RichText {
    private val heading = Regex("^(#{1,6})\\s+(.*)$")
    private val bullet = Regex("^(\\s*)[-*+]\\s+(.*)$")
    private val numbered = Regex("^(\\s*)(\\d+)[.)]\\s+(.*)$")
    private val fence = Regex("^\\s*(```|~~~)")
    private val tableRule = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")
    private val link = Regex("\\[([^\\]]+)]\\(([^)\\s]+)\\)")

    fun parse(text: String): List<Block> {
        val blocks = mutableListOf<Block>()
        val paragraph = mutableListOf<String>()
        fun endParagraph() {
            if (paragraph.isNotEmpty()) blocks += Block.Paragraph(spans(paragraph.joinToString(" ")))
            paragraph.clear()
        }
        val lines = text.trim().lines()
        var index = 0
        while (index < lines.size) {
            val line = lines[index]
            when {
                fence.containsMatchIn(line) -> {
                    endParagraph()
                    val code = mutableListOf<String>()
                    index++
                    // An unclosed fence, as in a reply that is still streaming, runs to the end.
                    while (index < lines.size && !fence.containsMatchIn(lines[index])) code += lines[index++]
                    blocks += Block.Code(code.joinToString("\n"))
                }
                line.isBlank() -> endParagraph()
                heading.matches(line) -> {
                    endParagraph()
                    val (marks, title) = heading.find(line)!!.destructured
                    blocks += Block.Heading(marks.length, spans(title.trimEnd('#', ' ')))
                }
                '|' in line && index + 1 < lines.size && tableRule.matches(lines[index + 1]) -> {
                    endParagraph()
                    val rows = mutableListOf(cells(line))
                    index += 2
                    while (index < lines.size && '|' in lines[index] && lines[index].isNotBlank()) rows += cells(lines[index++])
                    blocks += Block.Table(rows)
                    continue
                }
                bullet.matches(line) -> {
                    endParagraph()
                    val (indent, body) = bullet.find(line)!!.destructured
                    blocks += Block.Item("•", indent.length / 2, spans(body))
                }
                numbered.matches(line) -> {
                    endParagraph()
                    val (indent, number, body) = numbered.find(line)!!.destructured
                    blocks += Block.Item("$number.", indent.length / 2, spans(body))
                }
                else -> paragraph += line.trim()
            }
            index++
        }
        endParagraph()
        return blocks
    }

    /** The reply as one line of plain words, for places with room for a line only. */
    fun plain(text: String): String = parse(text).joinToString(" ") { block ->
        when (block) {
            is Block.Paragraph -> block.spans.joinToString("") { it.text }
            is Block.Heading -> block.spans.joinToString("") { it.text }
            is Block.Item -> block.spans.joinToString("") { it.text }
            is Block.Code -> block.text.lineSequence().firstOrNull().orEmpty()
            is Block.Table -> block.rows.firstOrNull().orEmpty().joinToString(", ")
        }
    }.replace(Regex("\\s+"), " ").trim()

    private fun cells(line: String): List<String> =
        line.trim().removePrefix("|").removeSuffix("|").split('|').map { cell -> spans(cell.trim()).joinToString("") { it.text } }

    /** Inline styles. A marker with no partner stays as the character it is. */
    fun spans(source: String): List<Span> {
        val text = link.replace(source) { it.groupValues[1] }
        val spans = mutableListOf<Span>()
        val run = StringBuilder()
        var bold = false
        var italic = false
        fun flush(code: Boolean = false) {
            if (run.isNotEmpty()) spans += Span(run.toString(), bold = bold && !code, italic = italic && !code, code = code)
            run.clear()
        }
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end == -1) run.append(c) else {
                        flush()
                        run.append(text, i + 1, end)
                        flush(code = true)
                        i = end
                    }
                }
                (c == '*' || c == '_') && i + 1 < text.length && text[i + 1] == c -> {
                    val marker = "$c$c"
                    if (bold || text.indexOf(marker, i + 2) != -1) {
                        flush()
                        bold = !bold
                        i++
                    } else run.append(c)
                }
                c == '*' || (c == '_' && wordEdge(text, i)) -> {
                    if (italic || closes(text, i, c)) {
                        flush()
                        italic = !italic
                    } else run.append(c)
                }
                else -> run.append(c)
            }
            i++
        }
        flush()
        return spans
    }

    // snake_case names are words, not emphasis.
    private fun wordEdge(text: String, i: Int): Boolean =
        i == 0 || i == text.length - 1 || !text[i - 1].isLetterOrDigit() || !text[i + 1].isLetterOrDigit()

    private fun closes(text: String, from: Int, marker: Char): Boolean {
        if (from + 1 >= text.length || text[from + 1].isWhitespace()) return false
        var i = from + 1
        while (i < text.length) {
            if (text[i] == marker && !text[i - 1].isWhitespace() && (marker == '*' || wordEdge(text, i))) return true
            i++
        }
        return false
    }
}
