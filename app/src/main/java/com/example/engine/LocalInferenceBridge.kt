package com.example.engine

import android.content.res.AssetManager
import android.os.Build
import android.os.Process
import android.util.Log
import com.example.domain.LocalModelUnloader
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.llamatik.library.platform.GenStream
import com.llamatik.library.platform.LlamaBridge
import com.llamatik.library.platform.WhisperBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

private const val TAG = "LocalInferenceBridge"
private const val IDLE_UNLOAD_TIMEOUT_MS = 3L * 60L * 1000L // 3 minutes of inactivity

/**
 * Thread-safe native runtime adapter supporting:
 * 1. Whisper.cpp (Llamatik WhisperBridge) for GGML speech models
 * 2. NVIDIA Parakeet TDT 0.6B (sherpa-onnx OfflineRecognizer, nemo_transducer) for ONNX speech models
 * 3. Llama.cpp (Llamatik LlamaBridge) for 2B–4B GGUF language models with tuned generation params,
 *    native GGUF chat templates, token streaming, smart RAM handoff, true cancellation,
 *    background thread priority (so UI stays buttery smooth), 3-minute idle auto-unload,
 *    and immediate OS low-memory / trimMemory eviction for idle models.
 */
class LocalInferenceBridge : LocalModelUnloader {

    private val whisperMutex = Mutex()
    private val parakeetMutex = Mutex()
    private val llamaMutex = Mutex()

    private val maintenanceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeInferenceOps = AtomicInteger(0)
    private val timerLock = Any()
    private var idleUnloadJob: Job? = null

    @Volatile
    private var loadedWhisperPath: String? = null

    @Volatile
    private var loadedParakeetDir: String? = null

    @Volatile
    private var parakeetRecognizer: OfflineRecognizer? = null

    @Volatile
    private var loadedLlamaPath: String? = null

    @Volatile
    private var loadedLlamaContextLength: Int = 4096

