package com.lennie.exploded.state

enum class EnvironmentMode(val label: String) {
    SUBJECT("Subject-specific"),
    LAB("Futuristic lab"),
    INFINITY("Infinity studio"),
    ;

    fun backdrop(subject: String?): Backdrop = when (this) {
        LAB -> Backdrop.LAB
        INFINITY -> Backdrop.INFINITY
        SUBJECT -> when (subject) {
            "jet_engine", "rocket_engine" -> Backdrop.HANGAR
            "golden_gate", "wind_turbine" -> Backdrop.BAY
            "computer", "computer_mouse", "smartphone", "hard_drive", "dc_motor", "flashlight" -> Backdrop.ELECTRONICS
            "song" -> Backdrop.RECORDING
            "paper", "ballpoint_pen" -> Backdrop.LIBRARY
            "mechanical_watch", "camera_lens" -> Backdrop.INFINITY
            else -> Backdrop.LAB
        }
    }
}

enum class Backdrop {
    HANGAR,
    BAY,
    ELECTRONICS,
    RECORDING,
    LIBRARY,
    LAB,
    INFINITY, ;

    val walkable get() = this == BAY || this == LAB || this == HANGAR || this == ELECTRONICS
}
