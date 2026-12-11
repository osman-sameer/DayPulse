/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import com.daypulse.app.domain.RichBlockType
import com.daypulse.app.domain.RichTextSpan

object RichTextRenderer {

    private val HighlightTint = Color(0x66FFD43B)

    fun buildAnnotated(
        text: String,
        spans: List<RichTextSpan>,
        quoteTint: Color,
        completedChecklistTint: Color
    ): AnnotatedString = buildAnnotatedString {
        append(text)

        // Block-level visual accents (quotes & completed checklist lines)
        var lineStart = 0
        while (lineStart < text.length) {
            val nextNewline = text.indexOf('\n', lineStart)
            val lineEnd = if (nextNewline < 0) text.length else nextNewline
            val line = text.substring(lineStart, lineEnd)

            when {
                line.startsWith(RichBlockType.QUOTE.prefix) -> {
                    addStyle(
                        style = SpanStyle(
                            color = quoteTint,
                            fontStyle = FontStyle.Italic
                        ),
                        start = lineStart,
                        end = lineEnd
                    )
                }
                line.startsWith(RichBlockType.CHECKLIST_DONE.prefix) -> {
                    addStyle(
                        style = SpanStyle(
                            color = completedChecklistTint,
                            textDecoration = TextDecoration.LineThrough
                        ),
                        start = lineStart,
                        end = lineEnd
                    )
                }
            }

            lineStart = if (nextNewline < 0) text.length else nextNewline + 1
        }

        // Inline rich text spans
        for (span in spans) {
            val s = span.start.coerceIn(0, text.length)
            val e = span.end.coerceIn(0, text.length)
            if (s >= e) continue
            val st = span.style

            val decorations = buildList {
                if (st.underline) add(TextDecoration.Underline)
                if (st.strikethrough) add(TextDecoration.LineThrough)
            }
            val textDecoration = when {
                decorations.isEmpty() -> null
                decorations.size == 1 -> decorations.first()
                else -> TextDecoration.combine(decorations)
            }

            val fontSize = when (st.headingLevel) {
                1 -> 22.sp
                2 -> 18.sp
                else -> androidx.compose.ui.unit.TextUnit.Unspecified
            }

            val fontWeight = when {
                st.bold || st.headingLevel == 1 -> FontWeight.Bold
                st.headingLevel == 2 -> FontWeight.SemiBold
                else -> null
            }

            addStyle(
                style = SpanStyle(
                    fontWeight = fontWeight,
                    fontStyle = if (st.italic) FontStyle.Italic else null,
                    textDecoration = textDecoration,
                    background = if (st.highlight) HighlightTint else Color.Unspecified,
                    fontSize = fontSize,
                    color = st.colorArgb?.let { Color(it) } ?: Color.Unspecified
                ),
                start = s,
                end = e
            )
        }
    }

    fun visualTransformation(
        spans: List<RichTextSpan>,
        quoteTint: Color,
        completedChecklistTint: Color
    ): VisualTransformation = VisualTransformation { input ->
        TransformedText(
            text = buildAnnotated(
                text = input.text,
                spans = spans,
                quoteTint = quoteTint,
                completedChecklistTint = completedChecklistTint
            ),
            offsetMapping = OffsetMapping.Identity
        )
    }
}
