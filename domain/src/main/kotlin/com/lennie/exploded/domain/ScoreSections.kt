package com.lennie.exploded.domain

internal fun musicSections(): Map<String, List<Element>> {
    val clock = item(
        "Step clock",
        "steps",
        "The 96 BPM grid places four sixteenth notes inside one quarter note.",
        item("Beat", "pulse", "60 seconds divided by 96 gives 625 ms per beat."),
        item("Subdivision", "steps", "Divide 625 ms by four to place steps 156.25 ms apart."),
        item("Loop", "ring", "Sixteen steps make one 2.5 second bar. Four bars wrap after 10 seconds."),
    )
    val onset = item(
        "Note trigger",
        "pulse",
        "A set bit in the track pattern schedules a new sound on the grid.",
        clock,
        item("Pattern mask", "grid", "Each row has 16 yes or no decisions. Several rows can fire together."),
        item(
            "Sample index",
            "steps",
            "Step time multiplied by the sample rate gives the position in the audio buffer.",
        ),
    )
    val sine = item(
        "Sine oscillator",
        "wave",
        "Each sample evaluates a sinusoid at the current phase.",
        item("Frequency", "pulse", "A frequency of 440 Hz completes 440 cycles per second."),
        item("Phase", "ring", "Each turn spans two pi radians. Uniform phase advance gives a constant pitch."),
        item("Amplitude", "wave", "Multiplying the sinusoid by a gain controls the sample magnitude."),
    )
    fun envelope(decay: Int) = item(
        "Amplitude envelope",
        "decay",
        "Exponential decay reduces amplitude to about 37% after ${1000 / decay} ms.",
        item("Attack", "wave", "A short ramp reaches full gain at 2.5 ms to reduce abrupt edges."),
        item("Decay", "decay", "The gain follows exp(−$decay × time in seconds). The tail falls steeply at first."),
        item("Tail", "steps", "A final fade reaches zero at 0.6 s. A tail crossing the loop end wraps to its start."),
    )
    val pan = item(
        "Stereo output",
        "wave",
        "Lab mixes four synthesized stems into a left and a right sample.",
        item("Level", "steps", "At 50% level, each sample is multiplied by one half."),
        item("Pan", "wave", "Moving right attenuates the left channel. Center passes both at the same gain."),
        item("PCM limit", "grid", "The summed channels are clamped to the signed 16-bit range before playback."),
    )
    val pitch =
        item(
            "Kick sweep",
            "decay",
            "The phase curve speeds through early cycles, then settles toward a 52 Hz tone.",
            sine,
            item("Transient", "pulse", "The exponential term gives an initial instantaneous frequency of 176.8 Hz."),
            item("Pitch tail", "decay", "The extra frequency decays with a 1/52 second time constant."),
        )
    val noise = item(
        "Noise source",
        "noise",
        "A seeded sequence creates a repeatable, non-tonal burst.",
        item("Seed", "grid", "Starting with 96 keeps repeated renders deterministic."),
        item("White noise", "noise", "The generator gives values from −0.5 up to, but excluding, +0.5."),
        item(
            "Difference filter",
            "pulse",
            "Subtract the previous sample. Slow changes shrink and fast changes stand out.",
        ),
    )
    fun harmonic(bass: Boolean) = item(
        "Harmonic stack",
        "wave",
        "Sine components add before the envelope shapes each note.",
        sine,
        item(
            "Second partial",
            if (bass) "octave" else "detuned",
            if (bass) {
                "A tone at twice the root contributes 27% of the base amplitude."
            } else {
                "A frequency ratio of 2.003 adds a slight detuning at 38% amplitude."
            },
        ),
        item(
            "Combined signal",
            if (bass) "bassSum" else "leadSum",
            if (bass) {
                "The fundamental and octave repeat together with a richer waveform."
            } else {
                "A third partial at three times the base frequency contributes another 19%."
            },
        ),
    )
    val notes = item(
        "Pitch sequence",
        "steps",
        "MIDI note numbers become frequencies relative to note 69 at 440 Hz.",
        item("Semitone", "wave", "Each step in pitch multiplies frequency by the twelfth root of two."),
        item("Octave", "wave", "Adding 12 to the note number doubles the frequency."),
        item("Bar change", "steps", "A four-bar progression changes the pitch choices while the onset grid repeats."),
    )
    return mapOf(
        "kick" to listOf(onset, pitch, envelope(13), pan),
        "hat" to listOf(onset, noise, envelope(45), pan),
        "bass" to listOf(notes, harmonic(true), envelope(10), pan),
        "lead" to listOf(notes, harmonic(false), envelope(7), pan),
    )
}

internal fun paperSections(): Map<String, List<Element>> {
    val unit = item(
        "Unit of analysis",
        "steps",
        "The observation is one sixteenth-note position within a bar.",
        item("Bar", "page", "Four beats define a 2.5 second cycle at 96 BPM."),
        item("Slot", "steps", "Number the 16 subdivisions from 1 to 16. The code uses 0 to 15."),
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
        item("Kick and hat", "steps", "Kick starts on 1, 5, 9 and 13. Hat starts on 3, 7, 11 and 15."),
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
    return mapOf(
        "question" to listOf(unit, claim, bias),
        "hypothesis" to listOf(claim, coverage, nullModel),
        "method" to listOf(unit, count, nullModel),
        "data" to listOf(tracks, count, coverage),
        "results" to listOf(count, coverage, tail),
        "limits" to listOf(claim, bias, tail),
    )
}
