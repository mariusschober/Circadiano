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

    private companion object {
        const val TEST_DB = "migration-test"
    }
}
