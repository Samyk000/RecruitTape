package com.example.domain.usecases

import com.example.data.MeetingSummaryEntity
import com.example.engine.MeetingSummaryEngine
import com.example.engine.SummaryProgressUpdate

class GenerateSummaryUseCase(
    private val summaryEngine: MeetingSummaryEngine
) {
    suspend operator fun invoke(
        meetingId: Long,
        templateId: String?,
        replaceExistingSummaries: Boolean = false,
        onProgress: (SummaryProgressUpdate) -> Unit = {}
    ): Result<MeetingSummaryEntity> = summaryEngine.generateSummary(
        meetingId = meetingId,
        templateId = templateId,
        replaceExistingSummaries = replaceExistingSummaries,
        onProgress = onProgress
    )

    fun cancelActive() {
        summaryEngine.cancelActiveGeneration()
    }
}
