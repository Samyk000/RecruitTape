package com.example.engine

import com.example.audio.formatDurationClock
import com.example.data.SpeakerEntity
import com.example.data.SummaryTemplateEntity
import com.example.data.TranscriptSegmentEntity
import com.example.data.VadSegmentEntity
import kotlin.math.abs

/**
 * Pure Kotlin prompt construction, speaker/bookmark formatting, boundary-safe transcript
 * chunking, and Markdown output sanitization for [MeetingSummaryEngine].
 */
internal object SummaryPromptSupport {

    fun estimateTargetSummaryChars(transcriptChars: Int, template: SummaryTemplateEntity?): Int {
        val sections = template?.markdownSections?.trim().orEmpty()
        val sectionCount = if (sections.isBlank()) {
            4
        } else {
            sections.lines().count { it.trim().startsWith("##") }.coerceIn(2, 6)
        }
        val base = sectionCount * 255
        val scaled = (transcriptChars * 0.20f).toInt().coerceIn(520, 1650)
        return ((base + scaled) / 2).coerceIn(620, 1700)
    }

    fun buildSummarySystemPrompt(
        template: SummaryTemplateEntity?,
        hasBookmarks: Boolean,
        hasSpeakers: Boolean
    ): String {
        val bookmarkRule = if (hasBookmarks) {
            "Highlight BOOKMARKED MOMENTS with their [MM:SS] timestamps."
        } else {
            "Cite inline [MM:SS] timestamps on key moments, decisions, and next steps where helpful."
        }
        val speakerRule = if (hasSpeakers) {
            "Preserve speaker attribution using the tagged speaker names when relevant."
        } else {
            "Focus on the ideas, decisions, questions, and next steps without inventing speaker labels."
        }

        if (template == null) {
            return """
                You are a clear, thoughtful meeting and conversation summarizer.
                Summarize the conversation naturally and accurately in an organized, easy-to-read flow that best fits what was actually discussed—do NOT force a rigid template or fixed boilerplate headings.
                Guidelines:
                - Choose whatever clean structure fits this conversation best (such as a brief overview followed by topic-based notes, crisp bullets, or short cohesive paragraphs).
                - Use natural Markdown headings only when they genuinely clarify distinct topics. Never include empty or forced sections.
                - Preserve key points, decisions, questions/answers if they happened, and concrete next steps. $speakerRule $bookmarkRule
                - Stay 100% faithful to what was actually spoken; never invent facts, speaker names, roles, or timestamps.
                - Output clean Markdown only—no preamble, no meta-commentary, no code fences.
            """.trimIndent()
        }

        val cleanSections = template.markdownSections.trim()
        if (cleanSections.isEmpty()) {
            val descLine = template.description.trim().takeIf { it.isNotEmpty() }
                ?.let { "\nFocus: $it" }
                .orEmpty()
            return """
                You are a precise meeting analyst. Summarize the transcript into crisp, scannable Markdown strictly matching what was discussed.
                Rules:
                - Follow the template title/focus only; never force unrelated headings unless discussed.
                - Use 3–4 natural ## headings. $speakerRule $bookmarkRule
                - Never invent facts, speakers, or timestamps. Output clean Markdown bullets ("- ") with **bold** labels only — no preamble, no code fences.
                Template: ${template.title}$descLine
            """.trimIndent()
        }

        val hasExplicitHeadings = cleanSections.lines().any { it.trim().startsWith("##") }
        val headingRule = if (hasExplicitHeadings) {
            "Use the exact ## headings from the template below."
        } else {
            "Follow the template instructions below using clear ## headings."
        }
        return """
            You are a precise meeting analyst. Produce concise, high-value Markdown notes strictly grounded in the transcript.
            Rules:
            - $headingRule
            - $speakerRule $bookmarkRule
            - Never invent facts, speakers, or timestamps. Write "- None mentioned." for any empty section.
            - Output clean Markdown bullets ("- ") with **bold** labels only — no preamble, no code fences.
            Template: ${template.title}
            $cleanSections
        """.trimIndent()
    }

