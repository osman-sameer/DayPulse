/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.domain

data class RichSpanStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val highlight: Boolean = false,
    val headingLevel: Int = 0, // 0 = Body, 1 = H1, 2 = H2
    val colorArgb: Int? = null
) {
    val isPlain: Boolean
        get() = !bold && !italic && !underline && !strikethrough && !highlight && headingLevel == 0 && colorArgb == null
}

data class RichTextSpan(
    val start: Int,
    val end: Int,
    val style: RichSpanStyle
)

data class LineEditResult(
    val text: String,
    val spans: List<RichTextSpan>,
    val selectionStart: Int,
    val selectionEnd: Int
)

enum class RichBlockType(val prefix: String) {
    BULLET("• "),
    CHECKLIST("☐ "),
    CHECKLIST_DONE("☑ "),
    QUOTE("┃ ")
}

object RichTextEngine {

    fun normalizeSpans(spans: List<RichTextSpan>, textLength: Int): List<RichTextSpan> {
        if (textLength <= 0 || spans.isEmpty()) return emptyList()
        val cleaned = spans
            .mapNotNull { span ->
                val s = span.start.coerceIn(0, textLength)
                val e = span.end.coerceIn(0, textLength)
                if (s < e && !span.style.isPlain) RichTextSpan(s, e, span.style) else null
            }
            .sortedWith(compareBy<RichTextSpan> { it.start }.thenBy { it.end })

        if (cleaned.isEmpty()) return emptyList()

        val merged = mutableListOf<RichTextSpan>()
        for (span in cleaned) {
            val prev = merged.lastOrNull()
            if (prev != null && prev.end == span.start && prev.style == span.style) {
                merged[merged.lastIndex] = prev.copy(end = span.end)
            } else {
                merged.add(span)
            }
        }
        return merged
    }

    fun styleAt(spans: List<RichTextSpan>, index: Int): RichSpanStyle {
        if (index < 0) return RichSpanStyle()
        return spans.firstOrNull { index in it.start until it.end }?.style ?: RichSpanStyle()
    }

    fun inspectSelectionStyle(
        spans: List<RichTextSpan>,
        selStart: Int,
        selEnd: Int
    ): RichSpanStyle {
        val min = minOf(selStart, selEnd)
        val max = maxOf(selStart, selEnd)
        if (min == max) {
            return if (min > 0) styleAt(spans, min - 1) else RichSpanStyle()
        }
        val segments = collectSegments(spans, min, max)
        if (segments.isEmpty()) return RichSpanStyle()

        val allBold = segments.all { it.style.bold }
        val allItalic = segments.all { it.style.italic }
        val allUnderline = segments.all { it.style.underline }
        val allStrike = segments.all { it.style.strikethrough }
        val allHighlight = segments.all { it.style.highlight }
        val firstHeading = segments.first().style.headingLevel
        val uniformHeading = if (segments.all { it.style.headingLevel == firstHeading }) firstHeading else 0
        val firstColor = segments.first().style.colorArgb
        val uniformColor = if (segments.all { it.style.colorArgb == firstColor }) firstColor else null

        return RichSpanStyle(
            bold = allBold,
            italic = allItalic,
            underline = allUnderline,
            strikethrough = allStrike,
            highlight = allHighlight,
            headingLevel = uniformHeading,
            colorArgb = uniformColor
        )
    }

    fun transformSelectionStyle(
        spans: List<RichTextSpan>,
        textLength: Int,
        selStart: Int,
        selEnd: Int,
        transform: (RichSpanStyle) -> RichSpanStyle
    ): List<RichTextSpan> {
        val min = minOf(selStart, selEnd).coerceIn(0, textLength)
        val max = maxOf(selStart, selEnd).coerceIn(0, textLength)
        if (min >= max) return normalizeSpans(spans, textLength)

        val normalized = normalizeSpans(spans, textLength)
        val result = mutableListOf<RichTextSpan>()

        // Preserve everything strictly outside [min, max)
        for (span in normalized) {
            if (span.end <= min || span.start >= max) {
                result.add(span)
            } else {
                if (span.start < min) {
                    result.add(span.copy(end = min))
                }
                if (span.end > max) {
                    result.add(span.copy(start = max))
                }
            }
        }

        // Partition [min, max) into contiguous existing-style and plain-style chunks, then transform
        val insideSegments = collectSegments(normalized, min, max)
        for (seg in insideSegments) {
            val updatedStyle = transform(seg.style)
            if (!updatedStyle.isPlain) {
                result.add(RichTextSpan(seg.start, seg.end, updatedStyle))
            }
        }

        return normalizeSpans(result, textLength)
    }

