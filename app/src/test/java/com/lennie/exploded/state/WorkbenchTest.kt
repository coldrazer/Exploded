package com.lennie.exploded.state

import com.lennie.exploded.domain.Afterglow
import com.lennie.exploded.domain.Exhibits
import com.lennie.exploded.domain.FaultLab
import com.lennie.exploded.domain.MotionEngine
import com.lennie.exploded.domain.PartMesh
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.Primitive
import com.lennie.exploded.domain.RepairPhase
import com.lennie.exploded.domain.RotorMeshes
import com.lennie.exploded.domain.Vec3
import com.lennie.exploded.domain.ViewMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
class WorkbenchTest {
    private val subjects = listOf("jet_engine", "golden_gate", "computer", "song", "paper")

    @Test
    fun everyPartCanOpenNestedMeshesAndReturnToItsPreviousView() = runTest {
        val store = harness(configured = false, extra = subjects.drop(1)).store
        val paths = mutableSetOf<String>()
        var roots = 0
        for (id in subjects) {
            store.openModel(id)
            runCurrent()
            val spec = requireNotNull(store.state.value.model).spec
            var leaves = 0
            var deepest = 0
            val start = paths.size

            fun walk(depth: Int) {
                val d = requireNotNull(store.state.value.detail)
                assertTrue(paths.add(d.scene.id))
                deepest = maxOf(depth, deepest)
                assertEquals(depth, store.state.value.trail.size)
                val parts = d.scene.parts
                assertTrue(parts.size in 2..4)
                val poses = PoseEngine.poses(d.scene, ViewMode.Free(1f))
                assertEquals(parts.size, poses.map { it.position }.distinct().size)
                val home = PoseEngine.poses(d.scene, ViewMode.Free(0f))
                fun gap(i: Int, j: Int, open: Boolean): Float {
                    val centers = if (open) poses else home
                    val vector = centers[i].position - centers[j].position
                    val a = requireNotNull(parts[i].params.size)
                    val b = requireNotNull(parts[j].params.size)
                    return listOf(vector.x, vector.y, vector.z).mapIndexed { k, x ->
                        abs(x) - .5f * (a[k] + b[k])
                    }.max()
                }
                for (i in parts.indices) {
                    val others = parts.indices.filter { it != i }
                    val clearance = others.minOf { gap(i, it, false) }
                    val separated = others.minOf { gap(i, it, true) }
                    assertTrue("${d.key} part $i is disconnected", clearance <= .006f)
                    assertTrue("${d.key} part $i still overlaps", separated >= -.001f)
                }
                val animation = d.drawing
                fun tracers(phase: Float) = animation.markers(home, phase, null)
                assertTrue(d.key, animation.animate(home, .17f) != home || tracers(0f) != tracers(.17f))
                for (sample in 0..20) {
                    val phase = sample / 20f
                    assertTrue(tracers(phase).all { it.length().isFinite() })
                    animation.animate(poses, phase).forEach {
                        assertTrue(it.position.length().isFinite())
                        assertTrue(abs(it.rotation.rotate(Vec3(1f, 0f, 0f)).length() - 1f) < .001f)
                    }
                }
                store.detailSpread(.42f)
                store.toggleDetailFocus()
                store.detailSpread(.66f)
                for ((index, part) in parts.withIndex()) {
                    val layers = d.drawing.layers(part)
                    assertTrue(part.name, layers.isNotEmpty())
                    for (mesh in layers.values) {
                        assertTrue(mesh.vertices.size in 3..65535)
                        assertTrue(mesh.vertices.all { it.length().isFinite() })
                        assertTrue(mesh.normals.all { abs(it.length() - 1f) < .001f })
                        assertTrue(mesh.indices.all { it in mesh.vertices.indices })
                    }
                    store.selectPart(part.id)
                    val parent = store.state.value.trail
                    val selected = parent.last()
                    assertEquals(index, selected.selected)
                    assertTrue(selected.close)
                    assertEquals(.42f, selected.spread)
                    assertEquals(.66f, selected.zoom)
                    assertEquals(part.name, selected.focus.title)
                    store.descend()
                    if (selected.focus.children.isEmpty()) {
                        assertTrue("${d.key} / ${part.name}", depth >= 2)
                        leaves++
                    } else {
                        walk(depth + 1)
                        store.backInside(depth)
                    }
                    assertEquals(parent, store.state.value.trail)
                }
            }
            store.snap(.36f)
            for (part in spec.parts) {
                roots++
                store.selectPart(part.id)
                val mode = store.state.value.mode
                store.openInside(part.id)
                walk(1)
                store.backInside(0)
                assertNull(store.state.value.detail)
                assertEquals(mode, store.state.value.mode)
                assertEquals(part.id, store.state.value.selectedPartId)
                assertEquals(spec, store.state.value.model?.spec)
            }
            println("$id diagrams=${paths.size - start} leaves=$leaves depth=$deepest")
        }
        assertEquals(90, roots)
    }

