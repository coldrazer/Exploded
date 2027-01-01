package com.lennie.exploded.domain

internal fun musicSections(): Map<String, List<Element>> {
    val clock = item(
        "Step clock",
        "steps",
        "The 96 BPM grid places four sixteenth notes inside one quarter note.",
        item("Beat", "pulse", "60 seconds divided by 96 gives 625 ms per beat."),
        item(
            "Subdivision",
            "steps",
            "Divide 625 ms by four to place steps 156.25 ms apart.",
            item("Quarter notes", "pulse", "Four equally spaced pulses give the beat."),
            item("Eighth notes", "pulse", "Add one pulse between adjacent beats to double the rate."),
            item("Sixteenths", "grid", "All 16 slots are available for triggers, even when most are empty."),
        ),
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
        item(
            "Phase",
            "ring",
            "Each turn spans two pi radians. Compare the same sine wave at three starting angles.",
            item("Zero degrees", "wave", "The trace begins at zero and rises."),
            item("Quarter cycle", "wave", "A 90 degree offset starts at the positive peak."),
            item("Half cycle", "wave", "An inverted copy cancels the original when both are added at equal gain."),
        ),
        item("Amplitude", "wave", "Multiplying the sinusoid by a gain controls the sample magnitude."),
    )
    fun envelope(decay: Int) = item(
        "Amplitude envelope",
        "decay",
        "Exponential decay reduces amplitude to about 37% after ${1000 / decay} ms.",
        item(
            "Attack",
            "wave",
            "Zoom into the first 10 ms to see how the fade softens an abrupt start.",
            item("Input", "wave", "A test tone starting near its peak would jump suddenly from silence."),
            item("Ramp", "decay", "The fade multiplier reaches one after 2.5 ms."),
            item("Windowed tone", "wave", "The product begins smoothly at zero and then follows the input."),
        ),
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
    val balance = item(
        "Pan law",
        "wave",
        "The center sends a full copy to each channel. Moving the pan reduces one side.",
        item("Left", "wave", "At hard left, the plotted left channel receives the full track."),
        item("Half right", "wave", "Panning halfway right cuts the left amplitude in half."),
        item("Right", "wave", "At hard right, the left channel is silent. Only the right channel receives this track."),
    )
    val level = item(
        "Gain stage",
        "steps",
        "Gain multiplies every sample before the tracks are added.",
        item("Mute", "grid", "A multiplier of zero removes the contribution without stopping the clock."),
        item("Half level", "wave", "Half the sample amplitude is about six decibels lower."),
        item("Unity", "wave", "A multiplier of one leaves this track unchanged."),
    )
    val limit = item(
        "Output ceiling",
        "wave",
        "When the sum exceeds the PCM range the player clamps it.",
        item("Headroom", "wave", "Space above the peak lets another signal add without clipping."),
        item("Overload", "wave", "Peaks from several tracks can line up and exceed the range together."),
        item("Clipped output", "wave", "Flattened peaks change the shape and introduce extra harmonics."),
    )
    val samples = item(
        "Digital samples",
        "steps",
        "A continuous-looking trace consists of individual amplitude readings.",
        clock,
        item("Quantization", "grid", "Signed 16-bit PCM has 65,536 possible values for each channel."),
        item("Interleaving", "steps", "The player writes left then right for each successive frame."),
    )
    val loop = item(
        "Loop boundary",
        "ring",
        "The four-bar buffer wraps after ten seconds.",
        clock,
        item("Overlap", "wave", "A late note can still be ringing when the next bar starts."),
        item("Wrap", "wave", "The end of a note crossing the fourth bar is added to the start of the buffer."),
    )
    return buildMap {
        for (track in Afterglow.pattern.keys) {
            val timing = if (track == "kick" || track == "hat") onset else notes
            val source = when (track) {
                "kick" -> pitch
                "hat" -> noise
                else -> harmonic(track == "bass")
            }
            val shape = envelope(Afterglow.decay(track))
            put(track, listOf(timing, source, shape, pan))
            put("${track}_source", listOf(timing, source, samples))
            put("${track}_env", listOf(onset, shape, loop))
            put("${track}_mix", listOf(level, balance, pan))
            put("${track}_out", listOf(pan, limit, samples, loop))
        }
    }
}
