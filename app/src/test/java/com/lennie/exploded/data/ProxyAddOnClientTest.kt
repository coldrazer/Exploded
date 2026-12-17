package com.lennie.exploded.data

import com.lennie.exploded.domain.Depth
import com.lennie.exploded.domain.Language
import com.lennie.exploded.domain.Part
import com.lennie.exploded.domain.SceneSpec
import com.lennie.exploded.state.TestSpecs
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The add-on endpoints and the streaming client against a local fake proxy. */
class ProxyAddOnClientTest {

    private lateinit var server: MockWebServer
    private val tokens = object : TokenStore {
        var value: String? = "tok-1"
        override fun token(): String? = value
        override fun saveToken(token: String?) {
            value = token
        }
    }
    private val spec: SceneSpec = TestSpecs.load("flashlight")
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() = server.shutdown()

    private fun client() = ProxyClient(server.url("/").toString().trimEnd('/'), tokens, backoffMs = emptyList())
    private fun ok(body: String) = MockResponse().setBody(body)
    private fun error(code: Int, errorCode: String, message: String = "msg") =
        MockResponse().setResponseCode(code).setBody("""{"error":{"code":"$errorCode","message":"$message"}}""")
    private fun body() = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject

    @Test
    fun `ask sends a compact context with the focus part and drops unknown mentions`() = runTest {
        server.enqueue(ok("""{"answer":"It reflects light.","mentionedPartIds":["lens","ghost"],"cached":true}"""))
        val partId = spec.parts[2].id
        val r = client().ask(spec, partId, "  why?  ") as AiResult.Ok
        assertEquals("It reflects light.", r.value.answer)
        assertTrue(r.cached)
        assertTrue("ghost" !in r.value.mentionedPartIds)
        val sent = body()
        assertEquals("why?", sent["question"]!!.jsonPrimitive.content)
        assertEquals(partId, sent["context"]!!.jsonObject["focusPartId"]!!.jsonPrimitive.content)
        // Only the focus part carries its failure effect; nulls are omitted, never sent as null.
        val parts = sent["context"]!!.jsonObject["parts"]!!.jsonArray.map { it.jsonObject }
        assertEquals(1, parts.count { it.containsKey("failureEffect") })
        assertFalse(sent.toString().contains("null"))
    }

    @Test
    fun `what-if keeps real links only and fails when none remain`() = runTest {
        val id = spec.parts[0].id
        server.enqueue(
            ok("""{"summary":"Dark.","links":[{"partId":"$id","effect":"Dead."},{"partId":"ghost","effect":"?"}]}"""),
        )
        val r = client().whatIf(spec, id, null) as AiResult.Ok
        assertEquals(listOf(id), r.value.links.map { it.partId })
        assertFalse(body().containsKey("scenario"))
        server.enqueue(ok("""{"summary":"Dark.","links":[{"partId":"ghost","effect":"?"}]}"""))
        assertTrue(client().whatIf(spec, id, "water gets in") is AiResult.Failed)
    }

    @Test
    fun `rewrite builds an overlay and rejects one that doesn't fit the model`() = runTest {
        val parts = spec.parts.joinToString(
            ",",
        ) { """{"id":"${it.id}","name":"N","function":"F","failureEffect":"X"}""" }
        val steps = spec.steps.joinToString(",") { "\"paso\"" }
        val quiz = spec.quiz.joinToString(",") { """{"question":"Q","options":["a","b","c","d"],"explanation":"E"}""" }
        server.enqueue(ok("""{"title":"Linterna","summary":"S","parts":[$parts],"steps":[$steps],"quiz":[$quiz]}"""))
        val r = client().rewrite(spec, Depth.KID, Language.ES) as AiResult.Ok
        assertEquals("Linterna", r.value.title)
        assertEquals(Language.ES, r.value.language)
        val sent = body()
        assertEquals("kid", sent["depth"]!!.jsonPrimitive.content)
        assertEquals("es", sent["language"]!!.jsonPrimitive.content)
        assertEquals(3, sent["quiz"]!!.jsonArray.size)
        server.enqueue(ok("""{"title":"Linterna","summary":"S","parts":[],"steps":[$steps],"quiz":[$quiz]}"""))
        assertTrue(client().rewrite(spec, Depth.KID, Language.ES) is AiResult.Failed)
    }

    @Test
    fun `compare, share and open share round trip`() = runTest {
        server.enqueue(ok("""{"summary":"Both glow.","similarities":[],"differences":["Size"],"cached":false}"""))
        val c = client().compare(spec, TestSpecs.load("jet_engine")) as AiResult.Ok
        assertEquals(listOf("Size"), c.value.differences)
        assertFalse(c.value.offline)
        server.takeRequest()

        server.enqueue(ok("""{"code":"7kqm4p","expiresInDays":90}"""))
        assertEquals("7KQM4P", (client().share(spec) as AiResult.Ok).value)
        val shared = body()["spec"]!!.jsonObject
        assertEquals(spec.id, shared["id"]!!.jsonPrimitive.content)

        server.enqueue(ok("""{"spec":${com.lennie.exploded.domain.SpecParser.encode(spec)}}"""))
        val opened = client().openShare("7kq-m4p") as AiResult.Ok
        assertEquals(spec, opened.value)
        val get = server.takeRequest()
        assertEquals("GET", get.method)
        assertEquals("/share/7KQM4P", get.path)

        server.enqueue(error(404, "not_found", "No model with that code."))
        assertEquals(FailKind.NOT_FOUND, (client().openShare("ZZZZZZ") as AiResult.Failed).kind)
        assertEquals(FailKind.INVALID, (client().openShare("bad") as AiResult.Failed).kind)
    }

