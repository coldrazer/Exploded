package com.lennie.exploded.scene

import androidx.compose.runtime.withFrameNanos
import com.lennie.exploded.domain.Bench
import com.lennie.exploded.domain.Quat4
import com.lennie.exploded.domain.Vec3
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.math.Vector3
import kotlin.math.cos
import kotlin.math.sin

/** Fixed-size pool. Only transforms and materials change when a lab parameter changes. */
internal class Instruments(private val bank: ResourceBank, private val scene: SceneController) {
    private val plot = Entity()
    private val cells = mutableListOf<Entity>()
    private val particles = mutableListOf<Entity>()
    private val targets = mutableMapOf<Long, Int>()
    private val colors = mutableMapOf<Long, String>()
    private var angles = 0f
    private var active: String? = null
    private var attached = false
    private var head: Entity? = null
    private var path = listOf<String>()
    private var phase = 0f
    private var time = 0L
    private var scale = 1f
    private var spread = 0f
    private var cb = false
    private val cyan get() = if (cb) "#76CFFF" else "#44E4D1"
    private val orange get() = if (cb) "#FFE05C" else "#FF943D"
    private val graphite = "#54788B"
    private val ice = "#D5F3FF"
    val plotting get() = active in setOf("song", "paper", "language_model")

    fun index(entity: Entity?) = if (plotting) entity?.let { targets[it.id] } else null
    fun rotate(delta: Float) {
        angles = (angles + delta).coerceIn(-1.35f, 1.35f)
        plot.components[TransformComponent::class.java]?.setQuaternion(
            (Quat4.axisAngle(Vec3(0f, 1f, 0f), angles) * Quat4.axisAngle(Vec3(1f, 0f, 0f), -.14f)).toSdk(),
        )
    }
    fun reset() {
        angles = 0f
        rotate(0f)
    }

