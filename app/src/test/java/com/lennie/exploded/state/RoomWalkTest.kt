package com.lennie.exploded.state

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RoomWalkTest {
    @Test
    fun guidedRouteClosesAndClearsTheFurniture() {
        val walk = RoomWalk(started = 0L)
        val end = walk.sample(RoomWalk.PERIOD)
        assertEquals(0f, end.x, .001f)
        assertEquals(2.65f, end.z, .001f)
        for (tick in 0..720) {
            val p = walk.sample(RoomWalk.PERIOD * tick / 720)
            assertTrue(p.clear)
            assertFalse(p.touring)
        }
    }

    @Test
    fun manualStepsStopAtThePadBenchesAndGlass() {
        var p = RoomWalk()
        repeat(12) { p = p.step(.32f, 0f) }
        assertTrue(p.z in 1.2f..1.52f)
        repeat(30) { p = p.step(-.32f, 0f) }
        assertTrue(p.z in 3.18f..3.5f)
        val beside = RoomWalk(x = 1.77f, z = -.5f)
        assertEquals(beside, beside.step(0f, .32f))
        assertTrue(beside.turn(4).step(-.32f, 0f).x < beside.x)
    }

    @Test
    fun leavingLabEndsWalkAndPreservesSubject() = runTest {
        val h = harness()
        h.store.setEnvironment(EnvironmentMode.LAB)
        h.store.walkRoom(RoomWalk())
        h.store.setEnvironment(EnvironmentMode.SUBJECT)
        assertEquals(null, h.store.state.value.roomWalk)
        assertEquals("jet_engine", h.store.state.value.model?.id)
    }

    @Test
    fun hangarTourAvoidsCartStairsAndExhibit() {
        val walk = RoomWalk(room = Backdrop.HANGAR, started = 0L)
        for (tick in 0..720) {
            val eye = walk.sample(RoomWalk.PERIOD * tick / 720)
            assertEquals(Backdrop.HANGAR, eye.room)
            assertTrue("Blocked at $eye", eye.clear)
        }
        assertEquals(walk.sample(0L), walk.sample(RoomWalk.PERIOD))
    }

    @Test
    fun hangarStepsCanCrossTheLabBoundaryButStopAtEquipment() {
        val start = RoomWalk(room = Backdrop.HANGAR)
        val aisle = start.copy(x = -3.3f, z = -.72f)
        assertEquals(aisle, aisle.step(.32f, 0f))
        val stairs = start.copy(x = 3f, z = -2.8f)
        assertEquals(stairs, stairs.step(.32f, 0f))
        val open = start.copy(z = 4f)
        assertTrue(open.step(0f, .32f).x > 0f)
        assertFalse(start.copy(z = 7.1f).clear)
    }

    @Test
    fun pcCircuitStaysClearOfTheBenchAndPerimeter() {
        val room = EnvironmentMode.SUBJECT.backdrop("computer")
        assertEquals(Backdrop.ELECTRONICS, room)
        assertTrue(room.walkable)
        val walk = RoomWalk(room = room, started = 0L)
        for (tick in 0..720) {
            val eye = walk.sample(RoomWalk.PERIOD * tick / 720)
            assertTrue("Blocked at $eye", eye.clear)
            assertEquals(room, eye.room)
        }
        assertEquals(walk.sample(0L), walk.sample(RoomWalk.PERIOD))
        val edge = RoomWalk(z = 1.2f, room = room)
        assertEquals(edge, edge.step(.32f, 0f))
        val aisle = edge.copy(x = -2.66f, z = 0f)
        assertEquals(aisle, aisle.step(0f, -.32f))
        assertTrue(aisle.step(.32f, 0f).z < 0f)
    }

    @Test
    fun bayLapAndManualStepsRespectPierFurniture() {
        val room = EnvironmentMode.SUBJECT.backdrop("golden_gate")
        assertEquals(Backdrop.BAY, room)
        assertTrue(room.walkable)
        val route = RoomWalk(room = room, started = 0L)
        for (tick in 0..720) {
            val eye = route.sample(RoomWalk.PERIOD * tick / 720)
            assertTrue("Blocked at $eye", eye.clear)
        }
        assertEquals(route.sample(0L), route.sample(RoomWalk.PERIOD))
        val viewer = RoomWalk(3.18f, -1.75f, room = room)
        assertEquals(viewer, viewer.step(.32f, 0f))
        for (side in listOf(-1f, 1f)) {
            assertFalse(route.copy(x = 3.6f * side, z = 1.6f * side).clear)
            assertFalse(route.copy(z = 4f * side).clear)
            assertFalse(route.copy(z = .75f * side).clear)
        }
    }

    @Test
    fun studioRouteAvoidsConsoleAndLounge() {
        val room = EnvironmentMode.SUBJECT.backdrop("song")
        assertEquals(Backdrop.RECORDING, room)
        assertTrue(room.walkable)
        val route = RoomWalk(room = room, started = 0L)
        for (tick in 0..720) {
            val pose = route.sample(RoomWalk.PERIOD * tick / 720)
            assertTrue("Blocked at $pose", pose.clear)
        }
        assertEquals(route.sample(0L), route.sample(RoomWalk.PERIOD))
        val start = RoomWalk(room = room)
        assertEquals(start, start.step(-.32f, 0f))
        val desk = start.copy(z = 1.22f)
        assertEquals(desk, desk.step(.32f, 0f))
        assertTrue(start.copy(x = 3.8f, z = 0f).clear)
        assertFalse(start.copy(x = 4.6f, z = 0f).clear)
        assertFalse(start.copy(x = -3.1f, z = -3.6f).clear)
    }

    @Test
    fun libraryLapPassesBetweenReadingChairsAndLampTables() {
        val room = EnvironmentMode.SUBJECT.backdrop("paper")
        assertEquals(Backdrop.LIBRARY, room)
        assertTrue(room.walkable)
        val route = RoomWalk(room = room, started = 0L)
        for (tick in 0..720) {
            val eye = route.sample(RoomWalk.PERIOD * tick / 720)
            assertTrue("Blocked at $eye", eye.clear)
        }
        assertEquals(route.sample(0L), route.sample(RoomWalk.PERIOD))
        val aisle = RoomWalk(room = room, z = 1.89f)
        assertEquals(aisle, aisle.step(.32f, 0f))
        assertFalse(aisle.copy(x = 1.62f, z = -1.42f).clear)
        assertFalse(aisle.copy(x = 4.45f, z = 0f).clear)
        assertTrue(aisle.copy(x = -3.85f, z = 0f).clear)
    }
}
