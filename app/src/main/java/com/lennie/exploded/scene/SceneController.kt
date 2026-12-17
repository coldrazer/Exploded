package com.lennie.exploded.scene

import com.lennie.exploded.domain.Fit
import com.lennie.exploded.domain.LabelLayout
import com.lennie.exploded.domain.PartPose
import com.lennie.exploded.domain.Quat4
import com.lennie.exploded.domain.RealScale
import com.lennie.exploded.domain.SceneSpec
import com.lennie.exploded.domain.Vec3
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.math.Vector3
import kotlin.math.abs

/**
 * Owns every Entity for one SpatialView: the main model rig, a second rig for compare mode
 * (add-on 16), leader lines for floating labels (add-on 12), the life-size reference figure
 * (add-on 11) and the virtual table (add-on 10). Main thread only.
 *
 *   owner (identity, SpatialView child; attachment panels hang here too)
 *     ├─ primary rig root
 *     ├─ secondary rig root (compare)
 *     ├─ leader line per label
 *     └─ reference figure / table
 */
class SceneController(private val workbench: Boolean = false) {

    val owner: Entity = Entity().also { it.setName("exploded_owner") }
    private val bank = ResourceBank()
    val primary = ModelRig(bank, "rig_primary")
    internal val instruments = Instruments(bank, this)
    private var secondary: ModelRig? = null
    private var attached = false
    private val adopted = HashSet<Long>()
    private val leaders = HashMap<String, Entity>()
    private var reference: Entity? = null
    private var referenceKey: String? = null
    private var table: Entity? = null

    /** Usable half-extent of the SpatialView, meters. */
    var halfExtent = DEFAULT_HALF_EXTENT
        private set

    /** Meters per pixel of drag, calibrated from the measured view (see [setBounds]). */
    var metersPerPx = DEFAULT_METERS_PER_PX
        private set

    val loadedSpecId: String? get() = primary.spec?.id

    fun attach(content: SpatialViewContent) {
        if (attached) return
        content.addEntity(owner)
        owner.addChild(primary.root)
        attached = true
        layout()
    }

    /** Hangs an attachment panel's entity under [owner] once, so panels share the model's space. */
    fun adopt(entity: Entity) {
        if (adopted.add(entity.id)) owner.addChild(entity)
    }

    /**
     * [halfExtentMeters] from converting the view's corner into entity space; [widthPx] from layout.
     * Their ratio turns drag pixels into meters, without needing a density-to-meters API.
     */
    fun setBounds(halfExtentMeters: Float, widthPx: Int, halfWidth: Float = halfExtentMeters) {
        if (!halfExtentMeters.isFinite() || halfExtentMeters <= 0f) return
        if (widthPx > 0) metersPerPx = 2f * halfWidth / widthPx
        if (abs(halfExtentMeters - halfExtent) < 1e-4f) return
        halfExtent = halfExtentMeters
        layout()
    }

    fun rotateBy(deltaRadians: Float) {
        if (!deltaRadians.isFinite()) return
        if (instruments.plotting)return instruments.rotate(deltaRadians)
        primary.rotateBy(deltaRadians)
        secondary?.rotateBy(deltaRadians)
    }

    fun resetRotation() {
        if (instruments.plotting)return instruments.reset()
        primary.resetRotation()
        secondary?.resetRotation()
    }

    suspend fun showPrimary(spec: SceneSpec, initial: List<PartPose>) = primary.sync(spec, initial)

    /** Compare mode: a second model to the right, both at half size. Null removes it. */
    suspend fun showSecondary(spec: SceneSpec?, poses: List<PartPose>) {
        if (spec == null) {
            secondary?.let {
                owner.removeChild(it.root)
                it.destroy()
            }
            secondary = null
            layout()
            return
        }
        val rig = secondary ?: ModelRig(bank, "rig_secondary").also {
            secondary = it
            owner.addChild(it.root)
        }
        if (rig.spec != spec) {
            layout()
        }
        rig.sync(spec, poses)
        rig.applyPoses(poses, emptyMap(), colorblind = false)
    }

    fun secondaryColorblind(poses: List<PartPose>, colorblind: Boolean) = secondary?.applyPoses(
        poses,
        emptyMap(),
        colorblind,
    )

    private fun layout() {
        val compare = secondary != null
        val each = if (compare) halfExtent * 0.5f else halfExtent
        primary.setHalfExtent(each * FILL)
        val center = if (workbench) Vec3(halfExtent * .46f, halfExtent * .09f, 0f) else Vec3.ZERO
        primary.offset = if (compare) center + Vec3(-halfExtent * 0.46f, 0f, 0f) else center
        secondary?.setHalfExtent(each * FILL)
        secondary?.offset = center + Vec3(halfExtent * 0.46f, 0f, 0f)
    }

    fun partIdFor(entity: Entity?): String? = primary.partIdFor(entity)

    fun partPositionInOwner(partId: String): Vector3? = primary.partPositionIn(partId, owner)

    /** Owner-space rig fit including any life-size override, for pull math and cutaway. */
    fun primaryFit(): Fit = Fit(primary.fit.center, primary.shownScale)

