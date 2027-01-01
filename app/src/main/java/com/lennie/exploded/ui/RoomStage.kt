package com.lennie.exploded.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.lennie.exploded.R
import com.lennie.exploded.audio.SongPlayer
import com.lennie.exploded.domain.BayPier
import com.lennie.exploded.domain.Desktop
import com.lennie.exploded.domain.ElectronicsLab
import com.lennie.exploded.domain.FutureLab
import com.lennie.exploded.domain.FutureLab.Finish
import com.lennie.exploded.domain.Hangar
import com.lennie.exploded.domain.Library
import com.lennie.exploded.domain.Panorama
import com.lennie.exploded.domain.PartMesh
import com.lennie.exploded.domain.Quat4
import com.lennie.exploded.domain.RecordingStudio
import com.lennie.exploded.domain.Vec3
import com.lennie.exploded.scene.RenderDirector
import com.lennie.exploded.scene.SceneController
import com.lennie.exploded.scene.toSdk
import com.lennie.exploded.state.Backdrop
import com.lennie.exploded.state.UiState
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun <F : Enum<F>> Map<F, PartMesh>.texturedBatches(uv: F.(Vec3, Vec3) -> Vector2, texture: F.() -> Bitmap) =
    map { (surface, shape) ->
        fun Vec3.sdk() = Vector3(x, y, z)
        val coords = shape.vertices.mapIndexed { i, point -> surface.uv(point, shape.normals[i]) }
        val data =
            MeshModel(shape.vertices.map { it.sdk() }, shape.indices, shape.normals.map { it.sdk() }, uv0 = coords)
        Triple(surface.name, data, surface.texture())
    }

