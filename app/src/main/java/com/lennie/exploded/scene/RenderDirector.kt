package com.lennie.exploded.scene

import com.lennie.exploded.domain.Cascade
import com.lennie.exploded.domain.Cutaway
import com.lennie.exploded.domain.Detail
import com.lennie.exploded.domain.Emphasis
import com.lennie.exploded.domain.Field
import com.lennie.exploded.domain.Gauge
import com.lennie.exploded.domain.HandAssembly
import com.lennie.exploded.domain.MotionEngine
import com.lennie.exploded.domain.PartPose
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.SceneSpec
import com.lennie.exploded.domain.StreamPreview
import com.lennie.exploded.domain.TimeDial
import com.lennie.exploded.domain.UserAsset
import com.lennie.exploded.domain.Vec3
import com.lennie.exploded.domain.ViewMode

/**
 * Composes everything that moves into one pose per part per frame: the explode/step/challenge
 * target, hand pulls, the transition toward it, and the living mechanism on top. Also decides
 * each part's look (selected, failed, cut away, highlighted, ghosted). One instance per scene.
 *
 * The UI calls [update] when inputs change and then [frame] on each frame until it returns false,
 * so an idle model costs nothing.
 */
class RenderDirector(private val scene: SceneController, private val durationNs: Long = TRANSITION_NS) {

    data class Inputs(
        val spec: SceneSpec?,
        val mode: ViewMode,
        val pulls: Map<String, Float> = emptyMap(),
        val selected: String? = null,
        val highlight: Set<String> = emptySet(),
        val failed: List<String> = emptyList(),
        val cutaway: Float? = null,
        val stopped: Set<String> = emptySet(),
        val motionOn: Boolean = false,
        val motionSpeed: Float = 1f,
        val animate: Boolean = true,
        val reducedMotion: Boolean = false,
        val colorblind: Boolean = false,
        val compareSpec: SceneSpec? = null,
        val lifeScale: Float? = null,
        val bench: com.lennie.exploded.domain.Bench? = null,
        val spread: Float = 0f,
        val close: Boolean = false,
        val detail: Detail? = null,
        val gauge: Gauge? = null,
        val dial: TimeDial? = null,
        val overlay: Field? = null,
        val cascade: Cascade? = null,
        val physical: Boolean = false,
        val handsEnabled: Boolean = false,
        val depth: Int = 0,
        val layoutRevision: Long = 0,
        val asset: UserAsset? = null,
    )

    private var inputs: Inputs? = null
    private var targets: List<PartPose> = emptyList()
    private var from: Map<String, Vec3> = emptyMap()
    private var pendingTransition = false
    private var transitionStartNs: Long? = null
    private var motionStartNs: Long? = null
    var currentCycle = 0f
        private set
    private var elapsed = 0f
    private val phases = mutableMapOf<String, Float>()
    private val orientations = mutableMapOf<String, Pair<Float, Float>>()

    private val levels = mutableMapOf<Int, HandAssembly>()
    var hands: HandAssembly? = null
        private set
    private var displayed = emptyList<PartPose>()
    fun shown(id: String) = displayed.find { it.partId == id }

    fun resetHands() {
        levels.clear()
        hands = null
    }

    private fun updateHands(next: Inputs, spec: SceneSpec) {
        val previous = inputs
        if (!next.handsEnabled) return resetHands()
        if (next.depth == 0 && previous?.depth == 0 && previous.spec?.id != spec.id) resetHands()
        levels.keys.removeAll { it > next.depth }
        val layoutChanged = previous?.mode != next.mode || previous.layoutRevision != next.layoutRevision
        if (previous?.depth == next.depth && layoutChanged) levels.remove(next.depth)
        val saved = levels[next.depth]?.takeIf { it.spec == spec }
        val current = saved ?: HandAssembly(spec).also { levels[next.depth] = it }
        if (current !== hands) hands?.cancel()
        current.physical = next.physical
        hands = current
    }

