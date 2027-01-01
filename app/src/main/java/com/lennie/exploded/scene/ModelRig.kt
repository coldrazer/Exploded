package com.lennie.exploded.scene

import android.util.Log
import androidx.compose.runtime.withFrameNanos
import com.lennie.exploded.domain.BridgeBay
import com.lennie.exploded.domain.ColorToken
import com.lennie.exploded.domain.Desktop
import com.lennie.exploded.domain.DetailMeshes
import com.lennie.exploded.domain.Exhibits
import com.lennie.exploded.domain.Field
import com.lennie.exploded.domain.Fit
import com.lennie.exploded.domain.Gauge
import com.lennie.exploded.domain.HandAssembly
import com.lennie.exploded.domain.Part
import com.lennie.exploded.domain.PartMesh
import com.lennie.exploded.domain.PartPose
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.Primitive
import com.lennie.exploded.domain.Quat4
import com.lennie.exploded.domain.ResearchPaper
import com.lennie.exploded.domain.RotorMeshes
import com.lennie.exploded.domain.SceneSpec
import com.lennie.exploded.domain.Score
import com.lennie.exploded.domain.SongRack
import com.lennie.exploded.domain.SuspensionBridge
import com.lennie.exploded.domain.Turbofan
import com.lennie.exploded.domain.Vec3
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ResourceLoadingException
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.CancellationException
import kotlin.math.PI
import kotlin.math.max

/** GPU resources shared by every rig: one mesh per primitive size, one material per token, look and palette. */
class ResourceBank {
    private val meshes = HashMap<String, MeshResource>()
    private data class Key(val token: ColorToken, val look: Look, val accessible: Boolean, val model: String?)
    private val materials = HashMap<Key, Material>()

    // PICO closes resources when the last entity using them is destroyed. Share a small,
    // explicitly owned material palette. Mesh lifetimes stay tied to the entities.
    private val physicsResource = lazy { PhysicsMaterialResource().apply { toGlobal() } }
    val physics: PhysicsMaterialResource by physicsResource

    fun mesh(key: String, create: () -> MeshResource): MeshResource = meshes.getOrPut(key, create)

    fun forgetMeshes() = meshes.clear()

    fun material(token: ColorToken, look: Look, colorblind: Boolean, model: String? = null): Material =
        materials.getOrPut(
            Key(token, look, colorblind, model),
        ) {
            val finish = when {
                model == "jet_engine" && token == ColorToken.PLASTIC -> Finish("#08C4FF", .24f, .25f)
                model == "paper" && !colorblind -> Palette.paperFinish(token)
                model == "song" && colorblind -> Palette.finish(token, true).copy(opacity = 1f)
                model == "song" -> Palette.rackFinish(token)
                model == "computer" -> Palette.desktopFinish(token, colorblind)
                model == "golden_gate" && !colorblind -> Palette.bridgeFinish(token)
                else -> Palette.finish(token, colorblind)
            }
            val opacity = Palette.opacity(finish, look)
            val blending = if (opacity < 1f) BlendingMode.TRANSPARENT else BlendingMode.OPAQUE
            PhysicallyBasedMaterial.create(blending).apply {
                toGlobal()
                setBaseColor(Color4.fromSRGBHex(finish.hex))
                setRoughness(finish.roughness)
                setMetallic(finish.metallic)
                if (opacity < 1f) setOpacity(opacity)
                if (model == "paper" && !colorblind && look == Look.NORMAL) {
                    when (token) {
                        ColorToken.CERAMIC -> setEmissiveColor(Color4(.37f, .36f, .31f, 1f))
                        ColorToken.RUBBER -> setEmissiveColor(Color4(.009f, .024f, .043f, 1f))
                        ColorToken.BRASS -> setEmissiveColor(Color4(.43f, .21f, .045f, 1f))
                        ColorToken.COPPER -> setEmissiveColor(Color4(.002f, .08f, .07f, 1f))
                        ColorToken.ACCENT -> setEmissiveColor(Color4(.25f, .03f, .002f, 1f))
                        else -> Unit
                    }
                }
                if (model == "song" && !colorblind && look == Look.NORMAL) {
                    when (token) {
                        ColorToken.ACCENT -> setEmissiveColor(Color4(.92f, .075f, .024f, 1f))
                        ColorToken.GLASS -> setEmissiveColor(Color4(.01f, .65f, .98f, 1f))
                        ColorToken.BRASS -> setEmissiveColor(Color4(.36f, .83f, .05f, 1f))
                        ColorToken.COPPER -> setEmissiveColor(Color4(.49f, .14f, 1f, 1f))
                        else -> Unit
                    }
                }
                if ((model == "computer" || model == "jet_engine") && look == Look.NORMAL && !colorblind) {
                    when (token) {
                        ColorToken.ACCENT -> setEmissiveColor(
                            if (model == "computer") Color4(0f, .72f, 1.15f, 1f) else Color4(.38f, .07f, 0f, 1f),
                        )
                        ColorToken.DARK_METAL -> setEmissiveColor(Color4(.017f, .023f, .03f, 1f))
                        ColorToken.METAL -> setEmissiveColor(Color4(.065f, .07f, .08f, 1f))
                        ColorToken.RUBBER -> setEmissiveColor(Color4(.008f, .01f, .014f, 1f))
                        else -> Unit
                    }
                }
                if (model == "golden_gate" && !colorblind && look == Look.NORMAL) {
                    when (token) {
                        ColorToken.COPPER -> setEmissiveColor(Color4(.19f, .017f, .003f, 1f))
                        ColorToken.ACCENT -> setEmissiveColor(Color4(.38f, .056f, .008f, 1f))
                        else -> Unit
                    }
                }
                Palette.glow(look, colorblind)?.let { g -> setEmissiveColor(Color4(g[0], g[1], g[2], 1f)) }
            }
        }

