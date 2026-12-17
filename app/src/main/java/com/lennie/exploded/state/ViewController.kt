package com.lennie.exploded.state

import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.PullMath

/**
 * View options: living mechanism (1), hands-on pulls (7), cutaway (9), tabletop (10), life size (11),
 * labels (12) and the accessibility settings (20).
 */
class ViewController internal constructor(
    private val host: StoreHost,
    private val prefs: Preferences,
) {
    fun toggleMotion() {
        val spec = host.current.model?.spec ?: return
        if (spec.motion == null && spec.id != "song") return
        host.update {
            val fault = it.simulation
            if (spec.id == "song" && fault != null) {
                it.copy(cascade = fault.copy(audible = !fault.audible))
            } else {
                it.copy(timeline = null, view = it.view.copy(motionOn = !it.view.motionOn))
            }
        }
    }

    fun setMotionSpeed(speed: Float) {
        val v = if (speed.isFinite()) speed.coerceIn(MIN_SPEED, MAX_SPEED) else 1f
        host.update { it.copy(view = it.view.copy(motionSpeed = v)) }
    }

    fun toggleCutaway() = host.update {
        it.copy(view = it.view.copy(cutaway = if (it.view.cutaway == null) DEFAULT_CUT else null))
    }

    fun setCutaway(value: Float) {
        if (host.current.view.cutaway == null) return
        host.update { it.copy(view = it.view.copy(cutaway = PoseEngine.sanitizeFraction(value))) }
    }

    fun toggleLabels() {
        val v = !host.current.view.labels
        prefs.labels = v
        host.update { it.copy(view = it.view.copy(labels = v)) }
    }

    fun toggleLifeSize() {
        if (host.current.model?.spec?.realSizeMeters == null) return
        host.update { it.copy(view = it.view.copy(lifeSize = !it.view.lifeSize)) }
    }

    /** Sets how far [partId] is pulled out along its own explode axis, clamped to its travel. */
    fun setPull(partId: String, meters: Float) {
        val s = host.current
        if (!s.freeExplore) return
        val spec = s.model?.spec ?: return
        val part = spec.parts.firstOrNull { it.id == partId } ?: return
        val size = PoseEngine.assembledSize(spec)
        val clamped = PullMath.clamp(part, meters, maxOf(size.x, size.y, size.z))
        val pulls = if (clamped <= 0f) s.view.pulls - partId else s.view.pulls + (partId to clamped)
        host.update { it.copy(view = it.view.copy(pulls = pulls), animate = false) }
    }

    fun togglePullMode() = host.update { it.copy(view = it.view.copy(pullMode = !it.view.pullMode)) }

    fun releasePulls() {
        if (host.current.view.pulls.isEmpty()) return
        host.update { it.copy(view = it.view.copy(pulls = emptyMap()), animate = true) }
    }

    fun requestTabletop() = host.update { it.copy(view = it.view.copy(tabletop = Tabletop.SEARCHING)) }

    /** The platform found a real table ([onTable]) or fell back to a virtual one. */
    fun tabletopPlaced(onTable: Boolean) {
        if (host.current.view.tabletop == Tabletop.OFF) return
        host.update {
            it.copy(
                view = it.view.copy(tabletop = if (onTable) Tabletop.ON_TABLE else Tabletop.VIRTUAL_TABLE),
            )
        }
        host.toast(if (onTable) "Placed on your table" else "No table found, so here's a virtual one")
    }

    /** The system refused the stage (permission, another app immersive, no support). */
    fun tabletopFailed() {
        host.update { it.copy(view = it.view.copy(tabletop = Tabletop.OFF)) }
        host.toast("Tabletop mode isn't available right now.")
    }

    fun exitTabletop() = host.update { it.copy(view = it.view.copy(tabletop = Tabletop.OFF)) }

    fun setColorblind(on: Boolean) {
        prefs.colorblind = on
        host.update { it.copy(a11y = it.a11y.copy(colorblind = on)) }
    }

    fun setTextScale(scale: Float) {
        val v = TEXT_SCALES.minByOrNull { kotlin.math.abs(it - scale) } ?: 1f
        prefs.textScale = v
        host.update { it.copy(a11y = it.a11y.copy(textScale = v)) }
    }

    fun setCaptions(on: Boolean) {
        prefs.captions = on
        host.update { it.copy(a11y = it.a11y.copy(captions = on)) }
    }

    /** Per-model view state that shouldn't carry over to the next model. */
    internal fun resetForModel() = host.update {
        it.copy(
            view = it.view.copy(
                motionOn = false,
                cutaway = null,
                lifeSize = false,
                pulls = emptyMap(),
                pullMode = false,
            ),
        )
    }

    companion object {
        const val MIN_SPEED = 0.25f
        const val MAX_SPEED = 2f
        const val DEFAULT_CUT = 0.5f
        val TEXT_SCALES = listOf(1f, 1.2f, 1.4f)
    }
}