    /** Applies new inputs. Returns true when at least one frame is needed. */
    suspend fun update(next: Inputs): Boolean {
        val prev = inputs
        val spec = next.spec ?: return false
        val oldId = scene.primary.spec?.id
        val switching = oldId != spec.id
        if (switching) {
            currentCycle = 0f
            elapsed = 0f
        }
        if (switching && spec.id.startsWith("detail/") && oldId != null) {
            orientations[oldId] = scene.primary.orientation
        }
        scene.primary.imported = next.asset?.shapes.orEmpty()
        scene.primary.drawing = next.detail?.drawing
        if (next.detail == null) phases.clear()
        if (scene.primary.spec != spec || prev?.spec != spec || !scene.primary.ready) {
            targets = emptyList()
            motionStartNs = null
            // New models start assembled and open up; a streaming model shows parts where they land.
            val start = if (spec.id == StreamPreview.PREVIEW_ID) next.mode else ViewMode.Free(0f)
            scene.showPrimary(spec, PoseEngine.poses(spec, start))
        }
        scene.primary.scaleOverride = next.lifeScale
        val compare = next.compareSpec
        scene.showSecondary(compare, compare?.let { PoseEngine.poses(it, ViewMode.Free(COMPARE_EXPLODE)) }.orEmpty())
        if (compare != null && next.colorblind) {
            scene.secondaryColorblind(PoseEngine.poses(compare, ViewMode.Free(COMPARE_EXPLODE)), next.colorblind)
        }

        scene.primary.inspect(next.selected?.takeIf { next.bench?.isolate == true || next.close }, next.spread)
        if (switching) {
            orientations.remove(spec.id)?.let(scene.primary::restoreOrientation)
            if (!spec.id.startsWith("detail/")) orientations.clear()
        }
        scene.instruments.update(spec.id, next.bench, next.spread, next.colorblind)
        updateHands(next, spec)
        inputs = next
        val base = PoseEngine.poses(spec, next.mode, next.pulls)
        val newTargets = if (spec.id == "golden_gate" && next.bench != null) {
            base.map { pose ->
                if (pose.partId != "truck") {
                    pose
                } else {
                    pose.copy(
                        position = Vec3(
                            (next.bench.bridge.position - 50) * .0055f,
                            -.005f + .067f * next.spread,
                            .13f * next.spread,
                        ),
                    )
                }
            }
        } else {
            base
        }
        if (newTargets != targets) {
            val current = scene.primary.snapshot()
            val moves = newTargets.any { t -> current[t.partId]?.let { (it - t.position).length() > 1e-5f } ?: false }
            targets = newTargets
            if (moves && next.animate && !next.reducedMotion) {
                from = current
                pendingTransition = true
            } else {
                transitionStartNs = null
                pendingTransition = false
            }
        }
        if (!next.motionOn || next.dial != null) motionStartNs = null
        return true
    }

