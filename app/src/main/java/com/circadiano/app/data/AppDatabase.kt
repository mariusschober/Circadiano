package com.circadiano.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "user_signals")
data class UserSignalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val recordedAtEpochMillis: Long,
    val numericValue: Double?,
    val textValue: String?,
)

@Entity(tableName = "forecast_cache")
data class ForecastCacheEntity(
    @PrimaryKey val cacheKey: String,
    val payload: String,
    val fetchedAtEpochMillis: Long,
)

@Entity(
    tableName = "alarm_occurrences",
    indices = [
        Index(value = ["definitionId"]),
        Index(value = ["state", "triggerAtEpochMillis"]),
        Index(value = ["requestCode"], unique = true),
    ],
)
data class AlarmOccurrenceEntity(
    @PrimaryKey val occurrenceId: String,
    val definitionId: String,
    val parentOccurrenceId: String?,
    val kind: String,
    val deliveryType: String,
    val isWake: Boolean,
    val triggerAtEpochMillis: Long,
    val scheduleZoneId: String,
    val requestCode: Int,
    val label: String,
    val sound: Boolean,
    val vibrate: Boolean,
    val soundUri: String?,
    val state: String,
    val scheduleMode: String?,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val lastError: String?,
    val scheduledAtEpochMillis: Long?,
    val receivedAtEpochMillis: Long?,
)

@Dao
interface SignalDao {
    @Query("SELECT * FROM user_signals WHERE recordedAtEpochMillis >= :since ORDER BY recordedAtEpochMillis ASC")
    fun observeSince(since: Long): Flow<List<UserSignalEntity>>

    @Insert
    suspend fun insert(signal: UserSignalEntity): Long

    @Query("DELETE FROM user_signals WHERE recordedAtEpochMillis < :before")
    suspend fun prune(before: Long)

    @Query("DELETE FROM user_signals")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM user_signals")
    suspend fun count(): Int
}

@Dao
interface CacheDao {
    @Query("SELECT * FROM forecast_cache WHERE cacheKey = :key LIMIT 1")
    suspend fun get(key: String): ForecastCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(value: ForecastCacheEntity)

    @Query("DELETE FROM forecast_cache")
    suspend fun deleteAll()

    @Query("DELETE FROM forecast_cache WHERE fetchedAtEpochMillis < :before")
    suspend fun prune(before: Long)

    @Query("SELECT COUNT(*) FROM forecast_cache")
    suspend fun count(): Int
}

@Dao
interface AlarmOccurrenceDao {
    @Query("SELECT * FROM alarm_occurrences WHERE occurrenceId = :id LIMIT 1")
    suspend fun get(id: String): AlarmOccurrenceEntity?

    @Query("SELECT * FROM alarm_occurrences WHERE requestCode = :requestCode LIMIT 1")
    suspend fun getByRequestCode(requestCode: Int): AlarmOccurrenceEntity?

    @Query("SELECT * FROM alarm_occurrences WHERE definitionId = :definitionId AND kind = 'PARENT' AND state IN ('PENDING', 'ARMED') ORDER BY triggerAtEpochMillis ASC")
    suspend fun activeParents(definitionId: String): List<AlarmOccurrenceEntity>

    @Query("SELECT * FROM alarm_occurrences WHERE definitionId = :definitionId AND state IN ('PENDING', 'ARMED', 'RECEIVED', 'RINGING', 'FALLBACK_NOTIFIED') ORDER BY triggerAtEpochMillis ASC")
    suspend fun activeForDefinition(definitionId: String): List<AlarmOccurrenceEntity>

    @Query("SELECT * FROM alarm_occurrences WHERE state IN ('RECEIVED', 'RINGING', 'FALLBACK_NOTIFIED') AND deliveryType = 'ALARM' ORDER BY triggerAtEpochMillis ASC, occurrenceId ASC")
    suspend fun ringingQueue(): List<AlarmOccurrenceEntity>

    @Query("SELECT * FROM alarm_occurrences WHERE state IN ('PENDING', 'ARMED') ORDER BY triggerAtEpochMillis ASC")
    suspend fun armed(): List<AlarmOccurrenceEntity>

