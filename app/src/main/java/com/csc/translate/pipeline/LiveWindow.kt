package com.csc.translate.pipeline

internal const val LIVE_SENTENCE_WINDOW = 10

internal data class CaptionLine(
    val id: Long,
    val src: String,
    val tgt: String,
    val atMs: Long = 0L,
)

internal data class CaptionRow(
    val id: Long,
    val text: String,
    val typing: Boolean,
    val atMs: Long = 0L,
    val placeholder: Boolean = false,
)

internal data class LiveSnapshot(
    val lines: List<CaptionLine>,
    val pending: String,
    val pendingId: Long,
    val translatingId: Long,
    val queued: Int = 0,
)

/** Latest locked lines, plus the in-flight line when it has already slid off that window. */
internal fun liveCaptionWindow(
    lines: List<CaptionLine>,
    translatingId: Long,
    window: Int = LIVE_SENTENCE_WINDOW,
): List<CaptionLine> {
    val limit = window.coerceAtLeast(0)
    val locked = lines.filter { it.src.isNotBlank() }
    val keep = locked.takeLast(limit)
    if (translatingId == 0L || keep.any { it.id == translatingId }) return keep
    val current = locked.find { it.id == translatingId } ?: return keep
    return listOf(current) + keep
}

internal fun liveSourceRows(
    lines: List<CaptionLine>,
    pending: String,
    pendingId: Long,
    translatingId: Long = 0L,
    window: Int = LIVE_SENTENCE_WINDOW,
): List<CaptionRow> {
    val locked = liveCaptionWindow(lines, translatingId, window)
        .map { CaptionRow(id = it.id, text = it.src, typing = false, atMs = it.atMs) }
    if (pending.isNotBlank() && pendingId != 0L) {
        return locked + CaptionRow(id = pendingId, text = pending, typing = true)
    }
    if (locked.isEmpty()) return locked
    return locked.dropLast(1) + locked.last().copy(typing = true)
}

internal fun liveTargetRows(
    lines: List<CaptionLine>,
    translatingId: Long,
    pending: String = "",
    pendingId: Long = 0L,
    window: Int = LIVE_SENTENCE_WINDOW,
): List<CaptionRow> {
    val keep = liveCaptionWindow(lines, translatingId, window)
    val lastId = keep.lastOrNull()?.id ?: 0L
    val rows = keep.map { line ->
        val typing = line.id == translatingId ||
            (translatingId == 0L && pending.isBlank() && line.id == lastId)
        CaptionRow(
            id = line.id,
            text = line.tgt,
            typing = typing,
            atMs = line.atMs,
            placeholder = line.id == translatingId && line.tgt.isBlank(),
        )
    }
    if (pending.isNotBlank() && pendingId != 0L) {
        return rows + CaptionRow(id = pendingId, text = "", typing = false)
    }
    return rows
}

/**
 * English types one visible line at a time. Earlier lines stay frozen only after the
 * typewriter has caught up; later translations wait as empty slots.
 */
internal fun serialTypeIndex(
    rows: List<CaptionRow>,
    revealed: Map<Long, Int>,
): Int {
    for (i in rows.indices) {
        val row = rows[i]
        if (row.placeholder && row.text.isBlank()) return i
        if (row.text.isBlank()) continue
        if ((revealed[row.id] ?: 0) < row.text.length) return i
    }
    return -1
}
