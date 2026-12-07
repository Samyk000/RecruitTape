package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Transcribe
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.PlaybackState
import com.example.audio.formatDurationClock
import com.example.data.SpeakerEntity
import com.example.data.TranscriptSegmentEntity
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.InlineStatusBanner
import com.example.ui.components.VadPlaybackTimeline
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import com.example.ui.viewmodel.MeetingDetailState

@Composable
internal fun CompactAudioPlayerBar(
    detail: MeetingDetailState,
    playback: PlaybackState,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onCycleSpeed: () -> Unit
) {
    val totalMs = playback.durationMs.coerceAtLeast(detail.meeting?.durationMs ?: 0L)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VadPlaybackTimeline(
            durationMs = totalMs,
            positionMs = playback.positionMs,
            vadSegments = detail.vadSegments,
            onSeek = onSeek
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${formatDurationClock(playback.positionMs)} / ${formatDurationClock(totalMs)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = TelemetryMonoFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = { onSeek((playback.positionMs - 10_000L).coerceAtLeast(0L)) }) {
                    Icon(Icons.Default.Replay10, contentDescription = "Rewind 10 seconds")
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("playback_play_pause_button"),
                    onClick = onTogglePlay
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playback.isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
                IconButton(onClick = { onSeek(playback.positionMs + 10_000L) }) {
                    Icon(Icons.Default.Forward10, contentDescription = "Forward 10 seconds")
                }
            }
            OutlinedButton(
                onClick = onCycleSpeed,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairlineStrong),
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Text(
                    text = "${playback.playbackSpeed}x",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = TelemetryMonoFamily)
                )
            }
        }
        if (!playback.error.isNullOrBlank()) {
            Text(
                text = playback.error,
                style = MaterialTheme.typography.bodySmall,
                color = RecruitTapeTokens.colors.removedInk
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TranscriptTabContent(
    detail: MeetingDetailState,
    playback: PlaybackState,
    onProcess: () -> Unit,
    onCancelProcess: () -> Unit,
    onSwitchToSummary: () -> Unit,
    onEditSpeaker: (SpeakerEntity) -> Unit,
    onReassignSegment: (TranscriptSegmentEntity) -> Unit,
    onEditSegmentText: (TranscriptSegmentEntity) -> Unit,
    onSeekPlay: (Long) -> Unit
) {
    val meeting = detail.meeting ?: return
    val speakerMap = remember(detail.speakers) { detail.speakers.associateBy { it.speakerKey } }
    val palette = RecruitTapeTokens.colors.speakerColors

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            EditorialCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Transcribe,
                            contentDescription = null,
                            tint = RecruitTapeTokens.colors.studioAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (detail.transcript.isEmpty()) "Transcribe Meeting" else "Transcript Ready",
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center
                        )
                        if (detail.isProcessing) {
                            Spacer(Modifier.width(10.dp))
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = detail.liveStatusMessage
                            ?: if (detail.transcript.isEmpty()) {
                                "Convert this recording into a clean, timestamped transcript."
                            } else if (detail.speakers.isEmpty()) {
                                "${detail.transcript.size} segment${if (detail.transcript.size == 1) "" else "s"} ready · optionally tap any line to tag a speaker."
                            } else {
                                "${detail.transcript.size} segments · ${detail.speakers.size} speaker${if (detail.speakers.size == 1) "" else "s"} tagged."
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (detail.isProcessing && detail.isLocalProcessing) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Running locally on device — phone may slow down briefly.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transcript_local_slowdown_notice")
                        )
                    }

                    if (!meeting.errorMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
                        InlineStatusBanner(message = meeting.errorMessage, isError = true, onDismiss = {})
                    }

                    Spacer(Modifier.height(14.dp))
                    when {
                        detail.isProcessing -> {
                            OutlinedButton(
                                onClick = onCancelProcess,
                                modifier = Modifier
                                    .height(48.dp)
                                    .widthIn(min = 140.dp)
                            ) {
                                Text("Cancel")
                            }
                        }

                        detail.transcript.isEmpty() -> {
                            Button(
                                onClick = onProcess,
                                contentPadding = PaddingValues(horizontal = 24.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("process_meeting_button")
                            ) {
                                Text(
                                    text = "Transcribe Audio",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        else -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = onProcess,
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("process_meeting_button")
                                ) {
                                    Text(
                                        text = "Re-Transcribe",
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                Button(
                                    onClick = onSwitchToSummary,
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("go_to_summary_tab_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (detail.summary == null) "Summarize Call" else "View Summary",
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (detail.speakers.isNotEmpty()) {
            item {
                EditorialCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Tagged Speakers (${detail.speakers.size}) — Tap to Rename",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tap any speaker to edit their name or role. Tap a line's speaker tag below to reassign or clear it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        detail.speakers.forEach { spk ->
                            val (fg, bg) = palette[spk.colorIndex % palette.size]
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = bg,
                                border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .clickable { onEditSpeaker(spk) }
                                    .testTag("speaker_chip_${spk.speakerKey}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = spk.displayName, style = MaterialTheme.typography.labelLarge, color = fg)
                                    if (spk.roleTag.isNotBlank()) {
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "· ${spk.roleTag}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = fg.copy(alpha = 0.78f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        items(detail.transcript, key = { it.id }) { segment ->
            val hasSpeakerTag = segment.speakerKey.isNotBlank()
            val speaker = if (hasSpeakerTag) speakerMap[segment.speakerKey] else null
            val (spkFg, spkBg) = palette[(speaker?.colorIndex ?: 0) % palette.size]
            val isPlayingNow = playback.positionMs in segment.startMs..segment.endMs

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transcript_segment_${segment.id}"),
                shape = MaterialTheme.shapes.medium,
                color = if (isPlayingNow) {
                    RecruitTapeTokens.colors.studioAccentContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isPlayingNow) {
                        RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.45f)
                    } else {
                        RecruitTapeTokens.colors.hairline
                    }
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable { onSeekPlay(segment.startMs) }
                            ) {
                                Text(
                                    text = formatDurationClock(segment.startMs),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = TelemetryMonoFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                            if (hasSpeakerTag) {
                                EditorialBadge(
                                    label = speaker?.displayName?.takeIf { it.isNotBlank() } ?: segment.speakerKey,
                                    contentColor = spkFg,
                                    containerColor = spkBg,
                                    modifier = Modifier.clickable { onReassignSegment(segment) }
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairline),
                                    modifier = Modifier
                                        .clickable { onReassignSegment(segment) }
                                        .testTag("tag_speaker_chip_${segment.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "Tag speaker",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(
                            onClick = { onEditSegmentText(segment) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Edit transcript line",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = segment.text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (isPlayingNow) FontWeight.Medium else FontWeight.Normal,
                            lineHeight = 23.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.clickable { onSeekPlay(segment.startMs) }
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