    fun toggleBoldOnSelection(spans: List<RichTextSpan>, textLength: Int, selStart: Int, selEnd: Int): List<RichTextSpan> {
        val active = inspectSelectionStyle(spans, selStart, selEnd).bold
        return transformSelectionStyle(spans, textLength, selStart, selEnd) { it.copy(bold = !active) }
    }

    fun toggleItalicOnSelection(spans: List<RichTextSpan>, textLength: Int, selStart: Int, selEnd: Int): List<RichTextSpan> {
        val active = inspectSelectionStyle(spans, selStart, selEnd).italic
        return transformSelectionStyle(spans, textLength, selStart, selEnd) { it.copy(italic = !active) }
    }

    fun toggleUnderlineOnSelection(spans: List<RichTextSpan>, textLength: Int, selStart: Int, selEnd: Int): List<RichTextSpan> {
        val active = inspectSelectionStyle(spans, selStart, selEnd).underline
        return transformSelectionStyle(spans, textLength, selStart, selEnd) { it.copy(underline = !active) }
    }

    fun toggleStrikethroughOnSelection(spans: List<RichTextSpan>, textLength: Int, selStart: Int, selEnd: Int): List<RichTextSpan> {
        val active = inspectSelectionStyle(spans, selStart, selEnd).strikethrough
        return transformSelectionStyle(spans, textLength, selStart, selEnd) { it.copy(strikethrough = !active) }
    }

    fun toggleHighlightOnSelection(spans: List<RichTextSpan>, textLength: Int, selStart: Int, selEnd: Int): List<RichTextSpan> {
        val active = inspectSelectionStyle(spans, selStart, selEnd).highlight
        return transformSelectionStyle(spans, textLength, selStart, selEnd) { it.copy(highlight = !active) }
    }

    fun setHeadingOnSelection(
        spans: List<RichTextSpan>,
        textLength: Int,
        selStart: Int,
        selEnd: Int,
        headingLevel: Int
    ): List<RichTextSpan> {
        val current = inspectSelectionStyle(spans, selStart, selEnd).headingLevel
        val next = if (current == headingLevel) 0 else headingLevel
        return transformSelectionStyle(spans, textLength, selStart, selEnd) { it.copy(headingLevel = next) }
    }

    fun setColorOnSelection(
        spans: List<RichTextSpan>,
        textLength: Int,
        selStart: Int,
        selEnd: Int,
        colorArgb: Int?
    ): List<RichTextSpan> {
        return transformSelectionStyle(spans, textLength, selStart, selEnd) { it.copy(colorArgb = colorArgb) }
    }

    fun applyTextEdit(
        oldText: String,
        newText: String,
        oldSpans: List<RichTextSpan>,
        activeTypingStyle: RichSpanStyle
    ): List<RichTextSpan> {
        if (oldText == newText) return normalizeSpans(oldSpans, newText.length)

        var prefixLen = 0
        val minLen = minOf(oldText.length, newText.length)
        while (prefixLen < minLen && oldText[prefixLen] == newText[prefixLen]) {
            prefixLen++
        }

        var suffixLen = 0
        while (
            suffixLen < (minLen - prefixLen) &&
            oldText[oldText.length - 1 - suffixLen] == newText[newText.length - 1 - suffixLen]
        ) {
            suffixLen++
        }

        val deletedStart = prefixLen
        val deletedEnd = oldText.length - suffixLen
        val insertedCount = newText.length - prefixLen - suffixLen
        val delta = insertedCount - (deletedEnd - deletedStart)

        val updated = mutableListOf<RichTextSpan>()

        for (span in oldSpans) {
            // Portion strictly before edit
            if (span.start < deletedStart) {
                val beforeEnd = minOf(span.end, deletedStart)
                if (span.start < beforeEnd) {
                    updated.add(RichTextSpan(span.start, beforeEnd, span.style))
                }
            }
            // Portion strictly after deleted range
            if (span.end > deletedEnd) {
                val afterStart = maxOf(span.start, deletedEnd) + delta
                val afterEnd = span.end + delta
                if (afterStart < afterEnd) {
                    updated.add(RichTextSpan(afterStart, afterEnd, span.style))
                }
            }
        }

        if (insertedCount > 0 && !activeTypingStyle.isPlain) {
            updated.add(RichTextSpan(deletedStart, deletedStart + insertedCount, activeTypingStyle))
        }

        return normalizeSpans(updated, newText.length)
    }