@Composable
internal fun RoomStage(state: UiState, backdrop: Backdrop, song: SongPlayer) {
    val resources = LocalContext.current.resources
    var stage by remember { mutableStateOf<SpatialViewContent?>(null) }
    SpatialView(modifier = Modifier.fillMaxSize()) { content, _ -> stage = content }
    val content = stage ?: return
    val environment = remember(content) { Entity() }
    var installed by remember(content) { mutableStateOf<Entity?>(null) }
    DisposableEffect(environment) {
        content.addEntity(environment)
        onDispose { environment.destroy() }
    }
    // Keep the existing room visible until its replacement has finished loading.
    LaunchedEffect(environment, backdrop) {
        fun install(room: Entity) {
            environment.addChild(room)
            installed?.let {
                environment.removeChild(it)
                it.destroy()
            }
            installed = room
        }
        if (backdrop != Backdrop.LAB) {
            val batches = withContext(Dispatchers.Default) {
                if (backdrop == Backdrop.BAY) {
                    val pixels = BitmapFactory.decodeResource(
                        resources,
                        R.drawable.env_bay,
                        BitmapFactory.Options().apply { inMutable = true },
                    )
                    softenWrap(pixels)
                    BayPier().batches.texturedBatches(BayPier.Surface::sample, BayPier.Surface::texture) +
                        Triple("sunset", bayHorizon(), pixels)
                } else if (backdrop == Backdrop.LIBRARY) {
                    Library().batches.texturedBatches(Library.Surface::sample, Library.Surface::texture)
                } else if (backdrop == Backdrop.RECORDING) {
                    RecordingStudio().batches.texturedBatches(
                        RecordingStudio.Surface::sample,
                        RecordingStudio.Surface::texture,
                    )
                } else if (backdrop == Backdrop.HANGAR) {
                    Hangar().batches.texturedBatches(Hangar.Surface::sample, Hangar.Surface::texture)
                } else {
                    ElectronicsLab().batches.texturedBatches(
                        ElectronicsLab.Surface::sample,
                        ElectronicsLab.Surface::texture,
                    )
                }
            }
            val group = Entity()
            for ((surface, data, texture) in batches) {
                val mesh = MeshResource.createWithMeshModel(data, name = "${backdrop.name}_$surface")
                val child = Entity()
                child.components.set(ModelComponent(mesh, roomMaterial(texture)))
                group.addChild(child)
            }
            install(group)
            return@LaunchedEffect
        }
        val (room, floor) = withContext(Dispatchers.Default) { FutureLab() to floorMap() }
        val group = Entity()
        room.batches.forEach { (finish, shape) ->
            fun Vec3.sdk() = Vector3(x, y, z)
            val uv = shape.vertices.mapIndexed { index, p -> coordinates(finish, p, shape.normals[index]) }
            val data =
                MeshModel(shape.vertices.map { it.sdk() }, shape.indices, shape.normals.map { it.sdk() }, uv0 = uv)
            val mesh = MeshResource.createWithMeshModel(data, name = "lab_$finish")
            val child = Entity()
            child.components.set(ModelComponent(mesh, finish.material(floor)))
            group.addChild(child)
        }
        install(group)
    }
    val walk = state.roomWalk
    if (walk == null) {
        LaunchedEffect(environment) { environment.place(.22f, 0f, -2.42f, 0f) }
        return
    }
    val scene = remember(environment) { SceneController() }
    val director = remember(scene) { RenderDirector(scene) }
    DisposableEffect(scene) {
        scene.attach(content)
        scene.setBounds(if (backdrop == Backdrop.LAB) .71f else .85f, 1920)
        onDispose { scene.destroy() }
    }
    val desktop = backdrop == Backdrop.ELECTRONICS && state.model?.id == "computer"
    val bridge = backdrop == Backdrop.BAY && state.model?.id == "golden_gate"
    val studio = backdrop == Backdrop.RECORDING
    val paper = backdrop == Backdrop.LIBRARY && state.model?.id == "paper"
    val magnification = when {
        paper -> 2.44f - .34f * state.explode
        studio -> 2.7f - .34f * state.explode
        desktop -> ElectronicsLab.PC_SCALE - 1.22f * state.explode
        bridge -> 2.48f - .52f * state.explode
        else -> null
    }
    val inputs = renderInputs(state, magnification).copy(handsEnabled = false)
    LaunchedEffect(scene, inputs) {
        if (!director.update(inputs)) return@LaunchedEffect
        if (paper) {
            scene.primary.restoreOrientation(.055f to 0f)
            scene.primary.offset = Vec3(0f, .216f + .082f * state.explode, 0f)
        }
        if (studio) {
            scene.primary.restoreOrientation(0f to 0f)
            scene.primary.offset = Vec3(0f, .092f + .06f * state.explode, 0f)
        }
        if (bridge) {
            scene.primary.restoreOrientation(.24f to 0f)
            scene.primary.offset = Vec3(0f, -.044f + .19f * state.explode, 0f)
        }
        if (desktop) {
            // Remove the window's presentation tilt so all four case feet rest on the turntable.
            scene.primary.restoreOrientation(Desktop.YAW to 0f)
            val foot = (Desktop.FOOT_Y - scene.primary.fit.center.y) * ElectronicsLab.PC_SCALE
            scene.primary.offset = Vec3(0f, ElectronicsLab.PAD_HEIGHT - foot - 1.63f + .089f * state.explode, 0f)
        }
        do {
            val more = withFrameNanos { director.frame(it) }
        } while (more)
    }
    if (studio) {
        val live = state.songRequested && !state.muted && !state.reducedMotion
        LaunchedEffect(scene, live, song) {
            // The window owns playback. Read the same transport here without starting a second audio stream.
            do {
                scene.primary.playhead(if (live) song.slot else -1, song.mix)
                scene.primary.meters(if (live) song.peaks() else emptyList(), song.mix)
                if (live) delay(32)
            } while (live)
        }
    }
    LaunchedEffect(scene, walk) {
        do {
            // Sample at vsync so scheduling jitter does not change the apparent walking speed.
            val eye = if (walk.touring) withFrameNanos { walk.sample(it) } else walk
            val x = -eye.x * cos(eye.yaw) - eye.z * sin(eye.yaw)
            val z = eye.x * sin(eye.yaw) - eye.z * cos(eye.yaw)
            environment.place(x, 0f, z, eye.yaw)
            scene.owner.place(x, 1.63f, z, eye.yaw)
        } while (walk.touring)
    }
}