    /** Draws one frame. Returns true while something is still moving. */
    fun frame(nowNs: Long, audioSlot: Int = -1): Boolean {
        val i = inputs ?: return false
        val spec = i.spec ?: return false
        if (pendingTransition) {
            transitionStartNs = nowNs
            pendingTransition = false
        }
        var poses = targets
        var transitioning = false
        transitionStartNs?.let { start ->
            val t = ((nowNs - start).toFloat() / durationNs).coerceIn(0f, 1f)
            val e = PoseEngine.easeInOut(t)
            poses = targets.map { pose ->
                val a = from[pose.partId] ?: pose.position
                pose.copy(position = Vec3.lerp(a, pose.position, e))
            }
            if (t >= 1f) transitionStartNs = null else transitioning = true
        }
        val rest = poses
        val d = i.detail
        val dial = i.dial
        val manual = dial?.cycle(nowNs, d?.drawing?.seconds ?: TimeDial.duration(spec.id))
        val moving = if (dial != null)dial.speed != 0f else i.motionOn && (spec.motion != null || d != null)
        if (d != null) {
            val drawing = d.drawing
            var phase = phases[d.key] ?: 0f
            if (manual != null) {
                phase = manual
                phases[d.key] = phase
            } else if (moving) {
                val delta = motionStartNs?.let { ((nowNs - it) / 1e9f).coerceIn(0f, .1f) } ?: 0f
                motionStartNs = nowNs
                phase = (phase + delta * i.motionSpeed / drawing.seconds) % 1f
                if (audioSlot >= 0 && d.key.startsWith("song_") && (phase * 16).toInt() != audioSlot) {
                    phase = audioSlot / 16f
                }
                phases[d.key] = phase
            }
            currentCycle = phase
            scene.primary.fitDrawing(poses, d.selected.takeIf { d.close })
            poses = drawing.animate(poses, phase)
        } else if (manual != null) {
            currentCycle = manual
            elapsed = manual * TimeDial.duration(spec.id)
            poses = MotionEngine.apply(spec, poses, manual * TimeDial.turns(spec.id), i.stopped)
            if (spec.id == "song")scene.primary.playhead((manual * 16).toInt(), i.spread)
            if (spec.id == "paper") {
                val reading = (manual * poses.size).toInt()
                poses = poses.mapIndexed { index, p ->
                    if (index == reading) p.copy(position = p.position + Vec3(0f, .06f, .08f)) else p
                }
            }
        } else if (moving) {
            val dt = motionStartNs?.let { ((nowNs - it) / 1e9f).coerceIn(0f, .1f) } ?: 0f
            motionStartNs = nowNs
            val speed = if (i.reducedMotion) i.motionSpeed * REDUCED_SPEED else i.motionSpeed
            // Accumulate phase instead of multiplying the full run time by each new speed.
            elapsed += dt * speed
            currentCycle = (MotionEngine.cyclesAt(elapsed) / TimeDial.turns(spec.id)) % 1f
            poses = MotionEngine.apply(spec, poses, MotionEngine.cyclesAt(elapsed, 1f), i.stopped)
        }
        if (spec.id == "song" && manual == null && audioSlot >= 0) currentCycle = audioSlot / 16f
        i.cascade?.let { poses = it.deform(poses, if (i.reducedMotion) 0f else nowNs.rem(10000000000L) * 1e-9f) }
        poses = hands?.apply(poses, rest, nowNs) ?: poses
        if (i.gauge != null) {
            scene.primary.showMarkers(i.gauge.line(poses), null, false)
        } else if (d != null) scene.primary.drawGuides(poses, phases[d.key] ?: 0f, d.selected.takeIf { d.close })
        if (d == null && i.gauge == null) {
            val phase = manual ?: if (i.reducedMotion)0f else (nowNs % 3000000000L) / 3000000000f
            scene.primary.showMarkers(i.overlay?.markers(poses, phase).orEmpty(), null, false)
        }
        displayed = poses
        scene.primary.sockets(hands)
        scene.primary.applyPoses(poses, looks(i, targets), i.colorblind, hands, i.overlay)
        i.bench?.let { scene.instruments.trace(nowNs, it, moving && !i.reducedMotion) }
        val vibration = i.cascade?.let { it.subject == "jet_engine" && it.step > 1 && !i.reducedMotion } == true
        val flow = i.overlay != null && !i.reducedMotion && manual == null
        return flow || transitioning || moving || vibration || hands?.settling == true
    }

    /** Looks are decided on the target poses so a spinning part doesn't flicker in and out of the cut. */
    fun looks(i: Inputs, poses: List<PartPose>): Map<String, Look> {
        val failed = i.failed.toSet()
        val cut = i.cutaway?.let { Cutaway.cutParts(poses, scene.primaryFit(), scene.primary.yawRadians, it) }.orEmpty()
        return poses.associate { p ->
            p.partId to when {
                i.bench?.isolate == true || i.close -> Look.NORMAL
                hands?.held(p.partId) == true -> Look.SELECTED
                i.gauge?.ids?.contains(p.partId) == true -> Look.CURRENT
                p.partId == i.selected -> Look.SELECTED
                p.partId in failed -> Look.FAILED
                p.partId in cut -> Look.CUT
                p.partId in i.highlight -> Look.CURRENT
                p.emphasis == Emphasis.CURRENT -> Look.CURRENT
                p.emphasis == Emphasis.GHOST -> Look.GHOST
                else -> Look.NORMAL
            }
        }
    }

    companion object {
        const val TRANSITION_NS = 550_000_000L
        const val COMPARE_EXPLODE = 0.35f

        /** Reduce-motion keeps the mechanism visible but slow. */
        const val REDUCED_SPEED = 0.35f
    }
}
