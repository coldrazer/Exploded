package com.lennie.exploded.domain

import com.lennie.exploded.domain.UserAsset.Piece
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object AudioImport {
    fun wave(bytes: ByteArray, source: String): UserAsset {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(buf.int == 0x46464952 && buf.getInt(8) == 0x45564157) { "Expected a WAV file." }
        var offset = 12
        var rate = 0
        var channels = 0
        var start = 0
        var samples = 0
        while (offset <= bytes.size - 8) {
            val type = buf.getInt(offset)
            val size = buf.getInt(offset + 4)
            offset += 8
            require(size in 0..bytes.size - offset)
            if (type == 0x20746d66) {
                require(size >= 16 && buf.getShort(offset).toInt() == 1 && buf.getShort(offset + 14).toInt() == 16) {
                    "Use 16-bit uncompressed PCM WAV."
                }
                rate = buf.getInt(offset + 4)
                channels = buf.getShort(offset + 2).toInt()
            }
            if (type == 0x61746164) {
                start = offset
                samples = size / 2
            }
            offset += size + (size and 1)
        }
        require(
            rate in 8000..192000 && channels in 1..2 && samples >= 2048 * channels,
        ) { "Use a longer mono or stereo clip." }
        val frames = samples / channels
        fun sample(i: Int) = buf.getShort(start + i * 2 * channels) / 32768.0
        val parts = List(8) { row ->
            val mesh = PartMesh()
            val first = row * frames / 8
            var peak = 0.0
            for (i in 0..63) {
                val a = first + i * frames / 512
                val b = first + (i + 1) * frames / 512
                val high = (a until b).maxOf { abs(sample(it)) }
                peak = maxOf(peak, high)
                mesh.box(row + i / 64f, 0f, 0f, .013f, .02f + high.toFloat() * 1.8f, .09f)
            }
            var best = 0
            var amplitude = 0.0
            for (k in 1..127) {
                var x = 0.0
                var y = 0.0
                for (j in 0..255) {
                    val angle = 2 * PI * k * j / 256
                    val v = sample(first + j)
                    x += v * cos(angle)
                    y += v * sin(angle)
                }
                val strength = sqrt(x * x + y * y) / 128
                if (strength > amplitude) {
                    best = k
                    amplitude = strength
                }
                val h = .015f + strength.toFloat()
                mesh.box(row + k / 128f, -1.3f + h / 2, .1f, .006f, h, .04f)
            }
            Piece(
                "Window ${row + 1}",
                mesh,
                "${first * 1000L / rate} ms · peak ${(peak * 100).toInt()}% · " +
                    "dominant bin ${best * rate / 256} Hz in the opening 256 samples.",
            )
        }
        return UserAsset.build(
            "Audio microscope",
            "Left channel · waveform above, spectrum below. Pinch to audition.",
            parts,
            source,
        )
    }
}
