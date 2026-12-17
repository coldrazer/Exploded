package com.lennie.exploded.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Schema migration statements, kept free of Android types so MigrationSqlTest can run them on the
 * JVM against the exported Room schemas (app/schemas) with sqlite-jdbc.
 *
 * Every statement must produce exactly what Room would create for the new version; the test
 * compares the migrated database with a fresh one built from the exported schema, column by column.
 */
object MigrationSql {
    val V1_TO_V2: List<String> = listOf(
        // Remix lineage (add-on 4). Existing rows are originals: no parent, version 1.
        "ALTER TABLE `models` ADD COLUMN `parent_id` TEXT",
        "ALTER TABLE `models` ADD COLUMN `version` INTEGER NOT NULL DEFAULT 1",
        // Depth and language rewrites (add-ons 5, 20).
        "CREATE TABLE IF NOT EXISTS `text_variants` (`model_id` TEXT NOT NULL, `depth` TEXT NOT NULL, " +
            "`language` TEXT NOT NULL, `overlay_json` TEXT NOT NULL, `created_at_utc` INTEGER NOT NULL, " +
            "PRIMARY KEY(`model_id`, `depth`, `language`), FOREIGN KEY(`model_id`) REFERENCES `models`(`id`) " +
            "ON UPDATE NO ACTION ON DELETE CASCADE )",
        // Mastery and review (add-on 14).
        "CREATE TABLE IF NOT EXISTS `review_items` (`model_id` TEXT NOT NULL, `question_index` INTEGER NOT NULL, " +
            "`box` INTEGER NOT NULL, `due_at_utc` INTEGER NOT NULL, PRIMARY KEY(`model_id`, `question_index`), " +
            "FOREIGN KEY(`model_id`) REFERENCES `models`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_review_items_due_at_utc` ON `review_items` (`due_at_utc`)",
        "CREATE TABLE IF NOT EXISTS `achievements` (`model_id` TEXT NOT NULL, `badge` TEXT NOT NULL, " +
            "`earned_at_utc` INTEGER NOT NULL, PRIMARY KEY(`model_id`, `badge`), FOREIGN KEY(`model_id`) " +
            "REFERENCES `models`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        // Reassembly challenge (add-on 8).
        "CREATE TABLE IF NOT EXISTS `challenge_results` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`model_id` TEXT NOT NULL, `score` INTEGER NOT NULL, `seconds` INTEGER NOT NULL, " +
            "`mistakes` INTEGER NOT NULL, " +
            "`finished_at_utc` INTEGER NOT NULL, FOREIGN KEY(`model_id`) REFERENCES `models`(`id`) " +
            "ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_challenge_results_model_id_score` " +
            "ON `challenge_results` (`model_id`, `score`)",
    )
}

object Migrations {
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            MigrationSql.V1_TO_V2.forEach(db::execSQL)
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}
