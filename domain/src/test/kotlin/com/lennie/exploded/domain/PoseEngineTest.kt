package com.lennie.exploded.domain

import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PoseEngineTest {

    private val root = File(System.getProperty("exploded.repoRoot") ?: "..")
    private val base: SceneSpec =
        (SpecParser.parse(File(root, "schema/fixtures/valid_base.json").readText()) as ParseResult.Ok).spec

    private fun close(a: Float, b: Float, eps: Float = 1e-4f) = abs(a - b) < eps
    private fun assertVec(expected: Vec3, actual: Vec3, eps: Float = 1e-4f) {
        assertTrue(
            close(expected.x, actual.x, eps) && close(expected.y, actual.y, eps) && close(expected.z, actual.z, eps),
            "expected $expected, got $actual",
        )
    }

    private fun pose(spec: SceneSpec, mode: ViewMode, id: String) = PoseEngine.poses(
        spec,
        mode,
    ).first { it.partId == id }

    @Test
    fun `at 0 percent every part sits at its assembled position`() {
        PoseEngine.poses(base, ViewMode.Free(0f)).forEach { p ->
            val part = base.parts.first { it.id == p.partId }
            assertVec(Vec3.of(part.position), p.position)
        }
    }

    @Test
    fun `at 100 percent a root part moves exactly explodeDistance along its normalized axis`() {
        val p = pose(base, ViewMode.Free(1f), "battery_b")
        assertVec(Vec3(0.025f, 0.16f, 0f), p.position)
    }

    @Test
    fun `at 50 percent a part moves half way`() {
        val p = pose(base, ViewMode.Free(0.5f), "reflector")
        assertVec(Vec3(0.085f + 0.05f, 0f, 0f), p.position)
    }

    @Test
    fun `children move with their parent`() {
        // led: own offset 0.05 along +Z, parent reflector 0.1 along +X.
        val p = pose(base, ViewMode.Free(1f), "led")
        assertVec(Vec3(0.08f + 0.1f, 0f, 0.05f), p.position)
    }

    @Test
    fun `explode fraction outside 0 to 1 and NaN are clamped`() {
        assertVec(
            pose(base, ViewMode.Free(1f), "battery_b").position,
            pose(base, ViewMode.Free(1.01f), "battery_b").position,
        )
        assertVec(
            pose(base, ViewMode.Free(0f), "battery_b").position,
            pose(base, ViewMode.Free(-3f), "battery_b").position,
        )
        assertVec(
            pose(base, ViewMode.Free(0f), "battery_b").position,
            pose(base, ViewMode.Free(Float.NaN), "battery_b").position,
        )
    }

    @Test
    fun `non unit explode axis is normalized`() {
        val spec = base.copy(
            parts = base.parts.map {
                if (it.id == "battery_b") it.copy(explodeAxis = listOf(0f, 5f, 0f)) else it
            },
        )
        assertVec(Vec3(0.025f, 0.16f, 0f), pose(spec, ViewMode.Free(1f), "battery_b").position)
    }

    @Test
    fun `step mode assembles earlier steps, emphasizes current, ghosts later`() {
        val step0 = PoseEngine.poses(base, ViewMode.Step(0)).associateBy { it.partId }
        assertEquals(Emphasis.CURRENT, step0.getValue("battery_a").emphasis)
        assertEquals(Emphasis.GHOST, step0.getValue("reflector").emphasis)
        assertEquals(1f, step0.getValue("reflector").explodeFraction)
        assertEquals(0f, step0.getValue("battery_a").explodeFraction)
        // body is in no step: a base part, always assembled and normal.
        assertEquals(Emphasis.NORMAL, step0.getValue("body").emphasis)

        val step1 = PoseEngine.poses(base, ViewMode.Step(1)).associateBy { it.partId }
        assertEquals(Emphasis.NORMAL, step1.getValue("battery_a").emphasis)
        assertEquals(Emphasis.CURRENT, step1.getValue("led").emphasis)
        assertEquals(0f, step1.getValue("led").explodeFraction)
    }

    @Test
    fun `step index is clamped to the available steps`() {
        assertEquals(PoseEngine.poses(base, ViewMode.Step(1)), PoseEngine.poses(base, ViewMode.Step(99)))
        assertEquals(PoseEngine.poses(base, ViewMode.Step(0)), PoseEngine.poses(base, ViewMode.Step(-5)))
    }

    @Test
    fun `a parent cycle cannot hang the pose engine`() {
        val cyclic = base.copy(
            parts = base.parts.map {
                when (it.id) {
                    "battery_a" -> it.copy(parentId = "battery_b")
                    "battery_b" -> it.copy(parentId = "battery_a")
                    else -> it
                }
            },
        )
        val poses = PoseEngine.poses(cyclic, ViewMode.Free(1f))
        assertEquals(cyclic.parts.size, poses.size)
        assertTrue(poses.all { it.position.x.isFinite() })
    }

    @Test
    fun `fit centers the assembled model and keeps the exploded model inside the target`() {
        val fit = PoseEngine.fit(base, 0.3f)
        assertTrue(fit.scale > 0f)
        val radii = base.parts.associate { it.id to PoseEngine.boundingRadius(it) }
        listOf(0f, 0.5f, 1f).forEach { f ->
            PoseEngine.poses(base, ViewMode.Free(f)).forEach { p ->
                val extent = ((p.position - fit.center).maxAbs() + radii.getValue(p.partId)) * fit.scale
                assertTrue(extent <= 0.3f + 1e-4f, "part ${p.partId} at $f extends to $extent")
            }
        }
    }

    @Test
    fun `bounding radius covers each primitive`() {
        fun part(primitive: Primitive, params: PrimitiveParams) =
            base.parts[0].copy(primitive = primitive, params = params)
        assertTrue(
            close(
                0.5f * kotlin.math.sqrt(3f),
                PoseEngine.boundingRadius(part(Primitive.BOX, PrimitiveParams(size = listOf(1f, 1f, 1f)))),
            ),
        )
        assertTrue(close(0.2f, PoseEngine.boundingRadius(part(Primitive.SPHERE, PrimitiveParams(radius = 0.2f)))))
        assertTrue(
            close(
                0.5f,
                PoseEngine.boundingRadius(part(Primitive.CYLINDER, PrimitiveParams(radius = 0.3f, height = 0.8f))),
            ),
        )
        assertTrue(
            close(
                0.3f,
                PoseEngine.boundingRadius(
                    part(Primitive.TORUS, PrimitiveParams(outerRadius = 0.3f, innerRadius = 0.1f)),
                ),
            ),
        )
    }

    @Test
    fun `ease is monotonic and pinned at the ends`() {
        assertEquals(0f, PoseEngine.easeInOut(0f))
        assertEquals(1f, PoseEngine.easeInOut(1f))
        var last = -1f
        for (i in 0..100) {
            val v = PoseEngine.easeInOut(i / 100f)
            assertTrue(v >= last)
            last = v
        }
    }
}
