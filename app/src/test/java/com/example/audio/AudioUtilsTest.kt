package com.example.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AudioUtilsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `wav writer writes valid header and slices exact window`() {
        val src = File(tempFolder.root, "source_16k.wav")
        val samples = ShortArray(16000) { i -> ((i % 200) * 100).toShort() } // 1 second at 16kHz
        WavFileWriter(src, sampleRateHz = 16000, channels = 1).use { writer ->
            writer.writeSamples(samples, samples.size)
        }

        assertTrue(src.exists())
        assertEquals(44L + 16000L * 2L, src.length())

        val header = src.readBytes().copyOfRange(0, 12)
        assertEquals("RIFF", String(header.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals("WAVE", String(header.copyOfRange(8, 12), Charsets.US_ASCII))

        val dataSize = ByteBuffer.wrap(src.readBytes().copyOfRange(40, 44))
            .order(ByteOrder.LITTLE_ENDIAN)
            .int
        assertEquals(32000, dataSize)

        val slice = File(tempFolder.root, "slice.wav")
        val ok = WavFileWriter.slice16kMonoWav(src, slice, startMs = 250L, endMs = 750L)
        assertTrue(ok)
        // 500 ms at 16kHz mono PCM16 = 16000 bytes + 44 byte header
        assertEquals(44L + 16000L, slice.length())

        val readBack = WavFileWriter.read16kMonoSamples(src, startMs = 0L, endMs = 100L)
        assertEquals(1600, readBack.size)
        assertEquals(samples[0], readBack[0])
        assertEquals(samples[1599], readBack[1599])
    }

    @Test
    fun `slice returns false for missing or invalid range`() {
        val missing = File(tempFolder.root, "missing.wav")
        val target = File(tempFolder.root, "out.wav")
        assertFalse(WavFileWriter.slice16kMonoWav(missing, target, 0L, 1000L))
    }

    @Test
    fun `pcm resampler preserves 16k and downsamples 48k cleanly`() {
        val input16k = ShortArray(320) { it.toShort() }
        val same = PcmResampler.downsampleTo16k(input16k, input16k.size, 16000)
        assertEquals(320, same.size)
        assertEquals(input16k[123], same[123])

        val input48k = ShortArray(4800) { 1000 }
        val down = PcmResampler.downsampleTo16k(input48k, input48k.size, 48000)
        assertEquals(1600, down.size)
        assertEquals(1000, down[0].toInt())
        assertEquals(1000, down[1599].toInt())
    }

    @Test
    fun `vad detects speech, supports bookmarks, and flushes on finalize`() {
        val vad = EnergyZcrVad(baseThresholdDb = -40f, hangoverMs = 300L, minSegmentMs = 200L)
        val loudSpeech = ShortArray(800) { idx -> if (idx % 20 < 10) 8000 else -8000 } // ~ -12dB low ZCR
        val silence = ShortArray(800) { 0 }

        val a1 = vad.processFrame(silence, silence.size, 100L)
        assertFalse(a1.isSpeech)

        val a2 = vad.processFrame(loudSpeech, loudSpeech.size, 250L)
        assertTrue(a2.isSpeech)
        vad.markBookmark(300L)

        val a3 = vad.processFrame(loudSpeech, loudSpeech.size, 500L)
        assertTrue(a3.isSpeech)

        val segments = vad.finalizeSegments(650L)
        assertEquals(1, segments.size)
        assertTrue(segments[0].isBookmarked)
        assertTrue(segments[0].endMs >= segments[0].startMs)
    }

    @Test
    fun `duration and file size formatters handle boundaries`() {
        assertEquals("00:00", formatDurationClock(0L))
        assertEquals("01:05", formatDurationClock(65_000L))
        assertEquals("01:01:01", formatDurationClock(3_661_000L))

        assertEquals("512 B", formatFileSize(512L))
        assertTrue(formatFileSize(2048L).contains("KB"))
        assertTrue(formatFileSize(5L * 1024L * 1024L).contains("MB"))
        assertTrue(formatFileSize(2L * 1024L * 1024L * 1024L).contains("GB"))
    }

    @Test
    fun `audio decoder resamples 48k stereo wav to 16k mono wav and rejects missing input`() {
        val missing = File(tempFolder.root, "missing.m4a")
        val outMissing = File(tempFolder.root, "out_missing.wav")
        assertFalse(AudioDecoder.decodeTo16kMonoWav(missing, outMissing))

        val src48kStereo = File(tempFolder.root, "archive_48k_stereo.wav")
        // 4800 stereo frames = 9600 shorts (0.1s at 48kHz)
        val stereoSamples = ShortArray(9600) { idx -> if (idx % 2 == 0) 2000 else 4000 } // mono avg = 3000
        WavFileWriter(src48kStereo, sampleRateHz = 48000, channels = 2).use { writer ->
            writer.writeSamples(stereoSamples, stereoSamples.size)
        }

        val target16k = File(tempFolder.root, "decoded_16k.wav")
        assertTrue(AudioDecoder.decodeTo16kMonoWav(src48kStereo, target16k))
        // 0.1s at 16kHz mono PCM16 = 1600 samples = 3200 bytes + 44 header
        assertEquals(44L + 3200L, target16k.length())

        val samples = WavFileWriter.read16kMonoSamples(target16k, 0L, 100L)
        assertEquals(1600, samples.size)
        assertEquals(3000, samples[0].toInt())
    }

    @Test
    fun `normalizeQuiet16kMonoWavInPlace boosts quiet speech safely without altering loud or silent audio`() {
        val quietWav = File(tempFolder.root, "quiet.wav")
        val quietSamples = ShortArray(1600) { idx -> if (idx % 2 == 0) 2000 else -2000 } // peak ~0.061
        WavFileWriter(quietWav, sampleRateHz = 16000, channels = 1).use { it.writeSamples(quietSamples, quietSamples.size) }
        assertTrue(WavFileWriter.normalizeQuiet16kMonoWavInPlace(quietWav))
        val boosted = WavFileWriter.read16kMonoSamples(quietWav, 0L, 100L)
        assertTrue("Expected boosted sample > 5000, was ${boosted[0]}", boosted[0].toInt() > 5000)

        val loudWav = File(tempFolder.root, "loud.wav")
        val loudSamples = ShortArray(1600) { 24000 } // peak ~0.73 >= 0.34 threshold
        WavFileWriter(loudWav, sampleRateHz = 16000, channels = 1).use { it.writeSamples(loudSamples, loudSamples.size) }
        assertFalse(WavFileWriter.normalizeQuiet16kMonoWavInPlace(loudWav))
    }
}
