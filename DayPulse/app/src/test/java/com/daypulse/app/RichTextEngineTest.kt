/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app

import com.daypulse.app.domain.RichBlockType
import com.daypulse.app.domain.RichSpanStyle
import com.daypulse.app.domain.RichTextEngine
import com.daypulse.app.domain.RichTextSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RichTextEngineTest {

    @Test
    fun `toggle bold italic and underline across overlapping selections cleanly splits and merges`() {
        val text = "Hello World"
        // Bold whole string
        var spans = RichTextEngine.toggleBoldOnSelection(emptyList(), text.length, 0, text.length)
        assertEquals(1, spans.size)
        assertTrue(RichTextEngine.inspectSelectionStyle(spans, 0, text.length).bold)

        // Italicize "World" (6..11)
        spans = RichTextEngine.toggleItalicOnSelection(spans, text.length, 6, 11)
        assertEquals(2, spans.size)
        assertTrue(RichTextEngine.styleAt(spans, 0).bold)
        assertFalse(RichTextEngine.styleAt(spans, 0).italic)
        assertTrue(RichTextEngine.styleAt(spans, 7).bold)
        assertTrue(RichTextEngine.styleAt(spans, 7).italic)

        // Un-bold "World" (6..11) -> "Hello " stays Bold, "World" stays Italic only
        spans = RichTextEngine.toggleBoldOnSelection(spans, text.length, 6, 11)
        assertTrue(RichTextEngine.styleAt(spans, 2).bold)
        assertFalse(RichTextEngine.styleAt(spans, 7).bold)
        assertTrue(RichTextEngine.styleAt(spans, 7).italic)
    }

    @Test
    fun `applyTextEdit shifts spans on insertion and deletion and applies active typing style`() {
        val initialText = "Plan day"
        val boldDay = listOf(RichTextSpan(5, 8, RichSpanStyle(bold = true)))

        // Insert "my " at index 5 with italic typing style -> "Plan my day"
        val afterInsert = RichTextEngine.applyTextEdit(
            oldText = initialText,
            newText = "Plan my day",
            oldSpans = boldDay,
            activeTypingStyle = RichSpanStyle(italic = true)
        )
        assertTrue(RichTextEngine.styleAt(afterInsert, 5).italic) // 'm'
        assertTrue(RichTextEngine.styleAt(afterInsert, 8).bold)   // 'd' shifted from 5 -> 8

        // Delete "my " -> "Plan day", bold returns to 5..8
        val afterDelete = RichTextEngine.applyTextEdit(
            oldText = "Plan my day",
            newText = "Plan day",
            oldSpans = afterInsert,
            activeTypingStyle = RichSpanStyle()
        )
        assertEquals(1, afterDelete.size)
        assertEquals(5, afterDelete.first().start)
        assertEquals(8, afterDelete.first().end)
        assertTrue(afterDelete.first().style.bold)
    }

    @Test
    fun `bullet checklist and numbered list toggles adjust prefixes and shift spans`() {
        val text = "Buy milk\nWalk dog"
        val spans = listOf(RichTextSpan(4, 8, RichSpanStyle(bold = true))) // "milk"

        val bulleted = RichTextEngine.toggleBlockPrefix(text, spans, 0, text.length, RichBlockType.BULLET)
        assertEquals("• Buy milk\n• Walk dog", bulleted.text)
        assertEquals("milk", bulleted.text.substring(bulleted.spans.first().start, bulleted.spans.first().end))

        val numbered = RichTextEngine.toggleNumberedList(text, spans, 0, text.length)
        assertEquals("1. Buy milk\n2. Walk dog", numbered.text)
        assertEquals("milk", numbered.text.substring(numbered.spans.first().start, numbered.spans.first().end))

        // Checklist cycles: plain -> unchecked -> checked -> plain
        val unchecked = RichTextEngine.toggleBlockPrefix("Call doctor", emptyList(), 0, 0, RichBlockType.CHECKLIST)
        assertEquals("☐ Call doctor", unchecked.text)
        val checked = RichTextEngine.toggleBlockPrefix(unchecked.text, emptyList(), 0, 0, RichBlockType.CHECKLIST)
        assertEquals("☑ Call doctor", checked.text)
        val plainAgain = RichTextEngine.toggleBlockPrefix(checked.text, emptyList(), 0, 0, RichBlockType.CHECKLIST)
        assertEquals("Call doctor", plainAgain.text)
    }

    @Test
    fun `rich text spans serialize and deserialize cleanly without loss`() {
        val spans = listOf(
            RichTextSpan(
                start = 0,
                end = 7,
                style = RichSpanStyle(
                    bold = true,
                    italic = true,
                    underline = true,
                    highlight = true,
                    headingLevel = 1,
                    colorArgb = 0xFF3B5BDB.toInt()
                )
            ),
            RichTextSpan(
                start = 10,
                end = 15,
                style = RichSpanStyle(strikethrough = true, headingLevel = 2)
            )
        )
        val json = RichTextEngine.serializeSpans(spans)
        val restored = RichTextEngine.deserializeSpans(json, 20)
        assertEquals(spans, restored)
    }
}