    fun buildSinglePassUserPrompt(
        meetingTitle: String,
        durationLabel: String,
        speakerRoster: String,
        bookmarksBlock: String,
        template: SummaryTemplateEntity?,
        formattedTranscript: String
    ): String {
        val label = template?.title ?: "conversation"
        return buildString {
            appendLine("Meeting: $meetingTitle ($durationLabel)")
            if (speakerRoster.isNotBlank()) appendLine(speakerRoster)
            if (bookmarksBlock.isNotBlank()) {
                appendLine(bookmarksBlock)
            }
            appendLine()
            appendLine("Transcript:")
            appendLine(formattedTranscript)
            appendLine()
            if (template == null) {
                append("Summarize this conversation clearly and naturally in clean Markdown now.")
            } else {
                append("Write the $label summary in clean Markdown now.")
            }
        }
    }

    fun buildSynthesisUserPrompt(
        meetingTitle: String,
        durationLabel: String,
        speakerRoster: String,
        bookmarksBlock: String,
        template: SummaryTemplateEntity?,
        combinedNotes: String
    ): String {
        val label = template?.title ?: "conversation"
        return buildString {
            appendLine("Meeting: $meetingTitle ($durationLabel)")
            if (speakerRoster.isNotBlank()) appendLine(speakerRoster)
            if (bookmarksBlock.isNotBlank()) {
                appendLine(bookmarksBlock)
            }
            appendLine()
            appendLine("Section notes:")
            appendLine(combinedNotes)
            appendLine()
            if (template == null) {
                append("Merge and deduplicate into a clean, natural, well-organized Markdown summary of the conversation preserving key details, speaker names, and [MM:SS] timestamps.")
            } else {
                append("Merge and deduplicate into the final $label Markdown summary preserving speaker attribution, key answers, and [MM:SS] timestamps.")
            }
        }
    }

    fun buildSpeakerRosterLine(speakers: List<SpeakerEntity>): String {
        if (speakers.isEmpty()) return ""
        val formatted = speakers.joinToString(", ") { spk ->
            if (spk.roleTag.isNotBlank()) "${spk.displayName} (${spk.roleTag})" else spk.displayName
        }
        return "Speakers: $formatted"
    }

    fun buildBookmarksContextBlock(
        vadSegments: List<VadSegmentEntity>,
        transcript: List<TranscriptSegmentEntity>,
        speakers: List<SpeakerEntity>
    ): String {
        val bookmarked = vadSegments.filter { it.isBookmarked }
        if (bookmarked.isEmpty()) return ""
        val speakerMap = speakers.associateBy { it.speakerKey }
        val lines = bookmarked.take(8).map { vad ->
            val stamp = formatDurationClock(vad.startMs)
            val nearest = transcript.minByOrNull { seg ->
                when {
                    vad.startMs in seg.startMs..seg.endMs -> 0L
                    else -> minOf(abs(seg.startMs - vad.startMs), abs(seg.endMs - vad.startMs))
                }
            }
            if (nearest != null) {
                val spk = if (nearest.speakerKey.isBlank()) {
                    null
                } else {
                    speakerMap[nearest.speakerKey]?.displayName?.takeIf { it.isNotBlank() }
                        ?: nearest.speakerKey.takeIf { it.isNotBlank() }
                }
                if (spk != null) {
                    "- [$stamp] $spk: \"${nearest.text.trim().take(150)}\""
                } else {
                    "- [$stamp] \"${nearest.text.trim().take(150)}\""
                }
            } else {
                "- [$stamp] Bookmarked moment"
            }
        }
        return "BOOKMARKED MOMENTS:\n" + lines.joinToString("\n")
    }

    fun formatCompactSpeakerTranscript(
        segments: List<TranscriptSegmentEntity>,
        speakers: List<SpeakerEntity>
    ): String {
        val speakerMap = speakers.associateBy { it.speakerKey }
        val sb = StringBuilder()
        var lastSpeakerKey: String? = null
        var lastTimeMarkerMs = -60_000L

        for (seg in segments) {
            val cleanText = seg.text.trim()
            if (cleanText.isEmpty()) continue
            val hasSpeaker = seg.speakerKey.isNotBlank()
            val spk = if (hasSpeaker) speakerMap[seg.speakerKey] else null
            val name = if (hasSpeaker) {
                buildString {
                    append(spk?.displayName?.takeIf { it.isNotBlank() } ?: seg.speakerKey)
                    if (!spk?.roleTag.isNullOrBlank()) {
                        append(" (")
                        append(spk.roleTag)
                        append(")")
                    }
                }
            } else {
                ""
            }

            if (seg.startMs - lastTimeMarkerMs >= 60_000L) {
                if (sb.isNotEmpty()) sb.append("\n")
                sb.append("[").append(formatDurationClock(seg.startMs)).append("]\n")
                lastTimeMarkerMs = seg.startMs
                lastSpeakerKey = null
            }

            if (!hasSpeaker) {
                if (lastSpeakerKey == "" && sb.isNotEmpty() && !sb.endsWith("\n")) {
                    sb.append(" ").append(cleanText)
                } else {
                    if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append("\n")
                    sb.append(cleanText)
                    lastSpeakerKey = ""
                }
            } else if (seg.speakerKey == lastSpeakerKey) {
                sb.append(" ").append(cleanText)
            } else {
                if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append("\n")
                sb.append(name).append(": ").append(cleanText)
                lastSpeakerKey = seg.speakerKey
            }
        }
        return sb.toString().trim()
    }

