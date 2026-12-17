package com.lennie.exploded.domain

import kotlin.math.abs
import kotlin.math.sqrt

/** One level's removable pieces. Positions and orientations are in rig-local metres. */
class HandAssembly(val spec: SceneSpec) {
    enum class Action { OPEN, UP, PARK, SNAP, TURN, NONE }

    data class Frame(
        val orientation: Quat4,
        val scale: Float,
        val center: Vec3,
        val halfExtent: Float,
    ) {
        fun toLocal(delta: Vec3) = orientation.conjugate().rotate(delta) * (1f / scale)
    }

    data class Contact(
        val id: Long,
        val time: Long,
        val point: Vec3,
        val wrist: Quat4 = Quat4.IDENTITY,
        val direct: Boolean = false,
        val rotateOnly: Boolean = false,
    )

    private class Grip(
        val first: Contact,
        val start: PartPose,
        val frame: Frame,
        val home: PartPose,
        val tolerance: Float,
    ) {
        var cue: String? = null
        var moved = false
        var translated = false
        var turning = false
        var near = false
        var pose = start
    }

    var physical = false
    private var displayed = emptyList<PartPose>()
    private val parts = spec.parts.associateBy { it.id }
    private val cores = parts.mapValues { (_, part) ->
        part.params.size?.minOrNull()?.times(.44f) ?: PoseEngine.boundingRadius(part) * .32f
    }
    private val home = PoseEngine.poses(spec, ViewMode.Free(0f)).associateBy { it.partId }
    private val grips = mutableMapOf<Long, Grip>()
    private val loose = mutableMapOf<String, PartPose>()
    private val shelf = mutableSetOf<String>()

    fun arrange(frame: Frame, all: Boolean) {
        val targets = spec.parts.filter { all || it.id in loose }
        if (targets.isEmpty()) return
        cancel()
        val columns = minOf(targets.size, 5)
        targets.forEachIndexed { i, part ->
            val x = (i % columns - (columns - 1) * .5f) * .31f
            val y = if (all) .22f - (i / columns) * .4f else -.47f + (i / columns) * .27f
            val point = frame.center + frame.toLocal(Vec3(x, y, .16f) * frame.halfExtent)
            val pose = loose[part.id] ?: displayed.find { it.partId == part.id } ?: home.getValue(part.id)
            loose[part.id] = pose.copy(position = point)
            seated.remove(part.id)
            returns.remove(part.id)
            shelf.add(part.id)
        }
    }

    fun thumbnail(id: String, frame: Frame): Float {
        if (id !in shelf || held(id)) return 1f
        val size = PoseEngine.boundingRadius(parts.getValue(id)) * frame.scale
        return (.12f * frame.halfExtent / size.coerceAtLeast(.001f)).coerceAtMost(1f)
    }

    fun snapshot(angles: Pair<Float, Float>) = TrayLayout(
        spec.id,
        angles.first,
        angles.second,
        loose.values.toList(),
        seated.toSet(),
        shelf.toSet(),
    )

    fun restore(layout: TrayLayout) {
        require(layout.subject == spec.id)
        cancel()
        returns.clear()
        loose.clear()
        loose.putAll(layout.loose.associateBy { it.partId })
        seated.clear()
        seated.addAll(layout.seats)
        shelf.clear()
        shelf.addAll(layout.shelf)
    }

    private val seated = mutableSetOf<String>()
    private val returns = mutableMapOf<String, Pair<PartPose, Long>>()
    val settling get() = returns.isNotEmpty()
    val count get() = loose.size
    val active get() = grips.values.any { it.moved }
    fun held(partId: String) = grips.values.any { it.moved && it.start.partId == partId }
    fun hint(id: Long): String? {
        val g = grips[id] ?: return null
        return when {
            !g.moved -> null
            g.turning -> "Turning"
            g.near && g.cue?.contains("clips") == true -> g.cue
            g.near -> "Release to snap"
            else -> g.cue ?: "Move to the outline"
        }
    }
    fun socket(id: String): PartPose? = if (held(id)) home[id] else null

    fun press(c: Contact, shown: PartPose, frame: Frame): Boolean {
        if (grips.values.any { it.start.partId == shown.partId } || grips.containsKey(c.id)) return false
        if (!c.point.valid() || frame.scale <= 0f || !frame.scale.isFinite()) return false
        if (!frame.halfExtent.isFinite() || frame.halfExtent <= 0f) return false
        val seat = home[shown.partId] ?: return false
        val radius = PoseEngine.boundingRadius(spec.parts.first { it.id == shown.partId }) * frame.scale
        grips[c.id] = Grip(c, shown, frame, seat, (.32f * radius).coerceIn(.019f, .047f))
        return true
    }

