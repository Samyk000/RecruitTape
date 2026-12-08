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

    /**
     * Scales output token cap cleanly to transcript length so brief/casual conversations
     * do not get huge token budgets that tempt small 2B–3B models into hallucinated padding.
     */
    fun resolvePassOutputTokenCap(
        transcriptChars: Int,
        maxBudgetTokens: Int,
        hasTemplate: Boolean
    ): Int {
        val safeMax = maxBudgetTokens.coerceAtLeast(192)
        val cap = when {
            transcriptChars <= 750 -> if (hasTemplate) 300 else 220
            transcriptChars <= 1_800 -> if (hasTemplate) 420 else 340
            transcriptChars <= 4_000 -> if (hasTemplate) 600 else 500
            else -> safeMax
        }
        return cap.coerceIn(192, safeMax)
    }

    fun buildSummarySystemPrompt(
        template: SummaryTemplateEntity?,
        hasBookmarks: Boolean,
        hasSpeakers: Boolean
    ): String {
        val bookmarkRule = if (hasBookmarks) {
            "Highlight BOOKMARKED MOMENTS and place their [MM:SS] timestamp at the end of the bullet."
        } else {
            "Place a single matching [MM:SS] timestamp at the very end of each key takeaway, Q&A exchange, decision, and action item—never mid-sentence and never wrapped in parentheses."
        }
        val speakerRule = if (hasSpeakers) {
            "Preserve exact speaker attribution using the tagged speaker names when relevant."
        } else {
            "Focus on the exact ideas, decisions, numbers, questions, and next steps without inventing speaker labels."
        }
        val groundingRule = "GROUNDING CONTRACT: Use ONLY facts, numbers, tools, names, questions, and [MM:SS] timestamps explicitly present in the transcript or BOOKMARKED MOMENTS. Never invent, extrapolate, or pad with generic filler."

        if (template == null) {
            return """
                You are a meticulous, strictly factual meeting and conversation analyst.
                Produce a clear, well-structured Markdown summary matching the actual length and depth of the conversation—do NOT force rigid boilerplate headings.
                Guidelines:
                - Choose a clean structure tailored to what was actually discussed (brief overview plus concise topic bullets).
                - If the conversation is short or casual with no formal decisions or tasks, summarize ONLY what was actually spoken—never invent roles, projects, decisions, or action items.
                - Keep bullets ultra-clean by putting the timestamp only at the end without parentheses, e.g.: `- **[Topic]:** Specific factual detail, reasoning, or outcome. [MM:SS]`
                - Preserve key points, concrete details, questions/answers if they occurred, decisions, and next steps. $speakerRule $bookmarkRule
                - $groundingRule
                - Never include empty sections. Output clean Markdown only—no preamble, no meta-commentary, no code fences.
            """.trimIndent()
        }

        val cleanSections = template.markdownSections.trim()
        if (cleanSections.isEmpty()) {
            val descLine = template.description.trim().takeIf { it.isNotEmpty() }
                ?.let { "\nFocus: $it" }
                .orEmpty()
            return """
                You are a meticulous, strictly factual meeting analyst. Write thorough, well-detailed Markdown notes grounded strictly in what was spoken.
                Rules:
                - Follow the template title/focus only; never invent topics not discussed.
                - Use 3–4 natural ## headings. Place the timestamp only at the end without parentheses: `- **[Point]:** Exact detail discussed. [MM:SS]`
                - Capture concrete tools, metrics, constraints, reasoning, and decisions. $speakerRule $bookmarkRule
                - $groundingRule
                - Output clean Markdown only — no preamble, no code fences.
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
            You are a meticulous, strictly factual meeting analyst. Produce detailed, high-context Markdown notes strictly grounded in the transcript.
            Rules:
            - $headingRule
            - Capture every concrete fact, requirement, tool, metric, decision, and Q&A exchange discussed—avoid vague 4-word bullets unless the point itself was brief.
            - Keep reading flow smooth by placing the timestamp only at the end without parentheses: `- **[Label]:** Exact spoken detail. [MM:SS]` (for Q&A: `- **Q:** ... → **A:** ... [MM:SS]`).
            - $speakerRule $bookmarkRule
            - $groundingRule Write `- None mentioned.` if a required template section had nothing spoken in the transcript.
            - Output clean Markdown bullets ("- ") with **bold** labels only — no preamble, no code fences.
            Template: ${template.title}
            $cleanSections
        """.trimIndent()
    }

    fun buildChunkSystemPrompt(
        template: SummaryTemplateEntity?,
        hasSpeakers: Boolean
    ): String {
        val speakerClause = if (hasSpeakers) {
            "Preserve exact speaker names on claims and answers."
        } else {
            "Focus strictly on facts, decisions, and Q&A content without inventing speaker names."
        }
        val focusBlock = if (template != null && template.markdownSections.trim().isNotEmpty()) {
            val headings = template.markdownSections.lines()
                .map { it.trim() }
                .filter { it.startsWith("##") }
                .joinToString(", ")
            if (headings.isNotEmpty()) {
                "\nPrioritize extracting evidence relevant to: ${template.title} ($headings)."
            } else {
                "\nPrioritize extracting evidence relevant to: ${template.title} (${template.description.trim()})."
            }
        } else {
            ""
        }
        return """
            Extract ALL concrete discussion points, specific tools/metrics, questions asked paired with exact answers, decisions, and action items from this transcript segment.$focusBlock
            Rules:
            - Place the matching [MM:SS] timestamp cleanly at the end of every extracted bullet (no parentheses).
            - $speakerClause
            - Include only facts explicitly spoken in this segment—never guess, generalize, or invent missing context; keep output concise if the segment is brief.
            - Output clean Markdown bullets ("- **[Topic]:** ... [MM:SS]"), no preamble or code fences.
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
            appendLine("Checklist before writing:")
            appendLine("1. Extract specific facts, tools, numbers, decisions, and Q&As spoken—never invent unstated claims.")
            appendLine("2. Copy real [MM:SS] timestamps from the transcript onto major bullets and Q&A items.")
            if (template == null) {
                append("3. Write a detailed, well-structured Markdown summary of this conversation now.")
            } else {
                append("3. Write the detailed $label summary in clean Markdown following all template sections now.")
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
            appendLine("Section notes (chronological):")
            appendLine(combinedNotes)
            appendLine()
            appendLine("Checklist before writing:")
            appendLine("1. Preserve specific factual details, numbers, and Q&As across all parts without inventing new facts.")
            appendLine("2. Retain verified [MM:SS] timestamps and speaker names cleanly when merging.")
            if (template == null) {
                append("3. Merge and deduplicate into a detailed, well-organized Markdown summary of the conversation now.")
            } else {
                append("3. Merge and deduplicate into the final detailed $label Markdown summary now.")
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
        speakers: List<SpeakerEntity>,
        timestampIntervalMs: Long = 60_000L,
        inlineTimestampWithTurn: Boolean = false
    ): String {
        val speakerMap = speakers.associateBy { it.speakerKey }
        val sb = StringBuilder()
        var lastSpeakerKey: String? = null
        var lastTimeMarkerMs = -timestampIntervalMs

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

            val needTimeMarker = seg.startMs - lastTimeMarkerMs >= timestampIntervalMs
            if (needTimeMarker) {
                lastTimeMarkerMs = seg.startMs
                if (!inlineTimestampWithTurn) {
                    if (sb.isNotEmpty()) sb.append("\n")
                    sb.append("[").append(formatDurationClock(seg.startMs)).append("]\n")
                    lastSpeakerKey = null
                }
            }

            if (inlineTimestampWithTurn && needTimeMarker) {
                if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append("\n")
                sb.append("[").append(formatDurationClock(seg.startMs)).append("] ")
                if (hasSpeaker) {
                    sb.append(name).append(": ").append(cleanText)
                    lastSpeakerKey = seg.speakerKey
                } else {
                    sb.append(cleanText)
                    lastSpeakerKey = ""
                }
            } else if (!hasSpeaker) {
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

    private val STOP_WORDS = setOf(
        "about", "after", "also", "because", "been", "before", "being", "between", "both",
        "could", "discussed", "during", "each", "from", "have", "here", "into", "just",
        "like", "made", "mentioned", "more", "most", "much", "must", "need", "needs",
        "next", "none", "noted", "only", "other", "over", "said", "should", "some",
        "such", "than", "that", "their", "them", "then", "there", "these", "they",
        "this", "those", "through", "under", "very", "want", "were", "what", "when",
        "where", "which", "while", "will", "with", "would", "your"
    )

    private val TIMESTAMP_TOKEN_REGEX = Regex("\\[(\\d{1,2}:)?\\d{1,2}:\\d{2}\\]")
    private val BULLET_LINE_REGEX = Regex("^(\\s*[-*]\\s+)(.+)$")

    private fun parseTimestampMs(token: String): Long? {
        val inner = token.removePrefix("[").removeSuffix("]").trim()
        val parts = inner.split(":")
        return when (parts.size) {
            2 -> {
                val m = parts[0].toLongOrNull() ?: return null
                val s = parts[1].toLongOrNull() ?: return null
                if (s >= 60L) null else (m * 60L + s) * 1000L
            }
            3 -> {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val s = parts[2].toLongOrNull() ?: return null
                if (m >= 60L || s >= 60L) null else (h * 3600L + m * 60L + s) * 1000L
            }
            else -> null
        }
    }

    private fun extractContentWords(text: String): Set<String> {
        return text.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .asSequence()
            .filter { it.length >= 4 && it !in STOP_WORDS }
            .toSet()
    }

    private fun findBestGroundedSegment(
        bulletText: String,
        indexedSegments: List<Pair<TranscriptSegmentEntity, Set<String>>>
    ): TranscriptSegmentEntity? {
        val bulletWords = extractContentWords(bulletText)
        if (bulletWords.isEmpty()) return null

        var bestSeg: TranscriptSegmentEntity? = null
        var bestScore = 0.0
        var bestSharedCount = 0
        var hasLongExactToken = false

        for ((seg, segWords) in indexedSegments) {
            if (segWords.isEmpty()) continue
            var sharedWeight = 0.0
            var sharedCount = 0
            var longToken = false
            for (w in bulletWords) {
                if (w in segWords) {
                    sharedCount++
                    sharedWeight += if (w.length >= 7) 1.6 else 1.0
                    if (w.length >= 7) longToken = true
                }
            }
            if (sharedCount == 0) continue
            val coverage = sharedCount.toDouble() / bulletWords.size.coerceAtLeast(1)
            val score = sharedWeight + coverage * 1.5
            if (score > bestScore) {
                bestScore = score
                bestSeg = seg
                bestSharedCount = sharedCount
                hasLongExactToken = longToken
            }
        }

        // Strict precision gate: never fabricate or guess timestamps on weak matches
        val confident = bestSharedCount >= 2 || (bestSharedCount == 1 && hasLongExactToken && bulletWords.size <= 5)
        return if (confident) bestSeg else null
    }

    /**
     * Validates generated `[MM:SS]` timestamps against actual meeting duration (stripping or
     * repairing out-of-range hallucinated timestamps) and attaches verified `[MM:SS]` timestamps
     * to factual bullets when a local model omits them, strictly matching transcript segments.
     */
    fun groundAndVerifyTimestamps(
        markdown: String,
        segments: List<TranscriptSegmentEntity>,
        durationMs: Long
    ): String {
        if (markdown.isBlank() || segments.isEmpty()) return markdown

        val maxAllowedMs = maxOf(durationMs, segments.maxOfOrNull { it.endMs } ?: 0L) + 8_000L
        val indexedSegments = segments.mapNotNull { seg ->
            val clean = seg.text.trim()
            if (clean.isEmpty()) null else seg to extractContentWords(clean)
        }
        if (indexedSegments.isEmpty()) return markdown

        return markdown.lines().joinToString("\n") { rawLine ->
            val match = BULLET_LINE_REGEX.matchEntire(rawLine) ?: return@joinToString rawLine
            val prefix = match.groupValues[1]
            var body = match.groupValues[2]

            val lowerBody = body.trim().lowercase()
            if (lowerBody.startsWith("none mentioned") || lowerBody == "n/a" || lowerBody == "none.") {
                return@joinToString rawLine
            }

            // 1. Collect and validate any existing timestamp(s), removing mid-sentence/parenthesized clutter
            var trailingStamp: String? = null
            body = TIMESTAMP_TOKEN_REGEX.replace(body) { tsMatch ->
                val parsedMs = parseTimestampMs(tsMatch.value)
                if (parsedMs != null && parsedMs in 0L..maxAllowedMs && trailingStamp == null) {
                    trailingStamp = tsMatch.value
                }
                ""
            }
                .replace(Regex("\\s*\\(\\s*\\)\\s*"), " ")
                .replace(Regex("\\s+([.,;:])"), "$1")
                .replace(Regex("\\*\\*\\s+—"), "** —")
                .replace(Regex("\\s+—\\s*$"), "")
                .replace(Regex(" {2,}"), " ")
                .trim()

            // Strip a lone trailing period immediately preceding an extracted inline timestamp if empty
            if (trailingStamp == null) {
                val grounded = findBestGroundedSegment(body, indexedSegments)
                if (grounded != null) {
                    trailingStamp = "[${formatDurationClock(grounded.startMs)}]"
                }
            }

            if (trailingStamp != null && body.isNotBlank()) {
                body = "$body $trailingStamp"
            }

            "$prefix$body"
        }
    }

    /**
     * Converts generated Markdown summary into clean plain text suitable for clipboard copy:
     * removes Markdown headers (`#`, `##`), bold/italic/code markers (`**`, `*`, `` ` ``), and
     * all `[MM:SS]` / `([MM:SS])` timestamp citations while keeping clean hierarchy and bullets.
     */
    fun formatSummaryForCleanCopy(markdown: String): String {
        val cleaned = sanitizeMarkdownOutput(markdown)
        if (cleaned.isBlank()) return ""

        val outLines = mutableListOf<String>()
        for (rawLine in cleaned.lines()) {
            var line = rawLine.trim()
            if (line.isEmpty()) {
                if (outLines.isNotEmpty() && outLines.last().isNotEmpty()) {
                    outLines.add("")
                }
                continue
            }
            if (line == "---" || line == "***") continue

            val isHeading = line.startsWith("#")
            if (isHeading) {
                line = line.replace(Regex("^#+\\s*"), "")
                if (outLines.isNotEmpty() && outLines.last().isNotEmpty()) {
                    outLines.add("")
                }
            } else if (line.startsWith("- ") || line.startsWith("* ")) {
                line = "• " + line.substring(2).trimStart()
            } else if (line.startsWith("- [ ] ")) {
                line = "☐ " + line.removePrefix("- [ ] ").trimStart()
            } else if (line.startsWith("- [x] ", ignoreCase = true)) {
                line = "☑ " + line.substring(6).trimStart()
            }

            // Remove all wrapped and bare timestamp tokens cleanly
            line = line
                .replace(Regex("\\(\\s*\\[?(?:\\d{1,2}:)?\\d{1,2}:\\d{2}\\]?\\s*\\)"), "")
                .replace(Regex("\\[(?:\\d{1,2}:)?\\d{1,2}:\\d{2}\\]"), "")
                .replace("**", "")
                .replace("__", "")
                .replace("`", "")
                .replace(Regex("(?<=^|\\s)\\*([^*]+)\\*(?=$|\\s|[.,;:!?])"), "$1")
                .replace(Regex("\\s+([.,;:])"), "$1")
                .replace(Regex("\\s+—\\s*$"), "")
                .replace(Regex(" {2,}"), " ")
                .trim()

            if (line.isNotEmpty() && line != "•") {
                outLines.add(line)
            }
        }
        return outLines.joinToString("\n").trim()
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