    private val helpers = HashMap<Pair<String, Float>, Material>()

    /** Matte material for helper geometry: leader lines, reference figures, the virtual table. */
    fun helper(hex: String, opacity: Float = 1f): Material = helpers.getOrPut(hex to opacity) {
        PhysicallyBasedMaterial.create(if (opacity < 1f) BlendingMode.TRANSPARENT else BlendingMode.OPAQUE).apply {
            toGlobal()
            setBaseColor(Color4.fromSRGBHex(hex))
            setRoughness(if (hex == BridgeBay.WATER || hex == BridgeBay.RIPPLE) .5f else .8f)
            setMetallic(0f)
            if (opacity < 1f) setOpacity(opacity)
        }
    }

    fun clear() {
        if (physicsResource.isInitialized()) physics.close()
        materials.values.forEach { it.close() }
        helpers.values.forEach { it.close() }
        meshes.clear()
        materials.clear()
        helpers.clear()
    }
}

/**
 * One model's entities. Main thread only (SDK component writes throw off-main).
 *
 *   root (placement offset, fit or life scale, user yaw)
 *     └─ part entity (pose transform, collider, hover)    one per Part
 *          └─ mesh entity (basis correction, ModelComponent)   one or more
 */
class ModelRig(private val bank: ResourceBank, name: String) {

    private class Rotor(val entity: Entity, val basis: Quat4)
    private class PartNode(
        val part: Part,
        val entity: Entity,
        val meshEntities: Map<Entity, ColorToken>,
        val geometry: List<MeshResource>,
        val bounds: Gauge.Bounds?,
        val rotors: List<Rotor>,
        var socket: Entity? = null,
        var tint: String? = null,
        var look: Look? = null,
        var colorblind: Boolean = false,
    )

    val root: Entity = Entity().also { it.setName(name) }
    private val nodes = LinkedHashMap<String, PartNode>()
    private val entityToPart = HashMap<Long, String>()
    private val current = HashMap<String, Vec3>()
    var imported: Map<String, PartMesh> = emptyMap()
    var drawing: DetailMeshes? = null
    private val guides = mutableListOf<Entity>()
    private var assemblyYaw = 0f
    private var binding: Entity? = null
    private var bay: Entity? = null
    var jetSpread = 0f
    private var bridgeSpread = 0f
    private val bridgePairs = mutableMapOf<String, Map<Int, Entity>>()

    var spec: SceneSpec? = null
        private set
    var fit = Fit(Vec3.ZERO, 1f)
        private set
    val ready: Boolean get() = nodes.size + failedParts == spec?.parts?.size
    var failedParts = 0
        private set

    /** Where the rig sits in owner space (compare mode puts two rigs side by side). */
    var offset: Vec3 = Vec3.ZERO
        set(value) {
            field = value
            applyRootTransform()
        }
    var yawRadians = 0f
        private set

