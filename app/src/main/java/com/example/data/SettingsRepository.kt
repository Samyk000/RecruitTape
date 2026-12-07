package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AppSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.settingsDataStore by preferencesDataStore(name = "recruittape_settings")

enum class InferenceEngineMode {
    LOCAL_ON_DEVICE,
    BYO_ENDPOINT
}

enum class AudioCaptureMode {
    SPEAKERPHONE_ROOM,
    APP_AUDIO_AND_MIC
}

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class AppAccentColor(val label: String) {
    STUDIO_RED("Blood"),
    SMOKY_BLUE("Cobalt"),
    LIME_GREEN("Emerald"),
    SUBTLE_ORANGE("Yellow"),
    ROYAL_VIOLET("Violet"),
    TEAL_CYAN("Off White")
}

enum class ReadingTextScale(val label: String, val scaleFactor: Float) {
    COMPACT("Compact", 0.92f),
    DEFAULT("Default", 1.0f),
    LARGE("Large", 1.12f)
}

@Immutable
data class AppSettings(
    val archiveFormat: String = AudioArchiveFormat.M4A_AAC,
    val vadThresholdDb: Float = -35f,
    val speakerCountHint: Int = 2,
    val sttMode: InferenceEngineMode = InferenceEngineMode.LOCAL_ON_DEVICE,
    val llmMode: InferenceEngineMode = InferenceEngineMode.LOCAL_ON_DEVICE,
    val selectedLocalVoiceModelId: String = "",
    val selectedLocalLlmModelId: String = "",
    val byoBaseUrl: String = "https://openrouter.ai/api/v1",
    val byoModelId: String = "openai/gpt-4o-mini",
    val byoModelContextLength: Int = 0,
    val byoSttBaseUrl: String = "https://api.openai.com/v1",
    val byoSttModelId: String = "whisper-1",
    val hasByoApiKey: Boolean = false,
    val byoVoiceConfigured: Boolean = false,
    val byoLlmConfigured: Boolean = false,
    val showConsentChecklist: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val defaultSummaryTemplateId: String = SummaryTemplateSeeder.DEFAULT_TEMPLATE_ID,
    val dismissedBuiltInTemplateIds: Set<String> = emptySet(),
    val captureMode: AudioCaptureMode = AudioCaptureMode.SPEAKERPHONE_ROOM,
    val liveTranscriptEnabled: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val accentColor: AppAccentColor = AppAccentColor.STUDIO_RED,
    val readingTextScale: ReadingTextScale = ReadingTextScale.DEFAULT,
    val hapticsEnabled: Boolean = true,
    val smoothAnimations: Boolean = true
)

class KeystoreSecretBox {
    private val alias = "recruittape_byo_key_v1"

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(alias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun encrypt(plainText: String): String {
        if (plainText.isBlank()) return ""
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.onFailure { err ->
            Log.e("KeystoreSecretBox", "Failed to encrypt BYO secret", err)
        }.getOrDefault("")
    }

    fun decrypt(encoded: String): String {
        if (encoded.isBlank()) return ""
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= 12) return ""
            val iv = combined.copyOfRange(0, 12)
            val cipherBytes = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.onFailure { err ->
            Log.e("KeystoreSecretBox", "Failed to decrypt BYO secret", err)
        }.getOrDefault("")
    }
}

