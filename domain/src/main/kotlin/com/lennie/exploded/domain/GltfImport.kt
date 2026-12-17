package com.lennie.exploded.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64

/** Self-contained glTF 2.0. No filesystem or remote URI resolution. */
object GltfImport {
    private fun JsonObject.num(key: String, default: Int = 0) = get(key)?.jsonPrimitive?.int ?: default
    private fun JsonObject.items(key: String) = get(key)?.jsonArray ?: JsonArray(emptyList())
    private fun JsonObject.label(key: String) = get(key)?.jsonPrimitive?.content.orEmpty()
    private fun JsonObject.array(key: String) = items(key).map { it.jsonPrimitive.float }

    fun read(bytes: ByteArray): UserAsset {
        require(bytes.size in 4..16777216)
        val input = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val binary = input.getInt(0) == 0x46546c67
        fun chunk(expected: Int): ByteArray {
            val length = input.int
            require(input.int == expected && length in 1..input.remaining())
            return ByteArray(length).also { input.get(it) }
        }
        val raw = if (binary) {
            require(input.int == 0x46546c67 && input.int == 2 && input.int == bytes.size)
            chunk(0x4e4f534a)
        } else {
            bytes
        }
        // Limit nesting and token count before constructing the JSON tree. Embedded base64
        // contributes a single string even for a large mesh.
        var level = 0
        var separators = 0
        var quoted = false
        var escaped = false
        for (byte in raw) {
            val c = byte.toInt().toChar()
            when {
                escaped -> escaped = false
                quoted && c == '\\' -> escaped = true
                c == '"' -> quoted = !quoted
                quoted -> continue
                c == '[' || c == '{' -> require(++level <= 64)
                c == ']' || c == '}' -> require(--level >= 0)
                c == ',' || c == ':' -> require(++separators <= 100000)
            }
        }
        require(level == 0 && !quoted)
        val doc = Json.parseToJsonElement(raw.decodeToString()).jsonObject
        require(doc.getValue("asset").jsonObject.label("version") == "2.0")
        require(
            doc.items("buffers").size == 1 && doc.items("skins").isEmpty(),
        ) { "Use one embedded buffer and static meshes." }
        val buffer = doc.items("buffers").single().jsonObject
        val length = buffer.num("byteLength")
        require(length > 0)
        val data = if (binary) {
            require("uri" !in buffer)
            chunk(0x004e4942)
        } else {
            val uri = buffer.label("uri")
            require(uri.startsWith("data:") && uri.contains(";base64,")) { "Embed data in the glTF or use GLB." }
            Base64.getDecoder().decode(uri.substringAfter(";base64,"))
        }
        require(data.size >= length && data.size - length <= if (binary)3 else 0)
        val payload = ByteBuffer.wrap(data, 0, length).order(ByteOrder.LITTLE_ENDIAN)
        return Reader(doc, payload).load()
    }

    private class Reader(val doc: JsonObject, val data: ByteBuffer) {
        val pieces = mutableListOf<UserAsset.Piece>()
        val seen = mutableSetOf<Int>()
        var total = 0
        inner class Stream(index: Int, val vector: Boolean) {
            val a = doc.items("accessors")[index].jsonObject
            val view = doc.items("bufferViews")[a.num("bufferView", -1)].jsonObject
            val count = a.num("count")
            val type = a.num("componentType")
            val width = if (vector) {
                12
            } else {
                when (type) {
                    5121 -> 1
                    5123 -> 2
                    5125 -> 4
                    else -> error("Unsupported indices")
                }
            }
            val stride = view.num("byteStride", width)
            val base = view.num("byteOffset")
            val offset = a.num("byteOffset")
            init {
                require(view.num("buffer") == 0 && "sparse" !in a)
                require(if (vector) type == 5126 && a.label("type") == "VEC3" else a.label("type") == "SCALAR")
                require(count in 1..240000 && stride in width..252 && base >= 0 && offset >= 0)
                val size = view.num("byteLength")
                require(base.toLong() + size <= data.limit() && offset.toLong() + (count - 1L) * stride + width <= size)
            }
            fun at(i: Int): Int {
                require(i in 0 until count)
                return base + offset + stride * i
            }
            fun vertex(i: Int): Vec3 {
                val k = at(i)
                return Vec3(data.getFloat(k), data.getFloat(k + 4), data.getFloat(k + 8))
            }
            fun index(i: Int) = when (width) {
                1 -> data.get(at(i)).toInt() and 255
                2 -> data.getShort(at(i)).toInt() and 65535
                else -> data.getInt(at(i))
            }
        }

