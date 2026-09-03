package com.circadiano.app.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
    )

    @Test
    fun schemaVersionOneMatchesTheExportedSchema() {
        helper.createDatabase(TEST_DB, 1).use { db: SupportSQLiteDatabase ->
            db.query("SELECT count(*) FROM sqlite_master WHERE type='table' AND name IN ('user_signals','forecast_cache')")
                .use { cursor ->
                    cursor.moveToFirst()
                    assert(cursor.getInt(0) == 2) { "expected both tables in schema v1" }
                }
        }
    }

    @Test
    fun migrationOneToTwoPreservesSignalsAndAddsOccurrenceLedger() {
        helper.createDatabase(TEST_DB_V2, 1).use { db ->
            db.execSQL("INSERT INTO user_signals (id, type, recordedAtEpochMillis, numericValue, textValue) VALUES (1, 'MOOD', 1234, 4.0, 'kept')")
        }
        helper.runMigrationsAndValidate(TEST_DB_V2, 2, true, *AppDatabase.MIGRATIONS.toTypedArray()).use { db ->
            db.query("SELECT type, textValue FROM user_signals WHERE id = 1").use { cursor ->
                assert(cursor.moveToFirst())
                assert(cursor.getString(0) == "MOOD")
                assert(cursor.getString(1) == "kept")
            }
            db.query("SELECT count(*) FROM sqlite_master WHERE type='table' AND name='alarm_occurrences'").use { cursor ->
                cursor.moveToFirst()
                assert(cursor.getInt(0) == 1)
            }
        }
    }

    @Test
    fun migrationTwoToThreePreservesOccurrencesAndAddsTruthfulTimestamps() {
        helper.createDatabase(TEST_DB_V3, 2).use { db ->
            db.execSQL(
                """INSERT INTO alarm_occurrences (
                    occurrenceId, definitionId, parentOccurrenceId, kind, deliveryType, isWake,
                    triggerAtEpochMillis, scheduleZoneId, requestCode, label, sound, vibrate,
                    soundUri, state, scheduleMode, createdAtEpochMillis, updatedAtEpochMillis, lastError
                ) VALUES ('occurrence', 'wake-sunrise', NULL, 'PARENT', 'ALARM', 1,
                    2000, 'Europe/Berlin', 42, 'Wake alarm', 1, 1,
                    NULL, 'ARMED', 'EXACT', 1000, 1100, NULL)""",
            )
        }
        helper.runMigrationsAndValidate(TEST_DB_V3, 3, true, *AppDatabase.MIGRATIONS.toTypedArray()).use { db ->
            db.query(
                "SELECT occurrenceId, triggerAtEpochMillis, scheduledAtEpochMillis, receivedAtEpochMillis " +
                    "FROM alarm_occurrences WHERE occurrenceId = 'occurrence'",
            ).use { cursor ->
                assert(cursor.moveToFirst())
                assert(cursor.getString(0) == "occurrence")
                assert(cursor.getLong(1) == 2000L)
                assert(cursor.isNull(2))
                assert(cursor.isNull(3))
            }
        }
    }

    private companion object {
        const val TEST_DB = "migration-test"
        const val TEST_DB_V2 = "migration-test-v2"
        const val TEST_DB_V3 = "migration-test-v3"
    }
}