    fun toggleBlockPrefix(
        text: String,
        spans: List<RichTextSpan>,
        selStart: Int,
        selEnd: Int,
        blockType: RichBlockType
    ): LineEditResult {
        val minSel = minOf(selStart, selEnd).coerceIn(0, text.length)
        val maxSel = maxOf(selStart, selEnd).coerceIn(0, text.length)

        val lineStart = text.lastIndexOf('\n', (minSel - 1).coerceAtLeast(0))
            .let { if (minSel == 0 || it < 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', maxSel).let { if (it < 0) text.length else it }

        val targetSlice = text.substring(lineStart, lineEnd)
        val lines = targetSlice.split('\n')
        val prefix = blockType.prefix
        val allHavePrefix = lines.all { line ->
            when (blockType) {
                RichBlockType.CHECKLIST -> line.startsWith(RichBlockType.CHECKLIST.prefix) ||
                    line.startsWith(RichBlockType.CHECKLIST_DONE.prefix)
                else -> line.startsWith(prefix)
            }
        }

        var workingText = text
        var workingSpans = spans
        var newSelStart = minSel
        var newSelEnd = maxSel
        var currentLineOffset = lineStart

        for (line in lines) {
            val replacement = when {
                blockType == RichBlockType.CHECKLIST && line.startsWith(RichBlockType.CHECKLIST.prefix) -> {
                    // Toggle unchecked -> checked
                    RichBlockType.CHECKLIST_DONE.prefix + line.removePrefix(RichBlockType.CHECKLIST.prefix)
                }
                blockType == RichBlockType.CHECKLIST && line.startsWith(RichBlockType.CHECKLIST_DONE.prefix) -> {
                    // Toggle checked -> plain
                    line.removePrefix(RichBlockType.CHECKLIST_DONE.prefix)
                }
                allHavePrefix && line.startsWith(prefix) -> {
                    line.removePrefix(prefix)
                }
                else -> {
                    val stripped = stripKnownPrefixes(line)
                    prefix + stripped
                }
            }

            if (replacement != line) {
                val before = workingText.substring(0, currentLineOffset)
                val after = workingText.substring(currentLineOffset + line.length)
                val nextText = before + replacement + after
                val delta = replacement.length - line.length
                workingSpans = shiftSpansForLinePrefixEdit(
                    spans = workingSpans,
                    editOffset = currentLineOffset,
                    oldPrefixLen = (line.length - replacement.length).coerceAtLeast(0),
                    newPrefixLen = (replacement.length - line.length).coerceAtLeast(0),
                    newTextLength = nextText.length
                )
                workingText = nextText
                if (newSelStart >= currentLineOffset) newSelStart = (newSelStart + delta).coerceAtLeast(currentLineOffset)
                if (newSelEnd >= currentLineOffset) newSelEnd = (newSelEnd + delta).coerceAtLeast(currentLineOffset)
                currentLineOffset += replacement.length + 1
            } else {
                currentLineOffset += line.length + 1
            }
        }

        return LineEditResult(
            text = workingText,
            spans = normalizeSpans(workingSpans, workingText.length),
            selectionStart = newSelStart.coerceIn(0, workingText.length),
            selectionEnd = newSelEnd.coerceIn(0, workingText.length)
        )
    }

    fun toggleNumberedList(
        text: String,
        spans: List<RichTextSpan>,
        selStart: Int,
        selEnd: Int
    ): LineEditResult {
        val minSel = minOf(selStart, selEnd).coerceIn(0, text.length)
        val maxSel = maxOf(selStart, selEnd).coerceIn(0, text.length)

        val lineStart = text.lastIndexOf('\n', (minSel - 1).coerceAtLeast(0))
            .let { if (minSel == 0 || it < 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', maxSel).let { if (it < 0) text.length else it }

        val lines = text.substring(lineStart, lineEnd).split('\n')
        val numberRegex = Regex("^\\d+\\.\\s")
        val allNumbered = lines.all { numberRegex.containsMatchIn(it) }

        var workingText = text
        var workingSpans = spans
        var newSelStart = minSel
        var newSelEnd = maxSel
        var currentOffset = lineStart

        lines.forEachIndexed { idx, line ->
            val replacement = if (allNumbered) {
                line.replaceFirst(numberRegex, "")
            } else {
                "${idx + 1}. ${stripKnownPrefixes(line)}"
            }
            if (replacement != line) {
                val nextText = workingText.substring(0, currentOffset) +
                    replacement +
                    workingText.substring(currentOffset + line.length)
                val delta = replacement.length - line.length
                workingSpans = shiftSpansForLinePrefixEdit(
                    spans = workingSpans,
                    editOffset = currentOffset,
                    oldPrefixLen = (-delta).coerceAtLeast(0),
                    newPrefixLen = delta.coerceAtLeast(0),
                    newTextLength = nextText.length
                )
                workingText = nextText
                if (newSelStart >= currentOffset) newSelStart = (newSelStart + delta).coerceAtLeast(currentOffset)
                if (newSelEnd >= currentOffset) newSelEnd = (newSelEnd + delta).coerceAtLeast(currentOffset)
                currentOffset += replacement.length + 1
            } else {
                currentOffset += line.length + 1
            }
        }

        return LineEditResult(
            text = workingText,
            spans = normalizeSpans(workingSpans, workingText.length),
            selectionStart = newSelStart.coerceIn(0, workingText.length),
            selectionEnd = newSelEnd.coerceIn(0, workingText.length)
        )
    }

    fun serializeSpans(spans: List<RichTextSpan>): String {
        if (spans.isEmpty()) return "[]"
        return buildString {
            append('[')
            spans.forEachIndexed { index, span ->
                if (index > 0) append(',')
                val st = span.style
                append('{')
                append("\"s\":${span.start},\"e\":${span.end}")
                if (st.bold) append(",\"b\":1")
                if (st.italic) append(",\"i\":1")
                if (st.underline) append(",\"u\":1")
                if (st.strikethrough) append(",\"st\":1")
                if (st.highlight) append(",\"hl\":1")
                if (st.headingLevel != 0) append(",\"h\":${st.headingLevel}")
                if (st.colorArgb != null) append(",\"c\":${st.colorArgb}")
                append('}')
            }
            append(']')
        }
    }

    fun deserializeSpans(rawJson: String?, textLength: Int): List<RichTextSpan> {
        if (rawJson.isNullOrBlank() || rawJson == "[]") return emptyList()
        val objectRegex = Regex("\\{([^}]*)\\}")
        val pairRegex = Regex("\"([a-z]+)\"\\s*:\\s*(-?\\d+)")

        val parsed = objectRegex.findAll(rawJson).mapNotNull { match ->
            val fields = mutableMapOf<String, Int>()
            pairRegex.findAll(match.groupValues[1]).forEach { kv ->
                val value = kv.groupValues[2].toIntOrNull()
                if (value != null) {
                    fields[kv.groupValues[1]] = value
                }
            }
            val start = fields["s"] ?: return@mapNotNull null
            val end = fields["e"] ?: return@mapNotNull null
            val style = RichSpanStyle(
                bold = (fields["b"] ?: 0) == 1,
                italic = (fields["i"] ?: 0) == 1,
                underline = (fields["u"] ?: 0) == 1,
                strikethrough = (fields["st"] ?: 0) == 1,
                highlight = (fields["hl"] ?: 0) == 1,
                headingLevel = (fields["h"] ?: 0).coerceIn(0, 2),
                colorArgb = fields["c"]
            )
            RichTextSpan(start, end, style)
        }.toList()

        return normalizeSpans(parsed, textLength)
    }

    private fun stripKnownPrefixes(line: String): String {
        val numberRegex = Regex("^\\d+\\.\\s")
        return line
            .removePrefix(RichBlockType.BULLET.prefix)
            .removePrefix(RichBlockType.CHECKLIST.prefix)
            .removePrefix(RichBlockType.CHECKLIST_DONE.prefix)
            .removePrefix(RichBlockType.QUOTE.prefix)
            .replaceFirst(numberRegex, "")
    }

    private fun shiftSpansForLinePrefixEdit(
        spans: List<RichTextSpan>,
        editOffset: Int,
        oldPrefixLen: Int,
        newPrefixLen: Int,
        newTextLength: Int
    ): List<RichTextSpan> {
        val delta = newPrefixLen - oldPrefixLen
        val deleteEnd = editOffset + oldPrefixLen
        val shifted = spans.mapNotNull { span ->
            val newStart = when {
                span.start <= editOffset -> span.start
                span.start < deleteEnd -> editOffset
                else -> span.start + delta
            }
            val newEnd = when {
                span.end <= editOffset -> span.end
                span.end < deleteEnd -> editOffset
                else -> span.end + delta
            }
            if (newStart < newEnd) span.copy(start = newStart, end = newEnd) else null
        }
        return normalizeSpans(shifted, newTextLength)
    }

    private fun collectSegments(
        normalizedSpans: List<RichTextSpan>,
        min: Int,
        max: Int
    ): List<RichTextSpan> {
        val segments = mutableListOf<RichTextSpan>()
        var cursor = min
        for (span in normalizedSpans) {
            if (span.end <= min) continue
            if (span.start >= max) break
            val overlapStart = maxOf(span.start, min)
            val overlapEnd = minOf(span.end, max)
            if (cursor < overlapStart) {
                segments.add(RichTextSpan(cursor, overlapStart, RichSpanStyle()))
            }
            segments.add(RichTextSpan(overlapStart, overlapEnd, span.style))
            cursor = overlapEnd
        }
        if (cursor < max) {
            segments.add(RichTextSpan(cursor, max, RichSpanStyle()))
        }
        return segments
    }
}
