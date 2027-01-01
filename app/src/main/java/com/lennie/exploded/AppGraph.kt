package com.lennie.exploded

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import androidx.room.Room
import com.lennie.exploded.audio.SongPlayer
import com.lennie.exploded.audio.SpeechNarrator
import com.lennie.exploded.data.CuratedSeeder
import com.lennie.exploded.data.ProxyClient
import com.lennie.exploded.data.RoomLearningStore
import com.lennie.exploded.data.RoomModelStore
import com.lennie.exploded.data.RoomTextStore
import com.lennie.exploded.data.Settings
import com.lennie.exploded.data.db.ExplodedDatabase
import com.lennie.exploded.data.db.Migrations
import com.lennie.exploded.state.ExplodedStore
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Manual dependency graph, created once in [com.lennie.exploded.platform.SpatialApplication]. */
class AppGraph private constructor(context: Context) {
    private val app = context.applicationContext
    private val crashGuard = CoroutineExceptionHandler { _, e -> Log.e(TAG, "uncaught in app scope", e) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + crashGuard)
    val settings = Settings(app)
    val db: ExplodedDatabase = Room.databaseBuilder(app, ExplodedDatabase::class.java, ExplodedDatabase.NAME)
        // Every schema change ships a tested migration (MigrationSqlTest); never a destructive fallback.
        .addMigrations(*Migrations.ALL)
        .build()
    val models = RoomModelStore(db)
    val proxy = ProxyClient(BuildConfig.PROXY_BASE_URL, settings)
    val songPlayer = SongPlayer()
    val narrator = SpeechNarrator(app)
    val store = ExplodedStore(
        scope = scope,
        models = models,
        generator = proxy,
        ai = proxy,
        textStore = RoomTextStore(db),
        learning = RoomLearningStore(db),
        narrator = narrator,
        prefs = settings,
    )

    private fun start() {
        if (!proxy.configured) Log.w(TAG, "PROXY_BASE_URL not set: using offline exhibits")
        scope.launch {
            // Seed before the store opens its first model, so a fresh install can open the jet engine.
            try {
                val count = withContext(Dispatchers.IO) { CuratedSeeder(app.assets, db).seed() }
                Log.i(TAG, "curated models available: $count")
            } catch (e: IOException) {
                Log.e(TAG, "curated assets unreadable", e)
            } catch (e: IllegalArgumentException) {
                Log.e(TAG, "curated index unreadable", e)
            }
            store.start()
        }
    }

    companion object {
        private const val TAG = "EXPLODED/app"

        // Holds only the application context, which lives as long as the process.
        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: AppGraph? = null

        fun init(context: Context): AppGraph = instance ?: synchronized(this) {
            instance ?: AppGraph(context).also {
                instance = it
                it.start()
            }
        }

        fun get(): AppGraph = checkNotNull(instance) { "AppGraph.init was not called" }
    }
}
