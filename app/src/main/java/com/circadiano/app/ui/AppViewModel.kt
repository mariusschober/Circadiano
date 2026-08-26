package com.circadiano.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.circadiano.app.BuildConfig
import com.circadiano.app.CircadianoApplication
import com.circadiano.app.data.AppPreferences
import com.circadiano.app.data.BackgroundRefresh
import com.circadiano.app.data.ThemePreference
import com.circadiano.app.data.PlaceResult
import com.circadiano.app.alarm.ReminderRescheduler
import com.circadiano.core.location.TimezoneFallback
import com.circadiano.app.widget.CircadianoWidgetUpdater
import com.circadiano.core.model.CircadianWindows
import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.MarineSnapshot
import com.circadiano.core.model.NextWindowEvent
import com.circadiano.core.model.PackDaySummary
import com.circadiano.core.model.Recommendation
import com.circadiano.core.model.ProtocolRule
import com.circadiano.core.model.PolarState
import com.circadiano.core.model.RelativeReminder
import com.circadiano.core.model.SignalType
import com.circadiano.core.model.SolarSnapshot
import com.circadiano.core.model.SpectralWindows
import com.circadiano.core.model.TimeWindow
import com.circadiano.core.model.UserSignal
import com.circadiano.core.model.WeatherSnapshot
import com.circadiano.core.recommendation.RecommendationEngine
import com.circadiano.core.rhythm.CircadianPlanner
import com.circadiano.core.rhythm.FastingProtocol
import com.circadiano.core.rhythm.NextWindowFinder
import com.circadiano.core.rhythm.SleepScheduleMode
import com.circadiano.core.solar.SolarCalculator
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CircadianoUiState(
    val now: ZonedDateTime,
    val location: LocationSnapshot,
    val solar: SolarSnapshot,
    val spectral: SpectralWindows,
    val windows: CircadianWindows,
    val weather: WeatherSnapshot? = null,
    val weatherLoading: Boolean = true,
    val weatherError: String? = null,
    val marine: MarineSnapshot? = null,
    val marineLoading: Boolean = true,
    val signals: List<UserSignal> = emptyList(),
    val recommendation: Recommendation? = null,
    val nextWindowEvent: NextWindowEvent? = null,
    val preferences: AppPreferences = AppPreferences(),
    val refreshing: Boolean = false,
    val protocolRules: List<ProtocolRule> = emptyList(),
    val packSummary: PackDaySummary = PackDaySummary(enabled = false),
    val placeResults: List<PlaceResult> = emptyList(),
    val placeSearchLoading: Boolean = false,
    val placeSearchError: String? = null,
    val preferencesLoaded: Boolean = false,
    val showMorningCheckIn: Boolean = false,
    val openSignalSheetRequest: Boolean = false,
    val openRouteRequest: String? = null,
    val nextWakeAt: ZonedDateTime? = null,
    val nextTransitionAt: ZonedDateTime? = null,
) {
    val needsMorningCheckIn: Boolean
        get() {
            if (!preferencesLoaded) return false
            val today = now.toLocalDate().toString()
            return preferences.lastMorningCheckInDate != today
        }
    val phaseName: String
        get() = when {
            solar.polarState == PolarState.POLAR_DAY -> "Polar daylight"
            solar.polarState == PolarState.POLAR_NIGHT -> "Polar night"
            solar.civilDawn != null && now.isBefore(solar.civilDawn) -> "Night"
            solar.sunrise != null && now.isBefore(solar.sunrise) -> "Civil dawn"
            solar.solarNoon.isAfter(now) -> "Morning daylight"
            solar.sunset != null && now.isBefore(solar.sunset) -> "Afternoon daylight"
            solar.civilDusk != null && now.isBefore(solar.civilDusk) -> "Civil dusk"
            else -> "Night"
        }

    val nextSolarTransition: Pair<String, ZonedDateTime>?
        get() = listOfNotNull(
            solar.civilDawn?.let { "Civil dawn" to it },
            solar.sunrise?.let { "Sunrise" to it },
            "Solar noon" to solar.solarNoon,
            solar.sunset?.let { "Sunset" to it },
            solar.civilDusk?.let { "Civil dusk" to it },
        ).firstOrNull { (_, time) -> time.isAfter(now) }

    val nextMeaningfulTransition: Pair<String, ZonedDateTime>?
        get() = buildList {
            solar.civilDawn?.let { add("Civil dawn" to it) }
            solar.sunrise?.let { add("Sunrise" to it) }
            add("Solar noon" to solar.solarNoon)
            solar.sunset?.let { add("Sunset" to it) }
            solar.civilDusk?.let { add("Civil dusk" to it) }
            spectral.uva?.start?.let { add("UVA-rich light" to it) }
            spectral.uvb?.start?.let { add("UVB window" to it) }
            spectral.dEffective?.start?.let { add("D-effective UV" to it) }
        }.filter { (_, time) -> time.isAfter(now) }.minByOrNull { it.second }

    val coastAvailable: Boolean
        get() {
            val snapshot = marine ?: return false
            if (snapshot.modelDistanceKm > 30.0) return false
            return snapshot.seaSurfaceTemperatureC != null ||
                snapshot.significantWaveHeightM != null ||
                snapshot.seaLevelMeters != null
        }
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as CircadianoApplication
    private val solarCalculator = SolarCalculator()
    private val planner = CircadianPlanner(solarCalculator)
    private val recommendations = RecommendationEngine()
    private var preferences = AppPreferences()
    private var signals: List<UserSignal> = emptyList()
    private var weather: WeatherSnapshot? = null
    private var marine: MarineSnapshot? = null
    private var lastForecastLocation: String? = null
    private val protocolRules by lazy {
        recommendations.visibleRules(
            app.container.protocols.loadKruseV1(),
            allowUnreviewed = BuildConfig.ALLOW_UNREVIEWED_PROTOCOL,
        )
    }
    private var forecastJob: Job? = null

    private val fallbackLocation = TimezoneFallback.current()
    private val initialNow = ZonedDateTime.now(ZoneId.of(fallbackLocation.timeZoneId))
    private val initialSolar = solarCalculator.calculate(initialNow.toLocalDate(), fallbackLocation, initialNow.toInstant())
    private val _state = MutableStateFlow(
        CircadianoUiState(
            now = initialNow,
            location = fallbackLocation,
            solar = initialSolar,
            spectral = planner.spectralWindows(initialSolar, fallbackLocation),
            windows = planner.plan(initialSolar),
        ),
    )
    val state: StateFlow<CircadianoUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            app.container.preferences.preferences.collectLatest {
                preferences = it
                BackgroundRefresh.update(getApplication(), true)
                recompute(locationOverride = it.savedLocation ?: fallbackLocation)
                _state.value = _state.value.copy(preferencesLoaded = true)
            }
        }
        viewModelScope.launch {
            app.container.signals.recent.collectLatest {
                signals = it
                recompute()
            }
        }
        viewModelScope.launch {
            while (true) {
                recompute()
                val next = _state.value.nextTransitionAt
                val seconds = next?.let { Duration.between(_state.value.now, it).toSeconds().coerceIn(30L, 300L) } ?: 300L
                delay(seconds * 1000)
            }
        }
    }

    fun refreshForecast(force: Boolean = true) {
        val location = _state.value.location
        forecastJob?.cancel()
        forecastJob = viewModelScope.launch {
            _state.value = _state.value.copy(refreshing = true, weatherLoading = weather == null, marineLoading = marine == null)
            val (weatherResult, marineResult) = withContext(Dispatchers.IO) {
                coroutineScope {
                    val weatherDeferred = async { app.container.weather.load(location, force) }
                    val marineDeferred = async { app.container.marine.load(location, force) }
                    weatherDeferred.await() to marineDeferred.await()
                }
            }
            weatherResult.onSuccess { weather = it }
            marineResult.onSuccess { marine = it }
            val forecastFailed = weatherResult.isFailure && weather == null
            _state.value = _state.value.copy(
                refreshing = false,
                weatherLoading = false,
                marineLoading = false,
                weatherError = if (forecastFailed) "Forecast unavailable" else null,
            )
            recompute()
        }
    }

    fun updateLocation(location: LocationSnapshot) {
        viewModelScope.launch {
            app.container.preferences.setLocation(location)
            lastForecastLocation = null
            ReminderRescheduler.rescheduleAll(getApplication())
        }
    }

    fun setTheme(value: ThemePreference) = viewModelScope.launch { app.container.preferences.setTheme(value) }

    fun setFastingProtocol(protocol: FastingProtocol) = viewModelScope.launch {
        app.container.preferences.setFastingProtocol(protocol.fastingHours, protocol.eatingHours)
    }

    fun setRecommendationsEnabled(enabled: Boolean) = viewModelScope.launch { app.container.preferences.setActionsEnabled(enabled) }
    fun setProtocolEnabled(enabled: Boolean) = viewModelScope.launch {
        app.container.preferences.setProtocolOptIn(enabled)
        // Enabling Kruse pack defaults first meal to sunrise if user has never set an offset.
        if (enabled && preferences.firstMealOffsetMinutesAfterSunrise == 120) {
            app.container.preferences.setFirstMealOffsetMinutesAfterSunrise(0)
        }
    }

    fun setFirstMealOffsetMinutesAfterSunrise(minutes: Int) = viewModelScope.launch {
        app.container.preferences.setFirstMealOffsetMinutesAfterSunrise(minutes)
    }
    fun setFastingStarted(value: Instant?) = viewModelScope.launch { app.container.preferences.setFastingStartedAt(value) }

    fun setWakeAlarm(enabled: Boolean, soundUri: String?) = viewModelScope.launch {
        app.container.preferences.setWakeAlarm(enabled, soundUri)
        ReminderRescheduler.rescheduleAll(getApplication())
    }

    fun setPreferredSleepHours(hours: Double) = viewModelScope.launch {
        app.container.preferences.setPreferredSleepHours(hours)
    }

    fun setSleepSchedule(
        mode: SleepScheduleMode,
        wakeOffsetMinutes: Int,
        fixedBedMinuteOfDay: Int,
        preferredSleepHours: Double,
    ) = viewModelScope.launch {
        app.container.preferences.setSleepSchedule(mode, wakeOffsetMinutes, fixedBedMinuteOfDay, preferredSleepHours)
        ReminderRescheduler.rescheduleAll(getApplication())
    }

    fun applyRecommendedSleepSchedule() = viewModelScope.launch {
        app.container.preferences.setSleepSchedule(
            mode = SleepScheduleMode.WAKE_AT_SUNRISE,
            wakeOffsetMinutes = 0,
            fixedBedMinuteOfDay = 22 * 60,
            preferredSleepHours = 7.5,
        )
        app.container.preferences.setFirstMealOffsetMinutesAfterSunrise(0)
        ReminderRescheduler.rescheduleAll(getApplication())
    }

    fun searchPlaces(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _state.value = _state.value.copy(placeSearchLoading = true, placeSearchError = null)
            val result = withContext(Dispatchers.IO) { app.container.places.search(query) }
            _state.value = _state.value.copy(
                placeSearchLoading = false,
                placeResults = result.getOrDefault(emptyList()),
                placeSearchError = result.exceptionOrNull()?.let { "Place search unavailable" },
            )
        }
    }

    fun choosePlace(place: PlaceResult) {
        updateLocation(
            LocationSnapshot(
                latitude = place.latitude,
                longitude = place.longitude,
                timeZoneId = place.timeZoneId,
                source = com.circadiano.core.model.LocationSource.SAVED_PLACE,
                displayName = place.displayName,
                capturedAt = Instant.now(),
            ),
        )
    }

    fun saveReminder(value: RelativeReminder) = viewModelScope.launch {
        val updated = preferences.reminders.filterNot { it.id == value.id } + value
        app.container.preferences.setReminders(updated)
        ReminderRescheduler.rescheduleAll(getApplication())
    }

    fun deleteReminder(id: String) = viewModelScope.launch {
        com.circadiano.app.alarm.ReminderScheduler(getApplication()).cancel(id)
        app.container.preferences.setReminders(preferences.reminders.filterNot { it.id == id })
    }

    fun logSignal(type: SignalType, numeric: Double? = null, text: String? = null, at: Instant = Instant.now()) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                app.container.signals.add(type, numeric, text, at)
            }
            // Allow Room Flow to deliver before UI reads Next.
            delay(150)
            recompute()
        }
    }

    fun completeMorningCheckIn() {
        viewModelScope.launch {
            val date = _state.value.now.toLocalDate().toString()
            app.container.preferences.setMorningCheckInDate(date)
            _state.value = _state.value.copy(showMorningCheckIn = false)
        }
    }

    fun skipMorningCheckIn() = completeMorningCheckIn()

    fun dismissMorningCheckIn() {
        _state.value = _state.value.copy(showMorningCheckIn = false)
    }

    fun offerMorningCheckInIfNeeded() {
        val state = _state.value
        if (state.needsMorningCheckIn && !state.openSignalSheetRequest) {
            _state.value = state.copy(showMorningCheckIn = true)
        }
    }

    fun consumeLaunchRequest(openSignalSheet: Boolean, openRoute: String?) {
        _state.value = _state.value.copy(
            openSignalSheetRequest = openSignalSheet,
            openRouteRequest = openRoute?.takeIf { it.isNotBlank() },
            showMorningCheckIn = if (openSignalSheet) false else _state.value.showMorningCheckIn,
        )
    }

    fun clearSignalSheetRequest() {
        _state.value = _state.value.copy(openSignalSheetRequest = false)
    }

    fun clearRouteRequest() {
        _state.value = _state.value.copy(openRouteRequest = null)
    }

    fun deletePersonalData() {
        viewModelScope.launch {
            preferences.reminders.forEach { com.circadiano.app.alarm.ReminderScheduler(getApplication()).cancel(it.id) }
            app.container.signals.deleteAll()
            app.container.preferences.clearPersonalPreferences()
            BackgroundRefresh.update(getApplication(), false)
        }
    }

    private fun recompute(locationOverride: LocationSnapshot? = null) {
        viewModelScope.launch {
            val built = buildCircadianoState(
                container = app.container,
                preferences = preferences,
                signals = signals,
                weather = weather,
                marine = marine,
                protocolRules = protocolRules,
                locationOverride = locationOverride ?: _state.value.location,
            )
            _state.value = _state.value.copy(
                now = built.now,
                location = built.location,
                solar = built.solar,
                spectral = built.spectral,
                windows = built.windows,
                weather = built.weather,
                marine = built.marine,
                signals = built.signals,
                recommendation = built.recommendation,
                nextWindowEvent = built.nextWindowEvent,
                preferences = built.preferences,
                protocolRules = built.protocolRules,
                packSummary = built.packSummary,
                nextWakeAt = built.nextWakeAt,
                nextTransitionAt = built.nextTransitionAt,
            )
            CircadianoWidgetUpdater.updateAll(getApplication(), _state.value)
            val locationKey = "${_state.value.location.latitude},${_state.value.location.longitude}"
            if (lastForecastLocation != locationKey) {
                lastForecastLocation = locationKey
                refreshForecast(force = false)
            }
        }
    }
}
