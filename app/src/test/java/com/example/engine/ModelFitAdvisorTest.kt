package com.example.engine

import com.example.data.AppSettings
import com.example.data.InferenceEngineMode
import com.example.data.LocalModelEntity
import com.example.data.ModelKind
import com.example.data.ModelStatus
import com.example.data.TranscriptSegmentEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelFitAdvisorTest {

    private val gemma2B = LocalModelEntity(
        id = "gemma-2-2b-q4",
        kind = ModelKind.LLM_GGUF,
        name = "Gemma 2 2B Instruct",
        family = "llama.cpp",
        quantization = "Q4_K_M · 2B",
        sizeBytes = 1_708_000_000L,
        downloadUrl = "https://example.com/gemma.gguf",
        status = ModelStatus.READY
    )

    private val qwen4B = LocalModelEntity(
        id = "qwen3.5-4b-q4",
        kind = ModelKind.LLM_GGUF,
        name = "Qwen 3.5 4B",
        family = "llama.cpp",
        quantization = "Q4_K_M · 4B",
        sizeBytes = 2_740_000_000L,
        downloadUrl = "https://example.com/qwen4b.gguf",
        status = ModelStatus.READY
    )

    private fun segmentWithWords(words: Int): List<TranscriptSegmentEntity> {
        val text = (1..words).joinToString(" ") { "word$it" }
        return listOf(TranscriptSegmentEntity(meetingId = 1L, speakerKey = "", startMs = 0L, endMs = 60_000L, text = text))
    }

    @Test
    fun `returns null when transcript is empty`() {
        val res = ModelFitAdvisor.evaluate(60_000L, emptyList(), AppSettings(), listOf(gemma2B))
        assertNull(res)
    }

    @Test
    fun `short transcript with 2B model is optimal`() {
        val res = ModelFitAdvisor.evaluate(
            durationMs = 3 * 60_000L,
            transcript = segmentWithWords(250),
            settings = AppSettings(llmMode = InferenceEngineMode.LOCAL_ON_DEVICE, selectedLocalLlmModelId = gemma2B.id),
            allModels = listOf(gemma2B)
        )
        assertNotNull(res)
        assertEquals(ModelFitTier.OPTIMAL, res!!.tier)
    }

    @Test
    fun `long transcript with 2B model strongly recommends 4B upgrade when installed`() {
        val res = ModelFitAdvisor.evaluate(
            durationMs = 35 * 60_000L,
            transcript = segmentWithWords(5000),
            settings = AppSettings(llmMode = InferenceEngineMode.LOCAL_ON_DEVICE, selectedLocalLlmModelId = gemma2B.id),
            allModels = listOf(gemma2B, qwen4B)
        )
        assertNotNull(res)
        assertEquals(ModelFitTier.STRONGLY_RECOMMEND_UPGRADE, res!!.tier)
        assertEquals(qwen4B.id, res.targetLocalModelId)
    }

    @Test
    fun `cloud BYO without key prompts upgrade or local fallback`() {
        val res = ModelFitAdvisor.evaluate(
            durationMs = 5 * 60_000L,
            transcript = segmentWithWords(300),
            settings = AppSettings(llmMode = InferenceEngineMode.BYO_ENDPOINT, byoBaseUrl = "https://openrouter.ai/api/v1"),
            allModels = listOf(qwen4B)
        )
        assertNotNull(res)
        assertEquals(ModelFitTier.STRONGLY_RECOMMEND_UPGRADE, res!!.tier)
        assertTrue(res.badgeLabel.contains("KEY"))
        assertEquals(qwen4B.id, res.targetLocalModelId)
    }

    @Test
    fun `shortCloudModelName condenses long provider model ids concisely`() {
        assertEquals("Qwen3.5", ModelFitAdvisor.shortCloudModelName("qwen/qwen3.5-27b"))
        assertEquals("Gemma 2", ModelFitAdvisor.shortCloudModelName("google/gemma-2-2b-it:free"))
        assertEquals("GPT-4o Mini", ModelFitAdvisor.shortCloudModelName("openai/gpt-4o-mini"))
        assertEquals("Gemini 2.5 Flash", ModelFitAdvisor.shortCloudModelName("google/gemini-2.5-flash"))

        val cloudFit = ModelFitAdvisor.evaluate(
            durationMs = 4 * 60_000L,
            transcript = segmentWithWords(450),
            settings = AppSettings(
                llmMode = InferenceEngineMode.BYO_ENDPOINT,
                hasByoApiKey = true,
                byoModelId = "qwen/qwen3.5-27b"
            ),
            allModels = emptyList()
        )
        assertNotNull(cloudFit)
        assertEquals("GOOD FIT · CLOUD", cloudFit!!.badgeLabel)
        assertTrue(cloudFit.detailMessage.length < 40)
        assertTrue(!cloudFit.detailMessage.contains("qwen/"))
    }

    @Test
    fun `compactCatalogTitle and subtitle format voice, llm, and custom models concisely`() {
        val parakeet = LocalModelEntity(
            id = "parakeet-tdt-0.6b-v3-int8",
            kind = ModelKind.PARAKEET_ONNX,
            name = "Parakeet TDT 0.6B",
            family = "NVIDIA Parakeet ONNX",
            quantization = "INT8",
            sizeBytes = 487_211_443L,
            downloadUrl = "https://example.com/parakeet.tar.bz2",
            minRamGb = 4
        )
        assertEquals("NVIDIA Parakeet ONNX (464.6 MB)", ModelFitAdvisor.compactCatalogTitle(parakeet))
        assertTrue(ModelFitAdvisor.compactCatalogSubtitle(parakeet).contains("≥4 GB RAM"))

        assertEquals("Qwen 3.5 4B (2.55 GB)", ModelFitAdvisor.compactCatalogTitle(qwen4B))
        assertTrue(ModelFitAdvisor.compactCatalogSubtitle(qwen4B).contains("~40 min"))

        val custom = LocalModelEntity(
            id = "custom_phi",
            kind = ModelKind.LLM_GGUF,
            name = "Phi-4 Mini Instruct",
            family = "Custom GGUF",
            quantization = "Q4",
            sizeBytes = 1_073_741_824L,
            downloadUrl = "file:///custom.gguf",
            description = "Compact model (~1.00 GB) imported locally.",
            minRamGb = 6
        )
        assertEquals("Phi-4 Mini (1.00 GB)", ModelFitAdvisor.compactCatalogTitle(custom))
        assertEquals("Compact model imported locally.", ModelFitAdvisor.compactCatalogSubtitle(custom))
    }
}