class SettingsRepository(private val context: Context) : AppSettingsStore {
    private val secretBox = KeystoreSecretBox()
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private object Keys {
        val ARCHIVE_FORMAT = stringPreferencesKey("archive_format")
        val VAD_THRESHOLD_DB = floatPreferencesKey("vad_threshold_db")
        val SPEAKER_COUNT_HINT = intPreferencesKey("speaker_count_hint")
        val STT_MODE = stringPreferencesKey("stt_mode")
        val LLM_MODE = stringPreferencesKey("llm_mode")
        val SELECTED_LOCAL_VOICE_MODEL_ID = stringPreferencesKey("selected_local_voice_model_id")
        val SELECTED_LOCAL_LLM_MODEL_ID = stringPreferencesKey("selected_local_llm_model_id")
        val BYO_BASE_URL = stringPreferencesKey("byo_base_url")
        val BYO_MODEL_ID = stringPreferencesKey("byo_model_id")
        val BYO_MODEL_CONTEXT_LENGTH = intPreferencesKey("byo_model_context_length")
        val BYO_STT_BASE_URL = stringPreferencesKey("byo_stt_base_url")
        val BYO_STT_MODEL_ID = stringPreferencesKey("byo_stt_model_id")
        val BYO_API_KEY_ENC = stringPreferencesKey("byo_api_key_enc")
        val BYO_VOICE_CONFIGURED = booleanPreferencesKey("byo_voice_configured")
        val BYO_LLM_CONFIGURED = booleanPreferencesKey("byo_llm_configured")
        val SHOW_CONSENT_CHECKLIST = booleanPreferencesKey("show_consent_checklist")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val DEFAULT_SUMMARY_TEMPLATE_ID = stringPreferencesKey("default_summary_template_id")
        val DISMISSED_BUILTIN_TEMPLATE_IDS = stringSetPreferencesKey("dismissed_builtin_template_ids")
        val CAPTURE_MODE = stringPreferencesKey("capture_mode")
        val LIVE_TRANSCRIPT_ENABLED = booleanPreferencesKey("live_transcript_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val READING_TEXT_SCALE = stringPreferencesKey("reading_text_scale")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SMOOTH_ANIMATIONS = booleanPreferencesKey("smooth_animations")
    }

    override val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            archiveFormat = prefs[Keys.ARCHIVE_FORMAT] ?: AudioArchiveFormat.M4A_AAC,
            vadThresholdDb = prefs[Keys.VAD_THRESHOLD_DB] ?: -35f,
            speakerCountHint = (prefs[Keys.SPEAKER_COUNT_HINT] ?: 2).coerceIn(1, 5),
            sttMode = prefs[Keys.STT_MODE]?.let { runCatching { InferenceEngineMode.valueOf(it) }.getOrNull() }
                ?: InferenceEngineMode.LOCAL_ON_DEVICE,
            llmMode = prefs[Keys.LLM_MODE]?.let { runCatching { InferenceEngineMode.valueOf(it) }.getOrNull() }
                ?: InferenceEngineMode.LOCAL_ON_DEVICE,
            selectedLocalVoiceModelId = prefs[Keys.SELECTED_LOCAL_VOICE_MODEL_ID] ?: "",
            selectedLocalLlmModelId = prefs[Keys.SELECTED_LOCAL_LLM_MODEL_ID] ?: "",
            byoBaseUrl = prefs[Keys.BYO_BASE_URL] ?: "https://openrouter.ai/api/v1",
            byoModelId = prefs[Keys.BYO_MODEL_ID] ?: "openai/gpt-4o-mini",
            byoModelContextLength = prefs[Keys.BYO_MODEL_CONTEXT_LENGTH] ?: 0,
            byoSttBaseUrl = prefs[Keys.BYO_STT_BASE_URL] ?: "https://api.openai.com/v1",
            byoSttModelId = prefs[Keys.BYO_STT_MODEL_ID] ?: "whisper-1",
            hasByoApiKey = !prefs[Keys.BYO_API_KEY_ENC].isNullOrBlank(),
            byoVoiceConfigured = prefs[Keys.BYO_VOICE_CONFIGURED] ?: false,
            byoLlmConfigured = prefs[Keys.BYO_LLM_CONFIGURED] ?: false,
            showConsentChecklist = prefs[Keys.SHOW_CONSENT_CHECKLIST] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            defaultSummaryTemplateId = prefs[Keys.DEFAULT_SUMMARY_TEMPLATE_ID]
                ?: SummaryTemplateSeeder.DEFAULT_TEMPLATE_ID,
            dismissedBuiltInTemplateIds = prefs[Keys.DISMISSED_BUILTIN_TEMPLATE_IDS] ?: emptySet(),
            captureMode = prefs[Keys.CAPTURE_MODE]?.let { runCatching { AudioCaptureMode.valueOf(it) }.getOrNull() }
                ?: AudioCaptureMode.SPEAKERPHONE_ROOM,
            liveTranscriptEnabled = prefs[Keys.LIVE_TRANSCRIPT_ENABLED] ?: true,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.LIGHT,
            accentColor = prefs[Keys.ACCENT_COLOR]?.let { runCatching { AppAccentColor.valueOf(it) }.getOrNull() }
                ?: AppAccentColor.STUDIO_RED,
            readingTextScale = prefs[Keys.READING_TEXT_SCALE]?.let { runCatching { ReadingTextScale.valueOf(it) }.getOrNull() }
                ?: ReadingTextScale.DEFAULT,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            smoothAnimations = true
        )
    }.shareIn(repoScope, SharingStarted.Eagerly, replay = 1)

    override suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    override suspend fun getDecryptedByoApiKey(): String {
        val enc = context.settingsDataStore.data.first()[Keys.BYO_API_KEY_ENC].orEmpty()
        return secretBox.decrypt(enc)
    }

    override suspend fun setArchiveFormat(format: String) {
        context.settingsDataStore.edit { it[Keys.ARCHIVE_FORMAT] = format }
    }

    suspend fun setVadThresholdDb(thresholdDb: Float) {
        context.settingsDataStore.edit { it[Keys.VAD_THRESHOLD_DB] = thresholdDb.coerceIn(-55f, -15f) }
    }

    suspend fun setSpeakerCountHint(count: Int) {
        context.settingsDataStore.edit { it[Keys.SPEAKER_COUNT_HINT] = count.coerceIn(1, 5) }
    }

    override suspend fun setSttMode(mode: InferenceEngineMode) {
        context.settingsDataStore.edit { it[Keys.STT_MODE] = mode.name }
    }

    override suspend fun setLlmMode(mode: InferenceEngineMode) {
        context.settingsDataStore.edit { it[Keys.LLM_MODE] = mode.name }
    }

    override suspend fun setSelectedLocalVoiceModelId(modelId: String) {
        context.settingsDataStore.edit {
            it[Keys.SELECTED_LOCAL_VOICE_MODEL_ID] = modelId
            if (modelId.isNotBlank()) {
                it[Keys.STT_MODE] = InferenceEngineMode.LOCAL_ON_DEVICE.name
            }
        }
    }

    override suspend fun setSelectedLocalLlmModelId(modelId: String) {
        context.settingsDataStore.edit {
            it[Keys.SELECTED_LOCAL_LLM_MODEL_ID] = modelId
            if (modelId.isNotBlank()) {
                it[Keys.LLM_MODE] = InferenceEngineMode.LOCAL_ON_DEVICE.name
            }
        }
    }

    override suspend fun setShowConsentChecklist(show: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_CONSENT_CHECKLIST] = show }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        context.settingsDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    override suspend fun setDefaultSummaryTemplateId(templateId: String) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_SUMMARY_TEMPLATE_ID] = templateId }
    }

    override suspend fun markBuiltInTemplateDismissed(templateId: String) {
        if (templateId.isBlank()) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.DISMISSED_BUILTIN_TEMPLATE_IDS] ?: emptySet()
            prefs[Keys.DISMISSED_BUILTIN_TEMPLATE_IDS] = current + templateId
        }
    }

    override suspend fun setCaptureMode(mode: AudioCaptureMode) {
        context.settingsDataStore.edit { it[Keys.CAPTURE_MODE] = mode.name }
    }

    override suspend fun setLiveTranscriptEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.LIVE_TRANSCRIPT_ENABLED] = enabled }
    }

    override suspend fun setThemeMode(mode: AppThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun setAccentColor(accent: AppAccentColor) {
        context.settingsDataStore.edit { it[Keys.ACCENT_COLOR] = accent.name }
    }

    override suspend fun setReadingTextScale(scale: ReadingTextScale) {
        context.settingsDataStore.edit { it[Keys.READING_TEXT_SCALE] = scale.name }
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    override suspend fun setSmoothAnimations(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SMOOTH_ANIMATIONS] = enabled }
    }

    override suspend fun setByoModelContextLength(contextLength: Int) {
        context.settingsDataStore.edit { it[Keys.BYO_MODEL_CONTEXT_LENGTH] = contextLength.coerceAtLeast(0) }
    }

    override suspend fun saveByoConfig(
        baseUrl: String,
        modelId: String,
        sttBaseUrl: String,
        sttModelId: String,
        rawApiKey: String?,
        applyToVoice: Boolean,
        applyToLlm: Boolean
    ) {
        context.settingsDataStore.edit { prefs ->
            val cleanBase = baseUrl.trim().trimEnd('/')
            val cleanModel = modelId.trim()
            val cleanSttBase = sttBaseUrl.trim().trimEnd('/')
            val cleanSttModel = sttModelId.trim()

            if (cleanBase.isNotEmpty()) prefs[Keys.BYO_BASE_URL] = cleanBase
            if (cleanModel.isNotEmpty()) prefs[Keys.BYO_MODEL_ID] = cleanModel
            if (cleanSttBase.isNotEmpty()) prefs[Keys.BYO_STT_BASE_URL] = cleanSttBase
            if (cleanSttModel.isNotEmpty()) prefs[Keys.BYO_STT_MODEL_ID] = cleanSttModel

            if (rawApiKey != null) {
                val trimmed = rawApiKey.trim()
                if (trimmed.isEmpty()) {
                    prefs.remove(Keys.BYO_API_KEY_ENC)
                } else {
                    prefs[Keys.BYO_API_KEY_ENC] = secretBox.encrypt(trimmed)
                }
            }

            val hasKey = !prefs[Keys.BYO_API_KEY_ENC].isNullOrBlank()
            val isLocalBase = cleanBase.startsWith("http://127.0.0.1") ||
                cleanBase.startsWith("http://localhost") ||
                cleanBase.startsWith("http://10.0.2.2")
            val isLocalStt = cleanSttBase.startsWith("http://127.0.0.1") ||
                cleanSttBase.startsWith("http://localhost") ||
                cleanSttBase.startsWith("http://10.0.2.2")

            if (applyToLlm) {
                prefs[Keys.BYO_LLM_CONFIGURED] = cleanBase.isNotEmpty() && cleanModel.isNotEmpty() && (hasKey || isLocalBase)
                prefs[Keys.LLM_MODE] = InferenceEngineMode.BYO_ENDPOINT.name
            } else if (cleanBase.isNotEmpty() && cleanModel.isNotEmpty() && (hasKey || isLocalBase)) {
                prefs[Keys.BYO_LLM_CONFIGURED] = true
            }

            if (applyToVoice) {
                prefs[Keys.BYO_VOICE_CONFIGURED] = cleanSttBase.isNotEmpty() && cleanSttModel.isNotEmpty() && (hasKey || isLocalStt)
                prefs[Keys.STT_MODE] = InferenceEngineMode.BYO_ENDPOINT.name
            } else if (cleanSttBase.isNotEmpty() && cleanSttModel.isNotEmpty() && (hasKey || isLocalStt)) {
                prefs[Keys.BYO_VOICE_CONFIGURED] = true
            }
        }
    }

    override suspend fun clearByoApiKey() {
        context.settingsDataStore.edit {
            it.remove(Keys.BYO_API_KEY_ENC)
            it[Keys.BYO_VOICE_CONFIGURED] = false
            it[Keys.BYO_LLM_CONFIGURED] = false
        }
    }

    suspend fun getModelSpeedCalibration(modelBucket: String): ModelSpeedCalibration {
        val prefs = context.settingsDataStore.data.first()
        val prefillKey = floatPreferencesKey("speed_prefill_$modelBucket")
        val decodeKey = floatPreferencesKey("speed_decode_$modelBucket")
        val defaults = defaultSpeedForBucket(modelBucket)
        val prefill = prefs[prefillKey]?.takeIf { it in 4f..1200f } ?: defaults.prefillTokensPerSec
        val decode = prefs[decodeKey]?.takeIf { it in 6f..1200f } ?: defaults.decodeCharsPerSec
        return ModelSpeedCalibration(
            prefillTokensPerSec = prefill,
            decodeCharsPerSec = decode
        )
    }

    suspend fun recordModelSpeedSample(
        modelBucket: String,
        observedPrefillTokensPerSec: Float?,
        observedDecodeCharsPerSec: Float?
    ) {
        val prefillKey = floatPreferencesKey("speed_prefill_$modelBucket")
        val decodeKey = floatPreferencesKey("speed_decode_$modelBucket")
        val defaults = defaultSpeedForBucket(modelBucket)
        context.settingsDataStore.edit { prefs ->
            if (observedPrefillTokensPerSec != null && observedPrefillTokensPerSec in 4f..1200f) {
                val prev = prefs[prefillKey]?.takeIf { it in 4f..1200f } ?: defaults.prefillTokensPerSec
                prefs[prefillKey] = (prev * 0.55f + observedPrefillTokensPerSec * 0.45f).coerceIn(4f, 1200f)
            }
            if (observedDecodeCharsPerSec != null && observedDecodeCharsPerSec in 6f..1200f) {
                val prev = prefs[decodeKey]?.takeIf { it in 6f..1200f } ?: defaults.decodeCharsPerSec
                prefs[decodeKey] = (prev * 0.55f + observedDecodeCharsPerSec * 0.45f).coerceIn(6f, 1200f)
            }
        }
    }

    private fun defaultSpeedForBucket(modelBucket: String): ModelSpeedCalibration = when (modelBucket) {
        "cloud" -> ModelSpeedCalibration(prefillTokensPerSec = 550f, decodeCharsPerSec = 180f)
        "small_2b" -> ModelSpeedCalibration(prefillTokensPerSec = 85f, decodeCharsPerSec = 52f)
        "mid_3b" -> ModelSpeedCalibration(prefillTokensPerSec = 60f, decodeCharsPerSec = 38f)
        else -> ModelSpeedCalibration(prefillTokensPerSec = 42f, decodeCharsPerSec = 28f) // large_4b
    }
}

data class ModelSpeedCalibration(
    val prefillTokensPerSec: Float,
    val decodeCharsPerSec: Float
)

