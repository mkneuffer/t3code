package com.mkneuffer.neuffxrcode

import com.mkneuffer.neuffxrcode.domain.usecase.Block
import com.mkneuffer.neuffxrcode.domain.usecase.RichText
import com.mkneuffer.neuffxrcode.domain.usecase.Span
import kotlin.test.Test
import kotlin.test.assertEquals

class RichTextTest {
    @Test
    fun aReplyBecomesHeadingsParagraphsListsCodeAndTables() {
        val blocks = RichText.parse(
            """
            ## Plan

            Two steps,
            in order.

            - Add the **bed** model
              - with `soil`
            2. Run tests

            ```kotlin
            val beds = 3
            ```

            | File | Lines |
            | --- | ---: |
            | `Bed.kt` | 40 |
            """.trimIndent(),
        )
        assertEquals(
            listOf(
                Block.Heading(2, listOf(Span("Plan"))),
                Block.Paragraph(listOf(Span("Two steps, in order."))),
                Block.Item("•", 0, listOf(Span("Add the "), Span("bed", bold = true), Span(" model"))),
                Block.Item("•", 1, listOf(Span("with "), Span("soil", code = true))),
                Block.Item("2.", 0, listOf(Span("Run tests"))),
                Block.Code("val beds = 3"),
                Block.Table(listOf(listOf("File", "Lines"), listOf("Bed.kt", "40"))),
            ),
            blocks,
        )
    }

    @Test
    fun markersWithoutAPartnerStayAsWritten() {
        assertEquals(listOf(Span("2 * 3 and plant_bed_count")), RichText.spans("2 * 3 and plant_bed_count"))
        assertEquals(listOf(Span("a "), Span("b", italic = true), Span(" c")), RichText.spans("a *b* c"))
        assertEquals(listOf(Span("see the guide")), RichText.spans("see [the guide](https://example.com/g)"))
        assertEquals(listOf(Span("an open ` tick")), RichText.spans("an open ` tick"))
    }

    @Test
    fun aReplyStillStreamingKeepsItsOpenCodeBlock() {
        assertEquals(listOf(Block.Paragraph(listOf(Span("Running:"))), Block.Code("gradle test")), RichText.parse("Running:\n```\ngradle test"))
    }

    @Test
    fun oneLineOfPlainWordsForStatusLines() {
        assertEquals("Done All 48 tests pass.", RichText.plain("# Done\n\nAll **48** tests `pass`."))
    }
}
