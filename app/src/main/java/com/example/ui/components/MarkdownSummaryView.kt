package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily

private sealed interface MdBlock {
    data class Heading1(val text: String) : MdBlock
    data class Heading2(val text: String) : MdBlock
    data class Heading3(val text: String) : MdBlock
    data class Bullet(val text: String, val marker: String = "•") : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data object Divider : MdBlock
}

private val TIMESTAMP_REGEX = Regex("\\[(\\d{1,2}:\\d{2}(?::\\d{2})?)\\]")

/**
 * Editorial Markdown renderer with tactile clickable `[MM:SS]` timestamp chips that jump
 * straight to the exact spoken moment in the meeting audio player.
 */
@Composable
fun MarkdownSummaryView(
    markdown: String,
    onTimestampClick: ((Long) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = RecruitTapeTokens.prefs.hapticsEnabled
    val accentColor = RecruitTapeTokens.colors.studioAccent
    val accentContainer = RecruitTapeTokens.colors.studioAccentContainer
    val codeContainer = MaterialTheme.colorScheme.surfaceVariant
    val primaryInk = MaterialTheme.colorScheme.onBackground

    val handleTimestampTap: ((Long) -> Unit)? = if (onTimestampClick != null) {
        { ms ->
            if (hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onTimestampClick(ms)
        }
    } else {
        null
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        blocks.forEachIndexed { idx, block ->
            when (block) {
                is MdBlock.Heading1 -> {
                    if (idx > 0) Spacer(Modifier.height(4.dp))
                    Text(
                        text = remember(block.text, accentColor, accentContainer, codeContainer, primaryInk, handleTimestampTap != null) {
                            renderInlineMarkdown(
                                text = cleanDisplayLine(block.text),
                                primaryInk = primaryInk,
                                accentColor = accentColor,
                                accentContainer = accentContainer,
                                codeContainer = codeContainer,
                                onTimestampClick = handleTimestampTap
                            )
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = primaryInk
                    )
                }

                is MdBlock.Heading2 -> {
                    if (idx > 0) {
                        Spacer(Modifier.height(6.dp))
                        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                        Spacer(Modifier.height(4.dp))
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(16.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(accentColor)
                        )
                        Text(
                            text = remember(block.text, accentColor, accentContainer, codeContainer, primaryInk, handleTimestampTap != null) {
                                renderInlineMarkdown(
                                    text = cleanDisplayLine(block.text),
                                    primaryInk = primaryInk,
                                    accentColor = accentColor,
                                    accentContainer = accentContainer,
                                    codeContainer = codeContainer,
                                    onTimestampClick = handleTimestampTap
                                )
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = accentColor
                        )
                    }
                }

                is MdBlock.Heading3 -> {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = remember(block.text, accentColor, accentContainer, codeContainer, handleTimestampTap != null) {
                            renderInlineMarkdown(
                                text = cleanDisplayLine(block.text),
                                accentColor = accentColor,
                                accentContainer = accentContainer,
                                codeContainer = codeContainer,
                                onTimestampClick = handleTimestampTap
                            )
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = primaryInk
                    )
                }

                is MdBlock.Bullet -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = block.marker,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                            color = accentColor
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            text = remember(block.text, accentColor, accentContainer, codeContainer, primaryInk, handleTimestampTap != null) {
                                renderInlineMarkdown(
                                    text = cleanDisplayLine(block.text),
                                    primaryInk = primaryInk,
                                    accentColor = accentColor,
                                    accentContainer = accentContainer,
                                    codeContainer = codeContainer,
                                    onTimestampClick = handleTimestampTap
                                )
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = primaryInk,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.Paragraph -> {
                    Text(
                        text = remember(block.text, accentColor, accentContainer, codeContainer, handleTimestampTap != null) {
                            renderInlineMarkdown(
                                text = cleanDisplayLine(block.text),
                                accentColor = accentColor,
                                accentContainer = accentContainer,
                                codeContainer = codeContainer,
                                onTimestampClick = handleTimestampTap
                            )
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = primaryInk
                    )
                }

                MdBlock.Divider -> {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = RecruitTapeTokens.colors.hairline,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

private fun parseMarkdownBlocks(markdown: String): List<MdBlock> {
    val result = mutableListOf<MdBlock>()
    val numberedRegex = Regex("^(\\d+\\.)\\s+(.*)$")
    for (rawLine in markdown.lines()) {
        val line = rawLine.trim()
        if (line.isEmpty()) continue
        when {
            line == "---" || line == "***" -> result.add(MdBlock.Divider)
            line.startsWith("### ") -> result.add(MdBlock.Heading3(line.removePrefix("### ").trim()))
            line.startsWith("## ") -> result.add(MdBlock.Heading2(line.removePrefix("## ").trim()))
            line.startsWith("# ") -> result.add(MdBlock.Heading1(line.removePrefix("# ").trim()))
            line.startsWith("- [ ] ") -> result.add(MdBlock.Bullet(line.removePrefix("- [ ] ").trim(), "☐"))
            line.startsWith("- [x] ") || line.startsWith("- [X] ") ->
                result.add(MdBlock.Bullet(line.substring(6).trim(), "☑"))
            line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") ->
                result.add(MdBlock.Bullet(line.substring(2).trim(), "•"))
            else -> {
                val match = numberedRegex.matchEntire(line)
                if (match != null) {
                    result.add(MdBlock.Bullet(match.groupValues[2].trim(), match.groupValues[1]))
                } else {
                    result.add(MdBlock.Paragraph(line))
                }
            }
        }
    }
    return result
}

/**
 * Strips parenthesized/mid-line timestamp clutter (`([00:48])` / `( [00:48] )`) and places one
 * tidy clickable `[MM:SS]` anchor at the very end of the line for calm readability.
 */
private fun cleanDisplayLine(raw: String): String {
    var trailingStamp: String? = null
    val body = raw
        .replace(Regex("\\(\\s*(\\[\\d{1,2}:\\d{2}(?::\\d{2})?])\\s*\\)"), " $1 ")
        .let { normalized ->
            TIMESTAMP_REGEX.replace(normalized) { m ->
                if (trailingStamp == null) trailingStamp = m.value
                ""
            }
        }
        .replace(Regex("\\s+([.,;:])"), "$1")
        .replace(Regex("\\*\\*\\s+—"), "** —")
        .replace(Regex("\\s+—\\s*$"), "")
        .replace(Regex(" {2,}"), " ")
        .trim()
    val stamp = trailingStamp ?: return body
    return if (body.isEmpty()) stamp else "$body $stamp"
}

private fun parseTimestampToMs(clock: String): Long? {
    val parts = clock.split(":").mapNotNull { it.toLongOrNull() }
    return when (parts.size) {
        2 -> (parts[0] * 60L + parts[1]) * 1000L
        3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
        else -> null
    }
}

private fun renderInlineMarkdown(
    text: String,
    primaryInk: Color = Color.Unspecified,
    accentColor: Color,
    accentContainer: Color,
    codeContainer: Color,
    onTimestampClick: ((Long) -> Unit)?
): AnnotatedString = buildAnnotatedString {
    val tsMatches = TIMESTAMP_REGEX.findAll(text).associateBy { it.range.first }
    var i = 0
    while (i < text.length) {
        // Clickable [MM:SS] or [HH:MM:SS] timestamp chips
        val tsMatch = tsMatches[i]
        if (tsMatch != null) {
            val clockLabel = tsMatch.groupValues[1]
            val ms = parseTimestampToMs(clockLabel)
            val chipStyle = SpanStyle(
                fontFamily = TelemetryMonoFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                color = if (primaryInk != Color.Unspecified) primaryInk else accentColor,
                background = accentContainer,
                fontFeatureSettings = "tnum"
            )
            if (ms != null && onTimestampClick != null) {
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "ts_$ms",
                        styles = TextLinkStyles(style = chipStyle),
                        linkInteractionListener = { onTimestampClick(ms) }
                    )
                ) {
                    append(" $clockLabel ")
                }
            } else {
                withStyle(chipStyle) {
                    append(" $clockLabel ")
                }
            }
            i = tsMatch.range.last + 1
            continue
        }

        // Bold **text**
        if (i + 1 < text.length && text[i] == '*' && text[i + 1] == '*') {
            val end = text.indexOf("**", i + 2)
            if (end != -1) {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(text.substring(i + 2, end))
                }
                i = end + 2
                continue
            }
        }

        // Inline `code`
        if (text[i] == '`') {
            val end = text.indexOf('`', i + 1)
            if (end != -1 && end > i + 1) {
                withStyle(
                    SpanStyle(
                        fontFamily = TelemetryMonoFamily,
                        fontSize = 13.sp,
                        background = codeContainer
                    )
                ) {
                    append(" ")
                    append(text.substring(i + 1, end))
                    append(" ")
                }
                i = end + 1
                continue
            }
        }

        // Italic *text*
        if (text[i] == '*' && (i + 1 >= text.length || text[i + 1] != '*')) {
            val end = text.indexOf('*', i + 1)
            if (end != -1 && end > i + 1) {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(text.substring(i + 1, end))
                }
                i = end + 1
                continue
            }
        }

        append(text[i])
        i++
    }
}
