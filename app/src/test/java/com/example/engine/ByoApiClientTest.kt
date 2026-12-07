package com.example.engine

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ByoApiClientTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val client = ByoApiClient()

    @Test
    fun `validateEndpointUrl enforces https remotely and allows loopback http`() {
        assertEquals("https://openrouter.ai/api/v1", client.validateEndpointUrl("https://openrouter.ai/api/v1/"))
        assertEquals("http://127.0.0.1:11434/v1", client.validateEndpointUrl("http://127.0.0.1:11434/v1/"))
        assertEquals("http://localhost:8080/v1", client.validateEndpointUrl("http://localhost:8080/v1"))
        assertEquals("http://10.0.2.2:11434/v1", client.validateEndpointUrl("http://10.0.2.2:11434/v1"))

        val remoteHttp = runCatching { client.validateEndpointUrl("http://api.openai.com/v1") }
        assertTrue(remoteHttp.isFailure)

        val ftpScheme = runCatching { client.validateEndpointUrl("ftp://example.com") }
        assertTrue(ftpScheme.isFailure)
    }

    @Test
    fun `openRouterModelOption formats context labels cleanly`() {
        assertEquals("1M", OpenRouterModelOption("m1", "M1", 1_000_000, true).contextLabel)
        assertEquals("128K", OpenRouterModelOption("m2", "M2", 128_000, false).contextLabel)
        assertEquals("512", OpenRouterModelOption("m3", "M3", 512, false).contextLabel)
        assertEquals("", OpenRouterModelOption("m4", "M4", 0, false).contextLabel)
    }

    @Test
    fun `generateChatCompletionStream parses SSE delta tokens and completes`() = runTest {
        val ssePayload = """
            data: {"choices":[{"delta":{"content":"Hello "}}]}

            data: {"choices":[{"delta":{"content":"world"}}]}

            data: [DONE]
        """.trimIndent() + "\n"

        withLocalHttpServer(
            statusLine = "HTTP/1.1 200 OK",
            contentType = "text/event-stream",
            body = ssePayload
        ) { baseUrl ->
            val streamed = mutableListOf<String>()
            val result = client.generateChatCompletionStream(
                baseUrl = baseUrl,
                modelId = "test-model",
                apiKey = "test-key",
                systemPrompt = "sys",
                userPrompt = "usr",
                onToken = { streamed.add(it) }
            )
            assertTrue("Expected success but got ${result.exceptionOrNull()}", result.isSuccess)
            assertEquals("Hello world", result.getOrThrow())
            assertEquals(listOf("Hello ", "world"), streamed)
        }
    }

    @Test
    fun `generateChatCompletionStream falls back to non-streaming JSON response`() = runTest {
        val jsonBody = """{"choices":[{"message":{"content":"Summary ready"}}]}"""
        withLocalHttpServer(
            statusLine = "HTTP/1.1 200 OK",
            contentType = "application/json",
            body = jsonBody
        ) { baseUrl ->
            val result = client.generateChatCompletion(
                baseUrl = baseUrl,
                modelId = "test-model",
                apiKey = "",
                systemPrompt = "sys",
                userPrompt = "usr"
            )
            assertTrue("Expected success but got ${result.exceptionOrNull()}", result.isSuccess)
            assertEquals("Summary ready", result.getOrThrow())
        }
    }

    @Test
    fun `transcribeWavSegment rejects missing or header-only wav`() = runTest {
        val emptyWav = File(tempFolder.root, "empty.wav").apply { writeBytes(ByteArray(44)) }
        val result = client.transcribeWavSegment(
            baseUrl = "http://127.0.0.1:8080/v1",
            modelId = "whisper-1",
            apiKey = "",
            wavFile = emptyWav
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun `transcribeWavSegment retries transient 429 and sends prompt`() = runTest {
        val wavFile = File(tempFolder.root, "sample.wav")
        com.example.audio.WavFileWriter(wavFile, sampleRateHz = 16000, channels = 1).use { writer ->
            val tone = ShortArray(1600) { 4000 }
            writer.writeSamples(tone, tone.size)
        }
        var attempts = 0
        var sawPrompt = false
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            attempts++
            val reqBody = exchange.requestBody.use { it.readBytes().toString(Charsets.UTF_8) }
            if (reqBody.contains("name=\"prompt\"") && reqBody.contains("Sprint review")) {
                sawPrompt = true
            }
            if (attempts == 1) {
                exchange.responseHeaders.add("Retry-After", "1")
                val errBytes = """{"error":{"message":"rate limit"}}""".toByteArray(Charsets.UTF_8)
                exchange.sendResponseHeaders(429, errBytes.size.toLong())
                exchange.responseBody.use { it.write(errBytes) }
            } else {
                val okBytes = """{"text":"Recovered cleanly"}""".toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, okBytes.size.toLong())
                exchange.responseBody.use { it.write(okBytes) }
            }
        }
        server.start()
        try {
            val res = client.transcribeWavSegment(
                baseUrl = "http://127.0.0.1:${server.address.port}/v1",
                modelId = "whisper-1",
                apiKey = "k",
                wavFile = wavFile,
                prompt = "Sprint review"
            )
            assertTrue("Expected retry success, got ${res.exceptionOrNull()}", res.isSuccess)
            assertEquals("Recovered cleanly", res.getOrThrow())
            assertEquals(2, attempts)
            assertTrue(sawPrompt)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `generateChatCompletionStream surfaces helpful error when reasoning exhausts tokens`() = runTest {
        val ssePayload = """
            data: {"choices":[{"delta":{"reasoning":"Thinking deeply..."},"finish_reason":"length"}]}

            data: [DONE]
        """.trimIndent() + "\n"
        withLocalHttpServer(
            statusLine = "HTTP/1.1 200 OK",
            contentType = "text/event-stream",
            body = ssePayload
        ) { baseUrl ->
            val result = client.generateChatCompletionStream(
                baseUrl = baseUrl,
                modelId = "reasoning-test",
                apiKey = "",
                systemPrompt = "sys",
                userPrompt = "usr",
                onToken = {}
            )
            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("internal reasoning"))
        }
    }

    private suspend fun withLocalHttpServer(
        statusLine: String,
        contentType: String,
        body: String,
        block: suspend (String) -> Unit
    ) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.requestBody.use { it.readBytes() }
            val bytes = body.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", contentType)
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            block("http://127.0.0.1:${server.address.port}/v1")
        } finally {
            server.stop(0)
        }
    }
}
