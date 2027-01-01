package com.lennie.exploded.state

import com.lennie.exploded.domain.Anatomy
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.Quat4
import com.lennie.exploded.domain.ResearchPaper
import com.lennie.exploded.domain.Score
import com.lennie.exploded.domain.Study
import com.lennie.exploded.domain.ViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResearchPaperTest {
    private val paper = TestSpecs.load("paper")

    @Test fun eachSectionHasAnOverviewAndThreeInspectableFigures() {
        assertEquals(6, paper.steps.size)
        assertEquals(24, paper.parts.size)
        assertTrue(paper.steps.all { it.partIds.size == 4 })
        assertEquals(paper.parts.map { it.id }, paper.steps.flatMap { it.partIds })
        for (part in paper.parts) {
            val node = requireNotNull(Anatomy.section("paper", part))
            assertEquals(3, node.children.size)
            assertTrue(node.children.all { it.children.isNotEmpty() })
        }
        ResearchPaper.binding().values.forEach { mesh ->
            assertTrue(mesh.vertices.size in 3..65535)
            assertTrue(mesh.indices.all { it in mesh.vertices.indices })
        }
    }

    @Test fun figuresMatchTheOriginalScore() {
        val score = Score()
        val baseline = Study().analyze(score)
        assertEquals(19, baseline.counts.sum())
        assertEquals(13, baseline.coverage)
        assertEquals(listOf(2, 8, 14), (1..16).filter { baseline.counts[it - 1] == 0 })
        assertEquals(4096, baseline.distribution.sum())
        assertEquals(1504, baseline.distribution.drop(13).sum())
        assertEquals(listOf(12, 12, 11, 10), List(4) { Study(excluded = it).analyze(score).coverage })
    }

    @Test fun explodedFiguresClearEachOtherAtTheHomeAngle() {
        val boxes = PoseEngine.poses(paper, ViewMode.Free(1f)).map { pose ->
            val rotation = Quat4.fromEulerDegrees(5f, if (pose.position.x < 0) -5f else 5f, 0f)
            val points = ResearchPaper.layers(pose.partId).values.flatMap { mesh ->
                mesh.vertices.map { pose.position + rotation.rotate(it) }
            }
            listOf(points.minOf { it.x }, points.maxOf { it.x }, points.minOf { it.y }, points.maxOf { it.y })
        }
        boxes.forEachIndexed { i, a ->
            for (b in boxes.take(i)) {
                assertTrue(a[1] < b[0] || b[1] < a[0] || a[3] < b[2] || b[3] < a[2])
            }
        }
    }
}
