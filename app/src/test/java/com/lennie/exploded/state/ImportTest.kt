package com.lennie.exploded.state

import com.lennie.exploded.domain.AudioImport
import com.lennie.exploded.domain.GltfImport
import com.lennie.exploded.domain.HandAssembly
import com.lennie.exploded.domain.UserAsset
import com.lennie.exploded.ui.renderInputs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import kotlin.math.PI
import kotlin.math.sin

@OptIn(ExperimentalCoroutinesApi::class)
class ImportTest {
    private fun buffer(size: Int) = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
    private val vertices = buffer(36).apply {
        listOf(0, 0, 0, 1, 0, 0, 0, 1, 0).forEach { putFloat(it.toFloat()) }
    }.array()

    private val header = """
        {"asset":{"version":"2.0"},"scenes":[{"nodes":[0]}],
        "nodes":[{"children":[1,2],"scale":[2,1,1]},{"mesh":0},{"mesh":0,"translation":[1,0,0]}],
        "meshes":[{"primitives":[{"attributes":{"POSITION":0}}]}],
        "accessors":[{"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"}],
        "bufferViews":[{"byteLength":36}],"buffers":[{"byteLength":36
    """.trimIndent()

    @Test fun staticNodesKeepTheirRelativeTransforms() {
        val deep = "[".repeat(100) + "0" + "]".repeat(100)
        assertTrue(runCatching { GltfImport.read(deep.toByteArray()) }.isFailure)
        val json = header + "}]}"
        val data = json.padEnd((json.length + 3) / 4 * 4).toByteArray()
        val file = buffer(28 + data.size + vertices.size)
        file.putInt(0x46546c67).putInt(2).putInt(file.capacity())
            .putInt(data.size).putInt(0x4e4f534a).put(data)
            .putInt(36).putInt(0x004e4942).put(vertices)
        val asset = GltfImport.read(file.array())
        assertEquals(2, asset.shapes.size)
        val parts = asset.spec.parts
        assertEquals(.315f, parts[1].position[0] - parts[0].position[0], .0001f)
        val uri = "data:application/octet-stream;base64," + Base64.getEncoder().encodeToString(vertices)
        val embedded = header + ""","uri":"$uri"}]}"""
        assertEquals(parts, GltfImport.read(embedded.toByteArray()).spec.parts)
        val mirrored = GltfImport.read(embedded.replace("[2,1,1]", "[-2,1,1]").toByteArray())
        assertTrue(mirrored.shapes.values.all { it.normals.first().z > 0f })
        val short = embedded.replace("36", "35")
        assertTrue(runCatching { GltfImport.read(short.toByteArray()) }.isFailure)
        for (input in listOf(
            embedded.replace(uri, "file:///external.bin"),
            embedded.replace("[1,2]", "[0]"),
            embedded.replace("36", "32"),
        )) {
            assertTrue(runCatching { GltfImport.read(input.toByteArray()) }.isFailure)
        }
        assertTrue(runCatching { GltfImport.read(file.array().dropLast(1).toByteArray()) }.isFailure)
    }

    @Test fun waveformAndSpectrum() {
        val wav = buffer(16044)
        wav.putInt(0x46464952).putInt(16036).putInt(0x45564157).putInt(0x20746d66)
            .putInt(16).putShort(1).putShort(1).putInt(8000).putInt(16000).putShort(2)
            .putShort(16).putInt(0x61746164).putInt(16000)
        repeat(8000) { wav.putShort((sin(PI * it / 8) * 16000).toInt().toShort()) }
        val asset = AudioImport.wave(wav.array())
        assertEquals(8, asset.shapes.size)
        assertTrue(asset.spec.parts.all { "500 Hz" in it.function })
        val clip = requireNotNull(asset.audio)
        for (i in 0..7) {
            val first = 44 + 2000 * i
            assertTrue(clip.window(i).contentEquals(wav.array().copyOfRange(first, first + 2000)))
        }
        assertTrue(runCatching { clip.window(8) }.isFailure)
        wav.putShort(34, 8)
        assertTrue(runCatching { AudioImport.wave(wav.array()) }.isFailure)
    }

    @Test fun paperAndListLimits() {
        val paper = UserAsset.paper(listOf("Abstract. A claim.", "Results. Observations.", ""))
        assertTrue(paper.spec.parts.first().name.startsWith("Claim"))
        assertTrue(paper.spec.parts[1].name.startsWith("Evidence"))
        assertTrue(paper.spec.parts.last().function.contains("No text"))
        assertTrue(runCatching { UserAsset.fromText("one") }.isFailure)
        assertTrue(runCatching { UserAsset.fromText("a,".repeat(25)) }.isFailure)
    }

    @Test fun studioIsolatedFromLibrary() = runTest {
        val s = harness().store
        s.openModel("jet_engine")
        runCurrent()
        val a = UserAsset.fromText("one, two")
        s.studio(true)
        s.displayAsset(a)
        s.onModelGesture("jet_engine", "fan", HandAssembly.Action.OPEN)
        assertEquals(null, s.state.value.assetPart)
        s.onModelGesture(a.spec.id, "piece_1", HandAssembly.Action.OPEN)
        val inputs = renderInputs(s.state.value, null)
        assertEquals("piece_1", inputs.selected)
        assertTrue(inputs.handsEnabled && inputs.asset === a)
        s.studio(false)
        s.displayAsset(a)
        assertEquals("jet_engine", renderInputs(s.state.value, null).spec?.id)
    }
}
