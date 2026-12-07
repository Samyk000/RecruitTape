package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MeetingEntity::class,
        VadSegmentEntity::class,
        SpeakerEntity::class,
        TranscriptSegmentEntity::class,
        TranscriptFtsEntity::class,
        LocalModelEntity::class,
        SummaryTemplateEntity::class,
        MeetingSummaryEntity::class
    ],
    version = 5,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun meetingDao(): MeetingDao
    abstract fun vadSegmentDao(): VadSegmentDao
    abstract fun speakerDao(): SpeakerDao
    abstract fun transcriptDao(): TranscriptDao
    abstract fun localModelDao(): LocalModelDao
    abstract fun summaryTemplateDao(): SummaryTemplateDao
    abstract fun meetingSummaryDao(): MeetingSummaryDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `summary_templates` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `markdownSections` TEXT NOT NULL,
                        `isBuiltIn` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `meeting_summaries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `meetingId` INTEGER NOT NULL,
                        `templateId` TEXT NOT NULL,
                        `templateTitle` TEXT NOT NULL,
                        `markdownContent` TEXT NOT NULL,
                        `modelUsed` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`meetingId`) REFERENCES `meetings`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_meeting_summaries_meetingId` ON `meeting_summaries` (`meetingId`)"
                )
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `requirement_diffs`")
                db.execSQL("DROP TABLE IF EXISTS `jd_requirements`")
                db.execSQL("DROP TABLE IF EXISTS `job_descriptions`")
            }
        }

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS `index_meeting_summaries_meetingId`")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_meeting_summaries_meetingId_templateId` ON `meeting_summaries` (`meetingId`, `templateId`)"
                )
            }
        }

        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS `transcript_fts` USING FTS4(`text` TEXT NOT NULL, content=`transcript_segments`)"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_transcript_fts_BEFORE_UPDATE BEFORE UPDATE ON `transcript_segments` BEGIN DELETE FROM `transcript_fts` WHERE `docid`=OLD.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_transcript_fts_BEFORE_DELETE BEFORE DELETE ON `transcript_segments` BEGIN DELETE FROM `transcript_fts` WHERE `docid`=OLD.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_transcript_fts_AFTER_UPDATE AFTER UPDATE ON `transcript_segments` BEGIN INSERT INTO `transcript_fts`(`docid`, `text`) VALUES (NEW.`rowid`, NEW.`text`); END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_transcript_fts_AFTER_INSERT AFTER INSERT ON `transcript_segments` BEGIN INSERT INTO `transcript_fts`(`docid`, `text`) VALUES (NEW.`rowid`, NEW.`text`); END"
                )
                db.execSQL("INSERT INTO `transcript_fts`(`transcript_fts`) VALUES ('rebuild')")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "recruittape.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { instance = it }
            }
        }
    }
}

object SummaryTemplateSeeder {
    const val AUTO_SMART_TEMPLATE_ID = "auto_smart"
    const val AUTO_SMART_TITLE = "No Template"
    const val DEFAULT_TEMPLATE_ID = AUTO_SMART_TEMPLATE_ID

    fun builtInTemplates(): List<SummaryTemplateEntity> = listOf(
        SummaryTemplateEntity(
            id = "tpl_hiring_intake_qa",
            title = "Hiring Intake & Q&A Brief",
            description = "Captures role details, questions asked by the team, and exact clarifications from the hiring manager so you can update your JD manually.",
            markdownSections = """
## Meeting Overview
Summarize the main purpose of this call and the role or topic discussed in 2–3 clear sentences.

## Role Details & Manager Clarifications
- Bullet every concrete detail, scope change, team context, level, location, or compensation/timeline detail clarified during the conversation.
- Preserve exact tools, skills, years of experience, or constraints mentioned.

## Questions Asked & Answers Given
- Format each exchange clearly as **Q:** [question or follow-up asked] → **A:** [answer or clarification given, noting the speaker when clear].

## Must-Haves vs. Nice-to-Haves Mentioned
- List skills, experience, or traits explicitly called essential vs. optional/bonus.
- Note anything explicitly ruled out or deprioritized.
            """.trimIndent(),
            isBuiltIn = true,
            updatedAt = 4L
        ),
        SummaryTemplateEntity(
            id = "tpl_standard_notes",
            title = "Standard Meeting Notes",
            description = "Clean, Meetily-style general meeting minutes with executive overview, topics discussed, decisions, and action items.",
            markdownSections = """
## Executive Summary
A concise 2–3 sentence overview of the conversation and main outcome.

## Key Discussion Topics
- Group the conversation into clear topic-by-topic takeaways with concrete details.

## Decisions Made
- Bullet every agreement, priority shift, or conclusion reached during the meeting.

## Action Items & Owners
- List each next step, who owns it (if mentioned), and any timeline discussed.

## Open Questions
- List unresolved questions or items parked for a follow-up call.
            """.trimIndent(),
            isBuiltIn = true,
            updatedAt = 2L
        ),
        SummaryTemplateEntity(
            id = "tpl_qa_clarifications",
            title = "Q&A & Clarifications Only",
            description = "Focused strictly on every question, follow-up, and direct answer given during the meeting—ideal for quick JD updates.",
            markdownSections = """
## Call Context
One short sentence describing what this meeting was about.

## Questions & Exact Answers
- Capture every question and follow-up raised by anyone in the room, paired with the exact clarification or answer provided.

## Changes & Updates Mentioned
- List anything the speakers explicitly said should be added, updated, or removed.

## Unresolved Items
- Questions that did not receive a final answer yet.
            """.trimIndent(),
            isBuiltIn = true,
            updatedAt = 1L
        )
    )
}

