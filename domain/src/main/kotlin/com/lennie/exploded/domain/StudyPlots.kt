package com.lennie.exploded.domain

import kotlin.math.exp

/** The same concept has the same plot wherever it occurs in the inspection tree. */
internal object StudyPlots {
    private val evidence = ResearchPaper.evidence
    private val counts = evidence.counts
    private val rows = Afterglow.pattern.values.toList()
    private val distribution = evidence.distribution.map { it.toDouble() / evidence.distribution.max() }
    private val shifted = Study(shift = 1).analyze(Score()).counts
    private fun mask(test: (Int) -> Boolean) = List(16) { if (test(it)) 1.0 else 0.0 }

    fun series(title: String): List<Double> = when (title) {
        "Unit of analysis", "Slot", "Sixteenth grid", "Falsifier", "Full example" -> List(16) { 1.0 }
        "Bar", "Quarter grid", "Timing check", "Beat markers", "Reference", "Kick row" -> mask { it in rows[0] }
        "Eighth grid", "Drum union", "Kick and hat" -> mask { it % 2 == 0 }
        "Hat row" -> mask { it in rows[1] }
        "Bass" -> mask { it in rows[2] }
        "Lead" -> mask { it in rows[3] }
        "Elapsed time" -> List(16) { (it + 1) / 16.0 }
        "Onset", "Count starts" -> counts.map { it / 2.0 }
        "Track records", "Totals" -> rows.map { it.size / 6.0 }
        "Overlap" -> mask { counts[it] > 1 }
        "Layer order" -> rows.indices.map { rows.take(it + 1).flatten().distinct().size / 16.0 }
        "With bass" -> mask { it in rows[0] || it in rows[1] || it in rows[2] }
        "Occupied slots", "Union", "With lead", "Scope", "Replication" -> mask { counts[it] > 0 }
        "Testable statement", "Prediction", "Complement", "Decision rule" -> mask { counts[it] == 0 }
        "One gap example" -> mask { it != 15 }
        "Phase comparison", "Enumeration" -> distribution
        "Circular shifts", "Shifted bass" -> mask { (it + 15) % 16 in rows[2] }
        "Changed gaps" -> mask { shifted[it] == 0 }
        "Upper tail", "Interpretation" -> distribution.mapIndexed { i, p -> if (i >= evidence.coverage) p else 0.0 }
        "Limits of inference", "Sustain" -> List(97) { exp(-it / 29.0) }
        "Resolution" -> counts.chunked(2).map { it.sum() / 4.0 }
        "Leave one out", "Remaining coverage" -> ResearchPaper.without.map { it / 16.0 }
        "Unique positions" -> ResearchPaper.without.map { (evidence.coverage - it) / 3.0 }
        else -> error("Missing study plot $title")
    }
}
