package com.example.audio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

private const val TAG = "AudioUtils"

/**
 * Streaming PCM16 mono/stereo WAV file writer with header patching on close.
 */
class WavFileWriter(
    private val file: File,
    private val sampleRateHz: Int,
    private val channels: Int = 1,
    private val bitsPerSample: Int = 16
) : AutoCloseable {
    private val fos = FileOutputStream(file)
    private val bos = BufferedOutputStream(fos, 32 * 1024)
    private var totalAudioBytes: Long = 0L

    init {
        bos.write(ByteArray(44))
    }

    fun writeSamples(samples: ShortArray, count: Int) {
        if (count <= 0) return
        val bytes = ByteArray(count * 2)
        var bi = 0
        for (i in 0 until count) {
            val s = samples[i].toInt()
            bytes[bi++] = (s and 0xFF).toByte()
            bytes[bi++] = ((s ushr 8) and 0xFF).toByte()
        }
        bos.write(bytes)
        totalAudioBytes += bytes.size
    }

    override fun close() {
        runCatching {
            bos.flush()
            bos.close()
            writeWavHeader(file, totalAudioBytes, sampleRateHz, channels, bitsPerSample)
        }.onFailure { Log.e(TAG, "Error finalizing WAV file", it) }
    }

    companion object {
        fun writeWavHeader(
            file: File,
            totalAudioBytes: Long,
            sampleRateHz: Int,
            channels: Int,
            bitsPerSample: Int
        ) {
            val byteRate = sampleRateHz.toLong() * channels * bitsPerSample / 8
            val blockAlign = (channels * bitsPerSample / 8).toShort()
            val totalDataLen = totalAudioBytes + 36

            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(totalDataLen.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // PCM chunk size
                putShort(1) // PCM format
                putShort(channels.toShort())
                putInt(sampleRateHz)
                putInt(byteRate.toInt())
                putShort(blockAlign)
                putShort(bitsPerSample.toShort())
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(totalAudioBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            }.array()

            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(0)
                raf.write(header)
            }
        }

        /**
         * Extracts a time slice [startMs, endMs] from a 16kHz mono PCM16 WAV file into a target WAV file.
         */
        fun slice16kMonoWav(
            sourceFile: File,
            targetFile: File,
            startMs: Long,
            endMs: Long
        ): Boolean {
            if (!sourceFile.exists() || sourceFile.length() <= 44L) return false
            val bytesPerMs = 16000L * 2L / 1000L // 32 bytes/ms
            val dataSize = sourceFile.length() - 44L
            val startOffset = ((startMs.coerceAtLeast(0L) * bytesPerMs) / 2L) * 2L
            val endOffset = (((endMs.coerceAtLeast(startMs + 200L) * bytesPerMs) / 2L) * 2L)
                .coerceAtMost(dataSize)
            if (endOffset <= startOffset) return false

            val lengthToCopy = endOffset - startOffset
            RandomAccessFile(sourceFile, "r").use { raf ->
                raf.seek(44L + startOffset)
                FileOutputStream(targetFile).use { fos ->
                    BufferedOutputStream(fos, 32 * 1024).use { bos ->
                        bos.write(ByteArray(44))
                        val buf = ByteArray(16 * 1024)
                        var remaining = lengthToCopy
                        while (remaining > 0) {
                            val toRead = min(buf.size.toLong(), remaining).toInt()
                            val read = raf.read(buf, 0, toRead)
                            if (read <= 0) break
                            bos.write(buf, 0, read)
                            remaining -= read
                        }
                        bos.flush()
                    }
                }
            }
            writeWavHeader(targetFile, lengthToCopy, 16000, 1, 16)
            return true
        }

        /**
         * Reads PCM16 samples from a 16kHz mono WAV file for a specific millisecond window.
         */
        fun read16kMonoSamples(sourceFile: File, startMs: Long, endMs: Long, maxSamples: Int = 16000 * 15): ShortArray {
            if (!sourceFile.exists() || sourceFile.length() <= 44L) return ShortArray(0)
            val bytesPerMs = 32L
            val dataSize = sourceFile.length() - 44L
            val startOffset = ((startMs.coerceAtLeast(0L) * bytesPerMs) / 2L) * 2L
            val rawEndOffset = (((endMs.coerceAtLeast(startMs + 100L) * bytesPerMs) / 2L) * 2L)
                .coerceAtMost(dataSize)
            val byteLen = min(rawEndOffset - startOffset, maxSamples.toLong() * 2L)
            if (byteLen <= 0L) return ShortArray(0)

            val bytes = ByteArray(byteLen.toInt())
            RandomAccessFile(sourceFile, "r").use { raf ->
                raf.seek(44L + startOffset)
                raf.readFully(bytes)
            }
            val sampleCount = bytes.size / 2
            val shorts = ShortArray(sampleCount)
            for (i in 0 until sampleCount) {
                val lo = bytes[i * 2].toInt() and 0xFF
                val hi = bytes[i * 2 + 1].toInt()
                shorts[i] = ((hi shl 8) or lo).toShort()
            }
            return shorts
        }

        /**
         * Safely normalizes quiet speech inside an already-sliced 16kHz mono PCM16 WAV file in place
         * so far-field laptop/room voices match Parakeet's 3.8x clarity boost for Whisper and Cloud STT
         * without amplifying dead room silence or clipping loud speech.
         */
        fun normalizeQuiet16kMonoWavInPlace(wavFile: File): Boolean {
            if (!wavFile.exists() || wavFile.length() <= 46L) return false
            val raw = wavFile.readBytes()
            val dataBytesLen = raw.size - 44
            val sampleCount = dataBytesLen / 2
            if (sampleCount <= 0) return false

            var peak = 0f
            var sumSq = 0.0
            for (i in 0 until sampleCount) {
                val lo = raw[44 + i * 2].toInt() and 0xFF
                val hi = raw[44 + i * 2 + 1].toInt()
                val s = ((hi shl 8) or lo).toShort().toFloat() / 32768.0f
                val a = abs(s)
                if (a > peak) peak = a
                sumSq += (s * s).toDouble()
            }
            val rms = sqrt(sumSq / sampleCount).toFloat()
            if (rms <= 0.002f || peak !in 0.008f..0.34f) return false

            val gain = (0.68f / peak).coerceIn(1.0f, 3.8f)
            if (gain <= 1.05f) return false

            for (i in 0 until sampleCount) {
                val lo = raw[44 + i * 2].toInt() and 0xFF
                val hi = raw[44 + i * 2 + 1].toInt()
                val s = ((hi shl 8) or lo).toShort().toFloat() * gain
                val clamped = s.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                raw[44 + i * 2] = (clamped and 0xFF).toByte()
                raw[44 + i * 2 + 1] = ((clamped ushr 8) and 0xFF).toByte()
            }
            FileOutputStream(wavFile).use { fos ->
                fos.write(raw)
                fos.flush()
            }
            return true
        }
    }
}

