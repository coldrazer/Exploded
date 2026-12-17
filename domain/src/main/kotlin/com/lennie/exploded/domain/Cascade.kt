package com.lennie.exploded.domain

import kotlin.math.sin

/** Reversible, qualitative cause-and-effect demonstrations. Never edits the source scene. */
data class Cascade(val subject: String, val step: Int = 0, val running: Boolean = false, val audible: Boolean = true) {
    data class Path(val trigger: String, val ids: List<String>, val effects: List<String>)
    val path get() = cases.getValue(subject)
    val damaged get() = path.ids.take(step)
    val message get() = path.effects.getOrNull(step - 1) ?: "Baseline · all links intact"
    fun seek(index: Int, play: Boolean = false) = copy(step = index.coerceIn(0, 3), running = play && index < 3)
    fun mix() = Score(
        levels = listOf(if (step >= 2)0 else 100, 100, if (step >= 1)0 else 100, if (step >= 3)0 else 100),
    )
    fun deform(poses: List<PartPose>, wave: Float): List<PartPose> {
        if (step == 0) return poses
        return poses.map { p ->
            val i = damaged.indexOf(p.partId)
            if (i < 0) return@map p
            val wobble = sin(wave * 12f) * .009f
            val offset = when {
                i == 0 -> Vec3(0f, .065f, .085f)
                subject == "golden_gate" -> Vec3(0f, -.018f * step, 0f)
                subject == "jet_engine" -> Vec3(0f, wobble, -wobble)
                else -> Vec3(.015f * i, .012f * i, .025f * i)
            }
            p.copy(position = p.position + offset)
        }
    }
    companion object {
        val cases = mapOf(
            "jet_engine" to Path(
                "Unbalance the fan", listOf("fan", "shaft", "lp_compressor"),
                listOf("Fan load fluctuates.", "The shaft vibrates.", "Compressor flow becomes uneven."),
            ),
            "golden_gate" to Path(
                "Sever a cable", listOf("cables", "hangers", "deck"),
                listOf("Cable support is lost.", "Hanger forces redistribute.", "The unsupported deck sags."),
            ),
            "computer" to Path(
                "Stop cooling", listOf("fan", "cpu", "gpu"),
                listOf("Airflow falls.", "CPU temperature rises.", "Shared thermal limits reduce GPU headroom."),
            ),
            "song" to Path(
                "Strip the mix", listOf("bass", "kick", "lead"),
                listOf("Bass drops out.", "Kick no longer marks the beat.", "Only the hi-hat remains."),
            ),
            "paper" to Path(
                "Withdraw the data", listOf("data", "results", "hypothesis"),
                listOf("Raw observations are missing.", "Counts cannot be verified.", "The claim loses support."),
            ),
        )
    }
}
