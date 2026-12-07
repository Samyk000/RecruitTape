package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import java.util.Locale
import kotlin.math.sin

/**
 * Onboarding Slide 1 Hero — Authentic Interactive Mini Studio Tape Preview:
 * Replaces generic geometric artwork with an interactive preview of RecruitTape's real
 * capture bar, calibrated VU ribbon, and live transcript stream.
 */
@Composable
fun AnimatedWaveToNotesScene(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val t = rememberHairlineIsoClock(isActive)
    val colors = RecruitTapeTokens.colors
    val primaryInk = MaterialTheme.colorScheme.onBackground
    val secondaryInk = MaterialTheme.colorScheme.onSurfaceVariant
    var appAudioPreview by remember { mutableStateOf(false) }

    val pulse = 0.5f + 0.5f * sin(t * 2.6f)
    val demoSec = 132 + (t.toInt() % 48)
    val clockLabel = String.format(Locale.US, "%02d:%02d", demoSec / 60, demoSec % 60)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, colors.hairline),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mode Switcher Preview + Live Tabular Clock
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, colors.hairline),
                    onClick = { appAudioPreview = !appAudioPreview }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (appAudioPreview) Icons.Outlined.Videocam else Icons.Outlined.PhoneInTalk,
                            contentDescription = null,
                            tint = colors.studioAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (appAudioPreview) "Zoom / Teams + Mic" else "Speakerphone / Room",
                            style = MaterialTheme.typography.labelMedium,
                            color = primaryInk,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.studioAccent.copy(alpha = 0.5f + 0.5f * pulse))
                    )
                    Text(
                        text = clockLabel,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        color = primaryInk
                    )
                }
            }

            // Compact VU Tape Ribbon Well
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, colors.hairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    val bars = 28
                    val midY = size.height / 2f
                    val slotW = size.width / bars
                    val barW = 2.4.dp.toPx()
                    val maxHalf = (size.height / 2f) - 2.dp.toPx()

                    drawLine(
                        color = colors.hairline,
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = 1.dp.toPx()
                    )

                    for (i in 0 until bars) {
                        val wave = 0.25f + 0.65f * kotlin.math.abs(sin(t * 2.2f - i * 0.34f))
                        val halfH = (3.dp.toPx() + maxHalf * wave).coerceAtMost(maxHalf)
                        val x = slotW * i + slotW / 2f
                        drawLine(
                            color = if (i >= bars - 7 && wave > 0.52f) colors.studioAccent else primaryInk.copy(alpha = 0.65f),
                            start = Offset(x, midY - halfH),
                            end = Offset(x, midY + halfH),
                            strokeWidth = barW,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            // Realistic Live Transcript Line Preview
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.studioAccent)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (appAudioPreview) {
                            "Maya: \"We can run the voice model offline on device and sync notes afterward.\""
                        } else {
                            "Alex: \"Let's lock the Android build for Friday and keep all audio local.\""
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = primaryInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Live transcript · tap mode badge above to preview capture types",
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private data class SampleMeetingMoment(
    val sectionHeading: String,
    val speakerLabel: String,
    val prompt: String,
    val decision: String,
    val timestamp: String
)

private val SAMPLE_MEETING_MOMENTS = listOf(
    SampleMeetingMoment(
        sectionHeading = "Decisions & ownership",
        speakerLabel = "Product Sync",
        prompt = "Should offline sync ship in Friday's build?",
        decision = "Confirmed for Friday — mobile team owns final QA.",
        timestamp = "03:18"
    ),
    SampleMeetingMoment(
        sectionHeading = "Privacy & local storage",
        speakerLabel = "Client Review",
        prompt = "Does call audio ever leave the phone?",
        decision = "Audio & notes stay encrypted locally; cloud API is optional.",
        timestamp = "07:42"
    ),
    SampleMeetingMoment(
        sectionHeading = "Next steps",
        speakerLabel = "Design Review",
        prompt = "Who is finalizing the Q2 architecture notes?",
        decision = "Maya shares exported Markdown before Tuesday 2 PM.",
        timestamp = "11:05"
    )
)

/**
 * Onboarding Slide 2 Hero — Authentic Interactive Distilled Summary Index Card:
 * Lets new users preview how RecruitTape structures decisions and clickable timestamps.
 */
@Composable
fun AnimatedHiringQaPrivacyScene(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    var userPaused by remember { mutableStateOf(false) }
    var manualOffset by remember { mutableIntStateOf(0) }
    val t = rememberHairlineIsoClock(isActive && !userPaused)
    val colors = RecruitTapeTokens.colors

    val cycleDur = 6.0f
    val autoIdx = (t / cycleDur).toInt()
    val cycleIdx = (autoIdx + manualOffset) % SAMPLE_MEETING_MOMENTS.size
    val localPhase = (t % cycleDur) / cycleDur
    val moment = SAMPLE_MEETING_MOMENTS[cycleIdx]

    val cardAlpha = if (userPaused) {
        1f
    } else when {
        localPhase < 0.08f -> (localPhase / 0.08f).coerceIn(0f, 1f)
        localPhase > 0.93f -> ((1f - localPhase) / 0.07f).coerceIn(0f, 1f)
        else -> 1f
    }
    val answerReveal = if (userPaused) 1f else ((localPhase - 0.14f) / 0.16f).coerceIn(0f, 1f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable { userPaused = !userPaused },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, colors.hairline),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = moment.speakerLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, colors.hairline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = colors.studioAccent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Private on device",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.hairline)

            // Index Card Summary Snippet with Signature 3dp Accent Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = cardAlpha },
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(16.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.studioAccent)
                    )
                    Text(
                        text = moment.sectionHeading,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.studioAccentContainer,
                        border = BorderStroke(1.dp, colors.studioAccent.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = colors.studioAccent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = moment.timestamp,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = TelemetryMonoFamily
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }

                Text(
                    text = moment.prompt,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = 0.4f + 0.6f * answerReveal }
                ) {
                    Text(
                        text = "• ${moment.decision}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Quiet Footer: Cycle Control + Dots
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (userPaused) "Paused · tap card to resume" else "Tap card to pause",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable {
                        manualOffset = (manualOffset + 1) % SAMPLE_MEETING_MOMENTS.size
                    }
                ) {
                    SAMPLE_MEETING_MOMENTS.indices.forEach { idx ->
                        val active = idx == cycleIdx
                        Box(
                            modifier = Modifier
                                .height(4.dp)
                                .width(if (active) 16.dp else 4.dp)
                                .clip(CircleShape)
                                .background(if (active) colors.studioAccent else colors.hairlineStrong)
                        )
                    }
                }
            }
        }
    }
}
