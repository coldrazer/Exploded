package com.lennie.exploded.data

import android.util.Log
import com.lennie.exploded.domain.AskAnswer
import com.lennie.exploded.domain.Comparison
import com.lennie.exploded.domain.ContextBuilder
import com.lennie.exploded.domain.Depth
import com.lennie.exploded.domain.FailureChain
import com.lennie.exploded.domain.Language
import com.lennie.exploded.domain.Overlays
import com.lennie.exploded.domain.ParseResult
import com.lennie.exploded.domain.Part
import com.lennie.exploded.domain.PartText
import com.lennie.exploded.domain.QuizText
import com.lennie.exploded.domain.SceneSpec
import com.lennie.exploded.domain.ShareCode
import com.lennie.exploded.domain.SpecLimits
import com.lennie.exploded.domain.SpecParser
import com.lennie.exploded.domain.TextOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Everything that can come back from asking for a new model. Each case maps to one UI state. */
sealed interface GenerateResult {
    data class Ok(val spec: SceneSpec, val cached: Boolean, val repaired: Boolean) : GenerateResult
    data class Refused(val message: String) : GenerateResult
    data class InvalidPrompt(val message: String) : GenerateResult
    data class RateLimited(val message: String) : GenerateResult
    data class Paused(val message: String) : GenerateResult
    data class Failed(val message: String) : GenerateResult
    data object Offline : GenerateResult
    data object NotConfigured : GenerateResult
}

/** Generation contract; [ProxyClient] is the network implementation, tests use fakes. */
interface Generator {
    val configured: Boolean
    suspend fun generate(prompt: String, idempotencyKey: String): GenerateResult

    /**
     * Add-on 6: same result as [generate], but [onPart] sees each part as soon as it is complete, so
     * the model assembles while Claude writes it. Implementations fall back to [generate].
     */
    suspend fun generateStreaming(prompt: String, idempotencyKey: String, onPart: (Part) -> Unit): GenerateResult =
        generate(prompt, idempotencyKey)
}

enum class FailKind { OFFLINE, NOT_CONFIGURED, REFUSED, INVALID, RATE_LIMITED, PAUSED, NOT_FOUND, FAILED }

/** Result of an add-on AI or share call. */
sealed interface AiResult<out T> {
    data class Ok<T>(val value: T, val cached: Boolean = false) : AiResult<T>
    data class Failed(val kind: FailKind, val message: String) : AiResult<Nothing>
}

/** The add-on endpoints of the proxy (ask, what-if, rewrite, compare, remix, share). */
interface AiService {
    val configured: Boolean
    suspend fun ask(spec: SceneSpec, partId: String, question: String): AiResult<AskAnswer>
    suspend fun whatIf(spec: SceneSpec, partId: String, scenario: String?): AiResult<FailureChain>
    suspend fun rewrite(spec: SceneSpec, depth: Depth, language: Language): AiResult<TextOverlay>
    suspend fun compare(a: SceneSpec, b: SceneSpec): AiResult<Comparison>
    suspend fun remix(spec: SceneSpec, instruction: String): GenerateResult
    suspend fun share(spec: SceneSpec): AiResult<String>
    suspend fun openShare(code: String): AiResult<SceneSpec>
}

interface TokenStore {
    fun token(): String?
    fun saveToken(token: String?)
}

