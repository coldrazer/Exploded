package com.lennie.exploded.data

import android.content.res.AssetManager
import android.database.sqlite.SQLiteConstraintException
import android.util.Log
import com.lennie.exploded.data.db.ExplodedDatabase
import com.lennie.exploded.data.db.ModelEntity
import com.lennie.exploded.data.db.ModelSource
import com.lennie.exploded.domain.ParseResult
import com.lennie.exploded.domain.SpecParser
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Keeps the 24 curated SceneSpecs in Room in step with the APK's assets. First launch inserts
 * them; after an app update, rows whose JSON changed (v1.1 added motion and real sizes) are
 * updated in place, keeping everything linked to them. Unchanged rows are left alone.
 */
class CuratedSeeder(
    private val assets: AssetManager,
    private val db: ExplodedDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    @Serializable
    private data class IndexEntry(val id: String, val title: String, val order: Int)

    /** Returns how many curated models are now in the database. */
    suspend fun seed(): Int {
        val index = Json.decodeFromString<List<IndexEntry>>(read("$DIR/index.json"))
        val stored = db.models().curatedJson().associate { it.id to it.specJson }
        val now = clock()
        index.forEach { entry ->
            val raw = read("$DIR/${entry.id}.json")
            val old = stored[entry.id]
            if (old == raw) return@forEach
            val spec = when (val parsed = SpecParser.parse(raw)) {
                is ParseResult.Ok -> parsed.spec
                else -> {
                    // CuratedModelsTest guarantees this never happens in a shipped build.
                    Log.e(TAG, "curated model ${entry.id} failed validation: $parsed")
                    return@forEach
                }
            }
            val hash = RoomModelStore.promptHash(spec.prompt)
            if (old == null) {
                db.models().insertIgnore(
                    ModelEntity(
                        id = entry.id,
                        title = spec.title,
                        prompt = spec.prompt,
                        promptHash = hash,
                        specJson = raw,
                        source = ModelSource.CURATED,
                        schemaVersion = spec.schemaVersion,
                        sortOrder = entry.order,
                        createdAtUtc = now,
                        lastOpenedAtUtc = 0L,
                    ),
                )
            } else {
                try {
                    db.models().refreshCurated(
                        entry.id,
                        spec.title,
                        spec.prompt,
                        hash,
                        raw,
                        spec.schemaVersion,
                        entry.order,
                    )
                    Log.i(TAG, "curated model ${entry.id} updated to the shipped version")
                } catch (e: SQLiteConstraintException) {
                    // A user model already owns this prompt; keep the old curated text rather than crash.
                    Log.w(TAG, "curated model ${entry.id} not updated: ${e.message}")
                }
            }
        }
        return db.models().curatedCount()
    }

    private fun read(path: String): String = assets.open(path).bufferedReader().use { it.readText() }

    private companion object {
        const val DIR = "curated"
        const val TAG = "EXPLODED/data"
    }
}