    @Test
    fun fiveOfflineSubjectsRoundTrip() = runTest {
        val store = harness(configured = false, extra = subjects.drop(1)).store
        for (id in subjects + subjects.reversed()) {
            store.openModel(id)
            runCurrent()
            val spec = requireNotNull(store.state.value.model).spec
            assertEquals(id, spec.id)
            assertNull(store.state.value.selectedPartId)
            store.snap(0f)
            assertEquals(ViewMode.Free(0f), store.state.value.mode)
            store.snap(1f)
            assertEquals(ViewMode.Free(1f), store.state.value.mode)
            for (part in spec.parts) {
                store.selectPart(part.id)
                assertEquals(part.id, store.state.value.selectedPartId)
            }
            store.enterSteps()
            repeat(spec.steps.lastIndex) { store.nextStep() }
            assertEquals(spec.steps.lastIndex, store.state.value.stepIndex)
            store.exitSteps()
            if (id == "song") {
                store.view.toggleMotion()
                assertTrue(store.state.value.view.motionOn)
                store.pauseSong()
                assertFalse(store.state.value.view.motionOn)
            }
        }
    }

    @Test
    fun aSlowPreviousOpenDoesNotReplaceANewerChoice() = runTest {
        val h = harness(extra = subjects.drop(1))
        h.models.loadDelay["computer"] = 1500
        h.store.openModel("computer")
        runCurrent()
        h.store.openModel("paper")
        advanceTimeBy(2000)
        assertEquals("paper", h.store.state.value.model?.id)
    }

    @Test
    fun eachCaseCanBeDiagnosedOnceAndRepairRestoresTheDrive() = runTest {
        val h = harness(configured = false, extra = FaultLab.cases.drop(1).map { it.modelId })
        val store = h.store
        for (case in FaultLab.cases) {
            store.startCase(case.modelId)
            runCurrent()
            val s = store.state.value
            val spec = requireNotNull(s.model).spec
            val lab = requireNotNull(s.diagnosis)
            assertTrue(MotionEngine.drivenPartIds(spec).containsAll(lab.stopped))
            val poses = PoseEngine.poses(spec, s.mode)
            val stalled = MotionEngine.apply(spec, poses, .29f, lab.stopped)
            assertTrue(stalled.filter { it.partId in lab.stopped }.all { it in poses })
            assertTrue(stalled != MotionEngine.apply(spec, poses, .29f))
            store.selectPart(spec.parts.first { it.id != case.culprit }.id)
            repeat(2) { store.testPart() }
            store.repair()
            assertEquals(1, store.state.value.diagnosis?.ruledOut?.size)
            assertEquals(RepairPhase.INSPECT, store.state.value.diagnosis?.phase)
            store.revealClue()
            store.selectPart(case.culprit)
            store.testPart()
            assertEquals(RepairPhase.LOCATED, store.state.value.diagnosis?.phase)
            store.repair()
            val fixed = requireNotNull(store.state.value.diagnosis)
            assertTrue(fixed.stopped.isEmpty())
            assertEquals(RepairPhase.RESTORED, fixed.phase)
            assertTrue(case.modelId in h.prefs.solved)
            store.exitCase()
            assertNull(store.state.value.diagnosis)
        }
    }

