package com.lennie.exploded.state

import com.lennie.exploded.domain.Anatomy
import com.lennie.exploded.domain.Detail
import com.lennie.exploded.domain.InspectionLens
import org.junit.Assert.assertTrue
import org.junit.Test

class LensTest {
    @Test fun projectAllSubjects() {
        for (id in listOf("jet_engine", "golden_gate", "computer", "song", "paper")) {
            val p = TestSpecs.load(id).parts.first()
            val d = Detail("${id}_${p.id}", requireNotNull(Anatomy.section(id, p)))
            val faces = InspectionLens.project(d, 30f)
            assertTrue(faces.isNotEmpty() && faces.all { it.light in 0f..1f && it.a.z.isFinite() })
            assertTrue(InspectionLens.reference(d.key, 5).contains("Example"))
        }
    }
}
