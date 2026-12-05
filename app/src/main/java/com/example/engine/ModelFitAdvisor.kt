package com.example.engine

import androidx.compose.runtime.Immutable
import com.example.audio.formatFileSize
import com.example.data.AppSettings
import com.example.data.InferenceEngineMode
import com.example.data.LocalModelEntity
import com.example.data.ModelKind
import com.example.data.ModelStatus
import com.example.data.TranscriptSegmentEntity
import kotlin.math.roundToInt

enum class ModelFitTier {
    OPTIMAL,
    RECOMMEND_UPGRADE,
    STRONGLY_RECOMMEND_UPGRADE
}

@Immutable
data class ModelFitRecommendation(
    val tier: ModelFitTier,
    val badgeLabel: String,
    val detailMessage: String,
    val actionLabel: String? = null,
    val targetLocalModelId: String? = null,
    val targetLocalModelName: String? = null,
    val switchToCloud: Boolean = false,
    val openLocalModelsSettings: Boolean = false
)

/**
 * Evaluates recording duration and transcribed word count against the active AI summary engine
 * so users know when a small 2B/3B local model may struggle with a long transcript and can switch
 * models in one tap.
 */
object ModelFitAdvisor {

    private enum class TranscriptSize { SHORT, MEDIUM, LONG }
    private enum class LocalSizeTier(val rank: Int, val label: String) {
        SMALL_2B(1, "2B"),
        MEDIUM_3B(2, "3B"),
        LARGE_4B(3, "4B+")
    }

    /**
     * Concise duration-capacity guidance displayed on each Local LLM card in Settings.
     */
    fun capacityHintForLocalLlm(model: LocalModelEntity): String? {
        if (model.kind != ModelKind.LLM_GGUF) return null
        return when (model.id) {
            "gemma-2-2b-q4" -> "Best for short calls (< 10 min) · Small models lose detail on long meetings"
            "llama-3.2-3b-q4", "qwen2.5-3b-q4" -> "Best for short & medium calls (up to ~25 min)"
            "qwen3.5-4b-q4" -> "Best local model for longer meetings (up to ~40 min)"
            else -> when (classifyLocalTier(model)) {
                LocalSizeTier.SMALL_2B -> "Best for short recordings (< 10 min)"
                LocalSizeTier.MEDIUM_3B -> "Best for short & medium calls (up to ~25 min)"
                LocalSizeTier.LARGE_4B -> "Best local model for longer meetings (up to ~40 min)"
            }
        }
    }

