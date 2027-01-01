package com.lennie.exploded.domain

internal fun paperSections(): Map<String, List<Element>> {
    val unit = item(
        "Unit of analysis",
        "steps",
        "The observation is one sixteenth-note position within a bar.",
        item("Bar", "page", "Four beats define a 2.5 second cycle at 96 BPM."),
        item(
            "Slot",
            "steps",
            "Divide the same two and a half seconds into progressively smaller intervals.",
            item("Quarter grid", "grid", "Four beats divide the bar into intervals of 625 ms."),
            item("Eighth grid", "grid", "Eight intervals each last 312.5 ms."),
            item("Sixteenth grid", "grid", "The study uses 16 slots, each lasting 156.25 ms."),
        ),
        item(
            "Onset",
            "pulse",
            "Count only the start of a note. Sound continuing from a previous step adds no new start.",
        ),
    )
    val tracks = item(
        "Track records",
        "grid",
        "Read the original score one instrument at a time.",
        item(
            "Kick and hat",
            "steps",
            "The two percussion patterns alternate without any shared starts.",
            item("Kick row", "steps", "The kick marks 1, 5, 9 and 13."),
            item("Hat row", "steps", "Moving each kick two positions later gives 3, 7, 11 and 15."),
            item("Drum union", "steps", "The two rows together occupy the eight odd positions."),
        ),
        item("Bass", "bass", "The six bass starts fall on 1, 4, 7, 9, 12 and 15."),
        item("Lead", "lead", "Melody starts fall on 3, 6, 10, 13 and 16."),
    )
    val count = item(
        "Count starts",
        "steps",
        "Sum the four binary track rows column by column.",
        tracks,
        item("Totals", "chart", "The original rows contribute 4 + 4 + 6 + 5 = 19 starts."),
        item(
            "Overlap",
            "grid",
            "At slot 1 the kick and bass both start. This adds two events but only one occupied position.",
        ),
    )
    val coverage = item(
        "Occupied slots",
        "coverage",
        "Reduce each column to a yes or no before counting.",
        count,
        item(
            "Union",
            "coverage",
            "Mark a position occupied if any row starts there. This gives 13 distinct positions.",
        ),
        item("Complement", "gaps", "The remaining positions are 2, 8 and 14. Three divided by 16 gives 18.75%."),
    )
    val claim = item(
        "Testable statement",
        "page",
        "At least one sixteenth-note position has no new start.",
        unit,
        item("Prediction", "gaps", "The complement of the occupied set should contain at least one position."),
        item(
            "Falsifier",
            "coverage",
            "A pattern covering all 16 slots rejects this claim for that pattern. Try filling the gaps in Song Lab.",
        ),
    )
    val nullModel =
        item(
            "Phase comparison",
            "chart",
            "A second question asks how unusual this amount of coverage is under independent shifts.",
            item("Reference", "steps", "Lock the kick to the original grid so the overall phase stays fixed."),
            item(
                "Circular shifts",
                "ring",
                "Rotate the other three tracks independently by 0–15 steps. Their internal spacing is preserved.",
            ),
            item(
                "Enumeration",
                "grid",
                "16 × 16 × 16 gives 4,096 alignments. Repeated alignments keep their multiplicity.",
            ),
        )
    val tail = item(
        "Upper tail",
        "chart",
        "Measure the share of alignments at least as dense as the observed pattern.",
        nullModel,
        coverage,
        item(
            "Interpretation",
            "page",
            "This comparison depends on the chosen phase model. It does not estimate how often all songs leave gaps.",
        ),
    )
    val bias =
        item(
            "Limits of inference",
            "page",
            "Sound, notation and a listener’s experience answer different questions.",
            item("Sustain", "decay", "An earlier note may ring across an empty grid slot."),
            item("Resolution", "grid", "A coarser time grid can merge two separate starts into one occupied position."),
            item(
                "Scope",
                "page",
                "Repeating one pattern four times still gives only one example of a song.",
            ),
        )
    val addition = item(
        "Layer order",
        "chart",
        "Combine masks in playback order. The total can increase only at a previously empty slot.",
        tracks,
        item("With bass", "coverage", "Adding bass to percussion fills two new slots, taking coverage to ten."),
        item("With lead", "coverage", "The melody adds three more positions, reaching thirteen."),
    )
    val remove = item(
        "Leave one out",
        "chart",
        "Omit each track in turn while the other three keep their original timing.",
        addition,
        item(
            "Remaining coverage",
            "chart",
            "From left to right, omit kick, hat, bass and lead. Coverage is 12, 12, 11 and 10.",
        ),
        item(
            "Unique positions",
            "chart",
            "Only one kick, one hat, two bass and three lead starts occupy a slot alone.",
        ),
    )
    val timing = item(
        "Timing check",
        "steps",
        "The same loop can be indexed in beats, slots or elapsed time.",
        unit,
        item("Beat markers", "pulse", "There are four equally spaced quarter notes per bar."),
        item("Elapsed time", "chart", "Each step adds 156.25 ms, reaching 2.5 seconds at the end of the bar."),
    )
    val replication = item(
        "Replication",
        "grid",
        "Keep the original result and compare it with a deliberately changed input.",
        coverage,
        item(
            "Shifted bass",
            "bass",
            "Move bass starts one position later. A start past the end wraps to the beginning.",
        ),
        item(
            "Changed gaps",
            "gaps",
            "Recompute the empty positions with the shifted bass and the other three rows fixed.",
        ),
    )
    val decision = item(
        "Decision rule",
        "grid",
        "Look for at least one zero in the final occupancy row.",
        claim,
        item("One gap example", "gaps", "An illustrative pattern with a gap at slot 16 satisfies the prediction."),
        item("Full example", "coverage", "A start in every position would contradict the prediction."),
    )
    return mapOf(
        "tempo" to listOf(timing, unit, tracks),
        "grid" to listOf(unit, timing, count),
        "voices" to listOf(tracks, addition, remove),
        "prediction" to listOf(claim, decision, coverage),
        "counterexample" to listOf(decision, claim, replication),
        "onset" to listOf(unit, bias, timing),
        "align" to listOf(timing, tracks, addition),
        "union" to listOf(addition, count, coverage),
        "shifts" to listOf(nullModel, replication, tail),
        "drums" to listOf(tracks, timing, addition),
        "bassline" to listOf(tracks, addition, replication),
        "melody" to listOf(addition, tracks, remove),
        "events" to listOf(tracks, count, addition),
        "coverage" to listOf(count, coverage, remove),
        "gaps" to listOf(coverage, decision, bias),
        "tail" to listOf(nullModel, tail, bias),
        "sensitivity" to listOf(remove, addition, replication),
        "scope" to listOf(bias, replication, tail),
        "question" to listOf(unit, claim, bias),
        "hypothesis" to listOf(claim, coverage, nullModel),
        "method" to listOf(unit, count, nullModel),
        "data" to listOf(tracks, count, coverage),
        "results" to listOf(count, coverage, tail),
        "limits" to listOf(claim, bias, tail),
    )
}