    private fun create(parent: Entity, interactive: Boolean, sphere: Boolean = false): Entity {
        val e = Entity()
        val mesh = if (sphere) {
            bank.mesh("packet") { MeshResource.createSphere(radius = .5f) }
        } else {
            bank.mesh("instrument") { MeshResource.createBox(size = Vector3(1f, 1f, 1f), cornerRadius = .035f) }
        }
        e.components.set(ModelComponent(mesh, bank.helper(ice)))
        if (interactive) {
            e.components.set(
                CollisionComponent(
                    collisionShape = listOf(ShapeResource.createBox(Vector3(1f, 1f, 1f))),
                    physicsMaterial = bank.physics,
                ),
            )
            e.components.set(InteractableComponent())
            e.components.set(HoverEffectComponent())
            targets[e.id] = cells.size
        }
        e.enabled = false
        parent.addChild(e)
        return e
    }
    private fun tint(e: Entity, color: String) {
        if (colors[e.id] == color) return
        e.components[ModelComponent::class.java]?.materials?.set(0, bank.helper(color))
        colors[e.id] = color
    }
    private fun block(i: Int, x: Float, y: Float, w: Float, h: Float, d: Float, color: String) {
        val e = cells[i]
        e.enabled = true
        tint(e, color)
        e.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(x, y, d / 2 - .12f))
            setScaleVector(Vector3(w, h, d))
        }
    }
    suspend fun update(id: String, b: Bench?, explode: Float, colorblind: Boolean) {
        if (b == null && !attached) return
        if (!attached) {
            scene.owner.addChild(plot)
            attached = true
        }
        val next = if (b == null) null else id
        if (next != active) {
            reset()
            time = 0L
        }
        active = next
        cb = colorblind
        spread = explode
        plot.enabled = plotting
        scene.primary.root.enabled = !plotting
        if (active != "song") head?.enabled = false
        val limit = id == "jet_engine" && b != null && b.engine.thrust == null
        if (b == null || plotting || b.isolate || limit) particles.forEach { it.enabled = false }
        path = emptyList()
        if (b == null || b.isolate || limit) return
        if (!plotting) {
            path = if (id == "jet_engine") {
                listOf(
                    "spinner", "fan", "lp_compressor", "hp_compressor", "combustor",
                    "hp_turbine", "lp_turbine", "exhaust_cone",
                )
            } else {
                listOf("ssd", "memory", "cpu", "board", "gpu")
            }
            while (particles.size < 32) {
                if (particles.size % 8 == 0) withFrameNanos {}
                particles += create(scene.primary.root, false, true)
            }
            particles.forEachIndexed { i, e -> e.enabled = id == "jet_engine" || i < 16 }
            scale = scene.halfExtent / scene.primary.shownScale
            return
        }
        val h = scene.halfExtent
        plot.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(.42f * h, .09f * h, 0f))
            setScaleVector(Vector3(h * .88f, h * .91f, h * .86f))
        }
        val size = when (id) {
            "song" -> 64
            "paper" -> if (b.study.histogram) 17 else 16
            else -> 30
        }
        cells.drop(size).forEach { it.enabled = false }
        while (cells.size < size) {
            if (cells.size % 8 == 0) withFrameNanos {}
            cells += create(plot, true)
        }
        when (id) {
            "song" -> {
                if (head == null) head = create(plot, false)
                repeat(64) { i ->
                    val r = i / 16
                    val c = i % 16
                    val hit = b.score.hit(r, c)
                    val color = when {
                        b.row == r && b.column == c -> orange
                        !hit -> if (c % 4 == 0) "#63859D" else "#365268"
                        b.score.solo != null && b.score.solo != r || b.score.levels[r] == 0 -> graphite
                        else -> listOf(cyan, ice, "#EFA74E", "#BC9CFF")[r]
                    }
                    val depth = if (hit) .11f + b.score.levels[r] * .0023f else .04f
                    block(
                        i,
                        (c - 7.5f) * .099f,
                        (1.5f - r) * (.14f + .102f * spread),
                        .083f,
                        if (hit) .115f else .068f,
                        depth,
                        color,
                    )
                }
            }
            "language_model" -> {
                val d = b.decoder
                repeat(25) { i ->
                    val r = i / 5
                    val c = i % 5
                    val w = d.weights[r][c].toFloat()
                    val color = when {
                        d.query == r && d.key == c -> orange
                        w == 0f -> "#344F61"
                        d.query == r -> ice
                        else -> cyan
                    }
                    block(
                        i,
                        (c - 2) * .265f,
                        (2 - r) * (.125f + .055f * spread) + .08f,
                        .225f,
                        if (w == 0f) .035f else .082f + .04f * w,
                        .033f + .46f * w,
                        color,
                    )
                }
                repeat(5) { i ->
                    val p = d.probs[i].toFloat()
                    block(
                        25 + i,
                        (i - 2) * .265f,
                        -.43f,
                        .045f + .19f * p,
                        .08f,
                        .05f + .42f * p,
                        if (i == b.column) orange else "#C8A1FF",
                    )
                }
            }
            "paper" -> {
                val e = b.study.analyze(b.score)
                val data = if (b.study.histogram) e.distribution else e.counts
                val max = if (b.study.histogram) data.max() else 4
                data.forEachIndexed { i, n ->
                    val height = .045f + .78f * n / max
                    val color = when {
                        i == b.column -> orange
                        b.study.histogram && i >= e.coverage -> "#D5A2FF"
                        n == 0 -> graphite
                        else -> cyan
                    }
                    block(
                        i,
                        (i - (size - 1) / 2f) * .093f,
                        -.39f + height / 2,
                        .079f,
                        height,
                        .05f + .26f * spread * n / max,
                        color,
                    )
                }
            }
        }
    }
    fun playhead(slot: Int) {
        if (active != "song") return
        val e = head ?: return
        e.enabled = slot >= 0
        if (slot < 0) return
        tint(e, ice)
        e.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3((slot - 7.5f) * .099f, 0f, .23f))
            setScaleVector(Vector3(.01f, .61f + .31f * spread, .009f))
        }
    }

    /** Interpolate on the moving part anchors so the tracer follows even during assembly. */
    fun trace(now: Long, b: Bench, running: Boolean) {
        if (path.isEmpty() || particles.size < 32) return
        val jet = active == "jet_engine"
        val speed = if (jet) .14f + b.engine.throttle * .004f else (4.0 / b.pc.frame).toFloat()
        if (running && time != 0L) phase = (phase + ((now - time) * 1e-9f).coerceIn(0f, .05f) * speed) % 1f
        time = if (running) now else 0L
        val rig = scene.primary
        val points = path.map { rig.anchor(it) ?: return }
        particles.forEachIndexed { i, e ->
            val t = (phase + (i % 16) / 16f) % 1f
            val secondary = i >= 16
            val q = t * path.lastIndex
            val j = q.toInt().coerceAtMost(path.lastIndex - 1)
            val p = if (jet && secondary) {
                val a = t * 12.566f
                Vec3.lerp(points.first(), points.last(), t) + Vec3(0f, cos(a), sin(a)) * .087f
            } else {
                val off = if (jet) Vec3(0f, -.048f, .035f) else Vec3(0f, 0f, .075f)
                Vec3.lerp(points[j], points[j + 1], q - j) + off
            }
            val size = scale * if (secondary) .022f else .032f
            val color = if (secondary) cyan else if (jet && j < 4) ice else orange
            if (jet || !secondary) {
                tint(e, color)
                e.components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(p.x, p.y, p.z))
                    setScaleVector(Vector3(size, size, size))
                }
            }
        }
    }
    fun destroy() {
        plot.destroy()
    }
}
