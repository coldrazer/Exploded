package com.lennie.exploded.scene

import com.lennie.exploded.domain.ColorToken

/** How a part is currently emphasized; each look is a separate shared material. */
enum class Look {
    NORMAL,

    /** Current assembly step, tour focus, parts an answer mentions, challenge hints. */
    CURRENT,

    /** Later assembly steps and challenge parts not yet placed. */
    GHOST,
    SELECTED,

    /** Revealed links of a what-if failure chain (add-on 3). */
    FAILED,

    /** In front of the cutaway plane (add-on 9): nearly invisible but still there for context. */
    CUT,
}

/** Physically based material parameters per color token. sRGB hex, roughness and metallic in 0..1. */
data class Finish(val hex: String, val roughness: Float, val metallic: Float, val opacity: Float = 1f)

object Palette {
    val finishes: Map<ColorToken, Finish> = mapOf(
        ColorToken.METAL to Finish("#DAE9F2", roughness = 0.35f, metallic = 0.62f),
        ColorToken.DARK_METAL to Finish("#87A0AE", roughness = 0.5f, metallic = 0.48f),
        ColorToken.BRASS to Finish("#C9A24A", roughness = 0.35f, metallic = 0.62f),
        ColorToken.COPPER to Finish("#C77B4C", roughness = 0.4f, metallic = 0.62f),
        ColorToken.RUBBER to Finish("#2C2C30", roughness = 0.9f, metallic = 0f),
        ColorToken.PLASTIC to Finish("#E6E2DA", roughness = 0.55f, metallic = 0f),
        ColorToken.GLASS to Finish("#A7D6E8", roughness = 0.1f, metallic = 0f, opacity = 0.45f),
        ColorToken.CERAMIC to Finish("#F3F0E9", roughness = 0.3f, metallic = 0f),
        ColorToken.ACCENT to Finish("#FF802B", roughness = 0.4f, metallic = 0.1f),
    )

    /**
     * Colorblind palette (add-on 20): the warm metals and the accent, which sit close together for
     * red-green color vision, move to Okabe-Ito hues that stay distinct. Neutrals are unchanged.
     */
    val colorblindFinishes: Map<ColorToken, Finish> = finishes + mapOf(
        ColorToken.BRASS to Finish("#E69F00", roughness = 0.35f, metallic = 0.7f),
        ColorToken.COPPER to Finish("#CC79A7", roughness = 0.4f, metallic = 0.6f),
        ColorToken.ACCENT to Finish("#0072B2", roughness = 0.4f, metallic = 0.1f),
        ColorToken.GLASS to Finish("#56B4E9", roughness = 0.1f, metallic = 0f, opacity = 0.45f),
    )

    /** Ghosted parts (later assembly steps) fade to this opacity. */
    const val GHOST_OPACITY = 0.22f
    const val CUT_OPACITY = 0.07f

    /** Linear-space emissive tints for emphasis, as RGB. */
    val CURRENT_GLOW = floatArrayOf(0.30f, 0.14f, 0.05f)
    val SELECTED_GLOW = floatArrayOf(0.22f, 0.09f, 0.018f)
    val FAILED_GLOW = floatArrayOf(0.60f, 0.02f, 0.02f)

    /** Colorblind emphasis: blue for focus, yellow for selection, vermillion-free failure in deep blue. */
    val CB_CURRENT_GLOW = floatArrayOf(0.05f, 0.22f, 0.45f)
    val CB_SELECTED_GLOW = floatArrayOf(0.50f, 0.45f, 0.05f)
    val CB_FAILED_GLOW = floatArrayOf(0.0f, 0.10f, 0.60f)

    fun finish(token: ColorToken, colorblind: Boolean = false): Finish =
        (if (colorblind) colorblindFinishes else finishes).getValue(token)

    fun glow(look: Look, colorblind: Boolean): FloatArray? = when (look) {
        Look.CURRENT -> if (colorblind) CB_CURRENT_GLOW else CURRENT_GLOW
        Look.SELECTED -> if (colorblind) CB_SELECTED_GLOW else SELECTED_GLOW
        Look.FAILED -> if (colorblind) CB_FAILED_GLOW else FAILED_GLOW
        else -> null
    }

    fun opacity(finish: Finish, look: Look): Float = when (look) {
        Look.GHOST -> minOf(finish.opacity, GHOST_OPACITY)
        Look.CUT -> CUT_OPACITY
        else -> finish.opacity
    }
}
