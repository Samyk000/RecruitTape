package com.example.data

import androidx.room.withTransaction
import com.example.domain.MeetingArchiveRepository
import com.example.domain.ModelCatalogRepository
import com.example.domain.TemplateRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

class RecruitTapeRepository(
    private val db: AppDatabase
) : MeetingArchiveRepository, ModelCatalogRepository, TemplateRepository {
    override val meetings: Flow<List<MeetingEntity>> = db.meetingDao().observeAllMeetings()
    override val localModels: Flow<List<LocalModelEntity>> = db.localModelDao().observeAllModels()
    override val summaryTemplates: Flow<List<SummaryTemplateEntity>> = db.summaryTemplateDao().observeAllTemplates()
    override val summarizedMeetingIds: Flow<Set<Long>> =
        db.meetingSummaryDao().observeSummarizedMeetingIds().map { it.toSet() }

    override fun searchMeetings(query: String): Flow<List<MeetingEntity>> {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return meetings
        val ftsQuery = buildSafeFtsPrefixQuery(cleaned)
        return if (ftsQuery.isEmpty()) {
            db.meetingDao().searchMeetingsLike(cleaned)
        } else {
            db.meetingDao().searchMeetingsFts(cleaned, ftsQuery)
        }
    }

    private fun buildSafeFtsPrefixQuery(raw: String): String {
        val reservedFtsOperators = setOf("AND", "OR", "NOT", "NEAR")
        return raw.split(Regex("[^\\p{L}\\p{Nd}_]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() && it !in reservedFtsOperators }
            .joinToString(" ") { token -> "$token*" }
    }

    suspend fun ensureSummaryTemplatesSeeded(dismissedBuiltInIds: Set<String> = emptySet()) {
        db.withTransaction {
            val builtIns = SummaryTemplateSeeder.builtInTemplates()
                .filterNot { it.id in dismissedBuiltInIds }
            if (builtIns.isEmpty()) return@withTransaction
            db.summaryTemplateDao().insertAllIfMissing(builtIns)
            builtIns.forEach { tpl ->
                db.summaryTemplateDao().refreshBuiltInIfOutdated(
                    id = tpl.id,
                    title = tpl.title,
                    description = tpl.description,
                    markdownSections = tpl.markdownSections,
                    updatedAt = tpl.updatedAt
                )
            }
        }
    }

    suspend fun ensureModelCatalogSeeded() {
        db.withTransaction {
            val catalog = ModelCatalogSeeder.defaultCatalog()
            db.localModelDao().deleteModelsByIds(ModelCatalogSeeder.obsoleteIds)
            db.localModelDao().insertAllIfMissing(catalog)
            catalog.forEach { m ->
                db.localModelDao().updateCatalogMetadata(
                    id = m.id,
                    name = m.name,
                    family = m.family,
                    quantization = m.quantization,
                    sizeBytes = m.sizeBytes,
                    expectedSha256 = m.expectedSha256,
                    description = m.description,
                    isRecommended = m.isRecommended,
                    downloadUrl = m.downloadUrl
                )
            }
        }
    }

    override fun observeMeeting(id: Long): Flow<MeetingEntity?> = db.meetingDao().observeMeeting(id)
    override fun observeVadSegments(meetingId: Long): Flow<List<VadSegmentEntity>> =
        db.vadSegmentDao().observeSegments(meetingId)

    override fun observeSpeakers(meetingId: Long): Flow<List<SpeakerEntity>> =
        db.speakerDao().observeSpeakers(meetingId)

    override fun observeTranscript(meetingId: Long): Flow<List<TranscriptSegmentEntity>> =
        db.transcriptDao().observeTranscript(meetingId)

    override suspend fun getMeetingById(id: Long): MeetingEntity? = db.meetingDao().getMeetingById(id)
    suspend fun getVadSegments(meetingId: Long): List<VadSegmentEntity> =
        db.vadSegmentDao().getSegmentsForMeeting(meetingId)

    suspend fun getSpeakers(meetingId: Long): List<SpeakerEntity> =
        db.speakerDao().getSpeakersForMeeting(meetingId)

    suspend fun getTranscript(meetingId: Long): List<TranscriptSegmentEntity> =
        db.transcriptDao().getTranscriptForMeeting(meetingId)

    suspend fun saveCompletedRecording(
        meeting: MeetingEntity,
        vadSegments: List<VadSegmentEntity>
    ): Long {
        return db.withTransaction {
            val meetingId = db.meetingDao().insertMeeting(meeting)
            if (vadSegments.isNotEmpty()) {
                db.vadSegmentDao().insertAll(vadSegments.map { it.copy(meetingId = meetingId) })
            }
            meetingId
        }
    }

    suspend fun saveTranscriptAndSpeakers(
        meetingId: Long,
        speakers: List<SpeakerEntity>,
        segments: List<TranscriptSegmentEntity>
    ) {
        db.withTransaction {
            db.speakerDao().deleteForMeeting(meetingId)
            db.transcriptDao().deleteForMeeting(meetingId)
            db.speakerDao().insertAll(speakers.map { it.copy(meetingId = meetingId) })
            db.transcriptDao().insertAll(segments.map { it.copy(meetingId = meetingId) })
            db.meetingDao().updateProcessingState(
                meetingId = meetingId,
                state = MeetingProcessingState.READY,
                message = "Transcript ready (${segments.size} segments)",
                error = null
            )
        }
    }

    suspend fun updateMeetingProcessingState(
        meetingId: Long,
        state: String,
        message: String? = null,
        error: String? = null
    ) {
        db.meetingDao().updateProcessingState(meetingId, state, message, error)
    }

    override suspend fun renameMeeting(meetingId: Long, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isNotEmpty()) {
            db.meetingDao().renameMeeting(meetingId, cleaned)
        }
    }

    suspend fun clearPcm16kFilePath(meetingId: Long) {
        db.meetingDao().updatePcm16kFilePath(meetingId, "")
    }

    override suspend fun renameSpeaker(
        meetingId: Long,
        speakerKey: String,
        displayName: String,
        roleTag: String
    ) {
        val cleaned = displayName.trim()
        if (cleaned.isNotEmpty()) {
            db.speakerDao().renameSpeaker(meetingId, speakerKey, cleaned, roleTag.trim())
        }
    }

    override suspend fun reassignSegmentSpeaker(segmentId: Long, newSpeakerKey: String) {
        db.transcriptDao().reassignSegmentSpeaker(segmentId, newSpeakerKey)
    }

    override suspend fun addManualSpeakerAndAssign(
        meetingId: Long,
        segmentId: Long,
        displayName: String,
        roleTag: String
    ) {
        val cleaned = displayName.trim()
        if (cleaned.isEmpty()) return
        db.withTransaction {
            val existing = db.speakerDao().getSpeakersForMeeting(meetingId)
            val matched = existing.firstOrNull { it.displayName.equals(cleaned, ignoreCase = true) }
            val speakerKey = if (matched != null) {
                if (roleTag.isNotBlank() && matched.roleTag.isBlank()) {
                    db.speakerDao().renameSpeaker(meetingId, matched.speakerKey, matched.displayName, roleTag.trim())
                }
                matched.speakerKey
            } else {
                val nextIndex = existing.size
                val key = "manual_${System.currentTimeMillis()}_${nextIndex + 1}"
                db.speakerDao().insert(
                    SpeakerEntity(
                        meetingId = meetingId,
                        speakerKey = key,
                        displayName = cleaned,
                        roleTag = roleTag.trim(),
                        colorIndex = nextIndex
                    )
                )
                key
            }
            db.transcriptDao().reassignSegmentSpeaker(segmentId, speakerKey)
        }
    }

    override suspend fun clearSegmentSpeaker(meetingId: Long, segmentId: Long) {
        db.withTransaction {
            db.transcriptDao().reassignSegmentSpeaker(segmentId, "")
            db.speakerDao().deleteUnusedForMeeting(meetingId)
        }
    }

    override suspend fun updateTranscriptSegmentText(segmentId: Long, newText: String) {
        db.transcriptDao().updateSegmentText(segmentId, newText.trim())
    }

    override suspend fun deleteMeetingWithFiles(meetingId: Long) {
        val existing = db.meetingDao().getMeetingById(meetingId)
        db.meetingDao().deleteMeeting(meetingId)
        existing?.let {
            runCatching { File(it.archiveFilePath).delete() }
            if (it.pcm16kFilePath != it.archiveFilePath) {
                runCatching { File(it.pcm16kFilePath).delete() }
            }
        }
    }

    // Model DAO delegates
    suspend fun getModelById(id: String): LocalModelEntity? = db.localModelDao().getById(id)
    suspend fun getLoadedModel(kind: String): LocalModelEntity? = db.localModelDao().getLoadedModel(kind)
    suspend fun getLoadedOrReadyModel(kind: String): LocalModelEntity? =
        db.localModelDao().getLoadedModel(kind) ?: db.localModelDao().getFirstReadyModel(kind)

    suspend fun resolveLocalVoiceModel(selectedId: String): LocalModelEntity? {
        if (selectedId.isNotBlank()) {
            val chosen = db.localModelDao().getById(selectedId)
            if (chosen != null &&
                (chosen.kind == ModelKind.PARAKEET_ONNX || chosen.kind == ModelKind.WHISPER_GGML) &&
                (chosen.status == ModelStatus.READY || chosen.status == ModelStatus.LOADED)
            ) {
                return chosen
            }
        }
        return db.localModelDao().getBestReadyVoiceModel()
    }

    suspend fun resolveLocalLlmModel(selectedId: String): LocalModelEntity? {
        if (selectedId.isNotBlank()) {
            val chosen = db.localModelDao().getById(selectedId)
            if (chosen != null &&
                chosen.kind == ModelKind.LLM_GGUF &&
                (chosen.status == ModelStatus.READY || chosen.status == ModelStatus.LOADED)
            ) {
                return chosen
            }
        }
        return getLoadedOrReadyModel(ModelKind.LLM_GGUF)
    }

    suspend fun upsertModel(model: LocalModelEntity) = db.localModelDao().upsert(model)
    suspend fun updateModelProgress(id: String, status: String, bytes: Long, error: String? = null) =
        db.localModelDao().updateDownloadProgress(id, status, bytes, error)

    suspend fun markModelComplete(
        id: String,
        status: String,
        filePath: String?,
        bytes: Long,
        verified: Boolean,
        error: String? = null
    ) = db.localModelDao().markDownloadComplete(id, status, filePath, bytes, verified, error)

    suspend fun markModelLoaded(model: LocalModelEntity) {
        db.withTransaction {
            if (model.kind == ModelKind.PARAKEET_ONNX || model.kind == ModelKind.WHISPER_GGML) {
                db.localModelDao().unloadAllVoiceModels()
            } else {
                db.localModelDao().unloadAllOfKind(model.kind)
            }
            db.localModelDao().updateStatus(model.id, ModelStatus.LOADED)
        }
    }

    suspend fun unloadModelsOfKind(kind: String) {
        if (kind == ModelKind.PARAKEET_ONNX || kind == ModelKind.WHISPER_GGML) {
            db.localModelDao().unloadAllVoiceModels()
        } else {
            db.localModelDao().unloadAllOfKind(kind)
        }
    }

    suspend fun deleteCustomModelRecord(id: String) {
        db.localModelDao().deleteCustomModel(id)
    }

    // Summary & Template delegates
    override fun observeSummaryForMeeting(meetingId: Long): Flow<MeetingSummaryEntity?> =
        db.meetingSummaryDao().observeSummaryForMeeting(meetingId)

    override fun observeSummariesForMeeting(meetingId: Long): Flow<List<MeetingSummaryEntity>> =
        db.meetingSummaryDao().observeSummariesForMeeting(meetingId)

    suspend fun getSummaryForMeeting(meetingId: Long): MeetingSummaryEntity? =
        db.meetingSummaryDao().getSummaryForMeeting(meetingId)

    suspend fun getSummaryForMeetingAndTemplate(meetingId: Long, templateId: String): MeetingSummaryEntity? =
        db.meetingSummaryDao().getSummaryForMeetingAndTemplate(meetingId, templateId)

    suspend fun saveSummary(summary: MeetingSummaryEntity, replaceExistingForMeeting: Boolean = false) {
        db.withTransaction {
            if (replaceExistingForMeeting) {
                db.meetingSummaryDao().deleteForMeeting(summary.meetingId)
                db.meetingSummaryDao().upsertSummary(summary.copy(id = 0L))
            } else {
                db.meetingSummaryDao().upsertSummary(summary)
            }
        }
    }

    override suspend fun deleteSummaryById(summaryId: Long) =
        db.meetingSummaryDao().deleteSummaryById(summaryId)

    suspend fun getTemplateById(id: String): SummaryTemplateEntity? =
        db.summaryTemplateDao().getById(id)

    override suspend fun saveCustomTemplate(template: SummaryTemplateEntity) =
        db.summaryTemplateDao().upsert(template)

    override suspend fun deleteTemplate(id: String) =
        db.summaryTemplateDao().deleteTemplate(id)
}