        // A negative determinant reverses triangle winding, including on parent nodes.
        private class Transform(val mirrored: Boolean, val apply: (Vec3) -> Vec3)

        private fun transform(node: JsonObject): Transform {
            val m = node.array("matrix")
            if (m.isNotEmpty()) {
                require(m.size == 16 && m.all { it.isFinite() })
                fun col(i: Int) = Vec3(m[i], m[i + 1], m[i + 2])
                val determinant = col(0) dot (col(4) cross col(8))
                return Transform(determinant < 0f) { p ->
                    fun row(i: Int) = p.x * m[i] + p.y * m[i + 4] + p.z * m[i + 8] + m[i + 12]
                    Vec3(row(0), row(1), row(2))
                }
            }
            val t = node.array("translation").let { if (it.isEmpty())Vec3.ZERO else Vec3.of(it) }
            val s = node.array("scale").let { if (it.isEmpty())Vec3(1f, 1f, 1f) else Vec3.of(it) }
            val r = node.array("rotation")
            require(r.isEmpty() || r.size == 4 && r.sumOf { (it * it).toDouble() } in .99..1.01)
            val q = if (r.isEmpty()) Quat4.IDENTITY else Quat4(r[0], r[1], r[2], r[3])
            return Transform(s.x * s.y * s.z < 0f) { p -> q.rotate(Vec3(p.x * s.x, p.y * s.y, p.z * s.z)) + t }
        }

        fun visit(index: Int, parent: (Vec3) -> Vec3, depth: Int, mirrored: Boolean = false) {
            require(depth <= 32 && seen.size < 512 && seen.add(index))
            val node = doc.items("nodes")[index].jsonObject
            val local = transform(node)
            val world = { v: Vec3 -> parent(local.apply(v)) }
            val flip = mirrored xor local.mirrored
            if ("mesh" in node) {
                val mesh = doc.items("meshes")[node.num("mesh")].jsonObject
                for (raw in mesh.items("primitives")) {
                    val prim = raw.jsonObject
                    require(prim.num("mode", 4) == 4 && pieces.size < 32) { "Use up to 32 triangle primitives." }
                    val points = Stream(prim.getValue("attributes").jsonObject.num("POSITION", -1), true)
                    val indices = if ("indices" in prim)Stream(prim.num("indices"), false) else null
                    val count = indices?.count ?: points.count
                    total += count
                    require(count % 3 == 0 && total <= 240000) { "Use at most 80,000 triangles." }
                    val shape = PartMesh()
                    for (i in 0 until count step 3) {
                        fun point(j: Int) = world(points.vertex(indices?.index(j) ?: j))
                        val a = point(i)
                        val b = point(i + if (flip) 2 else 1)
                        val c = point(i + if (flip) 1 else 2)
                        require(maxOf(a.maxAbs(), b.maxAbs(), c.maxAbs()) < 1e7f)
                        val normal = ((b - a) cross (c - a)).normalized()
                        if (normal == Vec3.ZERO) continue
                        shape.vertices.addAll(listOf(a, b, c))
                        repeat(3) {
                            shape.normals.add(normal)
                            shape.indices.add(shape.indices.size)
                        }
                    }
                    if (shape.vertices.isEmpty()) continue
                    val title = node.label("name").ifBlank { mesh.label("name").ifBlank { "Mesh ${pieces.size + 1}" } }
                    pieces.add(UserAsset.Piece(title, shape, "Node $index · ${shape.indices.size / 3} triangles"))
                }
            }
            node.items("children").forEach { visit(it.jsonPrimitive.int, world, depth + 1, flip) }
        }
        fun load(): UserAsset {
            val scene = doc.items("scenes")[doc.num("scene")].jsonObject
            scene.items("nodes").forEach { visit(it.jsonPrimitive.int, { v -> v }, 0) }
            val title = scene.label("name").ifBlank { "Imported assembly" }
            return UserAsset.build(title, "Static glTF · ${pieces.size} components. Workbench colors.", pieces)
        }
    }
}
