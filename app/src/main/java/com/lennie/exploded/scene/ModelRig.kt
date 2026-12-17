package com.lennie.exploded.scene

import android.util.Log
import androidx.compose.runtime.withFrameNanos
import com.lennie.exploded.domain.ColorToken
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
import com.lennie.exploded.domain.RotorMeshes
import com.lennie.exploded.domain.SceneSpec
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
import kotlin.math.PI
import kotlin.math.max

/** GPU resources shared by every rig: one mesh per primitive size, one material per token, look and palette. */
class ResourceBank {
    private val meshes = HashMap<String, MeshResource>()
    private val materials = HashMap<Triple<ColorToken, Look, Boolean>, Material>()

    // PICO closes resources when the last entity using them is destroyed. Share a small,
    // explicitly owned material palette. Mesh lifetimes stay tied to the entities.
    private val physicsResource = lazy { PhysicsMaterialResource().apply { toGlobal() } }
    val physics: PhysicsMaterialResource by physicsResource

    fun mesh(key: String, create: () -> MeshResource): MeshResource = meshes.getOrPut(key, create)

    fun forgetMeshes() = meshes.clear()

    fun material(token: ColorToken, look: Look, colorblind: Boolean): Material = materials.getOrPut(
        Triple(token, look, colorblind),
    ) {
        val finish = Palette.finish(token, colorblind)
        val opacity = Palette.opacity(finish, look)
        val blending = if (opacity < 1f) BlendingMode.TRANSPARENT else BlendingMode.OPAQUE
        PhysicallyBasedMaterial.create(blending).apply {
            toGlobal()
            setBaseColor(Color4.fromSRGBHex(finish.hex))
            setRoughness(finish.roughness)
            setMetallic(finish.metallic)
            if (opacity < 1f) setOpacity(opacity)
            Palette.glow(look, colorblind)?.let { g -> setEmissiveColor(Color4(g[0], g[1], g[2], 1f)) }
        }
    }

    private val helpers = HashMap<Pair<String, Float>, Material>()

    /** Matte material for helper geometry: leader lines, reference figures, the virtual table. */
    fun helper(hex: String, opacity: Float = 1f): Material = helpers.getOrPut(hex to opacity) {
        PhysicallyBasedMaterial.create(if (opacity < 1f) BlendingMode.TRANSPARENT else BlendingMode.OPAQUE).apply {
            toGlobal()
            setBaseColor(Color4.fromSRGBHex(hex))
            setRoughness(0.8f)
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

    private class PartNode(
        val part: Part,
        val entity: Entity,
        val meshEntities: Map<Entity, ColorToken>,
        val geometry: List<MeshResource>,
        val bounds: Gauge.Bounds?,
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
    val shownScale: Float get() = scaleOverride ?: fit.scale * importScale
    private var importScale = 1f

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
        "jet_engine", "dc_motor" -> 0.58f
        "gearbox", "centrifugal_pump" -> -0.52f
        "computer" -> 0.45f
        "golden_gate" -> .24f
        else -> drawing?.yaw ?: 0f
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
            if (drawing == null) pitch = 0f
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
        pitch = drawing?.pitch ?: 0f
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
            pitch = drawing?.pitch ?: 0f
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
            } catch (e: ResourceLoadingException) {
                failedParts++
                Log.e(TAG, "part ${part.id} (${part.primitive}) failed to build", e)
            } catch (e: IllegalStateException) {
                failedParts++
                Log.e(TAG, "part ${part.id} skipped: ${e.message}")
            }
        }
        applyRootTransform()
        // scripts/ship.sh's smoke test waits for this line (tag EXPLODED/render).
        Log.i(RENDER_TAG, "model ${newSpec.id} loaded: ${nodes.size} parts, $failedParts failed")
    }

    private var cursor: Entity? = null