    fun evaluate(
        durationMs: Long,
        transcript: List<TranscriptSegmentEntity>,
        settings: AppSettings,
        allModels: List<LocalModelEntity>
    ): ModelFitRecommendation? {
        if (transcript.isEmpty()) return null

        val wordCount = transcript.sumOf { seg ->
            seg.text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
        }
        val durationMin = durationMs / 60_000.0
        val lengthTag = formatLengthTag(durationMs, wordCount)

        val transcriptSize = when {
            durationMin > 25.0 || wordCount > 4_500 -> TranscriptSize.LONG
            durationMin >= 10.0 || wordCount >= 1_800 -> TranscriptSize.MEDIUM
            else -> TranscriptSize.SHORT
        }

        val downloadedLlms = allModels.filter {
            it.kind == ModelKind.LLM_GGUF &&
                (it.status == ModelStatus.READY || it.status == ModelStatus.LOADED)
        }
        val cloudConfigured = settings.hasByoApiKey ||
            settings.byoLlmConfigured ||
            settings.byoBaseUrl.startsWith("http://127.0.0.1") ||
            settings.byoBaseUrl.startsWith("http://localhost") ||
            settings.byoBaseUrl.startsWith("http://10.0.2.2")

        // Cloud BYO handles every duration tier comfortably
        if (settings.llmMode == InferenceEngineMode.BYO_ENDPOINT) {
            return if (cloudConfigured) {
                val cloudShort = shortCloudModelName(settings.byoModelId)
                ModelFitRecommendation(
                    tier = ModelFitTier.OPTIMAL,
                    badgeLabel = "GOOD FIT · CLOUD",
                    detailMessage = "$cloudShort · Ideal for $lengthTag"
                )
            } else {
                ModelFitRecommendation(
                    tier = ModelFitTier.STRONGLY_RECOMMEND_UPGRADE,
                    badgeLabel = "CLOUD KEY NEEDED",
                    detailMessage = "Add Cloud API key in Settings or switch local.",
                    actionLabel = downloadedLlms.maxByOrNull { classifyLocalTier(it).rank }?.let { "Use ${shortModelName(it)}" }
                        ?: "Open Settings",
                    targetLocalModelId = downloadedLlms.maxByOrNull { classifyLocalTier(it).rank }?.id,
                    targetLocalModelName = downloadedLlms.maxByOrNull { classifyLocalTier(it).rank }?.name,
                    openLocalModelsSettings = downloadedLlms.isEmpty()
                )
            }
        }

        // Local On-Device Mode
        val activeLocal = downloadedLlms.firstOrNull { it.id == settings.selectedLocalLlmModelId }
            ?: downloadedLlms.firstOrNull()

        if (activeLocal == null) {
            val recommendedName = when (transcriptSize) {
                TranscriptSize.SHORT -> "Qwen 2.5 3B or Gemma 2 2B"
                TranscriptSize.MEDIUM -> "Qwen 2.5 3B or Qwen 3.5 4B"
                TranscriptSize.LONG -> "Qwen 3.5 4B or Cloud"
            }
            return ModelFitRecommendation(
                tier = ModelFitTier.STRONGLY_RECOMMEND_UPGRADE,
                badgeLabel = "MODEL NEEDED",
                detailMessage = "No local summary model installed. For this $lengthTag transcript, use $recommendedName.",
                actionLabel = if (cloudConfigured) "Use Cloud" else "Get Model",
                switchToCloud = cloudConfigured,
                openLocalModelsSettings = !cloudConfigured
            )
        }

        val activeTier = classifyLocalTier(activeLocal)
        val best4B = downloadedLlms
            .filter { classifyLocalTier(it) == LocalSizeTier.LARGE_4B && it.id != activeLocal.id }
            .firstOrNull()
        val best3B = downloadedLlms
            .filter { classifyLocalTier(it) == LocalSizeTier.MEDIUM_3B && it.id != activeLocal.id }
            .sortedByDescending { it.isRecommended }
            .firstOrNull()

        return when (transcriptSize) {
            TranscriptSize.SHORT -> {
                val shortName = shortModelName(activeLocal)
                ModelFitRecommendation(
                    tier = ModelFitTier.OPTIMAL,
                    badgeLabel = "GOOD FIT · ${shortName.uppercase()}",
                    detailMessage = "$shortName · Ideal for $lengthTag"
                )
            }

            TranscriptSize.MEDIUM -> {
                when (activeTier) {
                    LocalSizeTier.LARGE_4B, LocalSizeTier.MEDIUM_3B -> {
                        val shortName = shortModelName(activeLocal)
                        ModelFitRecommendation(
                            tier = ModelFitTier.OPTIMAL,
                            badgeLabel = "GOOD FIT · ${shortName.uppercase()}",
                            detailMessage = "$shortName · Fits $lengthTag cleanly"
                        )
                    }
                    LocalSizeTier.SMALL_2B -> {
                        val upgradeTarget = best4B ?: best3B
                        when {
                            upgradeTarget != null -> ModelFitRecommendation(
                                tier = ModelFitTier.RECOMMEND_UPGRADE,
                                badgeLabel = "3B–4B ADVISED",
                                detailMessage = "Switch to ${shortModelName(upgradeTarget)} for stronger detail on $lengthTag.",
                                actionLabel = "Use ${shortModelName(upgradeTarget)}",
                                targetLocalModelId = upgradeTarget.id,
                                targetLocalModelName = upgradeTarget.name
                            )
                            cloudConfigured -> ModelFitRecommendation(
                                tier = ModelFitTier.RECOMMEND_UPGRADE,
                                badgeLabel = "CLOUD ADVISED",
                                detailMessage = "Cloud keeps full detail for $lengthTag.",
                                actionLabel = "Use Cloud",
                                switchToCloud = true
                            )
                            else -> ModelFitRecommendation(
                                tier = ModelFitTier.RECOMMEND_UPGRADE,
                                badgeLabel = "3B–4B ADVISED",
                                detailMessage = "3B–4B model advised for $lengthTag.",
                                actionLabel = "Get 3B / 4B",
                                openLocalModelsSettings = true
                            )
                        }
                    }
                }
            }

            TranscriptSize.LONG -> {
                when (activeTier) {
                    LocalSizeTier.LARGE_4B -> {
                        if (durationMin > 40.0 || wordCount > 7_000) {
                            ModelFitRecommendation(
                                tier = if (cloudConfigured) ModelFitTier.RECOMMEND_UPGRADE else ModelFitTier.OPTIMAL,
                                badgeLabel = if (cloudConfigured) "CLOUD RECOMMENDED" else "GOOD FIT · 4B LOCAL",
                                detailMessage = if (cloudConfigured) {
                                    "Cloud handles $lengthTag in one pass."
                                } else {
                                    "${shortModelName(activeLocal)} · Handles $lengthTag in parts"
                                },
                                actionLabel = if (cloudConfigured) "Use Cloud" else null,
                                switchToCloud = cloudConfigured
                            )
                        } else {
                            ModelFitRecommendation(
                                tier = ModelFitTier.OPTIMAL,
                                badgeLabel = "GOOD FIT · 4B LOCAL",
                                detailMessage = "${shortModelName(activeLocal)} · Equipped for $lengthTag"
                            )
                        }
                    }
                    LocalSizeTier.MEDIUM_3B, LocalSizeTier.SMALL_2B -> {
                        when {
                            cloudConfigured -> ModelFitRecommendation(
                                tier = ModelFitTier.STRONGLY_RECOMMEND_UPGRADE,
                                badgeLabel = "LONG CALL · CLOUD",
                                detailMessage = "Switch to Cloud for complete $lengthTag context.",
                                actionLabel = "Use Cloud",
                                switchToCloud = true
                            )
                            best4B != null -> ModelFitRecommendation(
                                tier = ModelFitTier.STRONGLY_RECOMMEND_UPGRADE,
                                badgeLabel = "LONG CALL · 4B",
                                detailMessage = "Switch to ${shortModelName(best4B)} for $lengthTag.",
                                actionLabel = "Use ${shortModelName(best4B)}",
                                targetLocalModelId = best4B.id,
                                targetLocalModelName = best4B.name
                            )
                            activeTier == LocalSizeTier.SMALL_2B && best3B != null -> ModelFitRecommendation(
                                tier = ModelFitTier.STRONGLY_RECOMMEND_UPGRADE,
                                badgeLabel = "LARGER MODEL",
                                detailMessage = "Switch to ${shortModelName(best3B)} for $lengthTag.",
                                actionLabel = "Use ${shortModelName(best3B)}",
                                targetLocalModelId = best3B.id,
                                targetLocalModelName = best3B.name
                            )
                            else -> ModelFitRecommendation(
                                tier = ModelFitTier.STRONGLY_RECOMMEND_UPGRADE,
                                badgeLabel = "4B OR CLOUD",
                                detailMessage = "Get Qwen 4B or Cloud for $lengthTag.",
                                actionLabel = "Get 4B",
                                openLocalModelsSettings = true
                            )
                        }
                    }
                }
            }
        }
    }

