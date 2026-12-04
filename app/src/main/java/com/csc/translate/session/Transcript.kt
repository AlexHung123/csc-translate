package com.csc.translate.session

import com.csc.translate.net.ServerEvent

data class Transcript(
    val sourceRaw: String = "",
    val targetRaw: String = "",
) {
    val isEmpty: Boolean get() = sourceRaw.isBlank() && targetRaw.isBlank()
}

fun Transcript.applyEvent(event: ServerEvent): Transcript = when (event.event) {
    "chunk", "flush" -> {
        val nextTarget = when {
            event.fullText != null -> event.fullText
            else -> targetRaw + (event.text ?: "")
        }
        val nextSource = when {
            event.sourceTextFull != null -> event.sourceTextFull
            event.sourceText != null -> sourceRaw + event.sourceText
            else -> sourceRaw
        }
        copy(sourceRaw = nextSource, targetRaw = nextTarget)
    }
    "done" -> copy(
        sourceRaw = event.sourceText ?: sourceRaw,
        targetRaw = event.fullText ?: targetRaw,
    )
    else -> this
}

private val ALL_CAPS_SENTENCE_REGEX = Regex("(^|[.!?。！？]\\s*|\\n+)([^a-z0-9]*)([a-z])")

internal fun hasUpperAndNoLower(raw: String): Boolean {
    var sawUpper = false
    for (i in 0 until raw.length) {
        val c = raw[i]
        if (c.isLowerCase()) return false
        if (!sawUpper && c.isUpperCase()) sawUpper = true
    }
    return sawUpper
}

private fun formatDisplaySegment(segment: String, direction: String, sentenceCaseAllCaps: Boolean): String {
    if (segment.isEmpty()) return segment
    val cased = if (!sentenceCaseAllCaps || direction != "en-zh") {
        segment
    } else {
        ALL_CAPS_SENTENCE_REGEX.replace(segment.lowercase()) { match ->
            match.groupValues[1] + match.groupValues[2] + match.groupValues[3].uppercase()
        }
    }
    return ChineseDisplay.toTraditional(cased)
}

private fun formatDisplayChunk(chunk: String, direction: String, sentenceCaseAllCaps: Boolean): String {
    if (chunk.isEmpty()) return chunk
    val firstNl = chunk.indexOf('\n')
    if (firstNl < 0) return formatDisplaySegment(chunk, direction, sentenceCaseAllCaps)
    return buildString(chunk.length) {
        var start = 0
        var nl = firstNl
        while (nl >= 0) {
            if (nl > start) {
                append(formatDisplaySegment(chunk.substring(start, nl), direction, sentenceCaseAllCaps))
            }
            append('\n')
            start = nl + 1
            nl = chunk.indexOf('\n', start)
        }
        if (start < chunk.length) {
            append(formatDisplaySegment(chunk.substring(start), direction, sentenceCaseAllCaps))
        }
    }
}

fun sourceForDisplay(raw: String, direction: String): String {
    if (raw.isEmpty()) return raw
    val allCaps = direction == "en-zh" && hasUpperAndNoLower(raw)
    return formatDisplayChunk(raw, direction, allCaps)
}

/**
 * Incrementally formats full-session transcripts so completed lines are converted
 * via OpenCC / casing only once instead of re-converting hundreds of thousands of
 * characters on every streaming token.
 */
internal class DisplaySideCache(private val isSource: Boolean) {
    private var lastRaw: String = ""
    private var lastDirection: String = ""
    private var lastAllCaps: Boolean = false
    private var settledRawEnd: Int = 0
    private var settledDisplay: String = ""
    private var lastFullDisplay: String = ""

    @Synchronized
    fun clear() {
        lastRaw = ""
        lastDirection = ""
        lastAllCaps = false
        settledRawEnd = 0
        settledDisplay = ""
        lastFullDisplay = ""
    }

    @Synchronized
    fun format(raw: String, direction: String = ""): String {
        if (raw.isEmpty()) {
            clear()
            return ""
        }
        if ((raw === lastRaw || raw == lastRaw) && direction == lastDirection) {
            return lastFullDisplay
        }
        val allCaps = isSource && direction == "en-zh" && hasUpperAndNoLower(raw)
        if (direction != lastDirection || allCaps != lastAllCaps) {
            val cut = raw.lastIndexOf('\n') + 1
            settledRawEnd = cut
            settledDisplay = if (cut > 0) formatDisplayChunk(raw.substring(0, cut), direction, allCaps) else ""
            val tail = if (cut < raw.length) formatDisplayChunk(raw.substring(cut), direction, allCaps) else ""
            val full = if (settledDisplay.isEmpty()) tail else if (tail.isEmpty()) settledDisplay else settledDisplay + tail
            lastRaw = raw
            lastDirection = direction
            lastAllCaps = allCaps
            lastFullDisplay = full
            return full
        }

        if (settledRawEnd > 0 && (raw.length < settledRawEnd || !raw.regionMatches(0, lastRaw, 0, settledRawEnd))) {
            val limit = minOf(lastRaw.length, raw.length)
            var common = 0
            while (common < limit && lastRaw[common] == raw[common]) common++
            val cut = if (common > 0) raw.lastIndexOf('\n', common - 1) + 1 else 0
            settledRawEnd = cut
            settledDisplay = if (cut > 0) formatDisplayChunk(raw.substring(0, cut), direction, allCaps) else ""
        }

        val latestCut = raw.lastIndexOf('\n') + 1
        if (latestCut > settledRawEnd) {
            settledDisplay += formatDisplayChunk(raw.substring(settledRawEnd, latestCut), direction, allCaps)
            settledRawEnd = latestCut
        }

        val tail = if (settledRawEnd < raw.length) {
            formatDisplayChunk(raw.substring(settledRawEnd), direction, allCaps)
        } else {
            ""
        }
        val full = if (settledDisplay.isEmpty()) tail else if (tail.isEmpty()) settledDisplay else settledDisplay + tail
        lastRaw = raw
        lastFullDisplay = full
        return full
    }
}

object TitleFormatter {
    private val endPunct = Regex("[。！？.!?\\n]")
    const val EMPTY = "No speech detected"

    fun title(source: String, target: String): String {
        firstMeaningful(source)?.let { return it }
        firstMeaningful(target)?.let { return it }
        return EMPTY
    }

    internal fun firstMeaningful(text: String): String? {
        val t = text.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        if (t.isEmpty()) return null
        if (t.all { it.isWhitespace() || it in "。！？.!?,，、；;:：…—-" }) return null
        val idx = endPunct.find(t)?.range?.first ?: -1
        val sentence = if (idx > 0) t.substring(0, idx).trim() else t
        return sentence.take(40).ifBlank { null }
    }
}