// Project the lower hemisphere onto the water plane. The horizon stays distant as the eye moves.
private fun bayHorizon(): MeshModel {
    val sky = Panorama(yawTurns = -.052)
    val points = sky.vertices.map { (p) ->
        val distance = if (p.y < -.06f) -4.13f / p.y else 68f
        Vector3(p.x * distance, 1.63f + p.y * distance, p.z * distance)
    }
    return MeshModel(
        points,
        sky.indices,
        sky.vertices.map { (p) -> Vector3(-p.x, -p.y, -p.z) },
        uv0 = sky.vertices.map { Vector2(it.u, it.v) },
    )
}

private fun Entity.place(x: Float, y: Float, z: Float, yaw: Float) {
    components[TransformComponent::class.java]?.apply {
        setPosition(Vector3(x, y, z))
        setQuaternion(Quat4.axisAngle(Vec3(0f, 1f, 0f), yaw).toSdk())
    }
}

// A small ramp bakes directional light into the static room without per-pixel lighting on the headset.
private fun Finish.lighting(): Bitmap {
    val base = Color.parseColor(hex)
    val map = Bitmap.createBitmap(256, 4, Bitmap.Config.ARGB_8888)
    for (x in 0..255) {
        val gain = x / 160f
        val spec = ((gain - 1f).coerceAtLeast(0f) * 94).toInt()
        fun channel(c: Int) = (c * gain + spec).toInt().coerceAtMost(255)
        val rgb = Color.rgb(channel(Color.red(base)), channel(Color.green(base)), channel(Color.blue(base)))
        for (i in 0..3) map.setPixel(x, i, rgb)
    }
    return map
}

private fun coordinates(f: Finish, p: Vec3, n: Vec3): Vector2 {
    if (f == Finish.FLOOR || f == Finish.PAD) {
        val span = if (f == Finish.FLOOR) 16f else 2.2f
        return Vector2(.5f + p.x / span, .5f - p.z / span)
    }
    if (f == Finish.FROST || f == Finish.GLASS) {
        val u = kotlin.math.atan2(p.x, p.z) * (12f / PI.toFloat()) + .5f
        val cell = kotlin.math.round(u)
        return Vector2(if (cell.toInt() % 2 == 0) .003f else .997f, (p.y / 3.1f).coerceIn(.005f, .995f))
    }
    val shade = if (p.y > 3f && f == Finish.SHELL) {
        val radius = kotlin.math.sqrt(p.x * p.x + p.z * p.z)
        .79f + .13f * cos(radius * 4.2f) - .15f * (3.62f - p.y)
    } else {
        val key = (-.47f * n.x + .74f * n.y + .48f * n.z).coerceAtLeast(0f)
        val rim = (.78f * n.x + .31f * n.y - .54f * n.z).coerceAtLeast(0f)
        val specular = (1f - kotlin.math.abs(n.y - .58f) * 4f).coerceAtLeast(0f)
        .52f + .59f * key + .46f * rim + .31f * specular + .06f * sin(p.x * 4 + p.y)
    }
    return Vector2((shade * .626f).coerceIn(.01f, .99f), .5f)
}

