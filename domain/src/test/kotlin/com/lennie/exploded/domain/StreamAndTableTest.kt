package com.lennie.exploded.domain

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StreamAndTableTest {

    private val root = File(System.getProperty("exploded.repoRoot") ?: "..")
    private fun curated(id: String): SceneSpec =
        (SpecParser.parse(File(root, "app/src/main/assets/curated/$id.json").readText()) as ParseResult.Ok).spec

    // ---- 6 streaming build ----

    @Test
    fun `preview keeps arrival order, waits for parents and drops duplicates`() {
        val spec = curated("planetary_gearset")
        val child = spec.parts.first { it.parentId != null }
        val parent = spec.parts.first { it.id == child.parentId }
        assertNull(StreamPreview.spec("p", listOf(child)))
        val preview = assertNotNull(StreamPreview.spec("p", listOf(child, parent, parent)))
        assertEquals(listOf(parent.id), preview.parts.map { it.id })
        val full = assertNotNull(StreamPreview.spec("p", spec.parts))
        assertEquals(spec.parts.map { it.id }, full.parts.map { it.id })
        assertEquals(StreamPreview.PREVIEW_ID, full.id)
        assertTrue(full.steps.isEmpty())
    }

    @Test
    fun `preview refuses parts that can't be drawn`() {
        val good = curated("flashlight").parts.first { it.parentId == null }
        val bad = listOf(
            good.copy(id = "Bad Id"),
            good.copy(position = listOf(Float.NaN, 0f, 0f)),
            good.copy(position = listOf(9f, 0f, 0f)),
            good.copy(explodeDistance = -1f),
            good.copy(params = PrimitiveParams()),
            good.copy(primitive = Primitive.TORUS, params = PrimitiveParams(outerRadius = 0.01f, innerRadius = 0.02f)),
            good.copy(
                primitive = Primitive.GEAR,
                params = PrimitiveParams(radius = 0.02f, thickness = 0.01f, toothDepth = 0.005f, teeth = 3),
            ),
        )
        bad.forEach { assertNull(StreamPreview.spec("p", listOf(it)), it.toString()) }
        assertNotNull(StreamPreview.spec("p", listOf(good)))
    }

    @Test
    fun `every curated model streams into a preview the pose engine can draw`() {
        File(
            root,
            "app/src/main/assets/curated",
        ).listFiles { f -> f.name.endsWith(".json") && f.name != "index.json" }!!.forEach { f ->
            val spec = curated(f.nameWithoutExtension)
            for (n in 1..spec.parts.size) {
                val preview = StreamPreview.spec(spec.prompt, spec.parts.take(n)) ?: continue
                val poses = PoseEngine.poses(preview, ViewMode.Free(0.5f))
                assertTrue(poses.all { it.position.x.isFinite() && it.position.y.isFinite() }, f.name)
                assertTrue(PoseEngine.fit(preview, 0.3f).scale.isFinite(), f.name)
            }
        }
    }

    // ---- 10 tabletop ----

    private fun plane(table: Boolean = true, up: Boolean = true, w: Float = 1f, d: Float = 0.6f, y: Float = 0.7f) =
        TablePicker.Plane(table, up, w, d, Vec3(0f, y, -1f))

    @Test
    fun `picks the largest upward table big enough to hold a model`() {
        assertNull(TablePicker.pick(emptyList()))
        assertNull(
            TablePicker.pick(listOf(plane(table = false), plane(up = false), plane(w = 0.2f), plane(d = Float.NaN))),
        )
        val big = plane(w = 1.6f, d = 0.8f)
        assertEquals(big, TablePicker.pick(listOf(plane(), big, plane(table = false, w = 3f, d = 3f))))
    }

    @Test
    fun `model size and placement follow the table`() {
        assertEquals(0.18f, TablePicker.halfExtentFor(plane(w = 1f, d = 0.6f)), 1e-6f)
        assertEquals(0.35f, TablePicker.halfExtentFor(plane(w = 5f, d = 5f)))
        assertEquals(0.08f, TablePicker.halfExtentFor(plane(w = 0.25f, d = 0.25f)))
        assertEquals(Vec3(0f, 0.8f, -1f), TablePicker.placement(plane(y = 0.7f), 0.1f))
    }
}