    fun move(c: Contact) {
        val g = grips[c.id] ?: return
        if (!c.point.valid()) return
        val drag = c.point - g.first.point
        val twist = (c.wrist * g.first.wrist.conjugate()).unit()
        if (!g.moved) {
            if (drag.length() < .007f && abs(twist.w) > .996f) return
            g.moved = true
            g.turning = g.first.rotateOnly ||
                (!g.first.direct && c.time - g.first.time >= TURN_MS && drag.length() >= .007f)
        }
        if (drag.length() >= .007f) g.translated = true
        val f = g.frame
        val turn = if (g.turning) {
            Quat4.fromEulerDegrees(-drag.y * 690f, drag.x * 690f, 0f)
        } else {
            twist
        }
        val q = (f.orientation.conjugate() * turn * f.orientation * g.start.rotation).unit()
        val origin = f.orientation.rotate(g.start.position - f.center) * f.scale
        val dest = origin + drag
        val max = f.halfExtent
        // Keep the centre inside the workbench and in front of the drawing board.
        val bounded = Vec3(
            dest.x.coerceIn(minOf(origin.x, -.78f * max), maxOf(origin.x, .78f * max)),
            dest.y.coerceIn(minOf(origin.y, -.51f * max), maxOf(origin.y, .58f * max)),
            dest.z.coerceIn(minOf(origin.z, -.41f * max), maxOf(origin.z, .84f * max)),
        )
        var p = if (g.turning) g.start.position else f.center + f.toLocal(bounded)
        var orientation = q
        g.cue = null
        if (physical && !g.turning && g.translated) {
            val id = g.start.partId
            val joint = JointSolver.guide(parts.getValue(id), g.home, g.start, p, q, f.scale)
            p = joint.position
            orientation = joint.rotation
            g.cue = joint.cue
            var fraction = 1f
            for (other in displayed) {
                if (other.partId == id) continue
                val radius = cores.getValue(id) + cores.getValue(other.partId)
                if ((g.home.position - other.position).length() < radius) continue
                fraction = minOf(fraction, JointSolver.limit(g.pose.position, p, other.position, radius))
            }
            if (fraction < 1f) {
                p = Vec3.lerp(g.pose.position, p, fraction)
                g.cue = "Contact · move around the part"
            }
        }
        val difference = f.orientation.rotate(p - g.home.position) * f.scale
        // Eye-ray and mouse input can have no controllable depth. Match the projected socket there.
        val gap = if (g.first.direct) difference else difference.copy(z = 0f)
        g.near = !g.turning && g.translated && gap.length() <= g.tolerance
        if (physical && g.near) {
            p = Vec3.lerp(p, g.home.position, .45f)
            orientation = orientation.blend(g.home.rotation, .55f)
        }
        g.pose = g.start.copy(position = p, rotation = orientation)
    }

    fun release(id: Long, time: Long, nowNs: Long, reducedMotion: Boolean = false): Action {
        val g = grips.remove(id) ?: return Action.NONE
        val pid = g.start.partId
        if (!g.moved) {
            if (grips.isNotEmpty()) return Action.NONE
            if (time - g.first.time < BACK_MS) return Action.OPEN
            if (pid !in loose) return Action.UP
        }
        shelf.remove(pid)
        if (!g.moved || g.near) {
            loose.remove(pid)
            seated.add(pid)
            returns.remove(pid)
            if (!reducedMotion) returns[pid] = g.pose to nowNs
            return Action.SNAP
        }
        returns.remove(pid)
        seated.remove(pid)
        loose[pid] = g.pose
        return if (g.turning) Action.TURN else Action.PARK
    }

    fun cancel() = grips.clear()

    fun apply(moving: List<PartPose>, rest: List<PartPose>, nowNs: Long): List<PartPose> {
        if (grips.isEmpty() && loose.isEmpty() && seated.isEmpty()) {
            displayed = moving
            return moving
        }
        return moving.mapIndexed { i, pose ->
            val id = pose.partId
            val grip = grips.values.firstOrNull { it.moved && it.start.partId == id }
            grip?.pose ?: loose[id] ?: if (id in seated) {
                // Reattach at zero spread while preserving the mechanism's current phase.
                val seat = pose.copy(position = home.getValue(id).position + (pose.position - rest[i].position))
                val start = returns[id] ?: return@mapIndexed seat
                val t = ((nowNs - start.second) / 190000000f).coerceIn(0f, 1f)
                if (t >= 1f) {
                    returns.remove(id)
                    return@mapIndexed seat
                }
                val u = PoseEngine.easeInOut(t)
                seat.copy(
                    position = Vec3.lerp(start.first.position, seat.position, u),
                    rotation = start.first.rotation.blend(seat.rotation, u),
                )
            } else {
                pose
            }
        }
            .also { displayed = it }
    }

    private fun Vec3.valid() = x.isFinite() && y.isFinite() && z.isFinite()
    private fun Quat4.unit(): Quat4 {
        val n = sqrt(x * x + y * y + z * z + w * w)
        return if (!n.isFinite() || n < 1e-6f) Quat4.IDENTITY else Quat4(x / n, y / n, z / n, w / n)
    }
    private fun Quat4.blend(b: Quat4, t: Float): Quat4 {
        val k = if (x * b.x + y * b.y + z * b.z + w * b.w < 0) -t else t
        return Quat4(x * (1 - t) + b.x * k, y * (1 - t) + b.y * k, z * (1 - t) + b.z * k, w * (1 - t) + b.w * k).unit()
    }

    companion object {
        const val TURN_MS = 390L
        const val BACK_MS = 720L
    }
}