    /** Owner scale override (life size); null uses [fit]. */
    var scaleOverride: Float? = null
        set(value) {
            field = value
            applyRootTransform()
        }
    private var halfExtent = SceneController.DEFAULT_HALF_EXTENT

    // Leave a margin around user content for the title and the control rail.
    val shownScale: Float get() = scaleOverride ?: fit.scale * importScale * exhibitScale
    private var importScale = 1f
    private var exhibitScale = 1f

    fun frameExhibit(next: Float) {
        if (next != exhibitScale) {
            exhibitScale = next
            applyRootTransform()
        }
    }

    fun setHalfExtent(h: Float) {
        halfExtent = h
        spec?.let { fit = PoseEngine.fit(it, h) }
        applyRootTransform()
    }

    fun rotateBy(delta: Float) {
        yawRadians = (yawRadians + delta) % (2f * PI.toFloat())
        applyRootTransform()
    }

    private fun initialYaw(spec: SceneSpec?) = when (spec?.id) {
        "jet_engine" -> Turbofan.YAW
        "dc_motor" -> 0.58f
        "gearbox", "centrifugal_pump" -> -0.52f
        "computer" -> Desktop.YAW
        "golden_gate" -> SuspensionBridge.YAW
        else -> drawing?.yaw ?: 0f
    }

    private fun initialPitch(id: String?) = when (id) {
        "jet_engine" -> Turbofan.PITCH
        "computer" -> Desktop.PITCH
        "golden_gate" -> SuspensionBridge.PITCH
        else -> drawing?.pitch ?: 0f
    }

    private var isolated: String? = null
    private var pitch = 0f

    val orientation get() = yawRadians to pitch
    fun restoreOrientation(orientation: Pair<Float, Float>) {
        yawRadians = orientation.first
        pitch = orientation.second
        applyRootTransform()
    }

    fun inspect(id: String?, zoom: Float) {
        if (id != isolated) {
            isolated = id
            if (drawing == null) pitch = if (id == null) initialPitch(spec?.id) else 0f
            nodes.forEach { (key, node) -> node.entity.enabled = id == null || key == id }
        }
        if (id != null) {
            nodes[id]?.let {
                val radius = PoseEngine.boundingRadius(it.part).coerceAtLeast(.001f)
                scaleOverride = halfExtent * (.27f + .24f * zoom) / radius
            }
        }
    }

    fun tilt(delta: Float) {
        if ((isolated == null && spec?.id?.startsWith("detail/") != true) || !delta.isFinite()) return
        pitch = (pitch + delta).coerceIn(-1.5f, 1.5f)
        applyRootTransform()
    }

    fun resetRotation() {
        pitch = initialPitch(spec?.id)
        yawRadians = initialYaw(spec)
        applyRootTransform()
    }

