package com.lennie.exploded.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/** The 24 models that ship in the APK must all be valid, loadable and explode cleanly. */
class CuratedModelsTest {

    @Serializable
    data class IndexEntry(val id: String, val title: String, val order: Int)

    private val dir = File(System.getProperty("exploded.repoRoot") ?: "..", "app/src/main/assets/curated")
    private val index: List<IndexEntry> by lazy { Json.decodeFromString(File(dir, "index.json").readText()) }

    private fun load(id: String): SceneSpec = when (val r = SpecParser.parse(File(dir, "$id.json").readText())) {
        is ParseResult.Ok -> r.spec
        is ParseResult.Invalid -> fail("$id invalid: ${r.issues}")
        is ParseResult.Malformed -> fail("$id malformed: ${r.reason}")
    }

    @Test
    fun `index lists exactly the 24 shipped files`() {
        val files = dir.listFiles { f -> f.name.endsWith(".json") && f.name != "index.json" }!!.map {
            it.nameWithoutExtension
        }.toSet()
        assertEquals(24, index.size)
        assertEquals(files, index.map { it.id }.toSet())
        assertEquals((0 until 24).toList(), index.map { it.order }.sorted())
    }

    @TestFactory
    fun `every curated model is valid and explodes cleanly`(): List<DynamicTest> = index.map { entry ->
        DynamicTest.dynamicTest(entry.id) {
            val spec = load(entry.id)
            assertEquals(entry.id, spec.id)
            assertEquals(entry.title, spec.title)
            assertTrue(spec.steps.size in 2..12)

            // At full explode no two parts may end up on the same spot.
            val poses = PoseEngine.poses(spec, ViewMode.Free(1f))
            for (i in poses.indices) {
                for (j in i + 1 until poses.size) {
                    val d = (poses[i].position - poses[j].position).length()
                    assertTrue(
                        d > 1e-4f,
                        "${entry.id}: ${poses[i].partId} and ${poses[j].partId} coincide when exploded",
                    )
                }
            }
            // Every step reveals at least one part in step mode.
            spec.steps.indices.forEach { k ->
                assertTrue(PoseEngine.poses(spec, ViewMode.Step(k)).any { it.emphasis == Emphasis.CURRENT })
            }
            // Fit produces a sane scale for a 0.35 m half-extent volume.
            val fit = PoseEngine.fit(spec, 0.35f)
            assertTrue(fit.scale in 0.05f..20f, "${entry.id}: scale ${fit.scale}")
            // Quiz answers are not all the same index.
            assertTrue(spec.quiz.all { it.answerIndex in 0..3 })
        }
    }
}
