package com.mkneuffer.neuffxrcode.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.domain.usecase.Block
import com.mkneuffer.neuffxrcode.domain.usecase.RichText
import com.mkneuffer.neuffxrcode.domain.usecase.Span
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

/** An agent's reply with its headings, lists, code and tables drawn as such, not as raw marks. */
@Composable
fun RichTextView(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = PicoTheme.typography.bodyLargeMultiline,
    color: Color = BrandColors.Body,
) {
    val blocks = remember(text) { RichText.parse(text) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { block ->
            when (block) {
                is Block.Paragraph -> Text(styled(block.spans), style = style, color = color)
                is Block.Heading -> Text(
                    styled(block.spans),
                    style = if (block.level <= 2) PicoTheme.typography.titleMedium else style.copy(fontWeight = FontWeight.SemiBold),
                    color = BrandColors.White,
                )
                is Block.Item -> Row(
                    modifier = Modifier.padding(start = (block.depth * 20).dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(block.marker, style = style, color = BrandColors.Steel)
                    Text(styled(block.spans), style = style, color = color)
                }
                is Block.Code -> Text(
                    block.text,
                    style = PicoTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    color = BrandColors.Body,
                    softWrap = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BrandColors.Ink, RoundedCornerShape(12.dp))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
                is Block.Table -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    block.rows.forEachIndexed { index, row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { cell ->
                                Text(
                                    cell,
                                    style = PicoTheme.typography.bodyMedium,
                                    color = if (index == 0) BrandColors.Steel else color,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun styled(spans: List<Span>): AnnotatedString = buildAnnotatedString {
    spans.forEach { span ->
        val look = SpanStyle(
            fontWeight = if (span.bold) FontWeight.SemiBold else null,
            fontStyle = if (span.italic) FontStyle.Italic else null,
            fontFamily = if (span.code) FontFamily.Monospace else null,
            color = if (span.bold || span.code) BrandColors.White else Color.Unspecified,
        )
        withStyle(look) { append(span.text) }
    }
}