    private fun classifyLocalTier(model: LocalModelEntity): LocalSizeTier {
        val idLower = model.id.lowercase()
        val nameLower = model.name.lowercase()
        return when {
            idLower.contains("4b") || idLower.contains("7b") || idLower.contains("8b") ||
                nameLower.contains("4b") || nameLower.contains("7b") || nameLower.contains("8b") ||
                model.sizeBytes >= 2_400_000_000L -> LocalSizeTier.LARGE_4B
            idLower.contains("3b") || nameLower.contains("3b") ||
                model.sizeBytes >= 1_800_000_000L -> LocalSizeTier.MEDIUM_3B
            else -> LocalSizeTier.SMALL_2B
        }
    }

    private fun shortModelName(model: LocalModelEntity): String = when (model.id) {
        "gemma-2-2b-q4" -> "Gemma 2B"
        "llama-3.2-3b-q4" -> "Llama 3B"
        "qwen2.5-3b-q4" -> "Qwen 3B"
        "qwen3.5-4b-q4" -> "Qwen 4B"
        else -> model.name.removeSuffix(" Instruct").trim()
    }

    internal fun shortCloudModelName(rawModelId: String): String {
        val afterSlash = rawModelId.trim().substringAfterLast('/')
        val base = afterSlash.substringBefore(':').trim()
        if (base.isEmpty()) return "Cloud AI"

        val lower = base.lowercase()
        val cleaned = base
            .replace(Regex("(?i)(-(instruct|it|chat|preview|latest|hf|turbo|gguf))+$"), "")
            .replace(Regex("(?i)-(fp16|fp8|q4_k_m|q4_0|int8)$"), "")
        val parts = cleaned.split('-', '_').filter { it.isNotBlank() }
        val compact = when {
            lower.startsWith("gpt-4o") -> if (lower.contains("mini")) "GPT-4o Mini" else "GPT-4o"
            lower.startsWith("gpt-4.1") -> parts.take(3).joinToString(" ").uppercaseFirstWord("GPT")
            lower.startsWith("gpt-") -> parts.take(2).joinToString("-").uppercaseFirstWord("GPT")
            lower.startsWith("gemini-") -> parts.take(3).joinToString(" ") { capToken(it) }
            lower.startsWith("claude-") -> parts.take(2).joinToString(" ") { capToken(it) }
            lower.startsWith("deepseek-") -> parts.take(2).joinToString(" ") { capToken(it) }
            else -> parts
                .filterNot { it.matches(Regex("^\\d+[bBmM]$")) }
                .take(2)
                .joinToString(" ") { capToken(it) }
                .ifBlank { parts.take(2).joinToString(" ") { capToken(it) } }
        }
        return compact.take(22).trim().ifBlank { "Cloud AI" }
    }

