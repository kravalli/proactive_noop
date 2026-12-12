package com.noop.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.nio.file.Files
import java.nio.file.Path

/**
 * Opens the last released Room schema through the production migration chain (#1803).
 *
 * The structural tests can prove that migration numbers are consecutive, but they cannot prove the
 * SQL produces the entity shape Room expects. That gap once shipped a staging build which crashed
 * every existing install on launch while fresh installs and the whole JVM suite stayed green.
 *
 * Exported schemas under `src/test/resources/roomSchemas` are release inputs, not generated test
 * answers. Starting from `SCHEMA_VERSION - 1` makes an entity edit under an unchanged version fail
 * Room's own identity check; after a legitimate version bump, the new previous-version export becomes
 * the next fixture.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class WhoopDatabaseUpgradeTest {

    private val databaseName = "noop-room-upgrade-${WhoopDatabase.SCHEMA_VERSION}.db"
    private val previousVersion = WhoopDatabase.SCHEMA_VERSION - 1

    private val instrumentation = InstrumentationRegistry.getInstrumentation().also { instrumentation ->
        val schemaArchive = checkNotNull(System.getProperty("room.migrationAssets")) {
            "room.migrationAssets is not configured by app/build.gradle.kts"
        }
        listOf(instrumentation.context.assets, instrumentation.targetContext.assets).forEach { assets ->
            val cookie = ReflectionHelpers.callInstanceMethod<Int>(
                assets,
                "addAssetPath",
                ClassParameter.from(String::class.java, schemaArchive),
            )
            check(cookie != 0) { "Robolectric could not mount the Room schema test assets" }
        }
    }

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation,
        WhoopDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun previousReleasedSchemaOpensThroughTheProductionMigrationChain() {
        helper.createDatabase(databaseName, previousVersion).use { db ->
            db.execSQL(
                "INSERT INTO workout (deviceId, startTs, endTs, sport, source) " +
                    "VALUES ('goal-migration-fixture', 100, 200, 'Running', 'manual')",
            )
        }

        val migrated = Room.databaseBuilder(
            instrumentation.targetContext,
            WhoopDatabase::class.java,
            databaseName,
        )
            .addMigrations(*WhoopDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        try {
            val db = migrated.openHelper.writableDatabase
            db.query("SELECT COUNT(*) FROM workout WHERE deviceId = 'goal-migration-fixture'").use {
                check(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
            val cursor = db.query("PRAGMA user_version")
            cursor.use {
                check(it.moveToFirst()) { "PRAGMA user_version returned no row" }
                assertEquals(WhoopDatabase.SCHEMA_VERSION, it.getInt(0))
            }
        } finally {
            migrated.close()
        }
    }

    @Test
    fun liftImportMigrationKeepsNativeHistoryAndAllowsSameMinuteImports() {
        val name = "noop-workout-import-upgrade.db"
        helper.createDatabase(name, 42).use { db ->
            db.execSQL(
                "INSERT INTO liftSession (id, deviceId, startTs, sport) VALUES ('native', 'local', 60, 'Strength')"
            )
            db.execSQL(
                """
                INSERT INTO liftSet (id, deviceId, sessionId, ord, exercise, setIndex, reps)
                VALUES ('native-set', 'local', 'native', 0, 'Press', 1, 8)
                """.trimIndent()
            )
        }
        helper.runMigrationsAndValidate(name, 43, true, WhoopDatabase.MIGRATION_42_43).use { db ->
            db.setForeignKeyConstraintsEnabled(true)
            db.query("SELECT importKey FROM liftSession").use {
                check(it.moveToFirst())
                assertEquals("", it.getString(0))
            }
            db.query("SELECT reps FROM liftSet").use {
                check(it.moveToFirst())
                assertEquals(8, it.getInt(0))
            }
            db.execSQL(
                """
                INSERT OR IGNORE INTO liftSession (id, deviceId, startTs, sport)
                VALUES ('duplicate', 'local', 60, 'Strength')
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO liftSession (id, deviceId, startTs, sport, importKey) VALUES
                    ('first', 'local', 60, 'Strength', 'first-key'),
                    ('second', 'local', 60, 'Strength', 'second-key')
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO liftImportSession VALUES
                    ('first', 'alpha_progression', 'Demo', '2025-02-03 8:05', 'Europe/Berlin', 3600, 0)
                """.trimIndent()
            )
            db.execSQL(
                "INSERT INTO liftImportExercise (sessionId, ord, heading) VALUES ('first', 0, 'Custom press')"
            )
            db.execSQL(
                """
                INSERT INTO liftSet (id, deviceId, sessionId, ord, exercise, setIndex, importExerciseOrd)
                VALUES ('first-set', 'local', 'first', 0, 'Custom press', 1, 0)
                """.trimIndent()
            )
            db.execSQL("INSERT INTO liftImportLoad (setId, valueText, unit) VALUES ('first-set', '+0', 'kg')")
            db.query("SELECT COUNT(*) FROM liftSession").use {
                check(it.moveToFirst())
                assertEquals(3, it.getInt(0))
            }
            db.execSQL("DELETE FROM liftSet WHERE id = 'first-set'")
            db.execSQL("DELETE FROM liftSession WHERE id = 'first'")
            for (table in listOf("liftImportLoad", "liftImportExercise", "liftImportSession")) {
                db.query("SELECT COUNT(*) FROM $table").use {
                    check(it.moveToFirst())
                    assertEquals(0, it.getInt(0))
                }
            }
        }
    }

    /** A version bump is not complete until its exact Room export is preserved for the next upgrade. */
    @Test
    fun currentGeneratedSchemaIsCommitted() {
        val asset = "${WhoopDatabase::class.java.canonicalName}/${WhoopDatabase.SCHEMA_VERSION}.json"
        val committed = checkNotNull(javaClass.classLoader?.getResourceAsStream("roomSchemas/$asset")) {
            "committed Room schema missing: roomSchemas/$asset"
        }.use { it.readBytes() }
        val generatedRoot = checkNotNull(System.getProperty("room.schemaLocation")) {
            "room.schemaLocation is not configured by app/build.gradle.kts"
        }
        val generated = Files.readAllBytes(Path.of(generatedRoot).resolve(asset))

        assertArrayEquals(
            "The committed v${WhoopDatabase.SCHEMA_VERSION} schema must exactly match Room's export",
            generated,
            committed,
        )
    }
}
