package com.csc.translate.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import com.csc.translate.R
import com.csc.translate.data.DisplayMode
import com.csc.translate.data.HearSource
import com.csc.translate.data.TypeScale
import com.csc.translate.data.UserSettings
import com.csc.translate.pipeline.CaptionRow
import com.csc.translate.pipeline.serialTypeIndex
import com.csc.translate.session.LiveLine
import com.csc.translate.session.LiveUiState
import com.csc.translate.session.Phase
import kotlinx.coroutines.flow.first
import com.csc.translate.ui.theme.Danger
import com.csc.translate.ui.theme.FocusDim
import com.csc.translate.ui.theme.Ink
import com.csc.translate.ui.theme.Mute
import com.csc.translate.ui.theme.Pane

@Composable
fun LiveScreen(
    live: LiveUiState,
    settings: UserSettings,
    onBack: () -> Unit,
    onHistory: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onSettings: () -> Unit,
    onCopied: () -> Unit,
) {
    val labels = directionLabels(live.direction)
    val sourceEnglish = live.direction != "zh-en"
    val targetEnglish = live.direction == "zh-en"
    val connecting = live.phase == Phase.Connecting
    val finishing = live.phase == Phase.Finishing
    val listening = when {
        connecting && live.fromFile -> stringResource(R.string.uploading_file)
        connecting -> stringResource(R.string.connecting)
        finishing -> stringResource(R.string.finishing)
        live.paused -> stringResource(R.string.paused)
        live.fromFile -> stringResource(R.string.translating_file)
        settings.hearSource == HearSource.System -> stringResource(R.string.listening_system)
        else -> stringResource(R.string.listening_en)
    }
    val status = if (
        !connecting && !finishing && !live.paused && live.queued > 0
    ) {
        "$listening · ${stringResource(R.string.waiting_lines, live.queued)}"
    } else {
        listening
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White),
    ) {
        TranslateTopBar(
            sourceLabel = labels.first,
            targetLabel = labels.second,
            swapEnabled = false,
            onBack = onBack,
            onSwap = {},
            onHistory = onHistory,
        )
        if (live.watchUrl.isNotBlank()) {
            WatchLink(
                url = live.watchUrl,
                passcode = settings.passcode,
                onCopied = onCopied,
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when (settings.displayMode) {
                DisplayMode.Split -> {
                    Column(Modifier.fillMaxSize()) {
                        TranscriptPane(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            language = labels.first,
                            text = live.sourceText,
                            lines = live.sourceLines,
                            english = sourceEnglish,
                            status = status,
                            background = Color.White,
                            typeScale = settings.typeScale,
                            englishLetterMs = settings.typedLetterMs,
                            englishSpaceMs = settings.typedSpaceMs,
                        )
                        TranscriptPane(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(bottom = 96.dp),
                            language = labels.second,
                            text = live.targetText,
                            lines = live.targetLines,
                            english = targetEnglish,
                            status = status,
                            background = Pane,
                            typeScale = settings.typeScale,
                            englishLetterMs = settings.typedLetterMs,
                            englishSpaceMs = settings.typedSpaceMs,
                        )
                    }
                }
                DisplayMode.Translation -> {
                    TranscriptPane(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 96.dp),
                        language = labels.second,
                        text = live.targetText,
                        lines = live.targetLines,
                        english = targetEnglish,
                        status = status,
                        background = Pane,
                        typeScale = settings.typeScale,
                        englishLetterMs = settings.typedLetterMs,
                        englishSpaceMs = settings.typedSpaceMs,
                    )
                }
                DisplayMode.Source -> {
                    TranscriptPane(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 96.dp),
                        language = labels.first,
                        text = live.sourceText,
                        lines = live.sourceLines,
                        english = sourceEnglish,
                        status = status,
                        background = Color.White,
                        typeScale = settings.typeScale,
                        englishLetterMs = settings.typedLetterMs,
                        englishSpaceMs = settings.typedSpaceMs,
                    )
                }
            }
            SessionPill(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp),
                elapsedMs = live.elapsedMs,
                paused = live.paused,
                finishing = finishing,
                showPause = !live.fromFile,
                onPause = onPause,
                onStop = onStop,
                onSettings = onSettings,
            )
        }
    }
}

