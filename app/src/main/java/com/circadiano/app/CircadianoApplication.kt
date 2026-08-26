package com.circadiano.app

import android.app.Application
import androidx.room.Room
import androidx.work.Configuration
import com.circadiano.app.data.AppDatabase
import com.circadiano.app.data.MarineRepository
import com.circadiano.app.data.PreferencesRepository
import com.circadiano.app.data.ProtocolRepository
import com.circadiano.app.data.PlaceSearchRepository
import com.circadiano.app.data.SignalRepository
import com.circadiano.app.data.WeatherRepository

class CircadianoApplication : Application(), Configuration.Provider {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        val database = Room.databaseBuilder(this, AppDatabase::class.java, "circadiano.db")
            .addMigrations(*AppDatabase.MIGRATIONS.toTypedArray())
            .build()
        container = AppContainer(
            preferences = PreferencesRepository(this),
            signals = SignalRepository(database.signalDao()),
            weather = WeatherRepository(database.cacheDao()),
            marine = MarineRepository(database.cacheDao()),
            protocols = ProtocolRepository(this),
            places = PlaceSearchRepository(),
        )
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()
}

data class AppContainer(
    val preferences: PreferencesRepository,
    val signals: SignalRepository,
    val weather: WeatherRepository,
    val marine: MarineRepository,
    val protocols: ProtocolRepository,
    val places: PlaceSearchRepository,
)