    fun splitTranscriptBoundarySafe(text: String, chunkSizeChars: Int): List<String> {
        val rawUnits = text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .flatMap { line ->
                if (line.length <= chunkSizeChars) {
                    listOf(line)
                } else {
                    splitLongLineBySentences(line, chunkSizeChars)
                }
            }

        if (rawUnits.isEmpty()) return emptyList()
        val chunks = mutableListOf<String>()
        var startIdx = 0

        while (startIdx < rawUnits.size) {
            val sb = StringBuilder()
            var endIdx = startIdx
            while (endIdx < rawUnits.size) {
                val candidate = rawUnits[endIdx]
                val extra = candidate.length + if (sb.isEmpty()) 0 else 1
                if (sb.isNotEmpty() && sb.length + extra > chunkSizeChars) {
                    break
                }
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(candidate)
                endIdx++
            }
            chunks.add(sb.toString())
            if (endIdx >= rawUnits.size) break
            val nextStart = (endIdx - 2).coerceAtLeast(startIdx + 1)
            startIdx = nextStart
        }
        return chunks
    }

    private fun splitLongLineBySentences(line: String, maxChars: Int): List<String> {
        val sentences = line.split(Regex("(?<=[.!?])\\s+"))
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        for (s in sentences) {
            if (cur.isNotEmpty() && cur.length + s.length + 1 > maxChars) {
                out.add(cur.toString().trim())
                cur.clear()
            }
            if (s.length > maxChars) {
                var pos = 0
                while (pos < s.length) {
                    val end = (pos + maxChars).coerceAtMost(s.length)
                    out.add(s.substring(pos, end).trim())
                    pos = end
                }
            } else {
                if (cur.isNotEmpty()) cur.append(' ')
                cur.append(s)
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString().trim())
        return out
    }

    fun sanitizeMarkdownOutput(raw: String): String {
        var text = raw.trim()
        text = text.replace(Regex("(?s)<think>.*?</think>"), "").trim()
        val unclosedThinkIdx = text.indexOf("<think>")
        if (unclosedThinkIdx >= 0) {
            text = text.substring(0, unclosedThinkIdx).trim()
        }
        if (text.startsWith("```")) {
            text = text.removePrefix("```markdown").removePrefix("```md").removePrefix("```").trim()
            if (text.endsWith("```")) {
                text = text.removeSuffix("```").trim()
            }
        }
        val lines = text.lines()
        if (lines.size >= 2) {
            val firstLower = lines.first().trim().lowercase()
            val isChattyIntro = (firstLower.startsWith("sure") ||
                firstLower.startsWith("here is") ||
                firstLower.startsWith("here's") ||
                firstLower.startsWith("below is")) &&
                !firstLower.startsWith("#")
            if (isChattyIntro && lines.drop(1).any { it.trim().startsWith("#") }) {
                text = lines.drop(1).joinToString("\n").trim()
            }
        }
        return text
    }

    fun formatShortModelName(modelUsed: String): String {
        var clean = modelUsed.trim()
        if (clean.isEmpty()) return "AI"
        if (clean.startsWith("Cloud · ", ignoreCase = true)) {
            clean = clean.removeRange(0, "Cloud · ".length).trim()
        }
        if ('/' in clean) {
            clean = clean.substringAfterLast('/').trim()
        }
        if (':' in clean && !clean.contains(' ')) {
            clean = clean.substringBefore(':').trim()
        }
        clean = clean
            .replace(Regex("\\s*\\(Q[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+Instruct\\b", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+IT\\b", RegexOption.IGNORE_CASE), "")
            .trim()
        return clean.ifEmpty { modelUsed.trim() }
    }
}
