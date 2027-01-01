package com.lennie.exploded.state

import com.lennie.exploded.domain.HandAssembly
import com.lennie.exploded.domain.HandAssembly.Action
import com.lennie.exploded.domain.HandAssembly.Contact
import com.lennie.exploded.domain.HandAssembly.Frame
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.Quat4
import com.lennie.exploded.domain.SceneSpec
import com.lennie.exploded.domain.Vec3
import com.lennie.exploded.domain.ViewMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HandsTest {
    private val subjects = listOf("jet_engine", "golden_gate", "computer", "song", "paper")
    private val spec = TestSpecs.load(subjects.first())
    private val home = PoseEngine.poses(spec, ViewMode.Free(0f))
    private val hands = HandAssembly(spec)
    private val down = Contact(1, 0, Vec3.ZERO, direct = true)
    private val frame = Frame(Quat4.IDENTITY, 1f, home.first().position, 1f)
    private val shift = Vec3(.08f, .04f, .09f)

    @Test
    fun pinchAcrossAllTreesCanReachEveryLeafAndReturn() = runTest {
        val store = harness(configured = false, extra = subjects.drop(1)).store
        var levels = 0
        var parts = 0
        fun walk(scene: SceneSpec, depth: Int) {
            val model = HandAssembly(scene)
            val poses = PoseEngine.poses(scene, ViewMode.Free(0f))
            levels++
            for (p in poses) {
                parts++
                val f = frame.copy(center = p.position)
                assertTrue(model.press(down, p, f))
                model.move(down.copy(point = shift, time = 110))
                assertEquals(p, model.socket(p.partId))
                assertEquals(Action.PARK, model.release(1, 230, 0))
                val lifted = model.apply(poses, poses, 0).first { it.partId == p.partId }
                assertTrue((lifted.position - p.position - shift).length() < .0001f)
                assertTrue(model.press(down, lifted, f))
                model.move(down.copy(point = shift * -1f, time = 110))
                assertEquals(Action.SNAP, model.release(1, 230, 0, true))
                assertEquals(poses, model.apply(poses, poses, 0))
                assertTrue(model.press(down, p, f))
                store.onModelGesture(scene.id, p.partId, model.release(1, 80, 0))
                val s = store.state.value
                if (s.trail.size > depth) {
                    val child = requireNotNull(s.detail).scene
                    walk(child, depth + 1)
                    store.onModelGesture(child.id, child.parts.first().id, Action.UP)
                } else {
                    val d = requireNotNull(s.detail)
                    assertEquals(p.partId, d.scene.parts[d.selected].id)
                    assertTrue(d.focus.children.isEmpty())
                }
                assertEquals(depth, store.state.value.trail.size)
            }
        }
        for (id in subjects) {
            store.openModel(id)
            runCurrent()
            walk(requireNotNull(store.state.value.model).spec, 0)
        }
        assertEquals(737, levels)
        assertEquals(2290, parts)
        println("Verified $parts parts across $levels scenes")
    }

    @Test
    fun wristAndTranslationRespectRotatedScaledRigAndReleaseAtRest() {
        val f = frame.copy(orientation = Quat4.fromEulerDegrees(23f, 60f, 0f), scale = .5f)
        val twist = Quat4.fromEulerDegrees(0f, 0f, 63f)
        assertTrue(hands.press(down, home.first(), f))
        hands.move(down.copy(point = shift, wrist = twist))
        val pose = hands.apply(home, home, 1).first()
        assertTrue((pose.position - home.first().position - f.toLocal(shift)).length() < .0001f)
        val axis = Vec3(1f, 0f, 0f)
        val expected = twist.rotate(f.orientation.rotate(home.first().rotation.rotate(axis)))
        assertTrue((f.orientation.rotate(pose.rotation.rotate(axis)) - expected).length() < .0001f)
        hands.move(down.copy(wrist = twist))
        assertEquals("Release to snap", hands.hint(1))
        assertEquals(Action.SNAP, hands.release(1, 350, 0))
        assertTrue(hands.settling)
        hands.apply(home, home, 200000000)
        assertFalse(hands.settling)
    }

    @Test
    fun separateHandsCannotStealEachOthersPartOrLeaveAnOrphanOnCancel() {
        assertTrue(hands.press(down, home.first(), frame))
        val second = down.copy(id = 2)
        assertFalse(hands.press(second, home.first(), frame))
        assertTrue(hands.press(second, home[1], frame))
        hands.move(down.copy(point = shift))
        hands.move(second.copy(point = shift))
        assertEquals(Action.PARK, hands.release(1, 200, 0))
        hands.cancel()
        assertEquals(Action.NONE, hands.release(2, 300, 0))
        assertFalse(hands.active)
        assertEquals(home[1], hands.apply(home, home, 0)[1])
        assertEquals(1, hands.count)
    }

    @Test
    fun depthIsRequiredForNearPinchAndProjectedForRay() {
        for (direct in listOf(true, false)) {
            val m = HandAssembly(spec)
            val start = down.copy(direct = direct)
            m.press(start, home.first(), frame)
            m.move(start.copy(point = Vec3(.004f, 0f, .08f)))
            assertEquals(if (direct) Action.PARK else Action.SNAP, m.release(1, 150, 0))
        }
    }

    @Test
    fun stillHoldGoesUpOrRecoversLoosePartAndDelayedDragRotatesInPlace() {
        hands.press(down, home.first(), frame)
        hands.move(down.copy(point = Vec3(.003f, 0f, 0f)))
        assertEquals(Action.UP, hands.release(1, 850, 0))
        val ray = down.copy(direct = false)
        hands.press(ray, home.first(), frame)
        hands.move(ray.copy(time = 550, point = shift))
        assertEquals(Action.TURN, hands.release(1, 790, 0))
        val turned = hands.apply(home, home, 0).first()
        assertEquals(home.first().position, turned.position)
        assertTrue(home.first().rotation != turned.rotation)
        hands.press(down, turned, frame)
        assertEquals(Action.SNAP, hands.release(1, 820, 0, true))
        assertFalse(hands.settling)
        assertEquals(home, hands.apply(home, home, 0))
    }

    @Test
    fun parkedPiecesStayStillAndRejoinTheMovingMechanismWhenSnapped() {
        val spread = PoseEngine.poses(spec, ViewMode.Free(1f))
        val rest = spread.first()
        val f = frame.copy(center = rest.position)
        val moved = rest.copy(position = rest.position + shift)
        val spun = rest.copy(
            position = rest.position + Vec3(0f, .01f, 0f),
            rotation = Quat4.fromEulerDegrees(0f, 10f, 0f),
        )
        val live = listOf(spun) + spread.drop(1)
        hands.press(down, rest, f)
        hands.move(down.copy(time = 590, point = shift))
        assertEquals(Action.PARK, hands.release(1, 735, 0))
        val parked = hands.apply(live, spread, 0).first()
        assertTrue((parked.position - moved.position).length() < .0001f)
        for (axis in listOf(Vec3(1f, 0f, 0f), Vec3(0f, 1f, 0f))) {
            assertTrue((rest.rotation.rotate(axis) - parked.rotation.rotate(axis)).length() < .00001f)
        }
        hands.press(down, parked, f)
        assertEquals(Action.SNAP, hands.release(1, 900, 0))
        val seated = hands.apply(live, spread, 210000000).first()
        assertEquals(spun.rotation, seated.rotation)
        assertTrue((seated.position - home.first().position - Vec3(0f, .01f, 0f)).length() < .0001f)
    }

    @Test
    fun trackingGapsDoNotThrowPiecesOffTheBoard() {
        val missing = down.copy(point = Vec3(Float.NaN, 0f, 0f))
        assertFalse(hands.press(missing, home.first(), frame))
        assertFalse(hands.press(down, home.first(), frame.copy(scale = 0f)))
        hands.press(down, home.first(), frame)
        hands.move(missing)
        assertFalse(hands.active)
        hands.move(down.copy(point = Vec3(10f, 10f, 10f)))
        val local = hands.apply(home, home, 0).first().position - frame.center
        assertTrue(local.x < 1 && local.y < 1 && local.z < 1)
    }

    @Test
    fun staleEventsAndGuidedModesNeverOpenDetails() = runTest {
        val store = harness(configured = false).store
        store.openModel(spec.id)
        runCurrent()
        store.onModelGesture("stale", spec.parts.first().id, Action.OPEN)
        assertNull(store.state.value.detail)
        store.enterSteps()
        assertFalse(store.state.value.directHands)
        store.onModelGesture(spec.id, spec.parts.first().id, Action.OPEN)
        assertNull(store.state.value.detail)
    }
}
