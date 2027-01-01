package com.lennie.exploded.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.lennie.exploded.R
import com.lennie.exploded.domain.Panorama
import com.lennie.exploded.state.Backdrop
import com.lennie.exploded.state.ExplodedStore
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val ENVIRONMENT_STAGE = "environment"

private val Backdrop.image: Int
    get() = when (this) {
        Backdrop.LAB, Backdrop.HANGAR, Backdrop.ELECTRONICS -> error("This room uses geometry")
        Backdrop.INFINITY -> R.drawable.env_infinity
        Backdrop.BAY -> error("The bay uses geometry")
        Backdrop.RECORDING -> R.drawable.env_recording
        Backdrop.LIBRARY -> R.drawable.env_library
    }

// One closed, inward-facing sphere in stage space. No collision or gesture components.
@Composable
fun EnvironmentStage(store: ExplodedStore) {
    val state by store.state.collectAsState()
    val room = state.environment.backdrop(state.model?.id)
    if (room.walkable) {
        RoomStage(state, room)
        return
    }
    val image = room.image
    val resources = LocalContext.current.resources
    var stage by remember { mutableStateOf<SpatialViewContent?>(null) }
    SpatialView(modifier = Modifier.fillMaxSize()) { content, _ -> stage = content }
    val content = stage ?: return
    val sky = remember(content) { Entity() }
    DisposableEffect(sky) {
        content.addEntity(sky)
        sky.components[TransformComponent::class.java]?.setPosition(Vector3(0f, 1.5f, 0f))
        onDispose { sky.destroy() }
    }
    LaunchedEffect(sky, image) {
        val (bitmap, geometry) = withContext(Dispatchers.Default) {
            val options = BitmapFactory.Options().apply { inMutable = true }
            val pixels = BitmapFactory.decodeResource(resources, image, options)
            softenWrap(pixels)
            pixels to Panorama()
        }
        val material = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColorTexture(TextureResource.create(bitmap))
            setApplyToneMapping(false)
        }
        val data = MeshModel(
            geometry.vertices.map { (p) -> Vector3(18f * p.x, 18f * p.y, 18f * p.z) },
            geometry.indices,
            geometry.vertices.map { (p) -> Vector3(-p.x, -p.y, -p.z) },
            uv0 = geometry.vertices.map { Vector2(it.u, it.v) },
        )
        val mesh = MeshResource.createWithMeshModel(data, name = "panorama")
        sky.components.set(ModelComponent(mesh, material))
    }
}

// Match the two samples at the wrap, fading the correction over a few degrees on each side.
internal fun softenWrap(bitmap: android.graphics.Bitmap) {
    val band = (bitmap.width / 100).coerceAtLeast(1)
    val right = bitmap.width - band
    val leftPixels = IntArray(band * bitmap.height)
    val rightPixels = IntArray(leftPixels.size)
    bitmap.getPixels(leftPixels, 0, band, 0, 0, band, bitmap.height)
    bitmap.getPixels(rightPixels, 0, band, right, 0, band, bitmap.height)
    for (i in leftPixels.indices) {
        val x = i % band
        val j = i - x + band - 1 - x
        val a = leftPixels[i]
        val b = rightPixels[j]
        val weight = .5f * (1f - x.toFloat() / band)
        leftPixels[i] = androidx.core.graphics.ColorUtils.blendARGB(a, b, weight)
        rightPixels[j] = androidx.core.graphics.ColorUtils.blendARGB(b, a, weight)
    }
    bitmap.setPixels(leftPixels, 0, band, 0, 0, band, bitmap.height)
    bitmap.setPixels(rightPixels, 0, band, right, 0, band, bitmap.height)
}
