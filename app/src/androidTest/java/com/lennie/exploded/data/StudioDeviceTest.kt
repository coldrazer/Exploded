package com.lennie.exploded.data

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.util.Xml
import androidx.core.graphics.createBitmap
import androidx.core.graphics.set
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lennie.exploded.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser
import java.io.File

@RunWith(AndroidJUnit4::class)
class StudioDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun importsExcludedFromBackupAndTransfer() {
        for (id in listOf(R.xml.backup_rules, R.xml.data_extraction_rules)) {
            val byMode = mutableMapOf<String, MutableSet<String>>()
            var mode = "legacy"
            context.resources.getXml(id).use { parser ->
                while (parser.next() != XmlPullParser.END_DOCUMENT) {
                    if (parser.eventType != XmlPullParser.START_TAG) continue
                    when (parser.name) {
                        "cloud-backup", "device-transfer" -> mode = parser.name
                        "exclude" -> {
                            val attrs = Xml.asAttributeSet(parser)
                            if (attrs.getAttributeValue(null, "path") == "imports") {
                                byMode.getOrPut(mode) { mutableSetOf() }.add(attrs.getAttributeValue(null, "domain"))
                            }
                        }
                    }
                }
            }
            val expected = if (id == R.xml.backup_rules) setOf("legacy") else setOf("cloud-backup", "device-transfer")
            assertEquals(expected, byMode.keys)
            byMode.values.forEach { assertEquals(setOf("file", "external"), it) }
        }
    }

    @Test fun readsClaimAndEvidencePagesInOrder() {
        val file = File.createTempFile("study", ".pdf", context.cacheDir)
        try {
            val pdf = PdfDocument()
            try {
                // The emulator's default PICO font encodes I, i and l as NUL in generated PDFs.
                // Use a searchable font and keep a separate page with no text layer.
                listOf("Abstract. Initial claim", "Results. Supporting evidence", "").forEachIndexed { i, line ->
                    val page = pdf.startPage(PdfDocument.PageInfo.Builder(420, 480, i + 1).create())
                    page.canvas.drawText(
                        line,
                        25f,
                        50f,
                        Paint().apply {
                            typeface = Typeface.MONOSPACE
                            textSize = 15f
                        },
                    )
                    pdf.finishPage(page)
                }
                file.outputStream().use(pdf::writeTo)
            } finally {
                pdf.close()
            }
            val parts = LocalFiles.read(file).spec.parts
            val diagnostic = parts.joinToString { "${it.name} [${it.function}]" }
            assertEquals(3, parts.size)
            assertTrue(diagnostic, parts.first().name.startsWith("Claim"))
            assertTrue(diagnostic, parts[1].name.startsWith("Evidence"))
            assertTrue(diagnostic, parts[1].function.contains("Supporting evidence"))
            assertTrue(diagnostic, parts.last().function.contains("No text layer"))
        } finally {
            file.delete()
        }
    }

    @Test fun photoIgnoresTransparentPixels() {
        val file = File.createTempFile("relief", ".png", context.cacheDir)
        val bitmap = createBitmap(4, 1)
        try {
            bitmap[0, 0] = Color.WHITE
            bitmap[1, 0] = Color.DKGRAY
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val parts = LocalFiles.read(file).spec.parts
            assertEquals(listOf("Dark midtones", "Highlights"), parts.map { it.name })
        } finally {
            bitmap.recycle()
            file.delete()
        }
    }
}