    @Test
    fun paperCountsAreReproducibleFromTheAudibleScore() {
        val starts = Afterglow.pattern.values.flatten()
        assertEquals(19, starts.size)
        assertEquals(13, starts.distinct().size)
        assertEquals(listOf(2, 8, 14), (1..16).filter { it - 1 !in starts })
        assertEquals(Afterglow.pattern.keys.toList(), TestSpecs.load("song").parts.take(4).map { it.id })
        val rate = 44100
        val stems = Afterglow.pattern.keys.map { Afterglow.render(it, rate) }
        stems.forEach { stem ->
            assertEquals(rate * 10, stem.size)
            assertTrue(stem.any { abs(it.toInt()) > 1000 })
        }
        assertTrue(stems.first().indices.all { i -> abs(stems.sumOf { it[i].toInt() }) < 32768 })
    }

    @Test
    fun uploadedGeometryHasFiniteNormalsAndValidTriangleIndices() {
        subjects.map(TestSpecs::load).forEach { spec ->
            spec.parts.forEach parts@{ p ->
                val shapes = if (spec.id == "jet_engine" || (spec.id == "computer" && p.id == "fan")) {
                    RotorMeshes.layers(spec.id, p).values
                } else {
                    when (p.primitive) {
                        Primitive.BOX -> Exhibits.layers(spec.id, p).values
                        Primitive.CYLINDER, Primitive.GEAR, Primitive.CONE -> listOf(PartMesh.build(spec.id, p))
                        else -> return@parts
                    }
                }
                assertTrue(shapes.isNotEmpty())
                shapes.forEach {
                    assertTrue(it.vertices.size in 3..65535)
                    assertEquals(it.vertices.size, it.normals.size)
                    assertEquals(0, it.indices.size % 3)
                    assertTrue(it.indices.all { index -> index in it.vertices.indices })
                    assertTrue(it.normals.all { n -> abs(n.length() - 1f) < .001f })
                    assertTrue(it.vertices.all { v -> v.length().isFinite() })
                }
            }
        }
    }

    @Test
    fun labSelectsPartsAndCarriesEditedScoreToStudy() = runTest {
        val store = harness(configured = false, extra = subjects.drop(1)).store
        for (id in subjects) {
            store.openModel(id)
            runCurrent()
            store.showPanel(SidePanel.EXPERIMENT)
            val b = requireNotNull(store.state.value.experiment)
            when (id) {
                "jet_engine", "computer", "golden_gate" -> {
                    val stations = when (id) {
                        "jet_engine" -> b.engine.stations
                        "golden_gate" -> b.bridge.stations
                        else -> b.pc.stations
                    }
                    val model = requireNotNull(store.state.value.model)
                    assertEquals(model.spec.parts.map { it.id }.toSet(), stations.map { it.id }.toSet())
                    stations.forEachIndexed { i, station ->
                        store.selectPart(station.id)
                        assertEquals(i, store.state.value.bench.station)
                        val before = store.state.value.experiment
                        store.openInside(station.id)
                        store.descend()
                        assertEquals(2, store.state.value.trail.size)
                        store.backInside(0)
                        assertEquals(before, store.state.value.experiment)
                        assertNull(store.state.value.selectedPartId)
                    }
                }
                "song" -> store.probe(32)
                "paper" -> {
                    assertEquals(18, b.study.analyze(b.score).counts.sum())
                    store.probe(63)
                    assertEquals(0, store.state.value.bench.column)
                }
            }
            store.showPanel(SidePanel.LAB)
            assertNull(store.state.value.experiment)
        }
    }
}
