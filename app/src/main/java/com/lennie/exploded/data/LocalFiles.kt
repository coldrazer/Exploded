package com.lennie.exploded.data

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.graphics.get
import com.lennie.exploded.domain.AudioImport
import com.lennie.exploded.domain.GltfImport
import com.lennie.exploded.domain.PartMesh
import com.lennie.exploded.domain.UserAsset
import java.io.File

object LocalFiles {
    private const val LIMIT = 16 * 1024 * 1024
    private val formats = setOf("gltf", "glb", "wav", "pdf", "txt", "jpg", "jpeg", "png")
    fun inbox(context: Context) = (context.getExternalFilesDir("imports") ?: File(context.filesDir, "imports"))
        .apply { mkdirs() }

    fun copy(context: Context, uri: Uri): File {
        require(uri.scheme == "content")
        val resolver = context.contentResolver
        val display = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }.orEmpty()
        val ext = display.substringAfterLast('.').lowercase()
        require(ext in formats)
        val title = display.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
        val dir = inbox(context)
        val temp = File.createTempFile("input", ".pending", dir)
        try {
            requireNotNull(resolver.openInputStream(uri)).use { input ->
                temp.outputStream().use { out ->
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        require(total <= LIMIT)
                        out.write(buf, 0, n)
                    }
                    require(total > 0)
                }
            }
            val target = File(dir, "$title-${System.currentTimeMillis()}.$ext")
            require(!target.exists() && temp.renameTo(target))
            return target
        } finally {
            temp.delete()
        }
    }

    fun read(file: File): UserAsset {
        require(file.isFile && file.length() in 1..LIMIT.toLong()) { "Choose a file of up to 16 MiB." }
        return when (file.extension.lowercase()) {
            "gltf", "glb" -> GltfImport.read(file.readBytes())
            "txt" -> {
                require(file.length() <= 8192) { "Use a short parts list." }
                UserAsset.fromText(file.readText())
            }
            "wav" -> AudioImport.wave(file.readBytes())
            "pdf" -> ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { pdf ->
                    require(pdf.pageCount in 1..32) { "Use up to 32 pages." }
                    UserAsset.paper(
                        List(pdf.pageCount) { i ->
                            pdf.openPage(i).use { p ->
                                buildString {
                                    for (block in p.textContents) {
                                        if (length >= 3000) break
                                        if (isNotEmpty()) append(' ')
                                        append(block.text.take(3000 - length))
                                    }
                                }
                            }
                        },
                    )
                }
            }
            "jpg", "jpeg", "png" -> photo(file)
            else -> error("Unsupported format")
        }
    }

    private fun photo(file: File): UserAsset {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        require(options.outWidth in 1..16384 && options.outHeight in 1..16384)
        options.inJustDecodeBounds = false
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize.coerceAtLeast(1) > 512) {
            options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
        }
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.path, options))
        val groups = List(4) { PartMesh() }
        try {
            val stride = maxOf(1, (maxOf(bitmap.width, bitmap.height) + 31) / 32)
            for (x in 0 until bitmap.width step stride) {
                for (y in 0 until bitmap.height step stride) {
                    val c = bitmap[x, y]
                    if (Color.alpha(c) < 64) continue
                    val luma = (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10
                    val h = 1f + luma / 64f
                    groups[luma / 64].box(x.toFloat() / stride, -y.toFloat() / stride, h / 2, .98f, .98f, h)
                }
            }
        } finally {
            bitmap.recycle()
        }
        val names = listOf("Shadows", "Dark midtones", "Light midtones", "Highlights")
        val pieces = groups.mapIndexedNotNull { i, mesh ->
            if (mesh.vertices.isEmpty()) {
                null
            } else {
                UserAsset.Piece(
                    names[i],
                    mesh,
                    "Brightness ${i * 64}–${i * 64 + 63} · proposed visual layer. Height represents brightness.",
                )
            }
        }
        return UserAsset.build("Photo relief", "Approximate tonal layers. Hidden parts and depth are unknown.", pieces)
    }
}