    private fun capToken(token: String): String {
        val t = token.trim()
        if (t.isEmpty()) return ""
        return if (t.first().isLetter()) t.replaceFirstChar { it.uppercase() } else t
    }

    private fun String.uppercaseFirstWord(prefix: String): String =
        replaceFirst(Regex("(?i)^${Regex.escape(prefix)}"), prefix)

    fun compactCatalogTitle(model: LocalModelEntity): String {
        val sizeText = formatFileSize(model.sizeBytes)
        val baseTitle = when (model.id) {
            "parakeet-tdt-0.6b-v3-int8" -> "NVIDIA Parakeet ONNX"
            "whisper-base" -> "Whisper Base"
            "whisper-small" -> "Whisper Small"
            "whisper-medium" -> "Whisper Medium"
            "gemma-2-2b-q4" -> "Gemma 2 2B"
            "llama-3.2-3b-q4" -> "Llama 3.2 3B"
            "qwen2.5-3b-q4" -> "Qwen 2.5 3B"
            "qwen3.5-4b-q4" -> "Qwen 3.5 4B"
            else -> model.name.removeSuffix(" Instruct").trim().ifBlank { model.name }
        }
        return "$baseTitle ($sizeText)"
    }

    fun compactCatalogSubtitle(model: LocalModelEntity): String = when (model.id) {
        "parakeet-tdt-0.6b-v3-int8" -> "Fast auto-punctuated offline speech · ≥4 GB RAM"
        "whisper-base" -> "Lightweight fast offline speech · ≥4 GB RAM"
        "whisper-small" -> "Strong accents & technical terms · ≥6 GB RAM"
        "whisper-medium" -> "Maximum local speech fidelity · ≥8 GB RAM"
        "gemma-2-2b-q4" -> "Short calls (< 10 min) · Quick notes · ≥6 GB RAM"
        "llama-3.2-3b-q4" -> "Short & medium calls (~25 min) · ≥8 GB RAM"
        "qwen2.5-3b-q4" -> "Structured notes up to ~25 min · ≥8 GB RAM"
        "qwen3.5-4b-q4" -> "Best local fit for long calls (~40 min) · ≥8 GB RAM"
        else -> model.description
            .replace(Regex("\\s*\\(~[^)]+\\)"), "")
            .trim()
            .ifBlank { "${model.family} · ≥${model.minRamGb} GB RAM" }
    }

    private fun formatLengthTag(durationMs: Long, wordCount: Int): String {
        val mins = (durationMs / 60_000.0).roundToInt()
        val durLabel = if (mins >= 1) "${mins}m" else "<1m"
        return "$durLabel · ${wordCount}w"
    }
}