private fun windowMap(): Bitmap {
    val bitmap = Bitmap.createBitmap(256, 512, Bitmap.Config.ARGB_8888)
    val c = Canvas(bitmap)
    val paint = Paint()
    paint.shader = android.graphics.LinearGradient(
        0f, 0f, 0f, 512f,
        intArrayOf(0xff344654.toInt(), 0xffa6c1d2.toInt(), 0xff7a95a7.toInt(), 0xff435b70.toInt(), 0xff849fac.toInt()),
        floatArrayOf(0f, .18f, .54f, .9f, 1f), Shader.TileMode.CLAMP,
    )
    c.drawPaint(paint)
    paint.shader = android.graphics.LinearGradient(
        0f, 0f, 256f, 0f,
        intArrayOf(0x88111d28.toInt(), 0x33e0f6ff, 0x11455468, 0x660e1c2b),
        floatArrayOf(0f, .15f, .79f, 1f), Shader.TileMode.CLAMP,
    )
    c.drawPaint(paint)
    c.scale(1f, .36f)
    paint.shader = RadialGradient(128f, 209f, 109f, 0x99ecffff.toInt(), 0x00ffffff, Shader.TileMode.CLAMP)
    c.drawPaint(paint)
    return bitmap
}

private fun Finish.material(floor: Bitmap) =
    UnlitMaterial.create(if (this == Finish.GLASS) BlendingMode.TRANSPARENT else BlendingMode.OPAQUE).apply {
        setApplyToneMapping(false)
        when (this@material) {
            Finish.WHITE, Finish.CYAN, Finish.DISPLAY -> setBaseColor(Color4.fromSRGBHex(hex))
            Finish.GLASS -> {
                setBaseColorTexture(TextureResource.create(windowMap()))
                setOpacity(.27f)
            }
            Finish.FROST -> setBaseColorTexture(TextureResource.create(windowMap()))
            Finish.FLOOR -> setBaseColorTexture(TextureResource.create(floor))
            Finish.PAD -> setBaseColorTexture(TextureResource.create(padMap()))
            else -> setBaseColorTexture(TextureResource.create(this@material.lighting()))
        }
    }

private fun padMap(): Bitmap {
    val map = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    Canvas(map).apply {
        scale(1f, .65f, 128f, 128f)
        drawPaint(
            Paint().apply {
                shader = RadialGradient(128f, 128f, 115f, 0xff0b1018.toInt(), 0xff475564.toInt(), Shader.TileMode.CLAMP)
            },
        )
    }
    return map
}

private fun floorMap(): Bitmap {
    val map = Bitmap.createBitmap(1536, 1536, Bitmap.Config.ARGB_8888)
    val c = Canvas(map)
    c.drawColor(Color.rgb(131, 148, 160))
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    fun pool(x: Float, z: Float, w: Float, d: Float, color: Long) {
        c.save()
        c.translate(768 + x * 96, 768 + z * 96)
        c.scale(w * 96, d * 96)
        paint.shader = RadialGradient(0f, 0f, 1f, color.toInt(), color.toInt() and 0xffffff, Shader.TileMode.CLAMP)
        c.drawCircle(0f, 0f, 1f, paint)
        c.restore()
    }
    repeat(24) {
        val a = it * (PI / 12).toFloat()
        pool(3.5f * sin(a), 3.5f * cos(a), .8f, .72f, 0x99162330)
        pool(2.93f * sin(a), 2.93f * cos(a), .55f, .88f, 0x86e2faff)
    }
    for (x in listOf(-2.83f, 2.83f)) {
        pool(x, -.48f, 1.54f, .88f, 0xff101927)
        pool(x, -.03f, 1.04f, .38f, 0xc342efff)
        pool(x, .56f, .73f, .94f, 0x8034dfff)
        pool(x * .57f, 0f, .23f, 2.9f, 0x6cffffff)
    }
    pool(0f, 0f, 1.55f, 1.55f, 0xff111a22)
    paint.shader = null
    paint.color = 0x6632424c
    paint.strokeWidth = 1f
    for (i in 0..16) {
        val p = 96f * i
        c.drawLine(p, 0f, p, 1536f, paint)
        c.drawLine(0f, p, 1536f, p, paint)
    }
    val random = kotlin.random.Random(41)
    val pixels = IntArray(map.width * map.height)
    map.getPixels(pixels, 0, map.width, 0, 0, map.width, map.height)
    for (i in pixels.indices) pixels[i] += random.nextInt(-5, 6) * 0x010101
    map.setPixels(pixels, 0, map.width, 0, 0, map.width, map.height)
    return map
}