    /** A drag delta in pixels (y down) as an owner-space vector in meters (y up). */
    fun dragToOwner(dx: Float, dy: Float, dz: Float): Vec3 = Vec3(dx, -dy, dz) * metersPerPx

    // ---- floating labels ----

    /** Thin rods from each part to its tag. Labels not in [labels] lose their rods. */
    fun updateLeaders(labels: List<LabelLayout.Label>) {
        val keep = labels.map { it.partId }.toSet()
        leaders.keys.filterNot { it in keep }.forEach { id ->
            bank.forgetMeshes()
            leaders.remove(id)?.let {
                owner.removeChild(it)
                it.destroy()
            }
        }
        if (labels.isEmpty()) return
        val mesh = bank.mesh("leader") { MeshResource.createCylinder(height = 1f, radius = LEADER_RADIUS) }
        val material = bank.helper(LEADER_HEX, 0.85f)
        labels.forEach { label ->
            val rod = leaders.getOrPut(label.partId) {
                Entity().also { e ->
                    e.components.set(ModelComponent(mesh, material))
                    owner.addChild(e)
                }
            }
            val from = label.anchor
            val to = label.position
            val d = to - from
            val length = d.length()
            rod.enabled = length > 1e-4f
            if (length > 1e-4f) {
                val mid = (from + to) * 0.5f
                rod.components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(mid.x, mid.y, mid.z))
                    setQuaternion(Quat4.fromTo(Vec3(0f, 1f, 0f), d * (1f / length)).toSdk())
                    setScaleVector(Vector3(1f, length, 1f))
                }
            }
        }
    }

    // ---- life size reference ----

    /** Shows a hand or person silhouette at the shown scale when the model can't be shown 1:1. */
    fun updateReference(info: RealScale.Info?, visible: Boolean) {
        val show = visible && info != null && !info.fits && info.referenceShownMeters > 0.01f
        if (!show) {
            reference?.enabled = false
            return
        }
        val ref = info ?: return
        val h = ref.referenceShownMeters.coerceAtMost(halfExtent * 1.6f)
        val key = "${ref.reference}:${"%.3f".format(java.util.Locale.ROOT, h)}"
        val entity = reference ?: Entity().also {
            it.setName("life_size_reference")
            owner.addChild(it)
            reference = it
        }
        if (referenceKey != key) {
            val mesh = when (ref.reference) {
                RealScale.Reference.PERSON -> bank.mesh(
                    "ref:p:$key",
                ) { MeshResource.createCapsule(height = h, radius = h * 0.13f) }
                RealScale.Reference.HAND -> bank.mesh("ref:h:$key") {
                    MeshResource.createBox(size = Vector3(h * 0.45f, h, h * 0.12f), cornerRadius = h * 0.08f)
                }
            }
            entity.components.set(ModelComponent(mesh, bank.helper(REFERENCE_HEX, 0.55f)))
            referenceKey = key
        }
        entity.enabled = true
        entity.components[TransformComponent::class.java]?.setPosition(
            Vector3(halfExtent * 0.82f, -halfExtent * 0.55f + h / 2f, 0f),
        )
    }

    // ---- tabletop ----

    /** A virtual table slab under the model, for tabletop mode when no real table is found. */
    fun showTable(visible: Boolean, top: Vec3) {
        if (!visible) {
            table?.enabled = false
            return
        }
        val slab = table ?: Entity().also { e ->
            e.setName("virtual_table")
            val mesh = bank.mesh("table") {
                MeshResource.createBox(size = Vector3(TABLE_W, TABLE_T, TABLE_D), cornerRadius = 0.01f)
            }
            e.components.set(ModelComponent(mesh, bank.helper(TABLE_HEX)))
            owner.addChild(e)
            table = e
        }
        slab.enabled = true
        slab.components[TransformComponent::class.java]?.setPosition(Vector3(top.x, top.y - TABLE_T / 2f, top.z))
    }

    /** Moves the whole scene (used by the tabletop stage to sit the model on a table). */
    fun placeOwner(position: Vec3) {
        owner.components[TransformComponent::class.java]?.setPosition(Vector3(position.x, position.y, position.z))
    }

    fun destroy() {
        secondary?.destroy()
        secondary = null
        instruments.destroy()
        primary.destroy()
        leaders.values.forEach { it.destroy() }
        leaders.clear()
        reference?.destroy()
        table?.destroy()
        owner.destroy()
        bank.clear()
        adopted.clear()
        attached = false
    }

    companion object {
        /** Fallback until the SpatialView is measured, meters. */
        const val DEFAULT_HALF_EXTENT = 0.3f
        const val DEFAULT_METERS_PER_PX = 0.0006f

        /** Share of the measured half-extent the exploded model may fill. */
        const val FILL = 0.94f
        const val LEADER_RADIUS = 0.0012f
        const val LEADER_HEX = "#F2F2F2"
        const val REFERENCE_HEX = "#9DB4C8"
        const val TABLE_HEX = "#8A6A4A"
        const val TABLE_W = 0.9f
        const val TABLE_T = 0.04f
        const val TABLE_D = 0.6f
    }
}
