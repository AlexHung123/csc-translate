package com.csc.translate.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.csc.translate.R
import com.csc.translate.data.DisplayMode
import com.csc.translate.data.TypeScale
import com.csc.translate.data.UserSettings
import com.csc.translate.data.db.SessionEntity
import com.csc.translate.session.sourceForDisplay
import com.csc.translate.session.targetForDisplay
import com.csc.translate.ui.theme.Chip
import com.csc.translate.ui.theme.Hairline
import com.csc.translate.ui.theme.Ink
import com.csc.translate.ui.theme.Mute
import com.csc.translate.ui.theme.Pane

private const val MAX_PARAGRAPH_CHARS = 2_000

internal fun splitHistoryParagraphs(raw: String): List<String> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return emptyList()
    val out = ArrayList<String>()
    for (line in raw.split('\n')) {
        if (line.isEmpty()) continue
        if (line.length <= MAX_PARAGRAPH_CHARS) {
            out += line
        } else {
            var start = 0
            while (start < line.length) {
                val end = (start + MAX_PARAGRAPH_CHARS).coerceAtMost(line.length)
                out += line.substring(start, end)
                start = end
            }
        }
    }
    return out
}

@Composable
fun HistoryDetailScreen(
    session: SessionEntity?,
    settings: UserSettings,
    onBack: () -> Unit,
    onDownload: (SessionEntity) -> Unit,
) {
    val labels = directionLabels(session?.direction ?: "en-zh")
    var mode by remember(settings.displayMode) { mutableStateOf(settings.displayMode) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButtonCircle(onClick = onBack, label = stringResource(R.string.back)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, tint = Ink)
            }
            Text(
                text = session?.title ?: stringResource(R.string.history_title),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (session != null) {
                IconButtonCircle(onClick = { onDownload(session) }, label = stringResource(R.string.download)) {
                    Icon(Icons.Outlined.Download, contentDescription = null, tint = Ink)
                }
            }
        }
        if (session == null) {
            Text(
                text = stringResource(R.string.empty_history),
                color = Mute,
                modifier = Modifier.padding(24.dp),
            )
        } else {
            val sourceParagraphs = remember(session.id, session.sourceText, session.direction) {
                splitHistoryParagraphs(sourceForDisplay(session.sourceText, session.direction))
            }
            val targetParagraphs = remember(session.id, session.targetText) {
                splitHistoryParagraphs(targetForDisplay(session.targetText))
            }

            Text(
                text = "${formatHistoryDate(session.startedAt)}  ·  ${formatHistoryDuration(session.durationMs)}  ·  ${labels.first} → ${labels.second}",
                color = Mute,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
            HistoryModeTabs(
                sourceLabel = labels.first,
                targetLabel = labels.second,
                selected = mode,
                onSelect = { mode = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
            HorizontalDivider(color = Color(0xFFF0F0F0))

            when (mode) {
                DisplayMode.Translation -> {
                    LazyDetailPane(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        language = labels.second,
                        paragraphs = targetParagraphs,
                        background = Pane,
                        typeScale = settings.typeScale,
                    )
                }
                DisplayMode.Source -> {
                    LazyDetailPane(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        language = labels.first,
                        paragraphs = sourceParagraphs,
                        background = Color.White,
                        typeScale = settings.typeScale,
                    )
                }
                DisplayMode.Split -> {
                    LazyDetailPane(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        language = labels.first,
                        paragraphs = sourceParagraphs,
                        background = Color.White,
                        typeScale = settings.typeScale,
                    )
                    HorizontalDivider(color = Hairline)
                    LazyDetailPane(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        language = labels.second,
                        paragraphs = targetParagraphs,
                        background = Pane,
                        typeScale = settings.typeScale,
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryModeTabs(
    sourceLabel: String,
    targetLabel: String,
    selected: DisplayMode,
    onSelect: (DisplayMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Chip,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ModeTabButton(
                modifier = Modifier.weight(1f),
                label = targetLabel,
                selected = selected == DisplayMode.Translation,
                onClick = { onSelect(DisplayMode.Translation) },
            )
            ModeTabButton(
                modifier = Modifier.weight(1f),
                label = sourceLabel,
                selected = selected == DisplayMode.Source,
                onClick = { onSelect(DisplayMode.Source) },
            )
            ModeTabButton(
                modifier = Modifier.weight(1.3f),
                label = "$sourceLabel → $targetLabel",
                selected = selected == DisplayMode.Split,
                onClick = { onSelect(DisplayMode.Split) },
            )
        }
    }
}

@Composable
private fun ModeTabButton(
    modifier: Modifier,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.semantics { role = Role.Tab },
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) Color.White else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, Hairline) else null,
        shadowElevation = if (selected) 1.dp else 0.dp,
    ) {
        Text(
            text = label,
            color = if (selected) Ink else Mute,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun LazyDetailPane(
    modifier: Modifier,
    language: String,
    paragraphs: List<String>,
    background: Color,
    typeScale: TypeScale,
) {
    Column(
        modifier = modifier
            .background(background)
            .padding(horizontal = 20.dp),
    ) {
        Text(
            text = language,
            color = Mute,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
        )
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (paragraphs.isEmpty()) {
                item {
                    Text(
                        text = "—",
                        color = Mute,
                        fontSize = typeScale.sp.sp,
                        lineHeight = typeScale.lineHeight.sp,
                    )
                }
            } else {
                itemsIndexed(paragraphs) { _, paragraph ->
                    Text(
                        text = paragraph,
                        color = Ink,
                        fontSize = typeScale.sp.sp,
                        lineHeight = typeScale.lineHeight.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