    fun playhead(slot: Int, spread: Float) {
        if (slot !in 0..15 || spec?.id != "song") {
            cursor?.enabled = false
            return
        }
        val line = cursor ?: Entity().also {
            val mesh = bank.mesh("playhead") {
                MeshResource.createBox(size = Vector3(.004f, 1f, .003f), cornerRadius = 0f)
            }
            it.components.set(ModelComponent(mesh, bank.material(ColorToken.ACCENT, Look.SELECTED, false)))
            root.addChild(it)
            cursor = it
        }
        line.enabled = true
        line.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3((slot - 7.5f) * .041f, 0f, .045f))
            setScaleVector(Vector3(1f, .28f + spread * .372f, 1f))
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
                setScaleVector(Vector3(s, s, s))
            }
            current[pose.partId] = pose.position
            val look = looks[pose.partId] ?: Look.NORMAL
            val tint = overlay?.color(pose.partId, colorblind)?.takeIf { look == Look.NORMAL }
            if (node.look != look || node.colorblind != colorblind || node.tint != tint) {
                node.tint = tint
                node.meshEntities.forEach { (mesh, token) ->
                    val material = tint?.let { bank.helper(it) } ?: bank.material(token, look, colorblind)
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
    fun partPositionIn(partId: String, space: Entity): Vector3? =
        nodes[partId]?.entity?.convertPositionTo(Vector3.ZERO, space)

    fun clear() {
        cursor?.let {
            root.removeChild(it)
            it.destroy()
            cursor = null
        }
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
                node.geometry.forEach { mesh ->
                    val child = Entity()
                    child.components.set(ModelComponent(mesh, bank.helper("#56E9D8", .28f)))
                    group.addChild(child)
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
            setPosition(Vector3(offset.x, offset.y, offset.z))
            setQuaternion(handFrame.orientation.toSdk())
            setScaleVector(Vector3(s, s, s))
        }
    }

    // ---- building ----

    private fun buildPart(part: Part, minCollider: Float): PartNode {
        val entity = Entity().also { it.setName("part_${part.id}") }
        val p = part.params
        val meshEntities = mutableMapOf<Entity, ColorToken>()

        val geometry = mutableListOf<MeshResource>()
        val meshes = mutableListOf<PartMesh>()
        fun meshChild(mesh: MeshResource, token: ColorToken = part.colorToken) {
            val child = Entity()
            child.components.set(ModelComponent(mesh, bank.material(token, Look.NORMAL, false)))
            entity.addChild(child)
            meshEntities[child] = token
            geometry.add(mesh)
        }

        fun upload(key: String, shape: PartMesh): MeshResource {
            fun Vec3.sdk() = Vector3(x, y, z)
            val data = MeshModel(shape.vertices.map { it.sdk() }, shape.indices, shape.normals.map { it.sdk() })
            return MeshResource.createWithMeshModel(data, name = "part_${key.hashCode()}")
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
        // Spanning boxes across hollow structures would intercept pinches through empty space.
        val openFrame = when (spec?.id) {
            "golden_gate" -> part.id !in setOf("deck", "truck", "truss")
            "jet_engine" -> part.id == "nacelle"
            "computer" -> part.id == "cover"
            else -> false
        }
        val shapes = mutableListOf<ShapeResource>()
        if (openFrame) {
            try {
                geometry.forEach { shapes.add(ShapeResource.createStaticMesh(it)) }
            } catch (e: ResourceLoadingException) {
                shapes.forEach { it.close() }
                shapes.clear()
                Log.w(TAG, "Falling back to simple collider for ${part.id}", e)
            }
        }
        if (shapes.isEmpty()) shapes.add(collider) else collider.close()
        entity.components.set(CollisionComponent(collisionShape = shapes, physicsMaterial = bank.physics))
        entity.components.set(InteractableComponent())
        entity.components.set(HoverEffectComponent())
        return PartNode(part, entity, meshEntities, geometry, Gauge.bounds(meshes))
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
