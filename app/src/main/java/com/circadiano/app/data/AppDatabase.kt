package com.circadiano.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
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
}

@Dao
interface CacheDao {
    @Query("SELECT * FROM forecast_cache WHERE cacheKey = :key LIMIT 1")
    suspend fun get(key: String): ForecastCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(value: ForecastCacheEntity)

    @Query("DELETE FROM forecast_cache")
    suspend fun deleteAll()
}

@Database(
    entities = [UserSignalEntity::class, ForecastCacheEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun signalDao(): SignalDao
    abstract fun cacheDao(): CacheDao

    companion object {
        /**
         * Append a Migration(old, new) here every time [version] is bumped.
         * With no entry for a step, Room throws at open instead of silently
         * destroying user signals (deliberate; see CircadianoApplication).
         */
        val MIGRATIONS = emptyList<androidx.room.migration.Migration>()
    }
}

