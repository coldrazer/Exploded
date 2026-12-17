package com.lennie.exploded.domain

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Outcome of turning untrusted JSON into a renderable [SceneSpec]. */
sealed interface ParseResult {
    data class Ok(val spec: SceneSpec) : ParseResult

    /** The JSON was malformed, too large, or did not match the SceneSpec shape. */
    data class Malformed(val reason: String) : ParseResult

    /** The JSON had the right shape but broke a semantic rule. */
    data class Invalid(val issues: List<SpecIssue>) : ParseResult
}

object SpecParser {

    val json: Json = Json {
        ignoreUnknownKeys = false
        explicitNulls = false
        encodeDefaults = true
        // NaN and Infinity are rejected at the parser, before validation.
        allowSpecialFloatingPointValues = false
        prettyPrint = false
    }

    fun parse(raw: String): ParseResult {
        if (raw.toByteArray(Charsets.UTF_8).size > SpecLimits.MAX_SPEC_BYTES) {
            return ParseResult.Malformed("spec is larger than ${SpecLimits.MAX_SPEC_BYTES / 1024} KB")
        }
        val spec = try {
            json.decodeFromString(SceneSpec.serializer(), raw)
        } catch (e: SerializationException) {
            return ParseResult.Malformed(e.message?.lineSequence()?.firstOrNull() ?: "not a SceneSpec")
        } catch (e: IllegalArgumentException) {
            return ParseResult.Malformed(e.message?.lineSequence()?.firstOrNull() ?: "not a SceneSpec")
        }
        val issues = SpecValidator.validate(spec)
        return if (issues.isEmpty()) ParseResult.Ok(spec) else ParseResult.Invalid(issues)
    }

    fun encode(spec: SceneSpec): String = json.encodeToString(SceneSpec.serializer(), spec)
}