class ProxyClient(
    private val baseUrl: String,
    private val tokens: TokenStore,
    private val http: OkHttpClient = defaultHttp(),
    private val backoffMs: List<Long> = listOf(1_000L, 3_000L),
) : Generator, AiService {

    override val configured: Boolean = baseUrl.startsWith("https://") || baseUrl.startsWith("http://127.0.0.1") ||
        baseUrl.startsWith("http://localhost")

    /** For calls that wait on the model. A plain request stays silent until the whole answer is written. */
    private val modelHttp: OkHttpClient by lazy {
        http.newBuilder()
            .callTimeout(MODEL_TIMEOUT_S, TimeUnit.SECONDS)
            .readTimeout(MODEL_TIMEOUT_S, TimeUnit.SECONDS)
            .build()
    }
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }
    private val mediaJson = "application/json; charset=utf-8".toMediaType()

    // ---- request bodies ----

    @Serializable
    private data class GenerateBody(val prompt: String, val idempotencyKey: String)

    @Serializable
    private data class TokenResponse(val token: String)

    @Serializable
    private data class AskBody(val context: ContextBuilder.ModelContext, val partId: String, val question: String)

    @Serializable
    private data class WhatIfBody(
        val context: ContextBuilder.ModelContext,
        val partId: String,
        val scenario: String? = null,
    )

    @Serializable
    private data class RewriteBody(
        val context: ContextBuilder.ModelContext,
        val quiz: List<QuizText>,
        val depth: Depth,
        val language: Language,
    )

    @Serializable
    private data class CompareBody(val a: ContextBuilder.ModelContext, val b: ContextBuilder.ModelContext)

    @Serializable
    private data class RemixBody(val spec: JsonElement, val instruction: String)

    @Serializable
    private data class ShareBody(val spec: JsonElement)

    @Serializable
    private data class TextsResponse(
        val title: String,
        val summary: String,
        val parts: List<PartText>,
        val steps: List<String>,
        val quiz: List<QuizText>,
    )

    @Serializable
    private data class ShareResponse(val code: String)

    // ---- HTTP plumbing ----

    private sealed interface Http {
        data class Ok(val body: String) : Http
        data class Err(val status: Int, val code: String, val message: String) : Http
    }

    /** One request with the install token; on 401 it re-registers once. Throws IOException when offline. */
    private fun send(path: String, body: String?, allowReRegister: Boolean = true): Http {
        val token = tokens.token() ?: register() ?: return Http.Err(0, "register_failed", REGISTER_FAILED)
        val builder = Request.Builder().url("${baseUrl.trimEnd('/')}$path").header("Authorization", "Bearer $token")
        val request = if (body == null) builder.get().build() else builder.post(body.toRequestBody(mediaJson)).build()
        val client = if (path.startsWith("/share")) http else modelHttp
        client.newCall(request).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (res.code == 401 && allowReRegister) {
                tokens.saveToken(null)
                return send(path, body, allowReRegister = false)
            }
            if (res.isSuccessful) return Http.Ok(text)
            val (code, message) = parseError(text)
            Log.i(TAG, "$path failed http=${res.code} code=$code")
            return Http.Err(res.code, code, message)
        }
    }

    /** Retries transient failures (offline, upstream busy) with backoff. */
    private suspend fun <T> withRetry(transient: (T) -> Boolean, offline: T, block: () -> T): T {
        var result = offline
        for (attempt in 0..backoffMs.size) {
            result = try {
                block()
            } catch (e: IOException) {
                Log.w(TAG, "network error: ${e.javaClass.simpleName}")
                offline
            }
            if (!transient(result) || attempt == backoffMs.size) break
            delay(backoffMs[attempt])
        }
        return result
    }

    // ---- generate ----

    override suspend fun generate(prompt: String, idempotencyKey: String): GenerateResult = withContext(
        Dispatchers.IO,
    ) {
        if (!configured) return@withContext GenerateResult.NotConfigured
        val body = json.encodeToString(GenerateBody.serializer(), GenerateBody(prompt, idempotencyKey))
        // The idempotency key makes a retried request safe.
        withRetry(::isTransient, GenerateResult.Offline) { toGenerateResult(send("/generate", body)) }
    }

    override suspend fun generateStreaming(
        prompt: String,
        idempotencyKey: String,
        onPart: (Part) -> Unit,
    ): GenerateResult = withContext(Dispatchers.IO) {
        if (!configured) return@withContext GenerateResult.NotConfigured
        val streamed = try {
            streamOnce(prompt, idempotencyKey, onPart, allowReRegister = true)
        } catch (e: IOException) {
            Log.w(TAG, "stream failed, falling back: ${e.javaClass.simpleName}")
            null
        }
        // A broken stream still finishes server-side and is cached, so the plain request is cheap.
        streamed ?: generate(prompt, idempotencyKey)
    }

    /** Null means "fall back to the plain request" (old proxy, broken stream, no done event). */
    private suspend fun streamOnce(
        prompt: String,
        key: String,
        onPart: (Part) -> Unit,
        allowReRegister: Boolean,
    ): GenerateResult? {
        val token = tokens.token() ?: register() ?: return GenerateResult.Failed(REGISTER_FAILED)
        val body = json.encodeToString(GenerateBody.serializer(), GenerateBody(prompt, key)).toRequestBody(mediaJson)
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/generate/stream")
            .header("Authorization", "Bearer $token")
            .header("Accept", "text/event-stream")
            .post(body)
            .build()
        val call = modelHttp.newCall(request)
        val cancel = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { res ->
                if (res.code == 401 && allowReRegister) {
                    tokens.saveToken(null)
                    return streamOnce(prompt, key, onPart, allowReRegister = false)
                }
                if (res.code == 404) return null
                if (!res.isSuccessful) {
                    val (code, message) = parseError(res.body?.string().orEmpty())
                    return toGenerateResult(Http.Err(res.code, code, message))
                }
                if (res.header("Content-Type")?.startsWith("text/event-stream") != true) return null
                val source = res.body?.source() ?: return null
                var event = "message"
                val data = StringBuilder()
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: return null
                    when {
                        line.isEmpty() -> {
                            val done = onEvent(event, data.toString(), onPart)
                            if (done != null) return done
                            event = "message"
                            data.setLength(0)
                        }
                        line.startsWith("event:") -> event = line.substringAfter(':').trim()
                        line.startsWith("data:") -> data.append(line.substringAfter(':').removePrefix(" "))
                    }
                }
            }
        } finally {
            cancel?.dispose()
        }
    }

    private fun onEvent(event: String, data: String, onPart: (Part) -> Unit): GenerateResult? = when (event) {
        "part" -> {
            try {
                onPart(json.decodeFromString(Part.serializer(), data))
            } catch (e: SerializationException) {
                Log.w(TAG, "skipped unreadable streamed part")
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "skipped unreadable streamed part")
            }
            null
        }
        "done" -> parseSuccess(data)
        "error" -> {
            val (code, message) = try {
                val o = json.parseToJsonElement(data).jsonObject
                o.string("code") to o.string("message")
            } catch (e: IllegalArgumentException) {
                "" to ""
            }
            toGenerateResult(Http.Err(200, code, message))
        }
        else -> null
    }

    private fun isTransient(result: GenerateResult): Boolean =
        result is GenerateResult.Offline || (result is GenerateResult.Failed && result.message == UPSTREAM_BUSY)

    private fun toGenerateResult(http: Http): GenerateResult = when (http) {
        is Http.Ok -> parseSuccess(http.body)
        is Http.Err -> when (http.code) {
            "content_refused" -> GenerateResult.Refused(http.message)
            "invalid_prompt", "bad_request" -> GenerateResult.InvalidPrompt(http.message)
            "rate_limited" -> GenerateResult.RateLimited(http.message)
            "generation_paused" -> GenerateResult.Paused(http.message)
            "upstream_error" -> GenerateResult.Failed(UPSTREAM_BUSY)
            else -> GenerateResult.Failed(http.message.ifBlank { "Couldn't build that model. Try again." })
        }
    }

    private fun parseSuccess(text: String): GenerateResult {
        if (text.length > SpecLimits.MAX_SPEC_BYTES * 2) return GenerateResult.Failed("The model was too large.")
        val root: JsonObject = try {
            json.parseToJsonElement(text).jsonObject
        } catch (e: IllegalArgumentException) {
            return GenerateResult.Failed("Got an unreadable response. Try again.")
        }
        val specElement: JsonElement = root["spec"] ?: return GenerateResult.Failed("Got an empty response. Try again.")
        val cached = root["cached"]?.toString() == "true"
        val repaired = root["repaired"]?.toString() == "true"
        // The app validates again; the proxy is trusted for cost control, not for correctness.
        return when (val parsed = SpecParser.parse(specElement.toString())) {
            is ParseResult.Ok -> GenerateResult.Ok(parsed.spec, cached, repaired)
            is ParseResult.Invalid -> {
                Log.w(TAG, "proxy spec failed app validation: ${parsed.issues.take(3)}")
                GenerateResult.Failed("The model came back incomplete. Try rephrasing.")
            }
            is ParseResult.Malformed -> GenerateResult.Failed("The model came back incomplete. Try rephrasing.")
        }
    }

    // ---- add-on calls ----

    private suspend fun <T> aiCall(path: String, body: String?, decode: (String) -> AiResult<T>): AiResult<T> =
        withContext(Dispatchers.IO) {
            if (!configured) return@withContext AiResult.Failed(FailKind.NOT_CONFIGURED, NOT_CONFIGURED_MESSAGE)
            val offline: AiResult<T> = AiResult.Failed(FailKind.OFFLINE, OFFLINE_MESSAGE)
            withRetry(
                { it is AiResult.Failed && (it.kind == FailKind.OFFLINE || it.message == UPSTREAM_BUSY) },
                offline,
            ) {
                when (val r = send(path, body)) {
                    is Http.Ok -> try {
                        decode(r.body)
                    } catch (e: SerializationException) {
                        AiResult.Failed(FailKind.FAILED, "Got an unreadable answer. Try again.")
                    } catch (e: IllegalArgumentException) {
                        AiResult.Failed(FailKind.FAILED, "Got an unreadable answer. Try again.")
                    }
                    is Http.Err -> failure(r)
                }
            }
        }

    private fun failure(err: Http.Err): AiResult.Failed {
        val kind = when (err.code) {
            "content_refused" -> FailKind.REFUSED
            "invalid_prompt", "bad_request" -> FailKind.INVALID
            "rate_limited" -> FailKind.RATE_LIMITED
            "generation_paused" -> FailKind.PAUSED
            "not_found" -> FailKind.NOT_FOUND
            else -> FailKind.FAILED
        }
        val message = when {
            err.code == "upstream_error" -> UPSTREAM_BUSY
            err.message.isNotBlank() -> err.message
            else -> "That didn't work. Try again."
        }
        return AiResult.Failed(kind, message)
    }

    private fun <T> decodeWithCached(text: String, serializer: KSerializer<T>): Pair<T, Boolean> {
        val root = json.parseToJsonElement(text).jsonObject
        return json.decodeFromJsonElement(serializer, root) to (root["cached"]?.toString() == "true")
    }

    private fun specElement(spec: SceneSpec): JsonElement = json.parseToJsonElement(SpecParser.encode(spec))

    override suspend fun ask(spec: SceneSpec, partId: String, question: String): AiResult<AskAnswer> {
        val body = AskBody(ContextBuilder.build(spec, focusPartId = partId), partId, question.trim().take(QUESTION_CAP))
        return aiCall("/ask", json.encodeToString(AskBody.serializer(), body)) { text ->
            val (answer, cached) = decodeWithCached(text, AskAnswer.serializer())
            AiResult.Ok(answer.sanitized(spec), cached)
        }
    }

    override suspend fun whatIf(spec: SceneSpec, partId: String, scenario: String?): AiResult<FailureChain> {
        val body =
            WhatIfBody(
                ContextBuilder.build(
                    spec,
                    focusPartId = partId,
                ),
                partId,
                scenario?.trim()?.take(QUESTION_CAP)?.ifBlank {
                    null
                },
            )
        return aiCall("/whatif", json.encodeToString(WhatIfBody.serializer(), body)) { text ->
            val (chain, cached) = decodeWithCached(text, FailureChain.serializer())
            val clean = chain.sanitized(spec)
            if (clean.links.isEmpty()) {
                AiResult.Failed(
                    FailKind.FAILED,
                    "Couldn't trace that failure. Try again.",
                )
            } else {
                AiResult.Ok(clean, cached)
            }
        }
    }

    override suspend fun rewrite(spec: SceneSpec, depth: Depth, language: Language): AiResult<TextOverlay> {
        val quiz = spec.quiz.map { QuizText(it.question, it.options, it.explanation) }
        val body = RewriteBody(ContextBuilder.build(spec, fullText = true), quiz, depth, language)
        return aiCall("/rewrite", json.encodeToString(RewriteBody.serializer(), body)) { text ->
            val (t, cached) = decodeWithCached(text, TextsResponse.serializer())
            val overlay = TextOverlay(depth, language, t.title, t.summary, t.parts, t.steps, t.quiz)
            val issues = Overlays.validate(spec, overlay)
            if (issues.isEmpty()) {
                AiResult.Ok(overlay, cached)
            } else {
                Log.w(TAG, "rewrite didn't fit the model: ${issues.take(3)}")
                AiResult.Failed(FailKind.FAILED, "The rewrite didn't fit this model. Try again.")
            }
        }
    }

    override suspend fun compare(a: SceneSpec, b: SceneSpec): AiResult<Comparison> {
        val body = CompareBody(ContextBuilder.build(a), ContextBuilder.build(b))
        return aiCall("/compare", json.encodeToString(CompareBody.serializer(), body)) { text ->
            val (c, cached) = decodeWithCached(text, Comparison.serializer())
            AiResult.Ok(c.copy(offline = false), cached)
        }
    }

    override suspend fun remix(spec: SceneSpec, instruction: String): GenerateResult = withContext(Dispatchers.IO) {
        if (!configured) return@withContext GenerateResult.NotConfigured
        val body = json.encodeToString(
            RemixBody.serializer(),
            RemixBody(specElement(spec), instruction.trim().take(QUESTION_CAP)),
        )
        withRetry(::isTransient, GenerateResult.Offline) { toGenerateResult(send("/remix", body)) }
    }

    override suspend fun share(spec: SceneSpec): AiResult<String> =
        aiCall("/share", json.encodeToString(ShareBody.serializer(), ShareBody(specElement(spec)))) { text ->
            val code = ShareCode.normalize(json.decodeFromString(ShareResponse.serializer(), text).code)
            if (code == null) {
                AiResult.Failed(
                    FailKind.FAILED,
                    "Got an unreadable code. Try again.",
                )
            } else {
                AiResult.Ok(code)
            }
        }

    override suspend fun openShare(code: String): AiResult<SceneSpec> {
        val clean = ShareCode.normalize(code)
            ?: return AiResult.Failed(FailKind.INVALID, "Codes are ${ShareCode.LENGTH} letters and numbers.")
        return aiCall("/share/$clean", null) { text ->
            val spec = json.parseToJsonElement(text).jsonObject["spec"]
            when (val parsed = spec?.let { SpecParser.parse(it.toString()) }) {
                is ParseResult.Ok -> AiResult.Ok(parsed.spec)
                else -> AiResult.Failed(FailKind.FAILED, "That shared model couldn't be opened.")
            }
        }
    }

    // ---- helpers ----

    private fun JsonObject.string(key: String): String =
        (this[key]?.jsonPrimitive?.takeIf { it.isString }?.content).orEmpty()

    private fun parseError(text: String): Pair<String, String> = try {
        val err = json.parseToJsonElement(text).jsonObject["error"]?.jsonObject
        (err?.string("code").orEmpty()) to (err?.string("message").orEmpty())
    } catch (e: IllegalArgumentException) {
        "" to ""
    }

    private fun register(): String? {
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/register")
            .post("{}".toRequestBody(mediaJson))
            .build()
        http.newCall(request).execute().use { res ->
            if (!res.isSuccessful) return null
            val token = try {
                json.decodeFromString(TokenResponse.serializer(), res.body?.string().orEmpty()).token
            } catch (e: IllegalArgumentException) {
                return null
            }
            tokens.saveToken(token)
            return token
        }
    }

    companion object {
        const val UPSTREAM_BUSY = "The model service is busy. Try again in a minute."
        const val OFFLINE_MESSAGE = "You're offline. This works again when you reconnect."
        const val NOT_CONFIGURED_MESSAGE = "AI answers aren't set up in this build."
        const val REGISTER_FAILED = "Couldn't register this device. Try again."
        private const val QUESTION_CAP = 200
        private const val MODEL_TIMEOUT_S = 240L
        private const val TAG = "EXPLODED/net"

        fun defaultHttp(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(75, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }
}
