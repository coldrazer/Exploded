package com.lennie.exploded.state

import com.lennie.exploded.domain.Afterglow
import com.lennie.exploded.domain.Anatomy
import com.lennie.exploded.domain.Bench
import com.lennie.exploded.domain.Fields
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.Score
import com.lennie.exploded.domain.SongRack
import com.lennie.exploded.domain.ViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongRackTest {
    private val song = TestSpecs.load("song")

    @Test
    fun everyModuleRoutesToItsOwnStemAndCanOpenInside() {
        assertEquals(20, song.parts.size)
        assertEquals(5, song.steps.size)
        val ids = song.parts.map { it.id }
        assertEquals(ids, song.steps.flatMap { it.partIds })
        assertEquals(ids.toSet(), Fields.field("Spectrum", Bench()).weights.keys)
        assertNull(SongRack.solo(null))
        song.parts.chunked(4).forEach { stage ->
            assertEquals(Afterglow.pattern.keys.toList(), stage.map { SongRack.track(it.id) })
            stage.forEachIndexed { row, module ->
                val score = Score(solo = SongRack.solo(module.id))
                assertEquals(listOf(row), (0..3).filter { score.gains(it).first > 0 })
                val section = requireNotNull(Anatomy.section("song", module))
                assertTrue(section.children.all { it.children.isNotEmpty() })
            }
        }
    }

    @Test
    fun fourRowsRemainAlignedAcrossFiveColumns() {
        for (spread in listOf(0f, .5f, 1f)) {
            val poses = PoseEngine.poses(song, ViewMode.Free(spread))
            assertEquals(20, poses.map { it.position }.distinct().size)
            for (row in 0..3) {
                val track = poses.filterIndexed { index, _ -> index % 4 == row }
                track.zipWithNext { a, b ->
                    assertEquals(a.position.y, b.position.y, .0001f)
                    assertTrue(a.position.x < b.position.x)
                }
            }
        }
    }
}
