package com.example.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RecruitTapeRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: AppDatabase
    private lateinit var repository: RecruitTapeRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RecruitTapeRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `catalog and summary templates seed idempotently`() = runTest {
        repository.ensureModelCatalogSeeded()
        repository.ensureModelCatalogSeeded()
        val models = repository.localModels.first()
        assertEquals(8, models.size)
        assertTrue(models.all { it.expectedSha256.matches(Regex("^[0-9a-f]{64}$")) })

        repository.ensureSummaryTemplatesSeeded()
        repository.ensureSummaryTemplatesSeeded()
        val templates = repository.summaryTemplates.first()
        assertEquals(3, templates.size)
    }

    @Test
    fun `saving recording and transcript cascades cleanly on delete`() = runTest {
        val meetingId = repository.saveCompletedRecording(
            meeting = MeetingEntity(
                title = "Backend Intake",
                durationMs = 12_000L,
                archiveFilePath = "/tmp/test.m4a",
                pcm16kFilePath = "/tmp/test_16k.wav"
            ),
            vadSegments = listOf(VadSegmentEntity(meetingId = 0L, startMs = 0L, endMs = 4000L, avgRmsDb = -24f))
        )
        assertTrue(meetingId > 0L)

        repository.saveTranscriptAndSpeakers(
            meetingId = meetingId,
            speakers = emptyList(),
            segments = listOf(
                TranscriptSegmentEntity(meetingId = meetingId, speakerKey = "", startMs = 0L, endMs = 3000L, text = "Hello team")
            )
        )

        val segs = repository.getTranscript(meetingId)
        assertEquals(1, segs.size)

        repository.addManualSpeakerAndAssign(meetingId, segs.first().id, "Hiring Manager", "Lead")
        val speakersAfterAdd = repository.getSpeakers(meetingId)
        assertEquals(1, speakersAfterAdd.size)
        assertEquals("Hiring Manager", speakersAfterAdd.first().displayName)

        repository.clearSegmentSpeaker(meetingId, segs.first().id)
        assertTrue(repository.getSpeakers(meetingId).isEmpty())

        // Search matches transcript content even when title does not match
        val byTranscript = repository.searchMeetings("Hello team").first()
        assertEquals(1, byTranscript.size)
        assertEquals(meetingId, byTranscript.first().id)

        // Summarized ID projection emits without loading markdown blobs
        assertTrue(repository.summarizedMeetingIds.first().isEmpty())
        repository.saveSummary(
            MeetingSummaryEntity(
                meetingId = meetingId,
                templateId = SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID,
                templateTitle = SummaryTemplateSeeder.AUTO_SMART_TITLE,
                markdownContent = "## Overview\n- Discussed backend",
                modelUsed = "test"
            )
        )
        assertEquals(setOf(meetingId), repository.summarizedMeetingIds.first())

        repository.clearPcm16kFilePath(meetingId)
        assertEquals("", repository.getMeetingById(meetingId)?.pcm16kFilePath)

        repository.deleteMeetingWithFiles(meetingId)
        assertNull(repository.getMeetingById(meetingId))
        assertTrue(repository.getTranscript(meetingId).isEmpty())
    }

    @Test
    fun `resolveLocalVoiceModel prefers selected ready model and falls back`() = runTest {
        repository.ensureModelCatalogSeeded()
        val whisper = requireNotNull(repository.getModelById("whisper-base"))
        repository.markModelComplete(
            id = whisper.id,
            status = ModelStatus.READY,
            filePath = "/tmp/whisper-base.bin",
            bytes = whisper.sizeBytes,
            verified = true
        )
        val resolvedFallback = repository.resolveLocalVoiceModel("")
        assertNotNull(resolvedFallback)
        assertEquals("whisper-base", resolvedFallback?.id)
    }

    @Test
    fun `migration 2 to 3 drops obsolete jd tables while preserving meetings and transcripts`() = runTest {
        val dbFile = File(tempFolder.root, "legacy_v2.db")
        val legacySql = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        legacySql.execSQL(
            """
            CREATE TABLE meetings (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                title TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                durationMs INTEGER NOT NULL,
                speechDurationMs INTEGER NOT NULL,
                archiveFilePath TEXT NOT NULL,
                pcm16kFilePath TEXT NOT NULL,
                audioFormat TEXT NOT NULL,
                sampleRateHz INTEGER NOT NULL,
                linkedJdId INTEGER,
                processingState TEXT NOT NULL,
                processingMessage TEXT,
                errorMessage TEXT
            )
            """.trimIndent()
        )
        legacySql.execSQL(
            """
            INSERT INTO meetings (id, title, createdAt, durationMs, speechDurationMs, archiveFilePath, pcm16kFilePath, audioFormat, sampleRateHz, linkedJdId, processingState)
            VALUES (7, 'Preserved Sync', 1000, 5000, 3000, '/tmp/a.m4a', '/tmp/a.wav', 'M4A_AAC', 48000, NULL, 'READY')
            """.trimIndent()
        )
        legacySql.execSQL("CREATE TABLE vad_segments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, meetingId INTEGER NOT NULL, startMs INTEGER NOT NULL, endMs INTEGER NOT NULL, avgRmsDb REAL NOT NULL, isBookmarked INTEGER NOT NULL, FOREIGN KEY(meetingId) REFERENCES meetings(id) ON DELETE CASCADE)")
        legacySql.execSQL("CREATE INDEX index_vad_segments_meetingId ON vad_segments(meetingId)")
        legacySql.execSQL("CREATE TABLE speakers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, meetingId INTEGER NOT NULL, speakerKey TEXT NOT NULL, displayName TEXT NOT NULL, roleTag TEXT NOT NULL, colorIndex INTEGER NOT NULL, FOREIGN KEY(meetingId) REFERENCES meetings(id) ON DELETE CASCADE)")
        legacySql.execSQL("CREATE UNIQUE INDEX index_speakers_meetingId_speakerKey ON speakers(meetingId, speakerKey)")
        legacySql.execSQL("CREATE TABLE transcript_segments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, meetingId INTEGER NOT NULL, speakerKey TEXT NOT NULL, startMs INTEGER NOT NULL, endMs INTEGER NOT NULL, text TEXT NOT NULL, confidence REAL NOT NULL, FOREIGN KEY(meetingId) REFERENCES meetings(id) ON DELETE CASCADE)")
        legacySql.execSQL("CREATE INDEX index_transcript_segments_meetingId ON transcript_segments(meetingId)")
        legacySql.execSQL("CREATE TABLE job_descriptions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, companyOrTeam TEXT NOT NULL, rawText TEXT NOT NULL, sourceFileName TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
        legacySql.execSQL("CREATE TABLE jd_requirements (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, jdId INTEGER NOT NULL, section TEXT NOT NULL, text TEXT NOT NULL, priority TEXT NOT NULL, orderIndex INTEGER NOT NULL)")
        legacySql.execSQL("CREATE TABLE requirement_diffs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, jdId INTEGER NOT NULL, meetingId INTEGER NOT NULL, changeType TEXT NOT NULL, section TEXT NOT NULL, originalText TEXT NOT NULL, proposedText TEXT NOT NULL, priority TEXT NOT NULL, evidenceQuote TEXT NOT NULL, evidenceSpeaker TEXT NOT NULL, evidenceTimestampMs INTEGER NOT NULL, status TEXT NOT NULL, editedText TEXT, createdAt INTEGER NOT NULL)")
        legacySql.execSQL("CREATE TABLE local_models (id TEXT NOT NULL PRIMARY KEY, kind TEXT NOT NULL, name TEXT NOT NULL, family TEXT NOT NULL, quantization TEXT NOT NULL, sizeBytes INTEGER NOT NULL, expectedSha256 TEXT NOT NULL, downloadUrl TEXT NOT NULL, localFilePath TEXT, status TEXT NOT NULL, downloadedBytes INTEGER NOT NULL, minRamGb INTEGER NOT NULL, description TEXT NOT NULL, isRecommended INTEGER NOT NULL, checksumVerified INTEGER NOT NULL, errorMessage TEXT)")
        legacySql.execSQL("CREATE TABLE summary_templates (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, description TEXT NOT NULL, markdownSections TEXT NOT NULL, isBuiltIn INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
        legacySql.execSQL("CREATE TABLE meeting_summaries (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, meetingId INTEGER NOT NULL, templateId TEXT NOT NULL, templateTitle TEXT NOT NULL, markdownContent TEXT NOT NULL, modelUsed TEXT NOT NULL, updatedAt INTEGER NOT NULL, FOREIGN KEY(meetingId) REFERENCES meetings(id) ON DELETE CASCADE)")
        legacySql.execSQL("CREATE UNIQUE INDEX index_meeting_summaries_meetingId ON meeting_summaries(meetingId)")
        legacySql.execSQL("PRAGMA user_version = 2")
        legacySql.close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5
            )
            .allowMainThreadQueries()
            .build()
        try {
            val preserved = migrated.meetingDao().getMeetingById(7L)
            assertNotNull(preserved)
            assertEquals("Preserved Sync", preserved?.title)

            val cursor = migrated.openHelper.readableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type='table' AND name IN ('job_descriptions','jd_requirements','requirement_diffs')"
            )
            assertFalse(cursor.moveToFirst())
            cursor.close()

            // Verify MIGRATION_3_4 allows multiple summaries for distinct templates on the same meeting
            val repo = RecruitTapeRepository(migrated)
            repo.saveSummary(
                MeetingSummaryEntity(
                    meetingId = 7L,
                    templateId = SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID,
                    templateTitle = "No Template",
                    markdownContent = "## Overview\n- Smart",
                    modelUsed = "test"
                )
            )
            repo.saveSummary(
                MeetingSummaryEntity(
                    meetingId = 7L,
                    templateId = "tpl_interview",
                    templateTitle = "Interview",
                    markdownContent = "## Q&A\n- Good",
                    modelUsed = "test"
                )
            )
            assertEquals(2, repo.observeSummariesForMeeting(7L).first().size)
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `multi-summary replaces same template cleanly and honors replaceExistingForMeeting`() = runTest {
        val meetingId = repository.saveCompletedRecording(
            meeting = MeetingEntity(
                title = "Product Review",
                durationMs = 8_000L,
                archiveFilePath = "/tmp/pr.m4a",
                pcm16kFilePath = "/tmp/pr_16k.wav"
            ),
            vadSegments = emptyList()
        )

        repository.saveSummary(
            MeetingSummaryEntity(
                meetingId = meetingId,
                templateId = "tpl_a",
                templateTitle = "Template A",
                markdownContent = "First A",
                modelUsed = "local"
            )
        )
        repository.saveSummary(
            MeetingSummaryEntity(
                meetingId = meetingId,
                templateId = "tpl_b",
                templateTitle = "Template B",
                markdownContent = "First B",
                modelUsed = "local"
            )
        )
        assertEquals(2, repository.observeSummariesForMeeting(meetingId).first().size)

        // Same template replaces matching version only
        val existingB = requireNotNull(repository.getSummaryForMeetingAndTemplate(meetingId, "tpl_b"))
        repository.saveSummary(
            existingB.copy(markdownContent = "Updated B", updatedAt = existingB.updatedAt + 100L),
            replaceExistingForMeeting = false
        )
        val afterSame = repository.observeSummariesForMeeting(meetingId).first()
        assertEquals(2, afterSame.size)
        assertEquals("Updated B", afterSame.first { it.templateId == "tpl_b" }.markdownContent)

        // Discarding previous deletes all prior summaries for the meeting
        repository.saveSummary(
            MeetingSummaryEntity(
                meetingId = meetingId,
                templateId = "tpl_c",
                templateTitle = "Template C",
                markdownContent = "Only C",
                modelUsed = "cloud"
            ),
            replaceExistingForMeeting = true
        )
        val afterDiscard = repository.observeSummariesForMeeting(meetingId).first()
        assertEquals(1, afterDiscard.size)
        assertEquals("tpl_c", afterDiscard.first().templateId)
    }

    @Test
    fun `deleting built-in template skips re-seeding across app restart when dismissed`() = runTest {
        repository.ensureSummaryTemplatesSeeded()
        val initialTemplates = repository.summaryTemplates.first()
        val builtInTarget = initialTemplates.first { it.isBuiltIn }

        repository.deleteTemplate(builtInTarget.id)
        val afterDelete = repository.summaryTemplates.first()
        assertTrue(afterDelete.none { it.id == builtInTarget.id })

        // Re-running startup seeding with dismissed ID preserves the user's deletion
        repository.ensureSummaryTemplatesSeeded(dismissedBuiltInIds = setOf(builtInTarget.id))
        val afterRestart = repository.summaryTemplates.first()
        assertTrue(afterRestart.none { it.id == builtInTarget.id })
        assertEquals(initialTemplates.size - 1, afterRestart.size)
    }

    @Test
    fun `fts4 search matches transcript prefixes and handles punctuation safely`() = runTest {
        val meetingId = repository.saveCompletedRecording(
            meeting = MeetingEntity(
                title = "Backend Architecture",
                durationMs = 8_000L,
                archiveFilePath = "/tmp/arch.m4a",
                pcm16kFilePath = ""
            ),
            vadSegments = emptyList()
        )
        repository.saveTranscriptAndSpeakers(
            meetingId = meetingId,
            speakers = emptyList(),
            segments = listOf(
                TranscriptSegmentEntity(
                    meetingId = meetingId,
                    speakerKey = "",
                    startMs = 0L,
                    endMs = 4_000L,
                    text = "We need Kotlin Coroutines and C++ expertise for Q3/2026."
                )
            )
        )

        val prefixHits = repository.searchMeetings("kotl").first()
        assertEquals(listOf(meetingId), prefixHits.map { it.id })

        val operatorSafeHits = repository.searchMeetings("C++ (Q3/2026) OR -:").first()
        assertEquals(listOf(meetingId), operatorSafeHits.map { it.id })

        val punctuationOnlyHits = repository.searchMeetings("+++").first()
        assertTrue(punctuationOnlyHits.isEmpty())
    }
}
