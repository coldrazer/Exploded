package com.lennie.exploded.domain

/**
 * Authored bench demonstrations. The stopped drivers describe the visible symptom.
 * The diagnosis comes from the observations, never from generated text.
 */
data class FaultCase(
    val modelId: String,
    val title: String,
    val symptom: String,
    val clue: String,
    val culprit: String,
    val stalled: Set<String>,
    val explanation: String,
)

object FaultLab {
    val cases = listOf(
        FaultCase(
            "jet_engine",
            "Lost thrust",
            "The rear turbine turns, but the fan and its compressor stand still. What broke?",
            "Trace the long link through the center. It carries torque from back to front.",
            "shaft",
            setOf("fan", "spinner", "lp_compressor", "booster", "shaft"),
            "The low-pressure shaft had snapped. Reconnecting it lets the rear turbine drive the fan again.",
        ),
        FaultCase(
            "gearbox",
            "No output",
            "The large middle gear turns. The small pinion behind it and the output gear are still.",
            "Both middle gears have intact teeth. Which part should make them turn together?",
            "intermediate_shaft",
            setOf("intermediate_shaft", "intermediate_pinion", "output_gear", "output_shaft"),
            "The middle shaft broke between its gears. Power now reaches the second stage and the output turns.",
        ),
        FaultCase(
            "centrifugal_pump",
            "Dry outlet",
            "The shaft spins, but the vanes stay still. The inlet is clear. Which part has a stripped hub?",
            "Look inside the casing for the wheel that throws water outwards.",
            "impeller",
            setOf("impeller"),
            "The impeller slipped on the shaft. A new hub locks the vanes to the shaft so they move water again.",
        ),
        FaultCase(
            "dc_motor",
            "Open circuit",
            "The rotor turns freely. The powered upper contact no longer touches the copper ring.",
            "Find the sliding contact above the commutator. Its carbon tip has worn away.",
            "brush_top",
            setOf("shaft", "armature", "commutator"),
            "A fresh upper brush closes the circuit through the commutator. Current in the armature restores torque.",
        ),
    )

    fun forModel(id: String): FaultCase? = cases.firstOrNull { it.modelId == id }
}

enum class RepairPhase { INSPECT, LOCATED, RESTORED }

data class Diagnosis(
    val fault: FaultCase,
    val ruledOut: Set<String> = emptySet(),
    val phase: RepairPhase = RepairPhase.INSPECT,
    val clueVisible: Boolean = false,
) {
    val stopped: Set<String> get() = if (phase == RepairPhase.RESTORED) emptySet() else fault.stalled

    fun test(part: String): Diagnosis = when {
        phase != RepairPhase.INSPECT -> this
        part == fault.culprit -> copy(phase = RepairPhase.LOCATED)
        else -> copy(ruledOut = ruledOut + part)
    }

    fun restore(): Diagnosis = if (phase == RepairPhase.LOCATED) copy(phase = RepairPhase.RESTORED) else this
}
