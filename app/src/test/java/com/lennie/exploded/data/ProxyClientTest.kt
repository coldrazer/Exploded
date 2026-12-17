package com.lennie.exploded.data

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class ProxyClientTest {

    private lateinit var server: MockWebServer
    private val tokens = object : TokenStore {
        var value: String? = null
        override fun token(): String? = value
        override fun saveToken(token: String?) {
            value = token
        }
    }

    private val specJson: String by lazy {
        val here = File(System.getProperty("user.dir") ?: ".")
        listOf(
            File(here, "src/main/assets/curated/flashlight.json"),
            File(here, "app/src/main/assets/curated/flashlight.json"),
        )
            .first { it.exists() }.readText()
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun client() = ProxyClient(server.url("/").toString().trimEnd('/'), tokens, backoffMs = emptyList())
    private fun error(code: Int, errorCode: String, message: String = "msg") =
        MockResponse().setResponseCode(code).setBody("""{"error":{"code":"$errorCode","message":"$message"}}""")

    @Test
    fun `registers once, then sends the bearer token and idempotency key`() = runTest {
        server.enqueue(MockResponse().setBody("""{"token":"tok-1"}"""))
        server.enqueue(MockResponse().setBody("""{"spec":$specJson,"cached":false,"repaired":true}"""))
        val result = client().generate("How does a flashlight work?", "key-12345678")
        assertTrue(result is GenerateResult.Ok)
        assertTrue((result as GenerateResult.Ok).repaired)
        assertEquals("/register", server.takeRequest().path)
        val gen = server.takeRequest()
        assertEquals("/generate", gen.path)
        assertEquals("Bearer tok-1", gen.getHeader("Authorization"))
        assertTrue(gen.body.readUtf8().contains("\"idempotencyKey\":\"key-12345678\""))
        assertEquals("tok-1", tokens.value)
    }

    @Test
    fun `a rejected token is replaced once`() = runTest {
        tokens.value = "stale"
        server.enqueue(error(401, "unauthorized"))
        server.enqueue(MockResponse().setBody("""{"token":"fresh"}"""))
        server.enqueue(MockResponse().setBody("""{"spec":$specJson,"cached":true,"repaired":false}"""))
        val result = client().generate("flashlight", "key-12345678")
        assertTrue(result is GenerateResult.Ok)
        assertEquals("fresh", tokens.value)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `error codes map to distinct results`() = runTest {
        tokens.value = "t"
        val cases = listOf(
            error(400, "content_refused") to GenerateResult.Refused::class,
            error(400, "invalid_prompt") to GenerateResult.InvalidPrompt::class,
            error(429, "rate_limited") to GenerateResult.RateLimited::class,
            error(503, "generation_paused") to GenerateResult.Paused::class,
            error(422, "generation_failed") to GenerateResult.Failed::class,
            error(502, "upstream_error") to GenerateResult.Failed::class,
        )
        cases.forEach { (response, type) ->
            server.enqueue(response)
            val result = client().generate("flashlight", "key-12345678")
            assertEquals(type, result::class)
        }
    }

    @Test
    fun `a spec that fails app-side validation is rejected even if the proxy accepted it`() = runTest {
        tokens.value = "t"
        val broken = specJson.replaceFirst("\"schemaVersion\": 1", "\"schemaVersion\": 9")
        server.enqueue(MockResponse().setBody("""{"spec":$broken,"cached":false,"repaired":false}"""))
        assertTrue(client().generate("flashlight", "key-12345678") is GenerateResult.Failed)
    }

    @Test
    fun `garbage bodies become a failure, not a crash`() = runTest {
        tokens.value = "t"
        server.enqueue(MockResponse().setBody("<html>"))
        assertTrue(client().generate("flashlight", "key-12345678") is GenerateResult.Failed)
        server.enqueue(MockResponse().setBody("{}"))
        assertTrue(client().generate("flashlight", "key-12345678") is GenerateResult.Failed)
    }

    @Test
    fun `an unreachable server is reported as offline`() = runTest {
        tokens.value = "t"
        val url = server.url("/").toString().trimEnd('/')
        server.shutdown()
        val result = ProxyClient(url, tokens, backoffMs = emptyList()).generate("flashlight", "key-12345678")
        assertEquals(GenerateResult.Offline, result)
    }

    @Test
    fun `transient failures are retried with the same idempotency key`() = runTest {
        tokens.value = "t"
        server.enqueue(error(502, "upstream_error"))
        server.enqueue(MockResponse().setBody("""{"spec":$specJson,"cached":false,"repaired":false}"""))
        val result = ProxyClient(
            server.url("/").toString().trimEnd('/'),
            tokens,
            backoffMs = listOf(1L),
        ).generate("flashlight", "key-abc12345")
        assertTrue(result is GenerateResult.Ok)
        val first = server.takeRequest().body.readUtf8()
        val second = server.takeRequest().body.readUtf8()
        assertEquals(first, second)
    }

    @Test
    fun `no proxy url means not configured and no network`() = runTest {
        val result = ProxyClient("", tokens).generate("flashlight", "key-12345678")
        assertEquals(GenerateResult.NotConfigured, result)
        assertEquals(0, server.requestCount)
    }
}
