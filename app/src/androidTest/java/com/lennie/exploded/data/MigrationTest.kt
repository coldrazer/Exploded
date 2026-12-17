package com.lennie.exploded.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lennie.exploded.data.db.ExplodedDatabase
import com.lennie.exploded.data.db.Migrations
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Room's own migration check on device (./gradlew connectedDebugAndroidTest). The same SQL is
 * verified on the JVM by MigrationSqlTest, which runs in every scripts/check.sh.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), ExplodedDatabase::class.java)

    @Test
    fun migrate1To2KeepsModelsAndValidates() {
        helper.createDatabase(DB, 1).use { db ->
            db.execSQL("INSERT INTO models VALUES ('gen_a','Toaster','toaster','h2','{}','GENERATED',1,1000,30,40)")
        }
        helper.runMigrationsAndValidate(DB, 2, true, *Migrations.ALL).use { db ->
            db.query("SELECT id, parent_id, version FROM models").use { c ->
                c.moveToFirst()
                assertEquals("gen_a", c.getString(0))
                assertEquals(true, c.isNull(1))
                assertEquals(1, c.getInt(2))
            }
        }
    }

    private companion object {
        const val DB = "migration-test.db"
    }
}
