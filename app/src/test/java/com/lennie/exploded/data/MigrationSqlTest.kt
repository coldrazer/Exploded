package com.lennie.exploded.data

import com.lennie.exploded.data.db.MigrationSql
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Runs the 1 -> 2 migration on a real SQLite database (sqlite-jdbc, JVM) and checks the result is
 * identical to a fresh v2 database built from Room's exported schema. This is the same check Room
 * does at open time, so a mismatch here would be a crash on upgrade on device.
 */
class MigrationSqlTest {

    private val schemaDir = File("schemas/com.lennie.exploded.data.db.ExplodedDatabase")

    private fun schema(version: Int): JsonObject =
        Json.parseToJsonElement(File(schemaDir, "$version.json").readText()).jsonObject["database"]!!.jsonObject

    private fun createFrom(conn: Connection, schema: JsonObject) {
        conn.createStatement().use { st ->
            for (e in schema["entities"]!!.jsonArray) {
                val table = e.jsonObject["tableName"]!!.jsonPrimitive.content
                st.execute(e.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                for (i in e.jsonObject["indices"]?.jsonArray.orEmpty()) {
                    st.execute(i.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
        }
    }

    private fun memory(): Connection = DriverManager.getConnection("jdbc:sqlite::memory:").also {
        it.createStatement().use { st -> st.execute("PRAGMA foreign_keys = ON") }
    }

    private fun rows(conn: Connection, sql: String): List<List<String?>> = conn.createStatement().use { st ->
        st.executeQuery(sql).use { rs ->
            val n = rs.metaData.columnCount
            buildList { while (rs.next()) add((1..n).map { rs.getString(it) }) }
        }
    }

    /** Columns, foreign keys and indices (with their columns) of every table, in a comparable form. */
    private fun describe(conn: Connection, tables: List<String>): Map<String, List<Any>> = tables.associateWith { t ->
        listOf(
            rows(conn, "PRAGMA table_info(`$t`)"),
            rows(conn, "PRAGMA foreign_key_list(`$t`)").map { it.drop(2) },
            rows(conn, "PRAGMA index_list(`$t`)").filterNot { it[1]!!.startsWith("sqlite_autoindex") }
                .sortedBy { it[1] }
                .map { idx -> listOf(idx[1], idx[2]) + rows(conn, "PRAGMA index_info(`${idx[1]}`)").map { it[2] } },
        )
    }

    @Test
    fun `migration 1 to 2 produces exactly the exported v2 schema and keeps data`() {
        val v1 = schema(1)
        val v2 = schema(2)
        assertEquals(1, v1["version"]!!.jsonPrimitive.int)
        assertEquals(2, v2["version"]!!.jsonPrimitive.int)
        val tables = v2["entities"]!!.jsonArray.map { it.jsonObject["tableName"]!!.jsonPrimitive.content }

        memory().use { migrated ->
            createFrom(migrated, v1)
            migrated.createStatement().use { st ->
                st.execute(
                    "INSERT INTO models VALUES ('jet_engine','Jet engine','jet engine','h1','{}','CURATED',1,0,10,20)",
                )
                st.execute("INSERT INTO models VALUES ('gen_a','Toaster','toaster','h2','{}','GENERATED',1,1000,30,40)")
                st.execute("INSERT INTO quiz_attempts (model_id, score, taken_at_utc) VALUES ('gen_a', 2, 50)")
            }
            MigrationSql.V1_TO_V2.forEach { sql -> migrated.createStatement().use { it.execute(sql) } }

            memory().use { fresh ->
                createFrom(fresh, v2)
                val expected = describe(fresh, tables)
                val actual = describe(migrated, tables)
                for (t in tables) assertEquals("table $t", expected[t], actual[t])
            }

            // Existing rows survive with v2 defaults; old quiz history is intact.
            assertEquals(
                listOf(listOf("gen_a", null, "1"), listOf("jet_engine", null, "1")),
                rows(migrated, "SELECT id, parent_id, version FROM models ORDER BY id"),
            )
            assertEquals(listOf(listOf("2")), rows(migrated, "SELECT score FROM quiz_attempts"))

            // New tables work and cascade with their model.
            migrated.createStatement().use { st ->
                st.execute("INSERT INTO achievements VALUES ('gen_a','QUIZ_PERFECT',60)")
                st.execute("INSERT INTO review_items VALUES ('gen_a',1,1,70)")
                st.execute("INSERT INTO text_variants VALUES ('gen_a','KID','ES','{}',80)")
                st.execute(
                    "INSERT INTO challenge_results (model_id, score, seconds, mistakes, finished_at_utc) " +
                        "VALUES ('gen_a',900,12,1,90)",
                )
                st.execute("DELETE FROM models WHERE id = 'gen_a'")
            }
            for (t in listOf("achievements", "review_items", "text_variants", "challenge_results", "quiz_attempts")) {
                assertEquals("$t cascades", listOf(listOf("0")), rows(migrated, "SELECT COUNT(*) FROM $t"))
            }
        }
    }

    @Test
    fun `every exported schema version has a migration path`() {
        val versions = schemaDir.listFiles { f ->
            f.name.endsWith(
                ".json",
            )
        }!!.map { it.nameWithoutExtension.toInt() }.sorted()
        assertEquals(listOf(1, 2), versions)
        assertTrue(MigrationSql.V1_TO_V2.isNotEmpty())
    }
}