    @Query("SELECT * FROM alarm_occurrences ORDER BY updatedAtEpochMillis DESC")
    suspend fun all(): List<AlarmOccurrenceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(value: AlarmOccurrenceEntity)

    @Query("UPDATE alarm_occurrences SET state = :toState, updatedAtEpochMillis = :updatedAt WHERE occurrenceId = :id AND state = :fromState")
    suspend fun transition(id: String, fromState: String, toState: String, updatedAt: Long): Int

    @Query("UPDATE alarm_occurrences SET state = 'RECEIVED', receivedAtEpochMillis = :receivedAt, updatedAtEpochMillis = :receivedAt WHERE occurrenceId = :id AND state IN ('PENDING', 'ARMED')")
    suspend fun markReceived(id: String, receivedAt: Long): Int

    @Query("UPDATE alarm_occurrences SET state = :state, scheduleMode = :scheduleMode, lastError = :error, scheduledAtEpochMillis = :scheduledAt, updatedAtEpochMillis = :updatedAt WHERE occurrenceId = :id")
    suspend fun updateSchedule(id: String, state: String, scheduleMode: String?, error: String?, scheduledAt: Long?, updatedAt: Long)

    @Query("UPDATE alarm_occurrences SET state = :state, updatedAtEpochMillis = :updatedAt WHERE occurrenceId = :id")
    suspend fun updateState(id: String, state: String, updatedAt: Long)

    @Query("DELETE FROM alarm_occurrences WHERE updatedAtEpochMillis < :before AND state NOT IN ('PENDING', 'ARMED', 'RECEIVED', 'RINGING', 'FALLBACK_NOTIFIED')")
    suspend fun pruneTerminal(before: Long)

    @Query("DELETE FROM alarm_occurrences")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM alarm_occurrences")
    suspend fun count(): Int
}

@Database(
    entities = [UserSignalEntity::class, ForecastCacheEntity::class, AlarmOccurrenceEntity::class],
    version = 3,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun signalDao(): SignalDao
    abstract fun cacheDao(): CacheDao
    abstract fun alarmOccurrenceDao(): AlarmOccurrenceDao

    companion object {
        /**
         * Append a Migration(old, new) here every time [version] is bumped.
         * With no entry for a step, Room throws at open instead of silently
         * destroying user signals (deliberate; see CircadianoApplication).
         */
        val MIGRATIONS = listOf(
            object : androidx.room.migration.Migration(1, 2) {
                override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL(
                        """CREATE TABLE IF NOT EXISTS `alarm_occurrences` (`occurrenceId` TEXT NOT NULL, `definitionId` TEXT NOT NULL, `parentOccurrenceId` TEXT, `kind` TEXT NOT NULL, `deliveryType` TEXT NOT NULL, `isWake` INTEGER NOT NULL, `triggerAtEpochMillis` INTEGER NOT NULL, `scheduleZoneId` TEXT NOT NULL, `requestCode` INTEGER NOT NULL, `label` TEXT NOT NULL, `sound` INTEGER NOT NULL, `vibrate` INTEGER NOT NULL, `soundUri` TEXT, `state` TEXT NOT NULL, `scheduleMode` TEXT, `createdAtEpochMillis` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, `lastError` TEXT, PRIMARY KEY(`occurrenceId`))""",
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_alarm_occurrences_definitionId` ON `alarm_occurrences` (`definitionId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_alarm_occurrences_state_triggerAtEpochMillis` ON `alarm_occurrences` (`state`, `triggerAtEpochMillis`)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_alarm_occurrences_requestCode` ON `alarm_occurrences` (`requestCode`)")
                }
            },
            object : androidx.room.migration.Migration(2, 3) {
                override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `alarm_occurrences` ADD COLUMN `scheduledAtEpochMillis` INTEGER")
                    db.execSQL("ALTER TABLE `alarm_occurrences` ADD COLUMN `receivedAtEpochMillis` INTEGER")
                }
            },
        )
    }
}