    @Test
    fun `remix validates the returned spec like generate`() = runTest {
        server.enqueue(
            ok(
                """{"spec":${com.lennie.exploded.domain.SpecParser.encode(
                    spec.copy(title = "Big flashlight"),
                )},"cached":false,"repaired":false}""",
            ),
        )
        val r = client().remix(spec, "make it bigger") as GenerateResult.Ok
        assertEquals("Big flashlight", r.spec.title)
        assertEquals("make it bigger", body()["instruction"]!!.jsonPrimitive.content)
        server.enqueue(error(400, "content_refused", "Not that."))
        assertEquals(GenerateResult.Refused("Not that."), client().remix(spec, "make it bigger"))
    }

    @Test
    fun `error codes map to failure kinds and unconfigured clients never call out`() = runTest {
        server.enqueue(error(429, "rate_limited", "Limit."))
        assertEquals(AiResult.Failed(FailKind.RATE_LIMITED, "Limit."), client().ask(spec, spec.parts[0].id, "why?"))
        server.enqueue(error(503, "generation_paused", "Paused."))
        assertEquals(FailKind.PAUSED, (client().ask(spec, spec.parts[0].id, "why?") as AiResult.Failed).kind)
        server.enqueue(error(502, "upstream_error"))
        assertEquals(
            ProxyClient.UPSTREAM_BUSY,
            (client().ask(spec, spec.parts[0].id, "why?") as AiResult.Failed).message,
        )
        val off = ProxyClient("", tokens, backoffMs = emptyList())
        assertEquals(FailKind.NOT_CONFIGURED, (off.ask(spec, spec.parts[0].id, "why?") as AiResult.Failed).kind)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `an unreachable proxy is offline`() = runTest {
        val dead = ProxyClient("http://127.0.0.1:1", tokens, backoffMs = emptyList())
        assertEquals(FailKind.OFFLINE, (dead.ask(spec, spec.parts[0].id, "why?") as AiResult.Failed).kind)
    }

    // ---- streaming ----

    private fun sse(vararg events: Pair<String, String>) = MockResponse()
        .setHeader("Content-Type", "text/event-stream; charset=utf-8")
        .setBody(events.joinToString("") { (e, d) -> "event: $e\ndata: $d\n\n" })

    private fun partJson(p: Part) = Json.encodeToString(Part.serializer(), p)

    @Test
    fun `streaming hands over each part, then the validated spec`() = runTest {
        val specJson = com.lennie.exploded.domain.SpecParser.encode(spec)
        server.enqueue(
            sse(
                "started" to """{"cached":false}""",
                "part" to partJson(spec.parts[0]),
                "part" to "{not json",
                "part" to partJson(spec.parts[1]),
                "done" to """{"spec":$specJson,"cached":false,"repaired":true,"quality":{"score":100,"issues":[]}}""",
            ),
        )
        val seen = mutableListOf<String>()
        val r = client().generateStreaming("flashlight", "key-12345678") { seen += it.id } as GenerateResult.Ok
        assertEquals(listOf(spec.parts[0].id, spec.parts[1].id), seen)
        assertTrue(r.repaired)
        val req = server.takeRequest()
        assertEquals("/generate/stream", req.path)
        assertEquals("text/event-stream", req.getHeader("Accept"))
    }

    @Test
    fun `stream error events map like HTTP errors`() = runTest {
        server.enqueue(sse("started" to "{}", "error" to """{"code":"content_refused","message":"Not that."}"""))
        assertEquals(GenerateResult.Refused("Not that."), client().generateStreaming("poem", "key-12345678") {})
    }

    @Test
    fun `an older proxy without streaming or a cut stream falls back to the plain request`() = runTest {
        val specJson = com.lennie.exploded.domain.SpecParser.encode(spec)
        server.enqueue(
            MockResponse().setResponseCode(404).setBody("""{"error":{"code":"not_found","message":"Not found."}}"""),
        )
        server.enqueue(ok("""{"spec":$specJson,"cached":true,"repaired":false}"""))
        assertTrue(client().generateStreaming("flashlight", "key-12345678") {} is GenerateResult.Ok)
        assertEquals("/generate/stream", server.takeRequest().path)
        assertEquals("/generate", server.takeRequest().path)

        server.enqueue(sse("started" to "{}", "part" to partJson(spec.parts[0])))
        server.enqueue(ok("""{"spec":$specJson,"cached":true,"repaired":false}"""))
        val parts = mutableListOf<Part>()
        val r = client().generateStreaming("flashlight", "key-12345678") { parts += it }
        assertTrue(r is GenerateResult.Ok)
        assertEquals(1, parts.size)
        assertTrue(r.let { (it as GenerateResult.Ok).cached })
    }

    @Test
    fun `streaming re-registers once on 401 and limits stop before any call`() = runTest {
        tokens.value = "stale"
        server.enqueue(MockResponse().setResponseCode(401).setBody("{}"))
        server.enqueue(ok("""{"token":"tok-2"}"""))
        server.enqueue(error(429, "rate_limited", "Limit."))
        assertEquals(GenerateResult.RateLimited("Limit."), client().generateStreaming("flashlight", "key-12345678") {})
        assertEquals("tok-2", tokens.value)
    }
}
