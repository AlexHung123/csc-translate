package com.csc.translate.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.csc.translate.R
import com.csc.translate.data.DisplayMode
import com.csc.translate.data.ENGLISH_LETTER_MS_MAX
import com.csc.translate.data.ENGLISH_LETTER_MS_MIN
import com.csc.translate.data.EnglishPace
import com.csc.translate.data.HearSource
import com.csc.translate.data.MeetingIds
import com.csc.translate.data.Pipeline
import com.csc.translate.data.SHOW_PIPELINE_CHOICE
import com.csc.translate.data.TranslateModel
import com.csc.translate.data.TypeScale
import com.csc.translate.data.UserSettings
import com.csc.translate.net.Health
import com.csc.translate.net.ServiceConfig
import com.csc.translate.ui.theme.AccentBlue
import com.csc.translate.ui.theme.AccentBlueFill
import com.csc.translate.ui.theme.Danger
import com.csc.translate.ui.theme.Hairline
import com.csc.translate.ui.theme.Ink
import com.csc.translate.ui.theme.Mute

private val GroupCardBg = Color(0xFFF8F9FB)
private val OkGreen = Color(0xFF16A34A)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: UserSettings,
    health: Health?,
    config: ServiceConfig?,
    healthError: String?,
    liveLocked: Boolean,
    onDismiss: () -> Unit,
    onSaveUrl: (String) -> Unit,
    onSelectPipeline: (Pipeline, String) -> Unit,
    onChunkMode: (String) -> Unit,
    onVad: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onDisplayMode: (DisplayMode) -> Unit,
    onTypeScale: (TypeScale) -> Unit,
    onEnglishPace: (EnglishPace) -> Unit,
    onEnglishLetterMs: (Int) -> Unit,
    onHearSource: (HearSource) -> Unit,
    onSelectTranslateModel: (TranslateModel) -> Unit,
    onSaveIndex: (String) -> Unit,
    onSaveRelay: (String) -> Unit,
    onShareRelay: (Boolean) -> Unit,
    onSavePasscode: (String) -> Unit,
    onResetMeeting: () -> Unit,
    onCopied: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var url by remember { mutableStateOf(settings.activeUrl()) }
    var indexUrl by remember { mutableStateOf(settings.indexUrl) }
    var relay by remember { mutableStateOf(settings.relayUrl) }
    var passcode by remember { mutableStateOf(settings.passcode) }
    var confirmReset by remember { mutableStateOf(false) }
    var letterDraft by remember { mutableStateOf(settings.typedLetterMs.toString()) }
    val needsServerAttention = settings.activeUrl().isBlank() || healthError != null
    var showServer by remember { mutableStateOf(needsServerAttention) }

    LaunchedEffect(settings.englishPace, settings.englishLetterMs, settings.typedLetterMs) {
        if (settings.englishPace != EnglishPace.Custom) {
            letterDraft = settings.typedLetterMs.toString()
        }
    }
    LaunchedEffect(settings.pipeline, settings.baseUrl, settings.tomoruUrl) {
        url = settings.activeUrl()
    }
    LaunchedEffect(settings.indexUrl) {
        indexUrl = settings.indexUrl
    }
    LaunchedEffect(settings.relayUrl) {
        relay = settings.relayUrl
    }
    LaunchedEffect(settings.passcode) {
        passcode = settings.passcode
    }

    ModalBottomSheet(
        onDismissRequest = {
            onSaveUrl(url)
            onSaveIndex(indexUrl)
            onSaveRelay(relay)
            onSavePasscode(passcode)
            onDismiss()
        },
        sheetState = sheetState,
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Hairline),
                )
            }
        },
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.settings),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                textAlign = TextAlign.Center,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
            )

            // 1. Display & reading pace
            SettingsGroupCard {
                SectionLabel(stringResource(R.string.display_mode))
                ChoiceRow(
                    options = listOf(
                        Choice(stringResource(R.string.display_split), settings.displayMode == DisplayMode.Split) {
                            onDisplayMode(DisplayMode.Split)
                        },
                        Choice(stringResource(R.string.display_translation), settings.displayMode == DisplayMode.Translation) {
                            onDisplayMode(DisplayMode.Translation)
                        },
                        Choice(stringResource(R.string.display_source), settings.displayMode == DisplayMode.Source) {
                            onDisplayMode(DisplayMode.Source)
                        },
                    ),
                )

                Spacer(Modifier.height(18.dp))
                SectionLabel(stringResource(R.string.font_size))
                ChoiceRow(
                    options = listOf(
                        Choice(stringResource(R.string.font_small), settings.typeScale == TypeScale.Small) {
                            onTypeScale(TypeScale.Small)
                        },
                        Choice(stringResource(R.string.font_medium), settings.typeScale == TypeScale.Medium) {
                            onTypeScale(TypeScale.Medium)
                        },
                        Choice(stringResource(R.string.font_large), settings.typeScale == TypeScale.Large) {
                            onTypeScale(TypeScale.Large)
                        },
                    ),
                )

                Spacer(Modifier.height(18.dp))
                SectionLabel(stringResource(R.string.english_pace))
                ChoiceRow(
                    options = listOf(
                        Choice(stringResource(R.string.english_pace_slow), settings.englishPace == EnglishPace.Slow) {
                            onEnglishPace(EnglishPace.Slow)
                        },
                        Choice(stringResource(R.string.english_pace_medium), settings.englishPace == EnglishPace.Medium) {
                            onEnglishPace(EnglishPace.Medium)
                        },
                        Choice(stringResource(R.string.english_pace_fast), settings.englishPace == EnglishPace.Fast) {
                            onEnglishPace(EnglishPace.Fast)
                        },
                    ),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ChoiceChip(
                        modifier = Modifier.weight(1f),
                        label = stringResource(R.string.english_pace_custom),
                        selected = settings.englishPace == EnglishPace.Custom,
                        onClick = { onEnglishPace(EnglishPace.Custom) },
                    )
                    PaceMsField(
                        value = letterDraft,
                        selected = settings.englishPace == EnglishPace.Custom,
                        onValueChange = { digits ->
                            letterDraft = digits
                            val n = digits.toIntOrNull() ?: return@PaceMsField
                            if (n in ENGLISH_LETTER_MS_MIN..ENGLISH_LETTER_MS_MAX) onEnglishLetterMs(n)
                        },
                        onFocus = { onEnglishPace(EnglishPace.Custom) },
                        modifier = Modifier.weight(2f),
                    )
                }
            }

            // 2. Audio source
            if (Build.VERSION.SDK_INT >= 29) {
                SettingsGroupCard {
                    SectionLabel(stringResource(R.string.hear_source))
                    ChoiceRow(
                        options = listOf(
                            Choice(stringResource(R.string.hear_mic), settings.hearSource == HearSource.Mic) {
                                if (!liveLocked) onHearSource(HearSource.Mic)
                            },
                            Choice(stringResource(R.string.hear_system), settings.hearSource == HearSource.System) {
                                if (!liveLocked) onHearSource(HearSource.System)
                            },
                        ),
                    )
                    if (settings.hearSource == HearSource.System) {
                        Text(
                            text = stringResource(R.string.system_audio_note),
                            color = Mute,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }

            // 3. Watch sharing & meeting passcode
            SettingsGroupCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        stringResource(R.string.relay_share),
                        modifier = Modifier.weight(1f),
                        color = Ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Switch(
                        checked = settings.shareRelay,
                        onCheckedChange = onShareRelay,
                        colors = SwitchDefaults.colors(checkedTrackColor = Ink),
                    )
                }
                if (settings.shareRelay) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = Hairline,
                    )
                    MeetingIdBlock(
                        meetingId = settings.meetingId,
                        relayUrl = relay.trim().trimEnd('/'),
                        passcode = passcode,
                        onPasscode = { next ->
                            if (next.length <= 12 && next.all { it.isLetterOrDigit() }) passcode = next
                        },
                        enabled = !liveLocked,
                        onReset = { confirmReset = true },
                        onCopied = onCopied,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.relay_share_off),
                        color = Mute,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            // 4. Collapsible Server settings
            val statusText = when {
                settings.activeUrl().isBlank() -> stringResource(R.string.server_address_missing)
                healthError != null -> stringResource(R.string.connection_down, healthError)
                settings.pipeline == Pipeline.Tomoru && health != null -> stringResource(R.string.asr_ready)
                health != null -> stringResource(
                    R.string.connection_ok,
                    health.activeSessions,
                    health.maxSessions,
                )
                else -> stringResource(R.string.connecting)
            }
            val dotColor = when {
                settings.activeUrl().isBlank() || healthError != null -> Danger
                health != null -> OkGreen
                else -> Mute
            }

            SettingsGroupCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { showServer = !showServer }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.server_settings),
                            color = Ink,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        if (!showServer) {
                            Text(
                                text = statusText,
                                color = Mute,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                    Icon(
                        imageVector = if (showServer) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = Mute,
                    )
                }

                if (showServer) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = Hairline,
                    )
                    if (SHOW_PIPELINE_CHOICE) {
                        SectionLabel(stringResource(R.string.pipeline))
                        ChoiceRow(
                            options = listOf(
                                Choice(stringResource(R.string.pipeline_simul), settings.pipeline == Pipeline.Simul) {
                                    if (!liveLocked) onSelectPipeline(Pipeline.Simul, url)
                                },
                                Choice(stringResource(R.string.pipeline_tomoru), settings.pipeline == Pipeline.Tomoru) {
                                    if (!liveLocked) onSelectPipeline(Pipeline.Tomoru, url)
                                },
                            ),
                        )
                        Spacer(Modifier.height(18.dp))
                    }

                    SectionLabel(
                        stringResource(
                            if (settings.pipeline == Pipeline.Tomoru) R.string.asr_url else R.string.server_url,
                        ),
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        placeholder = {
                            if (settings.pipeline == Pipeline.Tomoru) {
                                Text(stringResource(R.string.tomoru_url_hint), color = Mute)
                            }
                        },
                        singleLine = true,
                        enabled = !liveLocked,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = {
                                onSaveUrl(url)
                                onRefresh()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Ink,
                                contentColor = Color.White,
                                disabledContainerColor = Ink.copy(alpha = 0.38f),
                                disabledContentColor = Color.White.copy(alpha = 0.7f),
                            ),
                            enabled = !liveLocked,
                        ) {
                            Text(stringResource(R.string.test_connection), color = Color.White)
                        }
                        Text(
                            text = statusText,
                            color = Mute,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (settings.pipeline == Pipeline.Tomoru) {
                        Text(
                            text = stringResource(R.string.asr_pipeline_note),
                            color = Mute,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Spacer(Modifier.height(18.dp))
                        SectionLabel(stringResource(R.string.translate_model))
                        ChoiceRow(
                            options = listOf(
                                Choice(
                                    stringResource(R.string.translate_model_hy),
                                    settings.translateModel == TranslateModel.HyMt3,
                                ) {
                                    if (!liveLocked) onSelectTranslateModel(TranslateModel.HyMt3)
                                },
                                Choice(
                                    stringResource(R.string.translate_model_index),
                                    settings.translateModel == TranslateModel.Index,
                                ) {
                                    if (!liveLocked) onSelectTranslateModel(TranslateModel.Index)
                                },
                            ),
                        )
                        val draftTarget = settings.copy(indexUrl = indexUrl).indexTarget()
                        Text(
                            text = stringResource(R.string.translate_model_using, draftTarget.model),
                            color = Mute,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Spacer(Modifier.height(18.dp))
                        SectionLabel(stringResource(R.string.index_url))
                        OutlinedTextField(
                            value = indexUrl,
                            onValueChange = { indexUrl = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            placeholder = { Text(stringResource(R.string.index_url_hint), color = Mute) },
                            singleLine = true,
                            enabled = !liveLocked,
                        )
                        Text(
                            text = stringResource(
                                if (settings.translateModel == TranslateModel.HyMt3) {
                                    R.string.hy_mt3_url_note
                                } else {
                                    R.string.index_url_note
                                },
                            ),
                            color = Mute,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }

                    if (settings.shareRelay) {
                        Spacer(Modifier.height(18.dp))
                        SectionLabel(stringResource(R.string.relay_url))
                        OutlinedTextField(
                            value = relay,
                            onValueChange = { relay = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            placeholder = { Text(stringResource(R.string.relay_url_hint), color = Mute) },
                            singleLine = true,
                            enabled = !liveLocked,
                        )
                        Text(
                            text = stringResource(R.string.relay_note),
                            color = Mute,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }

                    if (settings.pipeline == Pipeline.Simul) {
                        Spacer(Modifier.height(18.dp))
                        SectionLabel(stringResource(R.string.chunk_mode))
                        ModeRow(
                            selected = settings.responseMode == "standard",
                            label = stringResource(R.string.chunk_standard),
                            enabled = !liveLocked,
                            onClick = { onChunkMode("standard") },
                        )
                        ModeRow(
                            selected = settings.responseMode == "short_chunk",
                            label = stringResource(R.string.chunk_short),
                            enabled = !liveLocked,
                            onClick = { onChunkMode("short_chunk") },
                        )

                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                stringResource(R.string.vad),
                                modifier = Modifier.weight(1f),
                                color = Ink,
                                fontSize = 16.sp,
                            )
                            Switch(
                                checked = settings.vad,
                                onCheckedChange = onVad,
                                enabled = !liveLocked && (config?.vadAvailable ?: true),
                                colors = SwitchDefaults.colors(checkedTrackColor = Ink),
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.meeting_reset_title)) },
            text = { Text(stringResource(R.string.meeting_reset_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    onResetMeeting()
                }) { Text(stringResource(R.string.meeting_reset), color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun SettingsGroupCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = GroupCardBg,
        border = BorderStroke(1.dp, Hairline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            content = content,
        )
    }
}

@Composable
private fun MeetingIdBlock(
    meetingId: String,
    relayUrl: String,
    passcode: String,
    onPasscode: (String) -> Unit,
    enabled: Boolean,
    onReset: () -> Unit,
    onCopied: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val formatted = MeetingIds.format(meetingId)
    val watchUrl = if (relayUrl.isNotBlank() && MeetingIds.isValid(meetingId)) {
        "$relayUrl/watch/${MeetingIds.canonical(meetingId)}"
    } else {
        ""
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            SectionLabel(stringResource(R.string.meeting_id))
            Text(
                text = formatted.ifBlank { "…" },
                color = Ink,
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        OutlinedButton(
            onClick = onReset,
            enabled = enabled && meetingId.isNotBlank(),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Hairline),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text(stringResource(R.string.meeting_reset), color = Ink, fontSize = 13.sp)
        }
    }
    if (watchUrl.isNotBlank()) {
        Text(
            text = watchUrl,
            color = AccentBlue,
            fontSize = 13.sp,
            modifier = Modifier
                .padding(top = 6.dp)
                .clickable {
                    clipboard.setText(AnnotatedString(watchUrl))
                    onCopied()
                },
        )
    }
    Text(
        text = stringResource(R.string.meeting_note),
        color = Mute,
        fontSize = 12.sp,
        modifier = Modifier.padding(top = 6.dp),
    )
    Spacer(Modifier.height(16.dp))
    SectionLabel(stringResource(R.string.passcode))
    OutlinedTextField(
        value = passcode,
        onValueChange = onPasscode,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        placeholder = { Text(stringResource(R.string.passcode_hint), color = Mute) },
        singleLine = true,
        enabled = enabled,
    )
    Text(
        text = stringResource(R.string.passcode_note),
        color = Mute,
        fontSize = 12.sp,
        modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(text = text, color = Mute, fontSize = 13.sp, fontWeight = FontWeight.Medium)
}

private data class Choice(
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun ChoiceRow(options: List<Choice>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        options.forEach { choice ->
            ChoiceChip(
                modifier = Modifier.weight(1f),
                label = choice.label,
                selected = choice.selected,
                onClick = choice.onClick,
            )
        }
    }
}

@Composable
private fun PaceMsField(
    value: String,
    selected: Boolean,
    onValueChange: (String) -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val active = selected || focused
    Surface(
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.5.dp, if (active) AccentBlue else Hairline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        text = stringResource(R.string.english_pace_ms_hint),
                        color = Mute,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = { raw -> onValueChange(raw.filter { it.isDigit() }.take(3)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { state ->
                            focused = state.isFocused
                            if (state.isFocused) onFocus()
                        },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = TextStyle(
                        color = Ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(Ink),
                )
            }
            Text(
                text = "ms",
                color = Mute,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun ChoiceChip(
    modifier: Modifier,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .semantics { role = Role.Button },
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) AccentBlueFill else Color.White,
        border = BorderStroke(1.5.dp, if (selected) AccentBlue else Hairline),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                modifier = Modifier.padding(horizontal = 4.dp),
                textAlign = TextAlign.Center,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Ink,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ModeRow(
    selected: Boolean,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            enabled = enabled,
            colors = RadioButtonDefaults.colors(selectedColor = Ink),
        )
        Text(label, color = Ink, fontSize = 16.sp)
    }
}
