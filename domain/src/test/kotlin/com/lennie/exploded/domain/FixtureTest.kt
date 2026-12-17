package com.lennie.exploded.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import java.io.File
import kotlin.test.assertTrue
import kotlin.test.fail

/** Runs every shared fixture in schema/fixtures through the parser + validator. */
class FixtureTest {

    @Serializable
    data class Entry(val file: String, val expect: String, val path: String? = null)

    private val root = File(System.getProperty("exploded.repoRoot") ?: "..")
    private val dir = File(root, "schema/fixtures")

    @TestFactory
    fun fixtures(): List<DynamicTest> {
        val manifest = Json.decodeFromString<List<Entry>>(File(dir, "manifest.json").readText())
        assertTrue(manifest.size >= 50, "expected at least 50 fixtures, found ${manifest.size}")
        return manifest.map { entry ->
            DynamicTest.dynamicTest(entry.file) {
                val result = SpecParser.parse(File(dir, entry.file).readText())
                when (entry.expect) {
                    "ok" -> if (result !is ParseResult.Ok) fail("${entry.file} should be valid, got $result")
                    "malformed" -> if (result !is ParseResult.Malformed) {
                        fail("${entry.file} should be malformed, got $result")
                    }
                    "invalid" -> {
                        if (result !is ParseResult.Invalid) fail("${entry.file} should be invalid, got $result")
                        val paths = result.issues.map { it.path }
                        assertTrue(entry.path in paths, "${entry.file}: expected issue at ${entry.path}, got $paths")
                    }
                    else -> fail("unknown expectation ${entry.expect}")
                }
            }
        }
    }
}
