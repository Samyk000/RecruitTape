package com.example.engine

import com.example.data.SpeakerEntity
import com.example.data.SummaryTemplateEntity
import com.example.data.TranscriptSegmentEntity
import com.example.data.VadSegmentEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryPromptSupportTest {

    @Test
    fun `estimateTargetSummaryChars clamps within expected bounds`() {
        assertEquals(770, SummaryPromptSupport.estimateTargetSummaryChars(transcriptChars = 100, template = null))
        val minimalTemplate = SummaryTemplateEntity(
            id = "tpl_min",
            title = "Short",
            description = "Desc",
            markdownSections = "## A\n## B",
            isBuiltIn = true,
            updatedAt = 0L
        )
        assertEquals(620, SummaryPromptSupport.estimateTargetSummaryChars(transcriptChars = 100, template = minimalTemplate))
        val largeTemplate = SummaryTemplateEntity(
            id = "tpl",
            title = "Detailed",
            description = "Desc",
            markdownSections = "## A\n## B\n## C\n## D\n## E\n## F\n## G",
            isBuiltIn = true,
            updatedAt = 0L
        )
        assertEquals(1590, SummaryPromptSupport.estimateTargetSummaryChars(transcriptChars = 20_000, template = largeTemplate))
    }

    @Test
    fun `splitTranscriptBoundarySafe splits cleanly without losing units and preserves overlap`() {
        val transcript = (1..12).joinToString("\n") { i ->
            "Speaker $i: Point number $i covers concrete roadmap milestones and hiring targets."
        }
        val chunks = SummaryPromptSupport.splitTranscriptBoundarySafe(transcript, chunkSizeChars = 220)

        assertTrue("Expected multiple chunks", chunks.size >= 3)
        chunks.forEach { chunk ->
            assertTrue("Chunk should respect soft boundary except oversize unit: ${chunk.length}", chunk.length <= 220)
        }
        assertTrue(chunks.first().contains("Point number 1"))
        assertTrue(chunks.last().contains("Point number 12"))
    }

    @Test
    fun `splitTranscriptBoundarySafe splits single huge paragraph by sentences`() {
        val longLine = (1..10).joinToString(" ") { i ->
            "Sentence $i validates candidate experience across Kotlin and Coroutines."
        }
        val chunks = SummaryPromptSupport.splitTranscriptBoundarySafe(longLine, chunkSizeChars = 150)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.last().contains("Sentence 10"))
    }

    @Test
    fun `sanitizeMarkdownOutput strips think tags fences and chatty intro`() {
        val raw = """
            <think>Internal reasoning about transcript...</think>
            ```markdown
            Sure, here is your structured summary:
            ## Key Takeaways
            - **Decision:** Proceed to technical round.
            ```
        """.trimIndent()

        val cleaned = SummaryPromptSupport.sanitizeMarkdownOutput(raw)
        assertFalse(cleaned.contains("<think>"))
        assertFalse(cleaned.contains("```"))
        assertFalse(cleaned.startsWith("Sure"))
        assertTrue(cleaned.startsWith("## Key Takeaways"))
        assertTrue(cleaned.contains("**Decision:**"))
    }

    @Test
    fun `sanitizeMarkdownOutput truncates unclosed think tag cleanly`() {
        val raw = "## Summary\n- Item one\n<think>unterminated reasoning"
        val cleaned = SummaryPromptSupport.sanitizeMarkdownOutput(raw)
        assertEquals("## Summary\n- Item one", cleaned)
    }

    @Test
    fun `formatCompactSpeakerTranscript merges consecutive turns and adds minute markers`() {
        val speakers = listOf(
            SpeakerEntity(meetingId = 1L, speakerKey = "spk_0", displayName = "Alice", roleTag = "Interviewer"),
            SpeakerEntity(meetingId = 1L, speakerKey = "spk_1", displayName = "Bob", roleTag = "")
        )
        val segments = listOf(
            TranscriptSegmentEntity(meetingId = 1L, speakerKey = "spk_0", startMs = 0L, endMs = 4_000L, text = "Hello Bob."),
            TranscriptSegmentEntity(meetingId = 1L, speakerKey = "spk_0", startMs = 5_000L, endMs = 9_000L, text = "How are you?"),
            TranscriptSegmentEntity(meetingId = 1L, speakerKey = "spk_1", startMs = 10_000L, endMs = 15_000L, text = "Doing well!"),
            TranscriptSegmentEntity(meetingId = 1L, speakerKey = "spk_0", startMs = 65_000L, endMs = 70_000L, text = "Let us review Kotlin.")
        )

        val formatted = SummaryPromptSupport.formatCompactSpeakerTranscript(segments, speakers)
        assertTrue(formatted.contains("[00:00]\nAlice (Interviewer): Hello Bob. How are you?"))
        assertTrue(formatted.contains("Bob: Doing well!"))
        assertTrue(formatted.contains("[01:05]\nAlice (Interviewer): Let us review Kotlin."))
    }

    @Test
    fun `buildBookmarksContextBlock maps nearest transcript segment and speaker`() {
        val speakers = listOf(
            SpeakerEntity(meetingId = 1L, speakerKey = "spk_0", displayName = "Sameer", roleTag = "Host")
        )
        val vad = listOf(
            VadSegmentEntity(meetingId = 1L, startMs = 12_000L, endMs = 15_000L, avgRmsDb = -18f, isBookmarked = true),
            VadSegmentEntity(meetingId = 1L, startMs = 30_000L, endMs = 32_000L, avgRmsDb = -20f, isBookmarked = false)
        )
        val transcript = listOf(
            TranscriptSegmentEntity(meetingId = 1L, speakerKey = "spk_0", startMs = 10_000L, endMs = 16_000L, text = "Budget approved for Q3.")
        )

        val block = SummaryPromptSupport.buildBookmarksContextBlock(vad, transcript, speakers)
        assertTrue(block.startsWith("BOOKMARKED MOMENTS:"))
        assertTrue(block.contains("[00:12] Sameer: \"Budget approved for Q3.\""))
        assertFalse(block.contains("00:30"))
    }

    @Test
    fun `formatShortModelName trims cloud prefixes provider namespaces variant suffixes and quantization tags`() {
        assertEquals("gpt-4o-mini", SummaryPromptSupport.formatShortModelName("Cloud · openai/gpt-4o-mini"))
        assertEquals("gemini-2.5-flash", SummaryPromptSupport.formatShortModelName("Cloud · google/gemini-2.5-flash:free"))
        assertEquals("Qwen2.5 1.5B", SummaryPromptSupport.formatShortModelName("Qwen2.5 1.5B Instruct (Q4)"))
        assertEquals("Gemma 2 2B", SummaryPromptSupport.formatShortModelName("Gemma 2 2B IT (Q4)"))
        assertEquals("AI", SummaryPromptSupport.formatShortModelName("   "))
    }

    @Test
    fun `inline turn timestamp mode emits compact 18s inline anchors directly before speaker turns`() {
        val speakers = listOf(
            SpeakerEntity(meetingId = 1L, speakerKey = "spk_0", displayName = "Priya", roleTag = "Lead")
        )
        val segments = listOf(
            TranscriptSegmentEntity(meetingId = 1L, speakerKey = "spk_0", startMs = 0L, endMs = 5_000L, text = "Opening notes."),
            TranscriptSegmentEntity(meetingId = 1L, speakerKey = "spk_0", startMs = 20_000L, endMs = 28_000L, text = "Kotlin coroutines required.")
        )

        val formatted = SummaryPromptSupport.formatCompactSpeakerTranscript(
            segments = segments,
            speakers = speakers,
            timestampIntervalMs = 18_000L,
            inlineTimestampWithTurn = true
        )
        assertTrue(formatted.contains("[00:00] Priya (Lead): Opening notes."))
        assertTrue(formatted.contains("[00:20] Priya (Lead): Kotlin coroutines required."))
    }

    @Test
    fun `buildChunkSystemPrompt preserves template headings and grounding rules`() {
        val template = SummaryTemplateEntity(
            id = "tpl_hiring",
            title = "Hiring Intake & Q&A Brief",
            description = "Role details and Q&A",
            markdownSections = "## Meeting Overview\n## Questions Asked & Answers Given",
            isBuiltIn = true,
            updatedAt = 0L
        )
        val prompt = SummaryPromptSupport.buildChunkSystemPrompt(template = template, hasSpeakers = true)
        assertTrue(prompt.contains("Hiring Intake & Q&A Brief"))
        assertTrue(prompt.contains("## Questions Asked & Answers Given"))
        assertTrue(prompt.contains("[MM:SS]"))
    }

    @Test
    fun `groundAndVerifyTimestamps strips impossible stamps and recovers grounded timestamps`() {
        val transcript = listOf(
            TranscriptSegmentEntity(
                meetingId = 1L,
                speakerKey = "spk_0",
                startMs = 22_000L,
                endMs = 30_000L,
                text = "Backend engineer needs Kubernetes deployment and Terraform automation experience."
            ),
            TranscriptSegmentEntity(
                meetingId = 1L,
                speakerKey = "spk_1",
                startMs = 95_000L,
                endMs = 104_000L,
                text = "Target compensation budget is 180 thousand dollars."
            )
        )
        val rawMarkdown = """
            ## Role Details
            - **Cloud Stack:** Candidate must know Kubernetes deployment and Terraform automation.
            - **Budget:** Compensation target set around 180 thousand dollars [85:00].
            - **General Note:** Unrelated vague line without anchor.
            - None mentioned.
        """.trimIndent()

        val verified = SummaryPromptSupport.groundAndVerifyTimestamps(
            markdown = rawMarkdown,
            segments = transcript,
            durationMs = 120_000L
        )

        assertTrue("Expected recovered [00:22] on Kubernetes bullet without parens:\n$verified", verified.contains("experience. [00:22]") || verified.contains("automation. [00:22]"))
        assertFalse("Expected impossible [85:00] hallucinated timestamp stripped:\n$verified", verified.contains("[85:00]"))
        assertTrue("Expected recovered [01:35] after stripping impossible stamp:\n$verified", verified.contains("[01:35]"))
        assertFalse("Must not wrap timestamps in parentheses:\n$verified", verified.contains("([00:22])") || verified.contains("([01:35])"))
        assertFalse("Unmatched vague bullet must not receive a guessed timestamp:\n$verified", verified.lines().first { it.contains("General Note") }.contains("["))
        assertTrue(verified.contains("- None mentioned."))
    }

    @Test
    fun `formatSummaryForCleanCopy strips markdown headings bold ticks and timestamps cleanly`() {
        val raw = """
            ## Meeting Overview
            - **Purpose:** ([00:12]) Discussed Kotlin backend hiring timeline and `Compose` UI polish. [00:12]

            ## Action Items & Owners
            - **Backend Setup:** Provision `Kubernetes` sandbox by Friday. [01:45]
        """.trimIndent()

        val copied = SummaryPromptSupport.formatSummaryForCleanCopy(raw)
        assertFalse("Copy text must not contain ## headers:\n$copied", copied.contains("##"))
        assertFalse("Copy text must not contain ** markers:\n$copied", copied.contains("**"))
        assertFalse("Copy text must not contain backticks:\n$copied", copied.contains("`"))
        assertFalse("Copy text must not contain timestamps:\n$copied", copied.contains("00:12") || copied.contains("01:45"))
        assertTrue(copied.contains("Meeting Overview"))
        assertTrue(copied.contains("• Purpose: Discussed Kotlin backend hiring timeline and Compose UI polish."))
        assertTrue(copied.contains("• Backend Setup: Provision Kubernetes sandbox by Friday."))
    }

    @Test
    fun `resolvePassOutputTokenCap scales proportionally for short conversations`() {
        assertEquals(220, SummaryPromptSupport.resolvePassOutputTokenCap(transcriptChars = 400, maxBudgetTokens = 720, hasTemplate = false))
        assertEquals(300, SummaryPromptSupport.resolvePassOutputTokenCap(transcriptChars = 400, maxBudgetTokens = 720, hasTemplate = true))
        assertEquals(340, SummaryPromptSupport.resolvePassOutputTokenCap(transcriptChars = 1_200, maxBudgetTokens = 720, hasTemplate = false))
        assertEquals(500, SummaryPromptSupport.resolvePassOutputTokenCap(transcriptChars = 3_000, maxBudgetTokens = 720, hasTemplate = false))
        assertEquals(620, SummaryPromptSupport.resolvePassOutputTokenCap(transcriptChars = 8_000, maxBudgetTokens = 620, hasTemplate = false))
    }

    @Test
    fun `no template system prompt includes anti-hallucination guard for casual chats`() {
        val prompt = SummaryPromptSupport.buildSummarySystemPrompt(
            template = null,
            hasBookmarks = false,
            hasSpeakers = false
        )
        assertTrue(prompt.contains("never invent roles, projects, decisions, or action items"))
        assertTrue(prompt.contains("GROUNDING CONTRACT"))
    }
}
