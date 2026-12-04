package com.csc.translate.pipeline

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import com.csc.translate.session.scrubCaption
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

private const val MIN_SPEECH = (0.25 * RATE).toInt()
private const val PREROLL = (0.4 * RATE).toInt()
/** Matches qwen-asr-demo-streaming's CHUNK_MS = 500. */
private const val VOLATILE = (0.5 * RATE).toInt()
private const val GAP = RATE
/** After a completed sentence, a breath shorter than this stays in the same stream. */
private const val ENDED_GAP = (0.35 * RATE).toInt()
private const val LONGEST = 15 * RATE
private const val TAIL_WAIT = (0.6 * RATE).toInt()
private const val TRANSLATION_QUEUE = 64
/** ~6 s of 100 ms frames. A slow decode drops extra live audio instead of growing forever. */
private const val AUDIO_QUEUE = 64
private const val TRANSLATE_LIMIT_MS = 30_000L
private const val TRANSLATE_FIRST_MS = 8_000L
private const val ASR_CONTEXT_LIMIT = 80
private const val ASR_FAILS = 5

/**
 * The phone's ASR + translate path. It hears 16 kHz PCM, cuts speech the way Tomoru's Qwen3-ASR
 * stretch runner does, and pushes only the samples not yet sent to [decode]. A true second
 * argument finishes that utterance. [translate] runs for each locked line. Each partial is shown
 * in full; the last few pieces stay unfixed. A sentence stays once shown. A new stream may carry
 * the recent caption as context. Echoed context is stripped before a sentence can lock.
 * A sentence with speech after it still waits 0.35 s of quiet before the stream ends, so a
 * breath does not split one utterance. The unfinished tail of a final waits 0.6 s, and joins
 * the next stretch if the speaker goes on.
 *
 * Finished lines wait in a queue of [translationQueue] and are translated one at a time, as
 * Tomoru's live session does. A line that does not fit is left untranslated. Only a locked
 * sentence is sent to [translate]; the open Chinese tail stays untranslated until it locks.
 * Tokens of a locked line append on screen as they stream in. A call with no first
 * token in [translateFirstMs] is dropped so the next locked line can start; a call
 * that is already streaming is kept until [translateLimitMs]. [onView] still
 * receives the full session, coalesced to the latest snapshot; [liveView] is the
 * latest [LIVE_SENTENCE_WINDOW] locked lines, the in-flight line if it is older,
 * and the open tail.
 */