@Composable
internal fun WatchLink(
    url: String,
    passcode: String = "",
    onCopied: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var showQr by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = Pane,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        clipboard.setText(AnnotatedString(url))
                        onCopied()
                    }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.watch_link),
                    color = Mute,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = url,
                    modifier = Modifier.weight(1f),
                    color = Ink,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButtonCircle(onClick = { showQr = true }, label = stringResource(R.string.watch_qr)) {
                Icon(
                    Icons.Outlined.QrCode2,
                    contentDescription = null,
                    tint = Ink,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
    if (showQr) {
        WatchQrDialog(
            url = url,
            passcode = passcode,
            onDismiss = { showQr = false },
        )
    }
}

@Composable
internal fun WatchQrDialog(
    url: String,
    passcode: String = "",
    onDismiss: () -> Unit,
) {
    val qr = remember(url) { QrCodes.bitmap(url)?.asImageBitmap() }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.watch_qr_title),
                    color = Ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (qr != null) {
                    Image(
                        bitmap = qr,
                        contentDescription = stringResource(R.string.watch_qr),
                        modifier = Modifier
                            .padding(top = 16.dp)
                            .size(232.dp),
                    )
                }
                Text(
                    text = url,
                    color = Mute,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp),
                )
                if (passcode.isNotBlank()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = Pane,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(R.string.passcode),
                                color = Mute,
                                fontSize = 12.sp,
                            )
                            Text(
                                text = passcode,
                                color = Ink,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.5.sp,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TranscriptPane(
    modifier: Modifier,
    language: String,
    text: String,
    lines: List<LiveLine>,
    english: Boolean,
    status: String,
    background: Color,
    typeScale: TypeScale,
    englishLetterMs: Long,
    englishSpaceMs: Long,
) {
    val scroll = rememberScrollState()
    var follow by remember { mutableStateOf(true) }
    val hasText = lines.any { it.text.isNotEmpty() } || text.isNotEmpty()
    LaunchedEffect(scroll.value, scroll.maxValue) {
        if (scroll.isScrollInProgress) {
            follow = scroll.maxValue == 0 || scroll.value >= scroll.maxValue - 24
        }
    }
    LaunchedEffect(scroll.maxValue, lines, text) {
        if (follow && hasText) scroll.scrollTo(scroll.maxValue)
    }
    val nowMs = System.currentTimeMillis()
    val caughtUp = remember { mutableStateMapOf<Long, Int>() }
    LaunchedEffect(lines.map { it.id }) {
        val ids = lines.map { it.id }.toSet()
        caughtUp.keys.filter { it !in ids }.forEach { caughtUp.remove(it) }
    }
    val typeIndex = if (english) {
        serialTypeIndex(
            lines.map { line ->
                CaptionRow(
                    id = line.id,
                    text = line.text,
                    typing = line.typing,
                    atMs = line.atMs,
                    placeholder = line.placeholder,
                )
            },
            caughtUp,
        )
    } else {
        lines.indexOfFirst { it.typing }
    }
    Column(
        modifier = modifier
            .background(background)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(language, color = Mute, fontSize = 14.sp)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = 12.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scroll),
            ) {
                if (lines.isNotEmpty()) {
                    lines.forEachIndexed { index, line ->
                        key(line.id) {
                            val typingHere = index == typeIndex
                            val caught = (caughtUp[line.id] ?: 0) >= line.text.length && line.text.isNotBlank()
                            when {
                                typingHere && line.placeholder && line.text.isBlank() -> Text(
                                    text = stringResource(R.string.translating_line),
                                    color = Mute,
                                    fontSize = typeScale.sp.sp,
                                    lineHeight = typeScale.lineHeight.sp,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                typingHere && (line.text.isNotBlank() || !english) -> FollowText(
                                    text = line.text,
                                    english = english,
                                    fontSizeSp = typeScale.sp,
                                    lineHeightSp = typeScale.lineHeight,
                                    letterMs = englishLetterMs,
                                    spaceMs = englishSpaceMs,
                                    caret = true,
                                    startUnrevealed = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    onCaughtUp = { length -> caughtUp[line.id] = length },
                                )
                                else -> FrozenLine(
                                    text = when {
                                        english && !caught -> "\u00A0"
                                        else -> line.text.ifEmpty { "\u00A0" }
                                    },
                                    atMs = line.atMs,
                                    nowMs = nowMs,
                                    fontSizeSp = typeScale.sp,
                                    lineHeightSp = typeScale.lineHeight,
                                )
                            }
                        }
                    }
                } else {
                    FollowText(
                        text = text,
                        english = english,
                        fontSizeSp = typeScale.sp,
                        lineHeightSp = typeScale.lineHeight,
                        letterMs = englishLetterMs,
                        spaceMs = englishSpaceMs,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Text(
            text = status,
            color = Mute,
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
        )
    }
}

@Composable
private fun FrozenLine(
    text: String,
    atMs: Long,
    nowMs: Long,
    fontSizeSp: Int,
    lineHeightSp: Int,
) {
    val focused = atMs == 0L || nowMs - atMs <= FOCUS_WINDOW_MS
    Text(
        text = text,
        color = if (focused) Ink else FocusDim,
        fontSize = fontSizeSp.sp,
        lineHeight = lineHeightSp.sp,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun FollowText(
    text: String,
    english: Boolean,
    fontSizeSp: Int,
    lineHeightSp: Int,
    letterMs: Long,
    spaceMs: Long,
    modifier: Modifier = Modifier,
    caret: Boolean = true,
    startUnrevealed: Boolean = false,
    onCaughtUp: (length: Int) -> Unit = {},
) {
    val start = remember {
        if (startUnrevealed) FollowCursor(emptyList(), 0, false)
        else initialCursor(text, System.currentTimeMillis())
    }
    var spans by remember { mutableStateOf(start.spans) }
    var revealed by remember { mutableIntStateOf(start.revealed) }
    var primed by remember { mutableStateOf(start.primed) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var cursorOn by remember { mutableStateOf(true) }

    LaunchedEffect(text, english) {
        val now = System.currentTimeMillis()
        nowMs = now
        val cursor = followCursor(spans, revealed, primed, text, english, now)
        spans = cursor.spans
        revealed = cursor.revealed
        primed = cursor.primed
    }
    LaunchedEffect(revealed, text) {
        if (text.isNotEmpty() && revealed >= text.length) onCaughtUp(text.length)
    }
    // Keep running across new text. Restarting here cancelled the wait, so nothing was ever revealed.
    // Scrolling waits for layout, so it stays out of this loop.
    LaunchedEffect(english, letterMs, spaceMs) {
        var marked = System.currentTimeMillis()
        while (true) {
            snapshotFlow {
                val full = spans.joinToString("") { it.text }
                revealed to full
            }.first { (shown, full) -> shown < full.length }
            marked = System.currentTimeMillis()
            val full = spans.joinToString("") { it.text }
            if (revealed >= full.length) continue
            delay(
                typeDelayMs(
                    full[revealed],
                    full.length - revealed,
                    english,
                    letterMs,
                    spaceMs,
                ),
            )
            val after = System.currentTimeMillis()
            val latest = spans.joinToString("") { it.text }
            val next = advanceRevealed(
                revealed,
                latest,
                latest.length,
                after - marked,
                english,
                letterMs,
                spaceMs,
            )
            marked = after
            if (next == revealed) continue
            revealed = next
            nowMs = after
        }
    }
    LaunchedEffect(spans) {
        while (spans.isNotEmpty()) {
            val now = System.currentTimeMillis()
            val nextExpiry = spans.map { it.arrivedAtMs + FOCUS_WINDOW_MS }.filter { it > now }.minOrNull()
                ?: break
            delay(nextExpiry - now)
            nowMs = System.currentTimeMillis()
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(530)
            cursorOn = !cursorOn
        }
    }
    val shown = buildAnnotatedString {
        for (piece in focusPieces(spans, revealed, nowMs)) {
            withStyle(SpanStyle(color = if (piece.focused) Ink else FocusDim)) {
                append(piece.text)
            }
        }
        if (caret) {
            withStyle(SpanStyle(color = if (cursorOn) Ink else Color.Transparent)) {
                append("▍")
            }
        }
    }
    Text(
        text = shown,
        fontSize = fontSizeSp.sp,
        lineHeight = lineHeightSp.sp,
        modifier = modifier,
    )
}

@Composable
private fun SessionPill(
    modifier: Modifier,
    elapsedMs: Long,
    paused: Boolean,
    finishing: Boolean,
    showPause: Boolean,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onSettings: () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Color.White,
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Danger),
            )
            Text(formatClock(elapsedMs), color = Ink, fontSize = 16.sp)
            if (showPause) {
                Icon(
                    imageVector = if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = stringResource(if (paused) R.string.resume else R.string.pause),
                    tint = Ink,
                    modifier = Modifier
                        .size(22.dp)
                        .clickable(enabled = !finishing, role = Role.Button, onClick = onPause),
                )
            }
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = stringResource(R.string.settings),
                tint = Ink,
                modifier = Modifier
                    .size(22.dp)
                    .clickable(role = Role.Button, onClick = onSettings),
            )
            Spacer(
                modifier = Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(Color(0xFFE5E7EB)),
            )
            Icon(
                imageVector = Icons.Filled.Stop,
                contentDescription = stringResource(R.string.stop),
                tint = Danger,
                modifier = Modifier
                    .size(22.dp)
                    .clickable(enabled = !finishing, role = Role.Button, onClick = onStop),
            )
        }
    }
}