/**
 * Real-time AAC-LC encoder wrapped in an M4A container via MediaCodec + MediaMuxer.
 */
class M4aAacEncoder(
    outputFile: File,
    private val sampleRateHz: Int,
    private val channels: Int = 1,
    bitRateBps: Int = 96_000
) : AutoCloseable {
    private val codec: MediaCodec
    private val muxer: MediaMuxer
    private val bufferInfo = MediaCodec.BufferInfo()
    private var trackIndex = -1
    private var muxerStarted = false
    private var totalSamplesEncoded = 0L

    init {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRateHz, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRateBps)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
        }
        codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    fun writeSamples(samples: ShortArray, count: Int) {
        if (count <= 0) return
        val bytes = ByteArray(count * 2)
        for (i in 0 until count) {
            val s = samples[i].toInt()
            bytes[i * 2] = (s and 0xFF).toByte()
            bytes[i * 2 + 1] = ((s ushr 8) and 0xFF).toByte()
        }
        var offset = 0
        while (offset < bytes.size) {
            val inputIndex = codec.dequeueInputBuffer(10_000L)
            if (inputIndex >= 0) {
                val inputBuffer = codec.getInputBuffer(inputIndex) ?: break
                inputBuffer.clear()
                val chunkSize = min(inputBuffer.remaining(), bytes.size - offset)
                inputBuffer.put(bytes, offset, chunkSize)
                val ptsUs = (totalSamplesEncoded * 1_000_000L) / sampleRateHz
                codec.queueInputBuffer(inputIndex, 0, chunkSize, ptsUs, 0)
                totalSamplesEncoded += (chunkSize / (2 * channels))
                offset += chunkSize
            }
            drainEncoder(endOfStream = false)
        }
    }

    private fun drainEncoder(endOfStream: Boolean) {
        if (endOfStream) {
            val inputIndex = codec.dequeueInputBuffer(10_000L)
            if (inputIndex >= 0) {
                val ptsUs = (totalSamplesEncoded * 1_000_000L) / sampleRateHz
                codec.queueInputBuffer(inputIndex, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
        }
        while (true) {
            val outputIndex = codec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
            when {
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                }
                outputIndex >= 0 -> {
                    val encoded = codec.getOutputBuffer(outputIndex)
                    if (encoded != null && bufferInfo.size > 0 &&
                        (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                        muxerStarted
                    ) {
                        encoded.position(bufferInfo.offset)
                        encoded.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(trackIndex, encoded, bufferInfo)
                    }
                    codec.releaseOutputBuffer(outputIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
    }

    override fun close() {
        runCatching { drainEncoder(endOfStream = true) }
            .onFailure { Log.w(TAG, "Error draining AAC encoder on close", it) }
        runCatching { codec.stop() }
            .onFailure { Log.w(TAG, "Error stopping AAC codec", it) }
        runCatching { codec.release() }
            .onFailure { Log.w(TAG, "Error releasing AAC codec", it) }
        if (muxerStarted) {
            runCatching { muxer.stop() }
                .onFailure { Log.w(TAG, "Error stopping M4A muxer", it) }
        }
        runCatching { muxer.release() }
            .onFailure { Log.w(TAG, "Error releasing M4A muxer", it) }
    }
}

/**
 * Fast linear downsampler to 16 kHz mono PCM16 for Whisper.cpp compatibility.
 */
object PcmResampler {
    fun downsampleTo16k(input: ShortArray, count: Int, inputSampleRateHz: Int): ShortArray {
        if (count <= 0) return ShortArray(0)
        if (inputSampleRateHz == 16000) return input.copyOf(count)
        val ratio = inputSampleRateHz.toDouble() / 16000.0
        val outCount = (count / ratio).toInt().coerceAtLeast(1)
        val out = ShortArray(outCount)
        for (i in 0 until outCount) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, count - 1)
            val idx1 = (idx0 + 1).coerceIn(0, count - 1)
            val frac = srcPos - idx0
            val sample = input[idx0] * (1.0 - frac) + input[idx1] * frac
            out[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }
}

data class VadWindow(
    val startMs: Long,
    val endMs: Long,
    val avgRmsDb: Float,
    val isBookmarked: Boolean = false
)

/**
 * Non-destructive frame-level Energy + Zero-Crossing-Rate Voice Activity Detector.
 * Preserves all timestamps without deleting silence from original audio.
 */
class EnergyZcrVad(
    private var baseThresholdDb: Float = -44f,
    private val hangoverMs: Long = 750L,
    private val minSegmentMs: Long = 300L
) {
    private var adaptiveNoiseFloorDb: Float = -60f
    private var inSpeech = false
    private var segmentStartMs = 0L
    private var lastSpeechMs = 0L
    private var dbAccum = 0.0
    private var frameCount = 0
    private var currentSegmentBookmarked = false
    private val completedSegments = mutableListOf<VadWindow>()

    fun updateThreshold(thresholdDb: Float) {
        baseThresholdDb = thresholdDb
    }

    fun markBookmark(currentTimeMs: Long) {
        if (inSpeech) {
            currentSegmentBookmarked = true
        } else {
            completedSegments.add(
                VadWindow(
                    startMs = (currentTimeMs - 1500L).coerceAtLeast(0L),
                    endMs = currentTimeMs + 500L,
                    avgRmsDb = -20f,
                    isBookmarked = true
                )
            )
        }
    }

    data class FrameAnalysis(
        val rmsDb: Float,
        val normalizedLevel: Float,
        val isSpeech: Boolean,
        val segmentCount: Int
    )

    fun processFrame(samples: ShortArray, count: Int, currentTimeMs: Long): FrameAnalysis {
        if (count <= 0) return FrameAnalysis(-90f, 0f, inSpeech, completedSegments.size)

        var sumSq = 0.0
        var zeroCrossings = 0
        var prev = samples[0].toInt()
        for (i in 0 until count) {
            val s = samples[i].toDouble()
            sumSq += s * s
            val curr = samples[i].toInt()
            if ((curr >= 0 && prev < 0) || (curr < 0 && prev >= 0)) {
                zeroCrossings++
            }
            prev = curr
        }
        val rms = sqrt(sumSq / count)
        val rmsDb = if (rms > 1.0) (20.0 * log10(rms / 32768.0)).toFloat() else -90f
        val zcr = zeroCrossings.toFloat() / count.toFloat()

        // Smoothly adapt ambient noise floor when below threshold, capped so laptop audio is never gated out
        if (!inSpeech && rmsDb < baseThresholdDb) {
            adaptiveNoiseFloorDb = (adaptiveNoiseFloorDb * 0.96f + rmsDb * 0.04f).coerceAtMost(-45f)
        }
        val effectiveThreshold = max(baseThresholdDb, min(-38f, adaptiveNoiseFloorDb + 6.5f))
        // Human speech (including laptop speaker playback) stays below pure white-noise hiss ZCR
        val speechNow = rmsDb > effectiveThreshold && zcr < 0.45f

        if (speechNow) {
            if (!inSpeech) {
                inSpeech = true
                segmentStartMs = (currentTimeMs - 240L).coerceAtLeast(0L)
                dbAccum = 0.0
                frameCount = 0
                currentSegmentBookmarked = false
            }
            lastSpeechMs = currentTimeMs
            dbAccum += rmsDb
            frameCount++
        } else if (inSpeech) {
            if (currentTimeMs - lastSpeechMs >= hangoverMs) {
                flushActiveSegment(lastSpeechMs + 280L)
            }
        }

        val normalized = ((rmsDb + 62f) / 56f).coerceIn(0.04f, 1f)
        return FrameAnalysis(
            rmsDb = rmsDb,
            normalizedLevel = normalized,
            isSpeech = inSpeech,
            segmentCount = completedSegments.size + if (inSpeech) 1 else 0
        )
    }

    private fun flushActiveSegment(endMs: Long) {
        val duration = endMs - segmentStartMs
        if (duration >= minSegmentMs || currentSegmentBookmarked) {
            val avgDb = if (frameCount > 0) (dbAccum / frameCount).toFloat() else -30f
            completedSegments.add(
                VadWindow(
                    startMs = segmentStartMs,
                    endMs = endMs,
                    avgRmsDb = avgDb,
                    isBookmarked = currentSegmentBookmarked
                )
            )
        }
        inSpeech = false
        currentSegmentBookmarked = false
    }

    fun finalizeSegments(totalDurationMs: Long): List<VadWindow> {
        if (inSpeech) {
            flushActiveSegment(totalDurationMs)
        }
        return completedSegments.toList()
    }
}

fun formatDurationClock(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0) {
        String.format("%02d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format("%02d:%02d", mins, secs)
    }
}

fun formatFileSize(bytes: Long): String {
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format("%.2f GB", gb)
        mb >= 1.0 -> String.format("%.1f MB", mb)
        kb >= 1.0 -> String.format("%.0f KB", kb)
        else -> "$bytes B"
    }
}