    private fun supportsLlamatikRuntime(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    private fun optimalLlamaThreads(): Int {
        // 4 threads match the Performance/Prime cores on modern Android big.LITTLE SoCs,
        // avoiding barrier stragglers caused by spilling work onto slow efficiency cores.
        val cores = Runtime.getRuntime().availableProcessors()
        return when {
            cores >= 6 -> 4
            else -> cores.coerceIn(2, 4)
        }
    }

    /**
     * Runs native AI inference at normal foreground worker priority (nice 0) so Android schedules
     * llama.cpp / whisper.cpp on Performance & Prime cores rather than trapping them in the
     * throttled background efficiency-core cgroup, while still staying below Android's UI
     * RenderThread priority (-4 / -8) for smooth scrolling and animations.
     */
    private inline fun <T> withInferencePriority(block: () -> T): T {
        val prev = runCatching { Process.getThreadPriority(Process.myTid()) }
            .getOrDefault(Process.THREAD_PRIORITY_DEFAULT)
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT) }
        return try {
            block()
        } finally {
            runCatching { Process.setThreadPriority(prev) }
        }
    }

    private fun markOperationStart() {
        activeInferenceOps.incrementAndGet()
        synchronized(timerLock) {
            idleUnloadJob?.cancel()
            idleUnloadJob = null
        }
    }

    private fun markOperationEnd() {
        val remaining = activeInferenceOps.decrementAndGet().coerceAtLeast(0)
        if (remaining == 0 && (isWhisperLoaded() || isParakeetLoaded() || isLlamaLoaded())) {
            scheduleIdleUnload()
        }
    }

    private fun scheduleIdleUnload() {
        synchronized(timerLock) {
            idleUnloadJob?.cancel()
            idleUnloadJob = maintenanceScope.launch {
                delay(IDLE_UNLOAD_TIMEOUT_MS)
                if (activeInferenceOps.get() == 0) {
                    Log.i(TAG, "Auto-unloading idle native AI models after 3-minute inactivity window")
                    unloadIdleModelsNonBlocking()
                }
            }
        }
    }

    /**
     * Triggered by Android Application.onTrimMemory / onLowMemory.
     * Safely evicts any currently idle native AI models without interrupting active work.
     */
    fun trimMemory(reason: String) {
        if (!isWhisperLoaded() && !isParakeetLoaded() && !isLlamaLoaded()) return
        maintenanceScope.launch {
            Log.i(TAG, "Memory trim requested ($reason); reclaiming idle native models")
            unloadIdleModelsNonBlocking()
        }
    }

    private suspend fun unloadIdleModelsNonBlocking() {
        if (whisperMutex.tryLock()) {
            try {
                if (loadedWhisperPath != null) {
                    runCatching { WhisperBridge.release() }
                    loadedWhisperPath = null
                }
            } finally {
                whisperMutex.unlock()
            }
        }
        if (parakeetMutex.tryLock()) {
            try {
                if (parakeetRecognizer != null || loadedParakeetDir != null) {
                    runCatching { parakeetRecognizer?.release() }
                    parakeetRecognizer = null
                    loadedParakeetDir = null
                }
            } finally {
                parakeetMutex.unlock()
            }
        }
        if (llamaMutex.tryLock()) {
            try {
                if (loadedLlamaPath != null) {
                    runCatching { LlamaBridge.nativeCancelGenerate() }
                    runCatching { LlamaBridge.shutdown() }
                    loadedLlamaPath = null
                }
            } finally {
                llamaMutex.unlock()
            }
        }
    }

    // =========================================================================
    // 1. WHISPER.CPP (Direct Llamatik WhisperBridge)
    // =========================================================================

    suspend fun loadWhisperModel(modelFilePath: String): Result<Unit> {
        markOperationStart()
        try {
            // Smart RAM handoff: free LLM RAM before loading speech recognizer
            if (isLlamaLoaded()) unloadLlamaModel()
            if (isParakeetLoaded()) unloadParakeetModel()
            return whisperMutex.withLock {
                withContext(Dispatchers.IO) {
                    withInferencePriority {
                        runCatching {
                            val file = File(modelFilePath)
                            require(file.exists() && file.length() > 1024L) {
                                "Whisper model file is missing or incomplete."
                            }
                            if (!supportsLlamatikRuntime()) {
                                throw IllegalStateException(
                                    "Local Whisper.cpp requires Android 8.0+ (detected API ${Build.VERSION.SDK_INT}). Switch Voice to Cloud BYO in Settings."
                                )
                            }
                            if (loadedWhisperPath == file.absolutePath) return@runCatching
                            if (loadedWhisperPath != null) {
                                runCatching { WhisperBridge.release() }
                                loadedWhisperPath = null
                            }
                            val ok = WhisperBridge.initModel(file.absolutePath)
                            if (!ok) {
                                throw IllegalStateException("Whisper runtime failed to initialize ${file.name}. Ensure enough free RAM.")
                            }
                            loadedWhisperPath = file.absolutePath
                        }.recoverCatching { err ->
                            val root = err.cause ?: err
                            Log.e(TAG, "Failed to load Whisper model", root)
                            if (root is UnsatisfiedLinkError) {
                                throw IllegalStateException(
                                    "Native whisper.cpp binary could not load on CPU ABI (${Build.SUPPORTED_ABIS.firstOrNull()}). Switch Voice to Cloud BYO."
                                )
                            }
                            throw root
                        }
                    }
                }
            }
        } finally {
            markOperationEnd()
        }
    }

    suspend fun transcribeWavFile(
        wavPath: String,
        language: String = "en",
        initialPrompt: String? = null
    ): Result<String> {
        markOperationStart()
        return try {
            whisperMutex.withLock {
                withContext(Dispatchers.IO) {
                    withInferencePriority {
                        runCatching {
                            require(!loadedWhisperPath.isNullOrBlank()) {
                                "No Whisper model is currently loaded into RAM."
                            }
                            WhisperBridge.transcribeWav(
                                wavPath = wavPath,
                                language = language,
                                initialPrompt = initialPrompt?.takeIf { it.isNotBlank() }
                            ).trim()
                        }.recoverCatching { err ->
                            val root = err.cause ?: err
                            Log.e(TAG, "Whisper transcription failed", root)
                            throw root
                        }
                    }
                }
            }
        } finally {
            markOperationEnd()
        }
    }

    override suspend fun unloadWhisperModel() = whisperMutex.withLock {
        withContext(Dispatchers.IO) {
            if (loadedWhisperPath != null) {
                runCatching { WhisperBridge.release() }
                loadedWhisperPath = null
            }
        }
    }

    // =========================================================================
    // 2. NVIDIA PARAKEET TDT 0.6B (sherpa-onnx OfflineRecognizer)
    // =========================================================================

    suspend fun loadParakeetModel(modelDirPath: String): Result<Unit> {
        markOperationStart()
        try {
            // Smart RAM handoff: free LLM/Whisper RAM before loading Parakeet
            if (isLlamaLoaded()) unloadLlamaModel()
            if (isWhisperLoaded()) unloadWhisperModel()
            return parakeetMutex.withLock {
                withContext(Dispatchers.IO) {
                    withInferencePriority {
                        runCatching {
                            val dir = File(modelDirPath)
                            require(dir.exists() && dir.isDirectory) {
                                "Parakeet ONNX folder not found. Re-download Parakeet TDT 0.6B in Settings → Local Models."
                            }
                            if (loadedParakeetDir == dir.absolutePath && parakeetRecognizer != null) {
                                return@runCatching
                            }
                            val files = dir.listFiles()?.toList().orEmpty()
                            val encoder = files.firstOrNull { it.name.startsWith("encoder") && it.name.endsWith(".onnx") }
                                ?: throw IllegalStateException("Missing encoder*.onnx inside Parakeet folder.")
                            val decoder = files.firstOrNull { it.name.startsWith("decoder") && it.name.endsWith(".onnx") }
                                ?: throw IllegalStateException("Missing decoder*.onnx inside Parakeet folder.")
                            val joiner = files.firstOrNull { it.name.startsWith("joiner") && it.name.endsWith(".onnx") }
                                ?: throw IllegalStateException("Missing joiner*.onnx inside Parakeet folder.")
                            val tokens = files.firstOrNull { it.name.equals("tokens.txt", ignoreCase = true) }
                                ?: throw IllegalStateException("Missing tokens.txt inside Parakeet folder.")

                            runCatching { parakeetRecognizer?.release() }
                            parakeetRecognizer = null
                            loadedParakeetDir = null

                            val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
                            val transducerConfig = OfflineTransducerModelConfig(
                                encoder = encoder.absolutePath,
                                decoder = decoder.absolutePath,
                                joiner = joiner.absolutePath
                            )
                            val modelConfig = OfflineModelConfig(
                                transducer = transducerConfig,
                                tokens = tokens.absolutePath,
                                numThreads = threads,
                                debug = false,
                                provider = "cpu",
                                modelType = "nemo_transducer"
                            )
                            val featConfig = FeatureConfig(
                                sampleRate = 16000,
                                featureDim = 80
                            )
                            val recognizerConfig = OfflineRecognizerConfig(
                                featConfig = featConfig,
                                modelConfig = modelConfig,
                                decodingMethod = "greedy_search"
                            )

                            val assetMgr: AssetManager? = null
                            val recognizer = OfflineRecognizer(assetManager = assetMgr, config = recognizerConfig)
                            parakeetRecognizer = recognizer
                            loadedParakeetDir = dir.absolutePath
                        }.recoverCatching { err ->
                            val root = err.cause ?: err
                            Log.e(TAG, "Failed to load Parakeet ONNX model", root)
                            if (root is UnsatisfiedLinkError) {
                                throw IllegalStateException(
                                    "Native sherpa-onnx runtime could not load on CPU ABI (${Build.SUPPORTED_ABIS.firstOrNull()}). Switch Voice to Cloud BYO."
                                )
                            }
                            throw root
                        }
                    }
                }
            }
        } finally {
            markOperationEnd()
        }
    }

    suspend fun transcribeWavWithParakeet(wavPath: String): Result<String> {
        markOperationStart()
        return try {
            parakeetMutex.withLock {
                withContext(Dispatchers.IO) {
                    withInferencePriority {
                        runCatching {
                            val recognizer = parakeetRecognizer
                                ?: throw IllegalStateException("Parakeet ONNX recognizer is not loaded.")
                            val samples = read16kMonoWavAsFloats(File(wavPath))
                            if (samples.isEmpty()) return@runCatching ""

                            val stream = recognizer.createStream()
                            try {
                                stream.acceptWaveform(samples, 16000)
                                recognizer.decode(stream)
                                val result = recognizer.getResult(stream)
                                result.text.trim()
                            } finally {
                                runCatching { stream.release() }
                            }
                        }.recoverCatching { err ->
                            val root = err.cause ?: err
                            Log.e(TAG, "Parakeet transcription failed", root)
                            throw root
                        }
                    }
                }
            }
        } finally {
            markOperationEnd()
        }
    }

    override suspend fun unloadParakeetModel() = parakeetMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching { parakeetRecognizer?.release() }
            parakeetRecognizer = null
            loadedParakeetDir = null
        }
    }

    /**
     * Reads a 16-bit PCM mono WAV file (skipping the 44-byte header) into normalized floats [-1.0, 1.0],
     * gently lifting very quiet far-field speech clips (without amplifying room silence or clipping).
     */
    private fun read16kMonoWavAsFloats(wavFile: File): FloatArray {
        if (!wavFile.exists() || wavFile.length() <= 44L) return FloatArray(0)
        val rawBytes = FileInputStream(wavFile).use { fis ->
            val skipped = fis.skip(44L)
            if (skipped < 44L) return FloatArray(0)
            fis.readBytes()
        }
        val sampleCount = rawBytes.size / 2
        if (sampleCount <= 0) return FloatArray(0)
        val buf = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
        val floats = FloatArray(sampleCount)
        var peak = 0f
        var sumSq = 0.0
        for (i in 0 until sampleCount) {
            val v = buf.short.toFloat() / 32768.0f
            floats[i] = v
            val a = kotlin.math.abs(v)
            if (a > peak) peak = a
            sumSq += (v * v).toDouble()
        }
        val rms = kotlin.math.sqrt(sumSq / sampleCount).toFloat()
        if (rms > 0.002f && peak in 0.008f..0.34f) {
            val gain = (0.68f / peak).coerceIn(1.0f, 3.8f)
            for (i in 0 until sampleCount) {
                floats[i] = (floats[i] * gain).coerceIn(-0.98f, 0.98f)
            }
        }
        return floats
    }

    // =========================================================================
    // 3. LLAMA.CPP (Tuned Llamatik LlamaBridge with Streaming & Warm Cache)
    // =========================================================================

    fun isLlamaModelWarm(modelFilePath: String, requiredContextLength: Int = 4096): Boolean {
        return loadedLlamaPath == File(modelFilePath).absolutePath &&
            loadedLlamaContextLength >= requiredContextLength
    }

    suspend fun loadLlamaModel(
        modelFilePath: String,
        contextLength: Int = 4096
    ): Result<Unit> {
        val targetCtx = contextLength.coerceIn(2048, 8192)
        markOperationStart()
        try {
            // Smart RAM handoff: free voice engine RAM before loading 2B-4B GGUF LLM
            if (isWhisperLoaded()) unloadWhisperModel()
            if (isParakeetLoaded()) unloadParakeetModel()
            return llamaMutex.withLock {
                withContext(Dispatchers.IO) {
                    withInferencePriority {
                        runCatching {
                            val file = File(modelFilePath)
                            require(file.exists() && file.length() > 1024L) {
                                "GGUF model file is missing or incomplete."
                            }
                            if (!supportsLlamatikRuntime()) {
                                throw IllegalStateException(
                                    "Local llama.cpp requires Android 8.0+ (detected API ${Build.VERSION.SDK_INT}). Switch LLM to Cloud BYO in Settings."
                                )
                            }
                            if (loadedLlamaPath == file.absolutePath && loadedLlamaContextLength >= targetCtx) {
                                return@runCatching
                            }
                            if (loadedLlamaPath != null) {
                                runCatching { LlamaBridge.shutdown() }
                                loadedLlamaPath = null
                            }
                            var effectiveCtx = targetCtx
                            fun configureParams(ctxLen: Int) {
                                LlamaBridge.updateGenerateParams(
                                    temperature = 0.15f,
                                    maxTokens = 1024,
                                    topP = 0.9f,
                                    topK = 40,
                                    repeatPenalty = 1.05f,
                                    contextLength = ctxLen,
                                    numThreads = optimalLlamaThreads(),
                                    useMmap = true,
                                    flashAttention = true,
                                    batchSize = 512,
                                    gpuLayers = 0
                                )
                            }
                            runCatching { configureParams(effectiveCtx) }
                            var ok = LlamaBridge.initGenerateModel(file.absolutePath)
                            if (!ok && effectiveCtx > 4096) {
                                Log.w(TAG, "Context $effectiveCtx init failed; retrying with 4096 context")
                                effectiveCtx = 4096
                                runCatching { configureParams(effectiveCtx) }
                                ok = LlamaBridge.initGenerateModel(file.absolutePath)
                            }
                            if (!ok && effectiveCtx > 2048) {
                                // Low-RAM automatic fallback to compact 2048 context
                                Log.w(TAG, "Context $effectiveCtx init failed; retrying with compact 2048 context")
                                effectiveCtx = 2048
                                runCatching { configureParams(effectiveCtx) }
                                ok = LlamaBridge.initGenerateModel(file.absolutePath)
                            }
                            if (!ok) {
                                throw IllegalStateException("llama.cpp failed to load ${file.name}. Ensure sufficient free RAM.")
                            }
                            loadedLlamaPath = file.absolutePath
                            loadedLlamaContextLength = effectiveCtx
                        }.recoverCatching { err ->
                            val root = err.cause ?: err
                            Log.e(TAG, "Failed to load Llama GGUF model", root)
                            if (root is UnsatisfiedLinkError) {
                                throw IllegalStateException(
                                    "Native llama.cpp binary could not load on CPU ABI (${Build.SUPPORTED_ABIS.firstOrNull()}). Switch LLM to Cloud BYO."
                                )
                            }
                            throw root
                        }
                    }
                }
            }
        } finally {
            markOperationEnd()
        }
    }

    suspend fun generateLlamaCompletion(prompt: String): Result<String> {
        markOperationStart()
        return try {
            llamaMutex.withLock {
                withContext(Dispatchers.IO) {
                    withInferencePriority {
                        runCatching {
                            require(!loadedLlamaPath.isNullOrBlank()) {
                                "No local GGUF LLM is currently loaded into RAM."
                            }
                            val output = LlamaBridge.generate(prompt).trim()
                            if (output.isBlank()) {
                                throw IllegalStateException("Local LLM returned an empty response.")
                            }
                            output
                        }.recoverCatching { err ->
                            val root = err.cause ?: err
                            Log.e(TAG, "Local LLM generation failed", root)
                            throw root
                        }
                    }
                }
            }
        } finally {
            markOperationEnd()
        }
    }

    /**
     * Streams a chat completion using the loaded GGUF model's native instruct template,
     * tuned sampling parameters, background thread priority, and immediate native cancellation.
     */
    suspend fun generateLlamaChatStream(
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int = 720,
        contextLength: Int = loadedLlamaContextLength,
        onToken: (String) -> Unit
    ): Result<String> {
        markOperationStart()
        return try {
            llamaMutex.withLock {
                withContext(Dispatchers.IO) {
                    val prevPrio = runCatching { Process.getThreadPriority(Process.myTid()) }
                        .getOrDefault(Process.THREAD_PRIORITY_DEFAULT)
                    runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT) }
                    try {
                        runCatching {
                            val modelPath = loadedLlamaPath
                            require(!modelPath.isNullOrBlank()) {
                                "No local GGUF LLM is currently loaded into RAM."
                            }

                            runCatching {
                                LlamaBridge.updateGenerateParams(
                                    temperature = 0.15f,
                                    maxTokens = maxTokens.coerceIn(192, 1280),
                                    topP = 0.9f,
                                    topK = 40,
                                    repeatPenalty = 1.05f,
                                    contextLength = contextLength.coerceIn(2048, loadedLlamaContextLength),
                                    numThreads = optimalLlamaThreads(),
                                    useMmap = true,
                                    flashAttention = true,
                                    batchSize = 512,
                                    gpuLayers = 0
                                )
                            }

                            val formattedPrompt = formatInstructPrompt(modelPath, systemPrompt, userPrompt)
                            val fullText = StringBuilder()

                            val streamed = suspendCancellableCoroutine<Result<String>> { cont ->
                                cont.invokeOnCancellation {
                                    runCatching { LlamaBridge.nativeCancelGenerate() }
                                }

                                val streamCallback = object : GenStream {
                                    override fun onDelta(text: String) {
                                        if (text.isNotEmpty()) {
                                            fullText.append(text)
                                            onToken(text)
                                        }
                                    }

                                    override fun onComplete() {
                                        if (cont.isActive) {
                                            cont.resume(Result.success(fullText.toString().trim()))
                                        }
                                    }

                                    override fun onError(message: String) {
                                        if (cont.isActive) {
                                            cont.resume(
                                                Result.failure(
                                                    IllegalStateException(message.ifBlank { "Local LLM streaming failed." })
                                                )
                                            )
                                        }
                                    }
                                }

                                try {
                                    LlamaBridge.generateStream(formattedPrompt, streamCallback)
                                } catch (e: Throwable) {
                                    if (cont.isActive) {
                                        cont.resume(Result.failure(e))
                                    }
                                }
                            }.getOrThrow()

                            if (streamed.isBlank()) {
                                throw IllegalStateException("Local LLM returned an empty response.")
                            }
                            streamed
                        }.recoverCatching { err ->
                            val root = err.cause ?: err
                            Log.e(TAG, "Local LLM stream generation failed", root)
                            throw root
                        }
                    } finally {
                        runCatching { Process.setThreadPriority(prevPrio) }
                    }
                }
            }
        } finally {
            markOperationEnd()
        }
    }

    fun cancelLlamaGeneration() {
        runCatching { LlamaBridge.nativeCancelGenerate() }
    }

    private fun formatInstructPrompt(
        modelPath: String,
        systemPrompt: String,
        userPrompt: String
    ): String {
        val lower = modelPath.lowercase()
        val isGemma = lower.contains("gemma")
        val isQwen3Only = (lower.contains("qwen3") || lower.contains("qwen-3") || lower.contains("qwen_3")) &&
            !lower.contains("3.5")
        val isQwenThinkingFamily = isQwen3Only || lower.contains("3.5")

        val messages = if (isGemma) {
            // Gemma 2 instruct Jinja templates expect user/model turns without a standalone system role
            listOf("user" to "$systemPrompt\n\n$userPrompt")
        } else {
            // Qwen 3 responds cleanly to /no_think in system/user; Qwen 3.5 relies cleanly on <think>\n\n</think>\n prefill
            val userContent = if (isQwen3Only) "$userPrompt\n/no_think" else userPrompt
            listOf("system" to systemPrompt, "user" to userContent)
        }

        val nativeFormatted = runCatching {
            LlamaBridge.applyChatTemplate(messages, true)
        }.getOrNull()?.trim()

        if (!nativeFormatted.isNullOrBlank()) {
            return if (isQwenThinkingFamily && !nativeFormatted.contains("<think>")) {
                "$nativeFormatted\n<think>\n\n</think>\n"
            } else {
                nativeFormatted
            }
        }

        // Model-family fallbacks if the GGUF metadata omits a chat template
        return when {
            isGemma -> "<start_of_turn>user\n$systemPrompt\n\n$userPrompt<end_of_turn>\n<start_of_turn>model\n"
            lower.contains("llama-3") || lower.contains("llama3") ->
                "<|begin_of_text|><|start_header_id|>system<|end_header_id|>\n\n$systemPrompt<|eot_id|><|start_header_id|>user<|end_header_id|>\n\n$userPrompt<|eot_id|><|start_header_id|>assistant<|end_header_id|>\n\n"
            isQwenThinkingFamily ->
                "<|im_start|>system\n$systemPrompt<|im_end|>\n<|im_start|>user\n$userPrompt<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n"
            else ->
                // ChatML (Qwen 2.5 / standard instruct)
                "<|im_start|>system\n$systemPrompt<|im_end|>\n<|im_start|>user\n$userPrompt<|im_end|>\n<|im_start|>assistant\n"
        }
    }

    override suspend fun unloadLlamaModel() = llamaMutex.withLock {
        withContext(Dispatchers.IO) {
            if (loadedLlamaPath != null) {
                runCatching { LlamaBridge.nativeCancelGenerate() }
                runCatching { LlamaBridge.shutdown() }
                loadedLlamaPath = null
            }
        }
    }

    fun isWhisperLoaded(): Boolean = !loadedWhisperPath.isNullOrBlank()
    fun isParakeetLoaded(): Boolean = parakeetRecognizer != null
    fun isLlamaLoaded(): Boolean = !loadedLlamaPath.isNullOrBlank()
}