object ModelCatalogSeeder {
    val obsoleteIds: List<String> = listOf(
        "parakeet-tdt-ctc-110m-int8",
        "whisper-tiny",
        "qwen2.5-1.5b-q4"
    )

    fun defaultCatalog(): List<LocalModelEntity> = listOf(
        // Voice Models (4 curated high-accuracy engines)
        LocalModelEntity(
            id = "parakeet-tdt-0.6b-v3-int8",
            kind = ModelKind.PARAKEET_ONNX,
            name = "Parakeet TDT 0.6B",
            family = "NVIDIA Parakeet ONNX",
            quantization = "INT8",
            sizeBytes = 487_211_443L,
            expectedSha256 = "1495e91b59d7fc53ddca91f3431758ec99f8fa253fdb0e1e851be0f72b14b0f9",
            downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8.tar.bz2",
            minRamGb = 4,
            description = "Fast, high-accuracy on-device speech recognition (~465 MB download) with automatic punctuation.",
            isRecommended = true
        ),
        LocalModelEntity(
            id = "whisper-base",
            kind = ModelKind.WHISPER_GGML,
            name = "Whisper Base",
            family = "whisper.cpp",
            quantization = "GGML F16",
            sizeBytes = 147_951_465L,
            expectedSha256 = "60ed5bc3dd14eea856493d334349b405782ddcaf0028d4b5df4088345fba2efe",
            downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.bin",
            minRamGb = 4,
            description = "Balanced offline transcription (~141 MB). Fast turnaround with solid intake clarity.",
            isRecommended = false
        ),
        LocalModelEntity(
            id = "whisper-small",
            kind = ModelKind.WHISPER_GGML,
            name = "Whisper Small",
            family = "whisper.cpp",
            quantization = "GGML F16",
            sizeBytes = 487_601_967L,
            expectedSha256 = "1be3a9b2063867b937e64e2ec7483364a79917e157fa98c5d94b5c1fffea987b",
            downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small.bin",
            minRamGb = 6,
            description = "High-accuracy offline transcription (~465 MB). Strong technical jargon & accent fidelity.",
            isRecommended = false
        ),
        LocalModelEntity(
            id = "whisper-medium",
            kind = ModelKind.WHISPER_GGML,
            name = "Whisper Medium",
            family = "whisper.cpp",
            quantization = "GGML F16",
            sizeBytes = 1_533_763_059L,
            expectedSha256 = "6c14d5adee5f86394037b4e4e8b59f1673b6cee10e3cf0b11bbdbee79c156208",
            downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-medium.bin",
            minRamGb = 8,
            description = "Maximum local speech fidelity (~1.43 GB). Best suited for 8–12 GB RAM devices.",
            isRecommended = false
        ),
        // Language Models (4 curated 2B–4B GGUF engines)
        LocalModelEntity(
            id = "gemma-2-2b-q4",
            kind = ModelKind.LLM_GGUF,
            name = "Gemma 2 2B Instruct",
            family = "llama.cpp",
            quantization = "Q4_K_M · 2B",
            sizeBytes = 1_708_582_752L,
            expectedSha256 = "e0aee85060f168f0f2d8473d7ea41ce2f3230c1bc1374847505ea599288a7787",
            downloadUrl = "https://huggingface.co/bartowski/gemma-2-2b-it-GGUF/resolve/main/gemma-2-2b-it-Q4_K_M.gguf",
            minRamGb = 6,
            description = "Compact 2B parameter local model (~1.59 GB). Crisp summarization and reasoning.",
            isRecommended = false
        ),
        LocalModelEntity(
            id = "llama-3.2-3b-q4",
            kind = ModelKind.LLM_GGUF,
            name = "Llama 3.2 3B Instruct",
            family = "llama.cpp",
            quantization = "Q4_K_M · 3B",
            sizeBytes = 2_019_373_920L,
            expectedSha256 = "c55a83bfb6396799337853ca69918a0b9bbb2917621078c34570bc17d20fd7a1",
            downloadUrl = "https://huggingface.co/hugging-quants/Llama-3.2-3B-Instruct-Q4_K_M-GGUF/resolve/main/llama-3.2-3b-instruct-q4_k_m.gguf",
            minRamGb = 8,
            description = "Meta 3B instruct model (~1.88 GB). Strong conversational nuance on hiring calls.",
            isRecommended = false
        ),
        LocalModelEntity(
            id = "qwen2.5-3b-q4",
            kind = ModelKind.LLM_GGUF,
            name = "Qwen 2.5 3B Instruct",
            family = "llama.cpp",
            quantization = "Q4_K_M · 3B",
            sizeBytes = 2_104_932_768L,
            expectedSha256 = "626b4a6678b86442240e33df819e00132d3ba7dddfe1cdc4fbb18e0a9615c62d",
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-3B-Instruct-GGUF/resolve/main/qwen2.5-3b-instruct-q4_k_m.gguf",
            minRamGb = 8,
            description = "Recommended 3B analyst (~1.96 GB). Reliable structured extraction and meeting notes.",
            isRecommended = true
        ),
        LocalModelEntity(
            id = "qwen3.5-4b-q4",
            kind = ModelKind.LLM_GGUF,
            name = "Qwen 3.5 4B",
            family = "llama.cpp",
            quantization = "Q4_K_M · 4B",
            sizeBytes = 2_740_937_888L,
            expectedSha256 = "00fe7986ff5f6b463e62455821146049db6f9313603938a70800d1fb69ef11a4",
            downloadUrl = "https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/resolve/main/Qwen3.5-4B-Q4_K_M.gguf",
            minRamGb = 8,
            description = "Flagship 4B local reasoning model (~2.55 GB). Deepest long-meeting comprehension.",
            isRecommended = false
        )
    )
}
