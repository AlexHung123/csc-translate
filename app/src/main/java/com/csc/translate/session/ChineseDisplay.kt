package com.csc.translate.session

import com.github.houbb.opencc4j.util.ZhConverterUtil

object ChineseDisplay {
    fun toTraditional(text: String): String {
        val cleaned = scrubCaption(text)
        if (cleaned.isEmpty() || cleaned.none(::isCjk)) return cleaned
        val converted = runCatching { ZhConverterUtil.toTraditional(cleaned) }.getOrDefault(cleaned)
        return if (converted === cleaned) converted else scrubCaption(converted)
    }
}

/** Drop ASR junk: U+FFFD replacement marks and the filler 誒 / 诶. */
internal fun scrubCaption(text: String): String {
    if (text.isEmpty()) return text
    var i = 0
    while (i < text.length) {
        if (isCaptionJunk(text[i])) break
        i++
    }
    if (i == text.length) return text
    return buildString(text.length) {
        append(text, 0, i)
        for (j in i until text.length) {
            val ch = text[j]
            if (!isCaptionJunk(ch)) append(ch)
        }
    }
}

private fun isCaptionJunk(ch: Char): Boolean =
    ch == '\uFFFD' || ch == '誒' || ch == '诶'

private fun isCjk(ch: Char): Boolean {
    val c = ch.code
    return c in 0x3400..0x4DBF || c in 0x4E00..0x9FFF || c in 0xF900..0xFAFF
}

fun targetForDisplay(raw: String): String = ChineseDisplay.toTraditional(raw)
