package com.csc.translate

import com.csc.translate.session.ChineseDisplay
import com.csc.translate.session.sourceForDisplay
import com.csc.translate.session.targetForDisplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ChineseDisplayTest {
    @Test
    fun convertsSimplifiedToTraditional() {
        assertEquals("這是繁體中文", ChineseDisplay.toTraditional("这是繁体中文"))
        assertEquals("頭髮", ChineseDisplay.toTraditional("头发"))
        assertEquals("軟件開發", ChineseDisplay.toTraditional("软件开发"))
    }

    @Test
    fun leavesEnglishUnchanged() {
        val raw = "Hello NASA"
        assertEquals(raw, ChineseDisplay.toTraditional(raw))
        assertSame(raw, ChineseDisplay.toTraditional(raw))
    }

    @Test
    fun displayHelpersConvertChinese() {
        assertEquals("你好，世界", sourceForDisplay("你好，世界", "zh-en"))
        assertEquals("這是測試", targetForDisplay("这是测试"))
    }

    @Test
    fun dropsReplacementMarksAndFiller() {
        assertEquals(
            "都會繼續舉辦呢一啲嘅活動。",
            ChineseDisplay.toTraditional("都會繼續舉辦呢一\uFFFD\uFFFD啲嘅活動。"),
        )
        assertEquals("咁好。", ChineseDisplay.toTraditional("誒咁好。"))
        assertEquals("咁好。", ChineseDisplay.toTraditional("诶咁好。"))
        assertEquals("Hello NASA", ChineseDisplay.toTraditional("Hello NASA\uFFFD"))
    }
}