internal class StretchSession(
    parent: CoroutineScope,
    private val srcLang: String,
    private val tgtLang: String,
    private val decode: suspend (pcm: ByteArray, finish: Boolean, context: String) -> String,
    private val translate: suspend (text: String, onPartial: (String) -> Unit) -> String,
    private val release: () -> Unit = {},
    floor: Double = 0.02,
    private val voice: Voice = Level(floor),
    private val onView: (src: String, tgt: String) -> Unit = { _, _ -> },
    private val onError: (Throwable) -> Unit = {},
    private val translationQueue: Int = TRANSLATION_QUEUE,
    private val translateLimitMs: Long = TRANSLATE_LIMIT_MS,
    private val translateFirstMs: Long = TRANSLATE_FIRST_MS,
) {
    private val scope = CoroutineScope(SupervisorJob(parent.coroutineContext[Job]) + Dispatchers.Default)
    private val detector = Detector(voice)
    private val incoming = Channel<Incoming>(AUDIO_QUEUE)
    private val translations = Channel<Work>(translationQueue)
    private val lock = Any()
    private val inflight = AtomicInteger(0)
    private val finished = CompletableDeferred<Unit>()
    private var viewDirty = false
    private var viewFlushing = false
    private var droppedAudio = 0

    private val pcm = ByteArrayOutputStream()
    private var base = 0
    private var total = 0
    private var stepped = 0
    private var voiceOn = false
    private var heardVoice = false
    private var onAt = 0
    private var offAt = 0
    private var open = false
    private var ended = false
    private var start = 0
    private var sent = 0
    private var decodedAt = 0
    private var generation = 0
    private var pendingDecode: Pending? = null
    private var streamContext = ""
    private var asrFails = 0

    private val hypothesis = Hypothesis()
    private val lines = mutableListOf<Line>()
    private val lockedSource = StringBuilder()
    private var cachedSourcePending: String? = ""
    private var cachedSource = ""
    private val settledTarget = StringBuilder()
    private var settledTargetIndex = 0
    private var cachedTargetDirty = false
    private var cachedTarget = ""
    private var pending = ""
    private var pendingId = 0L
    private var nextId = 1L
    private var translatingId = 0L
    private var shown = ""
    private var discarded = 0

    private val job = scope.launch {
        try {
            run()
        } catch (t: Throwable) {
            if (t !is CancellationException) onError(t)
        } finally {
            runCatching { release() }
            finished.complete(Unit)
        }
    }

    init {
        scope.launch {
            for (work in translations) translateFinal(work)
        }
    }

    fun write(chunk: ByteArray) {
        if (chunk.isEmpty()) return
        if (incoming.trySend(Incoming.Audio(chunk)).isFailure) {
            droppedAudio++
            if (droppedAudio == 1 || droppedAudio % 50 == 0) {
                trace("audio drop $droppedAudio")
            }
        }
    }

    suspend fun finish() {
        incoming.send(Incoming.Finish)
        finished.await()
    }

    fun stop() {
        scope.cancel()
        (voice as? AutoCloseable)?.close()
    }

    fun snapshot(): Pair<String, String> = synchronized(lock) { source() to target() }

    fun liveView(): LiveSnapshot = synchronized(lock) {
        val all = lines.map { CaptionLine(it.id, it.src, it.tgt, it.atMs) }
        val behind = inflight.get() - if (translatingId != 0L) 1 else 0
        LiveSnapshot(
            lines = liveCaptionWindow(all, translatingId),
            pending = pending,
            pendingId = pendingId,
            translatingId = translatingId,
            queued = behind.coerceAtLeast(0),
        )
    }

    /** For tests: returns once audio queued before the call has been decoded. */
    suspend fun awaitIdle() {
        val done = CompletableDeferred<Unit>()
        incoming.send(Incoming.Sync(done))
        done.await()
    }

    private suspend fun run() {
        while (true) {
            val first = incoming.receive()
            val batch = mutableListOf(first)
            while (true) {
                val next = incoming.tryReceive().getOrNull() ?: break
                batch += next
            }
            var stop = false
            var sync: CompletableDeferred<Unit>? = null
            for (item in batch) {
                when (item) {
                    is Incoming.Audio -> feed(item.pcm)
                    Incoming.Finish -> stop = true
                    is Incoming.Sync -> sync = item.done
                }
            }
            val req = takePending()
            if (req != null) applyDecoded(req)
            val tail = takeQuiet()
            if (tail.isNotEmpty()) publish(tail)
            if (stop) {
                val partial = takePending()
                if (partial != null) applyDecoded(partial)
                val last = finalNow()
                if (last != null) applyDecoded(last)
                val flushed = lockTail()
                if (flushed.isNotEmpty()) publish(flushed)
                sync?.complete(Unit)
                val deadline = System.nanoTime() + 30_000_000_000L
                while (inflight.get() > 0 && System.nanoTime() < deadline) delay(10)
                return
            }
            sync?.complete(Unit)
        }
    }

    private suspend fun callDecode(pcm: ByteArray, finish: Boolean, context: String): String =
        withContext(Dispatchers.IO) { decode(pcm, finish, context) }

    private fun asrContext(): String = synchronized(lock) {
        val tail = buildString(ASR_CONTEXT_LIMIT + 64) {
            if (pending.isNotBlank()) append(pending.replace("\n", ""))
            var idx = lines.lastIndex
            while (length < ASR_CONTEXT_LIMIT && idx >= 0) {
                val src = lines[idx].src
                if (src.isNotBlank()) {
                    insert(0, src.replace("\n", ""))
                }
                idx--
            }
        }
        tail.takeLast(ASR_CONTEXT_LIMIT)
    }

    private suspend fun applyDecoded(req: Pending) {
        val text = try {
            decodeLogged(req)
        } catch (t: CancellationException) {
            throw t
        } catch (t: Throwable) {
            asrFails++
            trace("asr fail $asrFails ${t.message.orEmpty().take(80)}")
            if (asrFails >= ASR_FAILS) throw t
            hypothesis.salvageUnfixed()
            return
        }
        asrFails = 0
        apply(req, text)
    }

    private suspend fun decodeLogged(req: Pending): String {
        val seconds = req.pcm.size / 2f / RATE
        val started = System.nanoTime()
        val text = callDecode(req.pcm, req.final, streamContext)
        val ms = (System.nanoTime() - started) / 1_000_000
        trace(
            "asr ${if (req.final) "final" else "partial"} ${"%.1f".format(seconds)}s ${ms}ms ${text.take(120)}",
        )
        return text
    }

    private fun feed(chunk: ByteArray) {
        pcm.write(chunk)
        total += chunk.size / 2
        for (change in detector.push(pcmToFloat(chunk))) {
            val at = (change.tSec * RATE).toInt()
            heardVoice = true
            if (change.on && !voiceOn) {
                voiceOn = true
                onAt = at
            } else if (!change.on) {
                voiceOn = false
                offAt = at
            }
        }
        while (total - stepped >= FRAME) {
            stepped += FRAME
            onStep()
        }
    }

    private fun speaking(): Boolean {
        if (!heardVoice) return false
        if (voiceOn) return open || stepped >= onAt + MIN_SPEECH
        val gap = when {
            open && ended -> ENDED_GAP
            open && stepped - start >= LONGEST -> 0
            else -> GAP
        }
        return open && stepped < offAt + gap
    }

    private fun onStep() {
        val speaking = speaking()
        when {
            speaking && !open -> {
                if (discarded >= RATE) trace("idle discarded ${"%.1f".format(discarded / RATE.toFloat())}s")
                discarded = 0
                open = true
                ended = false
                start = max(base, onAt - PREROLL)
                if (sent < start) sent = start
                decodedAt = stepped
                generation++
                hypothesis.resetStretch()
                streamContext = asrContext()
                trace("stretch open")
            }
            speaking && open && stepped - start >= LONGEST * 2 -> {
                trace("stretch cut ${"%.1f".format((stepped - start) / RATE.toFloat())}s")
                queue(final = true, end = stepped)
                start = stepped
                if (sent < stepped) sent = stepped
                decodedAt = stepped
                ended = false
                open = true
                generation++
                hypothesis.resetStretch()
                cut(start)
                streamContext = asrContext()
            }
            speaking && open && stepped - decodedAt >= VOLATILE -> {
                decodedAt = stepped
                queue(final = false, end = stepped)
            }
            !speaking && open -> {
                val why = when {
                    ended -> "sentence"
                    stepped - start >= LONGEST -> "after15"
                    else -> "silence"
                }
                trace(
                    "stretch end $why heard ${"%.1f".format((stepped - start) / RATE.toFloat())}s " +
                        "quiet ${"%.1f".format((stepped - offAt) / RATE.toFloat())}s",
                )
                queue(final = true, end = stepped)
            }
        }
        if (!open) {
            val keep = PREROLL + MIN_SPEECH + FRAME
            if (stepped - base > keep * 2) cut(stepped - keep)
        }
    }

    private fun queue(final: Boolean, end: Int) {
        val audio = slice(sent, end)
        if (audio.isEmpty() && !final) return
        val req = Pending(audio, final, generation, hypothesis.alignPrefix, end)
        val current = pendingDecode
        if (current == null || final || !current.final) pendingDecode = req
        if (final) open = false
    }

    private fun takePending(): Pending? {
        val req = pendingDecode ?: return null
        pendingDecode = null
        if (req.end > sent) sent = req.end
        return req
    }

    private fun finalNow(): Pending? {
        if (!open) return null
        val audio = slice(sent, total)
        open = false
        if (total > sent) sent = total
        return Pending(audio, final = true, generation, hypothesis.alignPrefix, total)
    }

    private fun takeQuiet(): List<String> {
        if (open || voiceOn || !heardVoice || stepped < offAt + TAIL_WAIT) return emptyList()
        if (!hypothesis.hasTail()) return emptyList()
        return lockTail()
    }

    private fun lockTail(): List<String> {
        val locked = hypothesis.commitHeld()
        if (locked.isNotEmpty()) trace("tail ${locked.joinToString("|").take(80)}")
        return locked
    }

    private fun apply(req: Pending, text: String) {
        if (req.generation != generation && !req.final) {
            trace("drop partial")
            return
        }
        val heard = stripEchoedContext(streamContext, scrubCaption(text))
        if (heard.isBlank() && text.isNotBlank()) {
            trace("drop echoed context")
            if (!req.final) return
            publish(emptyList())
            return
        }
        val newly = if (req.final) {
            val quiet = heardVoice && !voiceOn && stepped >= offAt + TAIL_WAIT
            hypothesis.absorb(heard, req.alignPrefix, final = true, quiet = quiet)
        } else {
            val shown = stripVolatileEnd(hypothesis.settle(heard))
            if (hypothesis.provisional) {
                hypothesis.preview(shown)
                emptyList()
            } else {
                if (splitHypothesis(hypothesis.stable).first.isNotEmpty()) ended = true
                val newly = hypothesis.absorb(
                    stripVolatileEnd(hypothesis.stable),
                    hypothesis.alignPrefix,
                    final = false,
                    quiet = false,
                )
                hypothesis.preview(shown)
                newly
            }
        }
        if (newly.isNotEmpty()) trace("lock ${newly.joinToString("|").take(80)}")
        publish(newly)
    }

    private fun publish(newly: List<String>) {
        val view: Pair<String, String>
        synchronized(lock) {
            if (newly.isEmpty()) {
                pending = hypothesis.pending
                if (pending.isBlank()) pendingId = 0L
                else if (pendingId == 0L) pendingId = nextId++
            } else {
                for ((index, sentence) in newly.withIndex()) {
                    val id = if (index == 0 && pendingId != 0L) pendingId else nextId++
                    lines += Line(id, sentence)
                    if (sentence.isNotBlank()) {
                        if (lockedSource.isNotEmpty()) lockedSource.append('\n')
                        lockedSource.append(sentence)
                        cachedSourcePending = null
                    }
                    inflight.incrementAndGet()
                    if (translations.trySend(Work(lines.lastIndex, sentence)).isFailure) {
                        inflight.decrementAndGet()
                        warnTranslate("drop ${sentence.take(40)}")
                    }
                }
                pending = hypothesis.pending
                pendingId = if (pending.isBlank()) 0L else nextId++
            }
            view = source() to target()
        }
        val (src, tgt) = view
        if (shown.isNotEmpty() && src.length + 12 < shown.length) {
            trace("source shrank ${shown.length} -> ${src.length} ${src.takeLast(80)}")
        }
        shown = src
        synchronized(lock) { viewDirty = false }
        onView(src, tgt)
    }

    private suspend fun translateFinal(work: Work) {
        val started = System.currentTimeMillis()
        val awaitingFirst = AtomicBoolean(true)
        val abortedForFirst = AtomicBoolean(false)
        val lineId = synchronized(lock) {
            advanceSettledTarget(work.index)
            val id = lines.getOrNull(work.index)?.id ?: 0L
            translatingId = id
            id
        }
        try {
            traceTranslate("start ${inflight.get()} ${work.text.take(40)}")
            val out = withTimeout(translateLimitMs) {
                coroutineScope {
                    val call = async {
                        translate(work.text) { partial ->
                            if (awaitingFirst.compareAndSet(true, false)) {
                                traceTranslate(
                                    "first ${System.currentTimeMillis() - started}ms ${work.text.take(40)}",
                                )
                            }
                            val changed = synchronized(lock) { growTarget(work, partial) }
                            if (changed) markView()
                        }
                    }
                    val watch = launch {
                        delay(translateFirstMs)
                        if (awaitingFirst.get()) {
                            abortedForFirst.set(true)
                            call.cancel()
                        }
                    }
                    try {
                        call.await()
                    } finally {
                        watch.cancel()
                    }
                }
            }
            val changed = synchronized(lock) {
                val line = lines.getOrNull(work.index)
                if (line != null && line.src == work.text && out.isNotBlank()) {
                    if (work.index < settledTargetIndex) resetSettledTarget()
                    line.tgt = out
                    cachedTargetDirty = true
                    true
                } else {
                    false
                }
            }
            if (changed) publishView()
            traceTranslate("done ${System.currentTimeMillis() - started}ms ${work.text.take(40)}")
        } catch (t: TimeoutCancellationException) {
            warnTranslate("timeout ${System.currentTimeMillis() - started}ms ${work.text.take(40)}")
        } catch (t: CancellationException) {
            if (abortedForFirst.get()) {
                warnTranslate("first timeout ${System.currentTimeMillis() - started}ms ${work.text.take(40)}")
            } else {
                throw t
            }
        } catch (t: Throwable) {
            // Keep any tokens already shown; a failed line with none stays blank.
            warnTranslate("fail ${work.text.take(40)}", t)
        } finally {
            synchronized(lock) {
                if (translatingId == lineId) translatingId = 0L
            }
            inflight.decrementAndGet()
        }
    }

    /** The caller holds [lock]. Grows this line's translation; never rewrites a longer prefix. */
    private fun growTarget(work: Work, partial: String): Boolean {
        val line = lines.getOrNull(work.index) ?: return false
        if (line.src != work.text) return false
        if (partial.isEmpty()) return false
        if (line.tgt.isNotEmpty() && !partial.startsWith(line.tgt)) return false
        if (partial == line.tgt) return false
        if (work.index < settledTargetIndex) resetSettledTarget()
        line.tgt = partial
        cachedTargetDirty = true
        return true
    }

    private fun advanceSettledTarget(untilIndex: Int) {
        val stop = untilIndex.coerceIn(0, lines.size)
        if (stop < settledTargetIndex) resetSettledTarget()
        while (settledTargetIndex < stop) {
            val tgt = lines[settledTargetIndex].tgt
            if (tgt.isNotBlank()) {
                if (settledTarget.isNotEmpty()) settledTarget.append('\n')
                settledTarget.append(tgt)
                cachedTargetDirty = true
            }
            settledTargetIndex++
        }
    }

    private fun resetSettledTarget() {
        settledTarget.setLength(0)
        settledTargetIndex = 0
        cachedTargetDirty = true
    }

    private fun markView() {
        val startFlush: Boolean
        synchronized(lock) {
            viewDirty = true
            if (viewFlushing) {
                startFlush = false
            } else {
                viewFlushing = true
                startFlush = true
            }
        }
        if (startFlush) scope.launch { flushView() }
    }

    private fun flushView() {
        while (true) {
            val snap = synchronized(lock) {
                if (!viewDirty) {
                    viewFlushing = false
                    return
                }
                viewDirty = false
                source() to target()
            }
            onView(snap.first, snap.second)
        }
    }

    private fun publishView() {
        val snap = synchronized(lock) {
            viewDirty = false
            source() to target()
        }
        onView(snap.first, snap.second)
    }

    private fun source(): String {
        val tail = if (pending.isNotBlank()) pending else ""
        if (tail == cachedSourcePending) return cachedSource
        cachedSourcePending = tail
        cachedSource = when {
            lockedSource.isEmpty() -> tail
            tail.isEmpty() -> lockedSource.toString()
            else -> buildString(lockedSource.length + 1 + tail.length) {
                append(lockedSource)
                append('\n')
                append(tail)
            }
        }
        return cachedSource
    }

    private fun target(): String {
        if (!cachedTargetDirty) return cachedTarget
        cachedTargetDirty = false
        cachedTarget = buildString(settledTarget.length + 128) {
            append(settledTarget)
            for (i in settledTargetIndex until lines.size) {
                val tgt = lines[i].tgt
                if (tgt.isBlank()) continue
                if (isNotEmpty()) append('\n')
                append(tgt)
            }
        }
        return cachedTarget
    }

    private fun slice(from: Int, to: Int): ByteArray {
        val startByte = (from - base) * 2
        val endByte = (to - base) * 2
        val bytes = pcm.toByteArray()
        if (startByte < 0 || endByte > bytes.size || endByte <= startByte) return ByteArray(0)
        return bytes.copyOfRange(startByte, endByte)
    }

    private fun cut(to: Int) {
        val drop = (to - base) * 2
        val bytes = pcm.toByteArray()
        if (drop <= 0 || drop > bytes.size) return
        if (!open) discarded += drop / 2
        pcm.reset()
        pcm.write(bytes, drop, bytes.size - drop)
        base = to
    }
}

private class Line(
    val id: Long,
    val src: String,
    var tgt: String = "",
    val atMs: Long = System.currentTimeMillis(),
)

private data class Pending(
    val pcm: ByteArray,
    val final: Boolean,
    val generation: Int,
    val alignPrefix: String,
    val end: Int,
)

private data class Work(val index: Int, val text: String)

private sealed interface Incoming {
    data class Audio(val pcm: ByteArray) : Incoming
    data object Finish : Incoming
    class Sync(val done: CompletableDeferred<Unit>) : Incoming
}

private fun trace(message: String) {
    try {
        Log.i("CscAsr", message)
    } catch (_: RuntimeException) {
        // JVM unit tests ship an android.util.Log that throws.
    }
}

private fun traceTranslate(message: String) {
    try {
        Log.i("CscTranslate", message)
    } catch (_: RuntimeException) {
    }
}

private fun warnTranslate(message: String, error: Throwable? = null) {
    try {
        if (error != null) Log.w("CscTranslate", message, error) else Log.w("CscTranslate", message)
    } catch (_: RuntimeException) {
    }
}