    /**
     * Builds entities for [newSpec]. If [newSpec] extends the shown one (a streamed model gaining
     * parts), only the new parts are built; otherwise everything is replaced.
     */
    suspend fun sync(newSpec: SceneSpec, initial: List<PartPose>) {
        val old = spec
        if (old == newSpec && ready) return
        val extends = old != null && old.id == newSpec.id && newSpec.parts.size > old.parts.size &&
            newSpec.parts.subList(0, old.parts.size) == old.parts
        if (!extends && old != newSpec) {
            clear()
            yawRadians = initialYaw(newSpec)
            pitch = initialPitch(newSpec.id)
            exhibitScale = 1f
        }
        spec = newSpec
        importScale = if (imported.isEmpty()) {
            1f
        } else {
            val span = PoseEngine.assembledSize(newSpec)
            if (span.y > span.x * .88f) .55f else .72f
        }
        fit = PoseEngine.fit(newSpec, halfExtent)
        val modelExtent = 1f / PoseEngine.fit(newSpec, 1f).scale
        val minCollider = modelExtent * 0.03f
        val startPoses = initial.associateBy { it.partId }
        newSpec.parts.filter { it.id !in nodes }.forEach { part ->
            try {
                // Yield between SDK uploads so the window can draw and accept input on cold launch.
                withFrameNanos { }
                val node = buildPart(part, minCollider)
                nodes[part.id] = node
                entityToPart[node.entity.id] = part.id
                node.meshEntities.keys.forEach { entityToPart[it.id] = part.id }
                root.addChild(node.entity)
                applyPoses(listOfNotNull(startPoses[part.id]), emptyMap(), false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ResourceLoadingException) {
                failedParts++
                Log.e(TAG, "part ${part.id} (${part.primitive}) failed to build", e)
            } catch (e: IllegalStateException) {
                failedParts++
                Log.e(TAG, "part ${part.id} skipped: ${e.message}")
            }
        }
        if (newSpec.id == "paper" && binding == null) {
            val group = Entity()
            root.addChild(group)
            binding = group
            ResearchPaper.binding().forEach { (token, shape) ->
                val key = "paper:binding:$token"
                val mesh = bank.mesh(key) { upload(key, shape) }
                val child = Entity()
                child.components.set(ModelComponent(mesh, bank.material(token, Look.NORMAL, false, "paper")))
                group.addChild(child)
            }
        }
        if (newSpec.id == "golden_gate" && bay == null) {
            val group = Entity()
            root.addChild(group)
            bay = group
            BridgeBay.layers().forEach { (hex, shape) ->
                val key = "bridge-bay:$hex"
                val child = Entity()
                child.components.set(ModelComponent(bank.mesh(key) { upload(key, shape) }, bank.helper(hex)))
                group.addChild(child)
            }
            frameBridge(0f, true)
        }
        applyRootTransform()
        // scripts/ship.sh's smoke test waits for this line (tag EXPLODED/render).
        Log.i(RENDER_TAG, "model ${newSpec.id} loaded: ${nodes.size} parts, $failedParts failed")
    }

    fun framePaper(spread: Float, reading: Boolean) {
        binding?.let { group ->
            group.enabled = reading && isolated == null && spread < .46f
            group.components[TransformComponent::class.java]?.setPosition(Vector3(0f, -fit.center.y, -.36f * spread))
        }
        frameExhibit(if (reading) .87f - .13f * spread else .72f)
    }

    fun frameBridge(fraction: Float, landscape: Boolean) {
        val t = if (isolated == null) fraction else 0f
        bridgeSpread = t
        assemblyYaw = -.42f * t
        bay?.let { group ->
            val reveal = (1f - fraction * 2.4f).coerceIn(0f, 1f)
            group.enabled = landscape && isolated == null && reveal > .001f
            if (group.enabled) {
                group.components[TransformComponent::class.java]?.apply {
                    setScaleVector(Vector3(reveal, reveal, reveal))
                    setPosition(Vector3(0f, BridgeBay.WATERLINE - fit.center.y - .055f * (1f - reveal), 0f))
                }
            }
        }
        for ((id, pair) in bridgePairs) {
            val pivot = SuspensionBridge.pivot(id)
            val x = (pivot + (SuspensionBridge.spacing(id) - pivot) * t) / SuspensionBridge.scale(id, t).x
            val yaw = if (id == "anchors") .38f else 1.06f
            for ((side, child) in pair) {
                child.components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(side * x, 0f, 0f))
                    setQuaternion(Quat4.axisAngle(Vec3(0f, 1f, 0f), yaw * t).toSdk())
                }
            }
        }
        exhibitScale = 1.01f - .13f * t
        applyRootTransform()
    }

    // Parent the indicators to their own modules so hand pulls and explosion preserve alignment.
    private val indicators = mutableMapOf<String, Entity>()

    private val meters = mutableMapOf<Int, Entity>()

    fun meters(peaks: List<Float>, score: Score) {
        for ((row, mask) in meters) {
            val gain = score.gains(row)
            val peak = (peaks.getOrNull(row) ?: 0f) * max(gain.first, gain.second)
            val bars = (kotlin.math.sqrt(peak) * 18f).toInt().coerceIn(0, 12)
            mask.enabled = peaks.isNotEmpty() && bars < 12
            if (!mask.enabled) continue
            val height = (12 - bars) * .007f
            mask.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(.007f, .0425f - height / 2, .029f))
                setScaleVector(Vector3(.025f, height, .002f))
            }
        }
    }

    fun playhead(slot: Int, score: Score = Score()) {
        if (spec?.id != "song") return
        for ((id, line) in indicators) {
            val row = SongRack.solo(id) ?: continue
            val pad = '_' !in id
            val active = slot in 0..15 && score.levels[row] > 0 && (score.solo == null || score.solo == row)
            line.enabled = active && (pad || score.hit(row, slot))
            if (!line.enabled) continue
            line.components[TransformComponent::class.java]?.apply {
                if (pad) {
                    setPosition(Vector3(SongRack.padX(slot), -.013f, .035f))
                    setScaleVector(Vector3(.005f, .045f, .002f))
                } else {
                    setPosition(Vector3(0f, 0f, .034f))
                    setScaleVector(Vector3(.013f, .013f, .003f))
                }
            }
        }
    }

    /** Fit the authored assembly, independent of where the hands put its pieces. */
    fun fitDrawing(poses: List<PartPose>, focus: Int?) {
        val design = drawing ?: return
        val displacement = poses.indices.maxOf { i ->
            (poses[i].position - Vec3.of(design.scene.parts[i].position)).length()
        }
        val extension = (displacement / .14f).coerceAtMost(1f)
        val angle = if (focus == null && design.axialView) extension * .50f else 0f
        if (assemblyYaw != angle) {
            assemblyYaw = angle
            applyRootTransform()
        }
        if (focus == null) {
            val extent = poses.indices.maxOf { i ->
                val radius = PoseEngine.boundingRadius(design.scene.parts[i])
                (poses[i].position - fit.center).length() + radius
            }
            val factor = when {
                design.scanning -> .76f
                design.axialView -> .64f + .12f * extension
                else -> .64f
            }
            val desired = halfExtent * factor / extent.coerceAtLeast(.01f)
            if (scaleOverride != desired) scaleOverride = desired
        }
    }

    /** Anchor guides to the displayed poses, including any free or reattached pieces. */
    fun drawGuides(poses: List<PartPose>, phase: Float, focus: Int?) {
        val design = drawing ?: return
        val positions = design.markers(poses, phase, focus)
        showMarkers(positions, focus, design.scanning)
    }

    fun showMarkers(positions: List<Vec3>, focus: Int?, scanning: Boolean) {
        while (guides.size < positions.size) {
            val mesh = bank.mesh("guide") { MeshResource.createSphere(radius = .5f) }
            val guide = Entity()
            guide.components.set(ModelComponent(mesh, bank.helper("#4AFAF3")))
            root.addChild(guide)
            guides.add(guide)
        }
        guides.forEachIndexed { index, entity ->
            entity.enabled = index < positions.size
            val pos = positions.getOrNull(index) ?: return@forEachIndexed
            val p = if (focus == null) pos - fit.center else pos
            entity.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(p.x, p.y, p.z))
                val r = .012f - (index % 5) * .0014f
                setScaleVector(if (scanning) Vector3(.004f, .05f, .006f) else Vector3(r, r, r))
            }
        }
    }

    fun bounds(id: String) = nodes[id]?.bounds

    fun anchor(id: String): Vec3? = current[id]?.minus(fit.center)

    fun snapshot(): Map<String, Vec3> = HashMap(current)

    fun applyPoses(
        poses: List<PartPose>,
        looks: Map<String, Look>,
        colorblind: Boolean,
        hands: HandAssembly? = null,
        overlay: Field? = null,
        fanTurns: Float = 0f,
    ) {
        val frame = handFrame
        poses.forEach { pose ->
            val node = nodes[pose.partId] ?: return@forEach
            if (isolated != null && isolated != pose.partId) return@forEach
            val local = if (isolated != null) Vec3.ZERO else pose.position - fit.center
            node.entity.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(local.x, local.y, local.z))
                setQuaternion(pose.rotation.toSdk())
                val s = if (isolated == null) hands?.thumbnail(pose.partId, frame) ?: 1f else 1f
                if (bridgeSpread > 0f) {
                    val size = SuspensionBridge.scale(pose.partId, bridgeSpread) * s
                    setScaleVector(Vector3(size.x, size.y, size.z))
                } else {
                    val size = if (jetSpread > 0f && isolated == null) s * Turbofan.scale(pose.partId, jetSpread) else s
                    setScaleVector(Vector3(size, size, size))
                }
            }
            node.rotors.forEach { rotor ->
                val spin = Quat4.axisAngle(Vec3(0f, 0f, 1f), fanTurns * 2f * PI.toFloat())
                rotor.entity.components[TransformComponent::class.java]?.setQuaternion((rotor.basis * spin).toSdk())
            }
            current[pose.partId] = pose.position
            val look = looks[pose.partId] ?: Look.NORMAL
            val tint = overlay?.color(pose.partId, colorblind)?.takeIf { look == Look.NORMAL }
            if (node.look != look || node.colorblind != colorblind || node.tint != tint) {
                node.tint = tint
                node.meshEntities.forEach { (mesh, token) ->
                    val material = tint?.let { bank.helper(it) }
                        ?: bank.material(token, look, colorblind, spec?.id)
                    mesh.components[ModelComponent::class.java]?.materials?.set(0, material)
                }
                node.look = look
                node.colorblind = colorblind
            }
        }
    }

    fun partIdFor(entity: Entity?): String? = entity?.let { entityToPart[it.id] }

    fun owns(partId: String): Boolean = partId in nodes

    /** A part's center in [space]'s coordinates (meters), for panels, labels and leader lines. */
    fun partPositionIn(partId: String, space: Entity): Vector3? {
        val side = if (partId == "saddles" || partId == "anchors") 1 else -1
        val anchor = bridgePairs[partId]?.get(side) ?: nodes[partId]?.entity
        return anchor?.convertPositionTo(Vector3.ZERO, space)
    }

    fun clear() {
        indicators.clear()
        meters.clear()
        nodes.values.forEach { node ->
            node.socket?.let {
                root.removeChild(it)
                it.destroy()
            }
            root.removeChild(node.entity)
            node.entity.destroy()
        }
        bank.forgetMeshes()
        isolated = null
        pitch = 0f
        guides.forEach {
            root.removeChild(it)
            it.destroy()
        }
        guides.clear()
        assemblyYaw = 0f
        bridgeSpread = 0f
        jetSpread = 0f
        bridgePairs.clear()
        bay?.let {
            root.removeChild(it)
            it.destroy()
        }
        bay = null
        binding?.let {
            root.removeChild(it)
            it.destroy()
        }
        binding = null
        nodes.clear()
        entityToPart.clear()
        current.clear()
        spec = null
        failedParts = 0
    }

    fun destroy() {
        clear()
        root.destroy()
    }

    val handFrame get() = HandAssembly.Frame(
        Quat4.axisAngle(Vec3(1f, 0f, 0f), pitch) * Quat4.axisAngle(Vec3(0f, 1f, 0f), yawRadians + assemblyYaw),
        shownScale,
        fit.center,
        halfExtent,
    )

    /** Non-interactive copies share the real meshes so openings and small fittings line up. */
    fun sockets(hands: HandAssembly?) {
        nodes.forEach { (id, node) ->
            val pose = hands?.socket(id)
            if (pose == null || isolated != null) {
                if (node.socket?.enabled == true) node.socket?.enabled = false
                return@forEach
            }
            val ghost = node.socket ?: Entity().also { group ->
                node.geometry.forEachIndexed { index, mesh ->
                    val child = Entity()
                    child.components.set(ModelComponent(mesh, bank.helper("#56E9D8", .28f)))
                    group.addChild(child)
                    if (id in bridgePairs) {
                        val side = if (index < node.geometry.size / 2) -1 else 1
                        val x = side * SuspensionBridge.pivot(id)
                        child.components[TransformComponent::class.java]?.setPosition(Vector3(x, 0f, 0f))
                    }
                }
                root.addChild(group)
                node.socket = group
            }
            ghost.enabled = true
            val p = pose.position - fit.center
            ghost.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(p.x, p.y, p.z))
                setQuaternion(pose.rotation.toSdk())
            }
        }
    }

    private fun applyRootTransform() {
        val s = shownScale
        root.components[TransformComponent::class.java]?.apply {
            val lift = when {
                isolated != null -> 0f
                spec?.id == "golden_gate" -> halfExtent * (.11f - .08f * bridgeSpread)
                spec?.id == "paper" -> halfExtent * .145f
                spec?.id == "song" -> halfExtent * .075f
                else -> 0f
            }
            setPosition(Vector3(offset.x, offset.y + lift, offset.z))
            setQuaternion(handFrame.orientation.toSdk())
            setScaleVector(Vector3(s, s, s))
        }
    }

    private fun upload(key: String, shape: PartMesh): MeshResource {
        fun Vec3.sdk() = Vector3(x, y, z)
        val data = MeshModel(shape.vertices.map { it.sdk() }, shape.indices, shape.normals.map { it.sdk() })
        return MeshResource.createWithMeshModel(data, name = "part_${key.hashCode()}")
    }

    // ---- building ----

    private fun buildPart(part: Part, minCollider: Float): PartNode {
        val entity = Entity().also { it.setName("part_${part.id}") }
        val p = part.params
        val meshEntities = mutableMapOf<Entity, ColorToken>()

        val geometry = mutableListOf<MeshResource>()
        val meshes = mutableListOf<PartMesh>()
        val desktop = spec?.id == "computer"
        val rotors = mutableListOf<Rotor>()
        val paired = spec?.id == "golden_gate" && SuspensionBridge.pivot(part.id) > 0f
        fun meshChild(mesh: MeshResource, token: ColorToken = part.colorToken, parent: Entity = entity): Entity {
            val child = Entity()
            child.components.set(ModelComponent(mesh, bank.material(token, Look.NORMAL, false, spec?.id)))
            parent.addChild(child)
            meshEntities[child] = token
            geometry.add(mesh)
            return child
        }

        fun radial() {
            val model = spec?.id.orEmpty()
            if (model == "jet_engine" || (model == "computer" && part.id == "fan")) {
                val layers = RotorMeshes.layers(model, part)
                meshes.addAll(layers.values)
                layers.forEach { (finish, mesh) ->
                    val key = "$model:${part.id}:$finish"
                    meshChild(bank.mesh(key) { upload(key, mesh) }, finish)
                }
                return
            }
            val key = "radial:$model:${part.id}:${part.primitive}:$p"
            meshChild(bank.mesh(key) { upload(key, PartMesh.build(model, part)) })
        }

        val collider: ShapeResource = when (part.primitive) {
            Primitive.BOX -> {
                val s = need(p.size, "size")
                val model = spec?.id.orEmpty()
                val detail = model.startsWith("detail/")
                val custom = imported[part.id]
                if (custom != null) {
                    val key = "$model:${part.id}"
                    meshChild(bank.mesh(key) { upload(key, custom) })
                } else if (paired) {
                    bridgePairs[part.id] = listOf(-1, 1).associateWith { side ->
                        val half = Entity()
                        entity.addChild(half)
                        entityToPart[half.id] = part.id
                        val shapes = SuspensionBridge.layers(part.id, side).map { (token, layer) ->
                            val key = "bridge:${part.id}:$side:$token"
                            val mesh = bank.mesh(key) { upload(key, layer) }
                            meshChild(mesh, token, half)
                            ShapeResource.createStaticMesh(mesh)
                        }
                        half.components.set(CollisionComponent(collisionShape = shapes, physicsMaterial = bank.physics))
                        half.components.set(InteractableComponent())
                        half.components.set(HoverEffectComponent())
                        half
                    }
                    meshes.addAll(SuspensionBridge.layers(part.id).values)
                } else if (detail || model in setOf("paper", "golden_gate", "song", "computer")) {
                    val layers = if (detail) {
                        requireNotNull(drawing).layers(part)
                    } else {
                        Exhibits.layers(model, part)
                    }
                    meshes.addAll(layers.values)
                    layers.forEach { (token, layer) ->
                        val key = "$model:${part.id}:$p:$token"
                        meshChild(bank.mesh(key) { upload(key, layer) }, token)
                    }
                } else {
                    meshChild(
                        bank.mesh("box:${s[0]}:${s[1]}:${s[2]}:${p.cornerRadius ?: 0f}") {
                            MeshResource.createBox(
                                size = Vector3(s[0], s[1], s[2]),
                                cornerRadius = p.cornerRadius ?: 0f,
                            )
                        },
                    )
                }
                ShapeResource.createBox(Vector3(max(s[0], minCollider), max(s[1], minCollider), max(s[2], minCollider)))
            }
            Primitive.CYLINDER -> {
                val r = need(p.radius, "radius")
                val h = need(p.height, "height")
                radial()
                ShapeResource.createBox(Vector3(max(2 * r, minCollider), max(h, minCollider), max(2 * r, minCollider)))
            }
            Primitive.CONE -> {
                val r = need(p.radius, "radius")
                val h = need(p.height, "height")
                radial()
                ShapeResource.createBox(Vector3(max(2 * r, minCollider), max(h, minCollider), max(2 * r, minCollider)))
            }
            Primitive.CAPSULE -> {
                val r = need(p.radius, "radius")
                val h = need(p.height, "height")
                meshChild(bank.mesh("cap:$r:$h") { MeshResource.createCapsule(height = h, radius = r) })
                ShapeResource.createCapsule(height = max(h, minCollider), radius = max(r, minCollider / 2))
            }
            Primitive.SPHERE -> {
                val r = need(p.radius, "radius")
                meshChild(bank.mesh("sph:$r") { MeshResource.createSphere(radius = r) })
                ShapeResource.createSphere(max(r, minCollider / 2))
            }
            Primitive.TORUS -> {
                val outer = need(p.outerRadius, "outerRadius")
                val inner = need(p.innerRadius, "innerRadius")
                if (spec?.id == "jet_engine") {
                    radial()
                } else {
                    meshChild(
                        bank.mesh(
                            "tor:$outer:$inner",
                        ) { MeshResource.createTorus(outerRingRadius = outer, innerRingRadius = inner) },
                    )
                }
                val tube = max(outer - inner, minCollider)
                ShapeResource.createBox(Vector3(max(2 * outer, minCollider), tube, max(2 * outer, minCollider)))
            }
            Primitive.GEAR -> {
                val r = need(p.radius, "radius")
                val thick = need(p.thickness, "thickness")
                radial()
                ShapeResource.createBox(
                    Vector3(max(2 * r, minCollider), max(thick, minCollider), max(2 * r, minCollider)),
                )
            }
        }
        if (paired) {
            collider.close()
            return PartNode(part, entity, meshEntities, geometry, Gauge.bounds(meshes), rotors)
        }
        // Spanning boxes across hollow structures would intercept pinches through empty space.
        val openFrame = when (spec?.id) {
            "golden_gate" -> part.id !in setOf("deck", "truck", "truss")
            "jet_engine" -> part.id in setOf(
                "intake", "nacelle", "lower_cowl", "fan_frame", "outlet_guide", "exhaust_frame", "nozzle",
            )
            "computer" -> part.id == "cover" || part.id == "tray"
            else -> false
        }
        val shapes = mutableListOf<ShapeResource>()
        if (openFrame) {
            try {
                geometry.forEachIndexed { index, mesh ->
                    // Keep the glass selectable at its frame while allowing pinches through the pane.
                    if (!desktop || meshEntities.values.elementAt(index) != ColorToken.GLASS) {
                        shapes.add(ShapeResource.createStaticMesh(mesh))
                    }
                }
            } catch (e: ResourceLoadingException) {
                shapes.forEach { it.close() }
                shapes.clear()
                Log.w(TAG, "Falling back to simple collider for ${part.id}", e)
            }
        }
        if (shapes.isEmpty()) shapes.add(collider) else collider.close()
        val meter = part.id.endsWith("_mix")
        if (spec?.id == "song" && ('_' !in part.id || part.id.endsWith("_out") || meter)) {
            val mesh = bank.mesh("song:indicator") {
                MeshResource.createBox(size = Vector3(1f, 1f, 1f), cornerRadius = 0f)
            }
            val light = Entity()
            light.enabled = false
            val token = if (meter) ColorToken.RUBBER else ColorToken.CERAMIC
            light.components.set(ModelComponent(mesh, bank.material(token, Look.NORMAL, false, "song")))
            entity.addChild(light)
            if (meter) meters[requireNotNull(SongRack.solo(part.id))] = light else indicators[part.id] = light
        }
        // Attach fans after the static colliders so their local meshes do not block the case centre.
        if (desktop) {
            Desktop.fans(part.id).forEach { (position, radius, basis) ->
                val key = "desktop:rotor:$radius"
                val mesh = bank.mesh(key) { upload(key, Desktop.rotor(radius)) }
                val child = meshChild(mesh, ColorToken.PLASTIC)
                child.components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(position.x, position.y, position.z))
                    setQuaternion(basis.toSdk())
                }
                rotors.add(Rotor(child, basis))
            }
        }
        entity.components.set(CollisionComponent(collisionShape = shapes, physicsMaterial = bank.physics))
        entity.components.set(InteractableComponent())
        entity.components.set(HoverEffectComponent())
        return PartNode(part, entity, meshEntities, geometry, Gauge.bounds(meshes), rotors)
    }

    /** Params are guaranteed by SpecValidator; a gap here means an unvalidated spec slipped through. */
    private fun <T : Any> need(value: T?, name: String): T =
        checkNotNull(value) { "validated spec is missing params.$name" }

    private companion object {
        const val TAG = "EXPLODED/rig"
        const val RENDER_TAG = "EXPLODED/render"
    }
}

internal fun Quat4.toSdk(): Quat = Quat(x, y, z, w)
