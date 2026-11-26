package com.csc.translate

import com.csc.translate.pipeline.CaptionLine
import com.csc.translate.pipeline.CaptionRow
import com.csc.translate.pipeline.liveSourceRows
import com.csc.translate.pipeline.liveTargetRows
import com.csc.translate.pipeline.serialTypeIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveWindowTest {
    @Test
    fun sourceKeepsTheLatestLockedLinesAndPending() {
        val lines = (1L..12L).map { CaptionLine(id = it, src = "中$it。", tgt = "En$it.") }
        val rows = liveSourceRows(lines, pending = "还在说", pendingId = 99L, window = 10)
        assertEquals((3L..12L).toList() + 99L, rows.map { it.id })
        assertEquals("还在说", rows.last().text)
        assertTrue(rows.last().typing)
        assertTrue(rows.dropLast(1).none { it.typing })
    }

    @Test
    fun lastLockedSourceTypesWhenThereIsNoPending() {
        val lines = listOf(
            CaptionLine(id = 1, src = "一。", tgt = "One."),
            CaptionLine(id = 2, src = "二。", tgt = "Two."),
        )
        val rows = liveSourceRows(lines, pending = "", pendingId = 0L, window = 10)
        assertEquals(listOf(1L, 2L), rows.map { it.id })
        assertFalse(rows[0].typing)
        assertTrue(rows[1].typing)
    }

    @Test
    fun targetTypesTheTranslatingLine() {
        val lines = (1L..3L).map { CaptionLine(id = it, src = "中$it。", tgt = "En$it.") }
        val rows = liveTargetRows(lines, translatingId = 2L, window = 2)
        assertEquals(listOf(2L, 3L), rows.map { it.id })
        assertTrue(rows[0].typing)
        assertFalse(rows[1].typing)
    }

    @Test
    fun targetKeepsAnEmptyLastLineWhileItTypes() {
        val lines = listOf(
            CaptionLine(id = 1, src = "一。", tgt = "One."),
            CaptionLine(id = 2, src = "二。", tgt = ""),
        )
        val rows = liveTargetRows(lines, translatingId = 2L, window = 10)
        assertEquals(listOf(1L, 2L), rows.map { it.id })
        assertEquals("", rows.last().text)
        assertTrue(rows.last().typing)
        assertTrue(rows.last().placeholder)
    }

    @Test
    fun targetKeepsEmptyQueuedLines() {
        val lines = listOf(
            CaptionLine(id = 1, src = "一。", tgt = "One."),
            CaptionLine(id = 2, src = "二。", tgt = ""),
            CaptionLine(id = 3, src = "三。", tgt = ""),
        )
        val rows = liveTargetRows(lines, translatingId = 2L)
        assertEquals(listOf(1L, 2L, 3L), rows.map { it.id })
        assertEquals("", rows[2].text)
        assertFalse(rows[2].typing)
        assertFalse(rows[2].placeholder)
        assertTrue(rows[1].placeholder)
    }

    @Test
    fun bothSidesShareTheSameLockedIds() {
        val lines = listOf(
            CaptionLine(id = 1, src = "一。", tgt = "One."),
            CaptionLine(id = 2, src = "二。", tgt = ""),
        )
        val src = liveSourceRows(lines, pending = "还在说", pendingId = 99L, translatingId = 2L)
        val tgt = liveTargetRows(lines, translatingId = 2L, pending = "还在说", pendingId = 99L)
        assertEquals(listOf(1L, 2L, 99L), src.map { it.id })
        assertEquals(src.map { it.id }, tgt.map { it.id })
        assertEquals("还在说", src.last().text)
        assertEquals("", tgt.last().text)
        assertFalse(tgt.last().typing)
        assertFalse(tgt.last().placeholder)
        assertTrue(tgt[1].placeholder)
    }

    @Test
    fun translatingLineOutsideTheWindowStaysVisible() {
        val lines = (1L..12L).map { id ->
            CaptionLine(id = id, src = "中$id。", tgt = if (id == 1L) "" else "En$id.")
        }
        val src = liveSourceRows(lines, pending = "", pendingId = 0L, translatingId = 1L, window = 10)
        val tgt = liveTargetRows(lines, translatingId = 1L, window = 10)
        assertEquals(listOf(1L) + (3L..12L).toList(), src.map { it.id })
        assertEquals(src.map { it.id }, tgt.map { it.id })
        assertEquals("", tgt.first().text)
        assertTrue(tgt.first().typing)
        assertTrue(tgt.first().placeholder)
        assertFalse(src.first().typing)
        assertTrue(src.last().typing)
    }

    @Test
    fun serialTypeIndexWaitsForThePreviousLine() {
        val rows = listOf(
            CaptionRow(id = 1, text = "One.", typing = false),
            CaptionRow(id = 2, text = "Two.", typing = true),
            CaptionRow(id = 3, text = "", typing = false, placeholder = true),
        )
        assertEquals(0, serialTypeIndex(rows, emptyMap()))
        assertEquals(1, serialTypeIndex(rows, mapOf(1L to 4)))
        assertEquals(2, serialTypeIndex(rows, mapOf(1L to 4, 2L to 4)))
    }

    @Test
    fun serialTypeIndexSkipsBlankQueuedLines() {
        val rows = listOf(
            CaptionRow(id = 1, text = "One.", typing = false),
            CaptionRow(id = 2, text = "", typing = false),
            CaptionRow(id = 3, text = "Three.", typing = false),
        )
        assertEquals(0, serialTypeIndex(rows, emptyMap()))
        assertEquals(2, serialTypeIndex(rows, mapOf(1L to 4)))
    }

    @Test
    fun serialTypeIndexIsNegativeWhenEveryLineIsCaughtUp() {
        val rows = listOf(CaptionRow(id = 1, text = "One.", typing = true))
        assertEquals(-1, serialTypeIndex(rows, mapOf(1L to 4)))
    }
}
