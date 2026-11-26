package com.csc.translate.session

import com.github.houbb.opencc4j.util.ZhConverterUtil

object ChineseDisplay {
    fun toTraditional(text: String): String {
        if (text.isEmpty() || text.none(::isCjk)) return text
        return runCatching { ZhConverterUtil.toTraditional(text) }.getOrDefault(text)
    }
}

private fun isCjk(ch: Char): Boolean {
    val c = ch.code
    return c in 0x3400..0x4DBF || c in 0x4E00..0x9FFF || c in 0xF900..0xFAFF
}

fun targetForDisplay(raw: String): String = ChineseDisplay.toTraditional(raw)
