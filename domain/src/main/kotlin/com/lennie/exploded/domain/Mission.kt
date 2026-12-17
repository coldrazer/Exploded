package com.lennie.exploded.domain

data class Mission(
    val subject: String,
    val timed: Boolean,
    val start: Long,
    val lifted: Boolean = false,
    val repaired: Boolean = false,
    val mistakes: Int = 0,
    val complete: Boolean = false,
    val feedback: String = "",
) {
    data class Case(
        val target: String,
        val symptom: String,
        val question: String,
        val answers: List<String>,
        val correct: Int,
    )
    val case get() = cases.getValue(subject)
    val badge get() = subject + if (timed)"/timed" else "/guided"
    fun remaining(now: Long) = (60 - ((now - start).coerceAtLeast(0) / 1000)).coerceAtLeast(0)
    fun expired(now: Long) = !complete && timed && remaining(now) == 0L

    fun handle(part: String, action: HandAssembly.Action, now: Long): Mission {
        if (complete || expired(now) || action == HandAssembly.Action.NONE) return this
        if (repaired) {
            if (part != case.target || action !in setOf(HandAssembly.Action.PARK, HandAssembly.Action.TURN)) return this
            return copy(repaired = false, lifted = true, feedback = "Seat the piece again before answering.")
        }
        if (part != case.target) {
            return copy(
                mistakes = mistakes + 1,
                feedback = "Different component. Trace the symptom again.",
            )
        }
        return when {
            action == HandAssembly.Action.PARK -> copy(lifted = true, feedback = "Now snap this piece home.")
            action == HandAssembly.Action.SNAP && lifted -> copy(
                repaired = true,
                feedback = "Seated. Check your reasoning.",
            )
            else -> copy(
                feedback = if (lifted)"Hold still and release to return it." else "Pull it free before reseating.",
            )
        }
    }
    fun assess(option: Int, now: Long): Mission {
        if (expired(now) || !repaired || complete)return this
        return if (option == case.correct) {
            copy(complete = true, feedback = "Passed")
        } else {
            copy(mistakes = mistakes + 1, feedback = "Review the symptom and try again.")
        }
    }
    companion object {
        val cases = mapOf(
            "jet_engine" to Case(
                "fan", "The front rotor no longer accelerates bypass air.",
                "What does the missing rotor accelerate?", listOf("Fuel", "Bypass air", "Oil"), 1,
            ),
            "golden_gate" to Case(
                "deck", "The roadway surface no longer carries traffic.",
                "Where does vehicle weight first enter the structure?", listOf("Deck", "Tower", "Anchorage"), 0,
            ),
            "computer" to Case(
                "fan", "Heat is building up because forced airflow has stopped.",
                "What does restored airflow improve?", listOf("Storage capacity", "Clock accuracy", "Heat transfer"), 2,
            ),
            "song" to Case(
                "kick", "The pulse on beats 1, 2, 3 and 4 is missing.",
                "How far apart are those hits in sixteenth notes?", listOf("Four", "Two", "Eight"), 0,
            ),
            "paper" to Case(
                "data", "The observations used to compute the counts have disappeared.",
                "Why retain observations?", listOf("To prove a claim", "To verify results", "To erase bias"), 1,
            ),
        )
    }
}
