package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.LiveTranscriptEntry
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily

@Composable
internal fun LiveTranscriptPanel(
    entries: List<LiveTranscriptEntry>,
    liveDraftText: String,
    isRecording: Boolean,
    isPaused: Boolean,
    isSpeechDetected: Boolean,
    liveEnabled: Boolean,
    statusNote: String?,
    expandedBodyHeight: Dp,
    onToggleLive: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val uiPrefs = RecruitTapeTokens.prefs
    val smooth = uiPrefs.smoothAnimations

    val committedWords = remember(entries) {
        entries.flatMap { entry ->
            entry.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        }
    }
    val draftWords = remember(liveDraftText) {
        liveDraftText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    }
    val targetWords = remember(committedWords, draftWords) {
        if (draftWords.isEmpty()) committedWords else committedWords + draftWords
    }
    val committedWordCount = committedWords.size

    // Word-level LCP smooth stream: stable prefix never resets or flickers, newly spoken words glide in softly
    var visibleWords by remember { mutableStateOf(targetWords) }
    var fadeStartIndex by remember { mutableStateOf(targetWords.size) }
    val wordFadeAlpha = remember { Animatable(1f) }

    LaunchedEffect(targetWords, smooth) {
        if (targetWords.isEmpty()) {
            visibleWords = emptyList()
            fadeStartIndex = 0
            wordFadeAlpha.snapTo(1f)
            return@LaunchedEffect
        }
        if (!smooth) {
            visibleWords = targetWords
            fadeStartIndex = targetWords.size
            wordFadeAlpha.snapTo(1f)
            return@LaunchedEffect
        }

        val lcp = commonNormalizedWordPrefix(visibleWords, targetWords)
        if (lcp == targetWords.size && visibleWords.size == targetWords.size) {
            // Exact same words (e.g., draft committed or casing/punctuation refined) — update silently with zero flicker
            visibleWords = targetWords
            fadeStartIndex = targetWords.size
            wordFadeAlpha.snapTo(1f)
            return@LaunchedEffect
        }

        if (targetWords.size > lcp) {
            val delta = targetWords.size - lcp
            val step = if (delta <= 4) 1 else 2
            var cursor = lcp
            // Keep stable prefix intact immediately while stepping new words in smoothly
            visibleWords = targetWords.take(cursor)
            while (cursor < targetWords.size) {
                val nextCursor = (cursor + step).coerceAtMost(targetWords.size)
                fadeStartIndex = cursor
                visibleWords = targetWords.take(nextCursor)
                wordFadeAlpha.snapTo(0.18f)
                wordFadeAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = if (step == 1) 130 else 105,
                        easing = FastOutSlowInEasing
                    )
                )
                cursor = nextCursor
            }
            fadeStartIndex = targetWords.size
        } else {
            // Rare ASR revision shortened the tail — settle softly without flashing the whole body
            fadeStartIndex = lcp
            visibleWords = targetWords
            wordFadeAlpha.snapTo(0.55f)
            wordFadeAlpha.animateTo(1f, animationSpec = tween(140, easing = FastOutSlowInEasing))
            fadeStartIndex = targetWords.size
        }
    }

    val hasAnyText = visibleWords.isNotEmpty()

    LaunchedEffect(visibleWords.size, liveEnabled) {
        if (liveEnabled && hasAnyText) {
            // Respect user scroll-up: auto-follow only when already near the bottom
            val isNearBottom = scrollState.maxValue == 0 || (scrollState.maxValue - scrollState.value) <= 120
            if (isNearBottom) {
                scrollState.animateScrollTo(
                    value = scrollState.maxValue,
                    animationSpec = tween(durationMillis = if (smooth) 190 else 0, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    val dropdownEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val expandProgress by animateFloatAsState(
        targetValue = if (liveEnabled) 1f else 0f,
        animationSpec = if (smooth) {
            tween(
                durationMillis = if (liveEnabled) 320 else 250,
                easing = dropdownEase
            )
        } else {
            tween(0)
        },
        label = "liveTranscriptExpand"
    )

    val chevronRotationState = animateFloatAsState(
        targetValue = if (liveEnabled) 180f else 0f,
        animationSpec = if (smooth) {
            tween(
                durationMillis = if (liveEnabled) 300 else 240,
                easing = dropdownEase
            )
        } else {
            tween(0)
        },
        label = "liveTranscriptChevron"
    )

    Surface(
        modifier = modifier.testTag("live_transcript_card"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isRecording && liveEnabled) {
                RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.52f)
            } else {
                RecruitTapeTokens.colors.hairline
            }
        ),
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact Header Bar — stays neatly closed when OFF; tapping header or switch toggles smoothly
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleLive(!liveEnabled) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ClosedCaption,
                        contentDescription = null,
                        tint = if (liveEnabled) {
                            RecruitTapeTokens.colors.studioAccent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Live Transcript",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = if (liveEnabled) "Collapse live transcript" else "Expand live transcript",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = chevronRotationState.value }
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (liveEnabled) "LIVE" else "OFF",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = TelemetryMonoFamily),
                        color = if (liveEnabled) RecruitTapeTokens.colors.studioAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = liveEnabled,
                        onCheckedChange = onToggleLive,
                        modifier = Modifier.testTag("live_transcript_toggle")
                    )
                }
            }

            // Synchronized clipped height + alpha + subtle vertical glide — silky smooth open & close with zero snap
            if (expandProgress > 0.005f) {
                val animatedHeight = expandedBodyHeight * expandProgress
                val contentAlpha = ((expandProgress - 0.14f) / 0.86f).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(animatedHeight)
                        .clipToBounds()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .requiredHeight(expandedBodyHeight)
                            .graphicsLayer {
                                alpha = contentAlpha
                                translationY = (1f - expandProgress) * (-12.dp.toPx())
                            }
                    ) {
                        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

                        if (!hasAnyText) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 20.dp, vertical = 18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isRecording) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            MiniFluidWaveGlyph(isActiveSpeech = isSpeechDetected)
                                            val friendlyNote = statusNote
                                                ?.takeUnless { it.startsWith("Listening", ignoreCase = true) }
                                            Text(
                                                text = if (isSpeechDetected) {
                                                    "capturing"
                                                } else {
                                                    friendlyNote ?: "listening"
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onBackground
                                            )
                                        }
                                        Text(
                                            text = "Start speaking and words will flow here live.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    } else {
                                        Text(
                                            text = "Live words will appear here",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = "Tap the orb above to start recording.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            // Flicker-free flowing transcript: committed prefix stays rock-steady,
                            // live draft shifts softly in accent ink, and only the newest words ease in
                            val primaryInk = MaterialTheme.colorScheme.onBackground
                            val liveWordInk = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.88f)
                            val revealAlpha = wordFadeAlpha.value.coerceIn(0.15f, 1f)

                            val flowingText = remember(
                                visibleWords,
                                committedWordCount,
                                fadeStartIndex,
                                revealAlpha,
                                primaryInk,
                                liveWordInk
                            ) {
                                val total = visibleWords.size
                                val committedEnd = committedWordCount.coerceIn(0, total)
                                val fadeStart = fadeStartIndex.coerceIn(0, total)

                                fun sliceWords(start: Int, end: Int): String =
                                    if (start < end) visibleWords.subList(start, end).joinToString(" ") else ""

                                buildAnnotatedString {
                                    // 1. Stable committed words
                                    val stableCommittedEnd = minOf(committedEnd, fadeStart)
                                    val stableCommitted = sliceWords(0, stableCommittedEnd)
                                    if (stableCommitted.isNotEmpty()) {
                                        withStyle(SpanStyle(color = primaryInk, fontWeight = FontWeight.Normal)) {
                                            append(stableCommitted)
                                        }
                                    }

                                    // 2. Newly fading committed words (if chunk committed while fading in)
                                    if (stableCommittedEnd < committedEnd) {
                                        if (length > 0) append(" ")
                                        withStyle(
                                            SpanStyle(
                                                color = primaryInk.copy(alpha = revealAlpha),
                                                fontWeight = FontWeight.Normal
                                            )
                                        ) {
                                            append(sliceWords(stableCommittedEnd, committedEnd))
                                        }
                                    }

                                    // 3. Stable live draft words
                                    val stableDraftStart = committedEnd
                                    val stableDraftEnd = maxOf(committedEnd, minOf(total, fadeStart))
                                    if (stableDraftStart < stableDraftEnd) {
                                        if (length > 0) append(" ")
                                        withStyle(SpanStyle(color = liveWordInk, fontWeight = FontWeight.Normal)) {
                                            append(sliceWords(stableDraftStart, stableDraftEnd))
                                        }
                                    }

                                    // 4. Newly gliding live draft words
                                    val fadingDraftStart = maxOf(committedEnd, fadeStart)
                                    if (fadingDraftStart < total) {
                                        if (length > 0) append(" ")
                                        withStyle(
                                            SpanStyle(
                                                color = liveWordInk.copy(alpha = liveWordInk.alpha * revealAlpha),
                                                fontWeight = FontWeight.Normal
                                            )
                                        ) {
                                            append(sliceWords(fadingDraftStart, total))
                                        }
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(scrollState)
                                    .padding(horizontal = 18.dp, vertical = 14.dp)
                            ) {
                                Text(
                                    text = flowingText,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 15.5.sp,
                                        lineHeight = 25.sp
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("live_transcript_flowing_text")
                                )
                                // Minimal creative bottom-left live whisper pill (pure Canvas/graphicsLayer, zero text recomposition)
                                if (isRecording) {
                                    Spacer(Modifier.height(10.dp))
                                    BottomLiveWhisperPill(isSpeechDetected = isSpeechDetected)
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun commonNormalizedWordPrefix(a: List<String>, b: List<String>): Int {
    val limit = minOf(a.size, b.size)
    var i = 0
    while (i < limit) {
        val normA = a[i].lowercase().trim('.', ',', '!', '?', ';', ':', '"', '\'')
        val normB = b[i].lowercase().trim('.', ',', '!', '?', ';', ':', '"', '\'')
        if (normA != normB) break
        i++
    }
    return i
}

@Composable
private fun BottomLiveWhisperPill(isSpeechDetected: Boolean) {
    val colors = RecruitTapeTokens.colors
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val containerColor by animateColorAsState(
        targetValue = if (isSpeechDetected) {
            colors.studioAccentContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "whisperPillBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSpeechDetected) {
            colors.studioAccent.copy(alpha = 0.28f)
        } else {
            colors.hairline
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "whisperPillBorder"
    )
    val labelColor by animateColorAsState(
        targetValue = if (isSpeechDetected) {
            colors.studioAccent
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "whisperPillText"
    )

    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MiniFluidWaveGlyph(isActiveSpeech = isSpeechDetected)
            Text(
                text = if (isSpeechDetected) "capturing" else "listening",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = TelemetryMonoFamily,
                    fontSize = 11.sp
                ),
                color = labelColor
            )
        }
    }
}

@Composable
private fun MiniFluidWaveGlyph(isActiveSpeech: Boolean) {
    val colors = RecruitTapeTokens.colors
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val phase = if (smooth) {
        val transition = rememberInfiniteTransition(label = "miniWavePhase")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * kotlin.math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isActiveSpeech) 820 else 1500),
                repeatMode = RepeatMode.Restart
            ),
            label = "miniWaveAngle"
        ).value
    } else {
        0f
    }
    val tint by animateColorAsState(
        targetValue = if (isActiveSpeech) {
            colors.studioAccent
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "miniWaveTint"
    )
    val strength by animateFloatAsState(
        targetValue = if (isActiveSpeech) 1f else 0.35f,
        animationSpec = tween(if (smooth) 220 else 0),
        label = "miniWaveStrength"
    )

    Canvas(modifier = Modifier.size(width = 13.dp, height = 10.dp)) {
        val barWidth = 1.7.dp.toPx()
        val gap = (size.width - barWidth) / 2f
        val midY = size.height / 2f
        val minHalf = 1.1.dp.toPx()
        val maxHalf = (size.height - barWidth) / 2f
        val base = floatArrayOf(0.75f, 1.0f, 0.75f)
        for (i in 0 until 3) {
            val osc = kotlin.math.sin((phase - i * 1.1f).toDouble()).toFloat() * 0.5f + 0.5f
            val hFrac = (0.18f + strength * (0.25f + 0.75f * osc)) * base[i]
            val half = (minHalf + (maxHalf - minHalf) * hFrac).coerceIn(minHalf, maxHalf)
            val x = barWidth / 2f + i * gap
            drawLine(
                color = tint,
                start = Offset(x, midY - half),
                end = Offset(x, midY + half),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
internal fun PulsingStatusDot(sizeDp: Int) {
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val alphaState = if (smooth) {
        val transition = rememberInfiniteTransition(label = "liveCaptionDotPulse")
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dotAlpha"
        )
    } else {
        remember { mutableStateOf(1f) }
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .graphicsLayer { alpha = alphaState.value }
            .background(RecruitTapeTokens.colors.studioAccent, CircleShape)
    )
}
