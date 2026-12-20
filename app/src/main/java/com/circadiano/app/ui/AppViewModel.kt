package com.circadiano.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.circadiano.app.BuildConfig
import com.circadiano.app.CircadianoApplication
import com.circadiano.app.data.AppPreferences
import com.circadiano.app.data.BackgroundWidgetWork
import com.circadiano.app.data.ForecastProvider
import com.circadiano.app.data.ThemePreference
import com.circadiano.app.data.PlaceResult
import com.circadiano.app.data.protocolIsAvailable
import com.circadiano.app.alarm.ReminderRescheduler
import com.circadiano.app.alarm.AlarmStatus
import com.circadiano.app.alarm.AlarmOccurrence
import com.circadiano.app.alarm.AlarmStatusReader
import com.circadiano.app.alarm.AlarmOperationLock
import com.circadiano.app.alarm.AndroidAlarmScheduleGateway
import com.circadiano.app.alarm.AppClock
import com.circadiano.app.alarm.ReminderOccurrencePlanner
import com.circadiano.app.widget.WidgetRefreshCoordinator
import com.circadiano.core.location.TimezoneFallback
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
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    val protocolDiagnostic: String? = null,
    val packSummary: PackDaySummary = PackDaySummary(enabled = false),
    val placeResults: List<PlaceResult> = emptyList(),
    val placeSearchLoading: Boolean = false,
    val placeSearchError: String? = null,
    val preferencesLoaded: Boolean = false,
    val deletingData: Boolean = false,
    val deletionMessage: String? = null,
    val showMorningCheckIn: Boolean = false,
    val openSignalSheetRequest: Boolean = false,
    val openRouteRequest: String? = null,
    val nextWakeAt: ZonedDateTime? = null,
    val nextTransitionAt: ZonedDateTime? = null,
    val alarmStatus: AlarmStatus = AlarmStatus.DISABLED,
    val reminderOccurrences: Map<String, AlarmOccurrence> = emptyMap(),
) {
    val protocolAvailable: Boolean
        get() = protocolIsAvailable(protocolRules.size, protocolDiagnostic)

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
    private var foreground = false
    private var forecastJob: Job? = null
    private var marineJob: Job? = null
    private var widgetRefreshPending = false
    private var widgetRefreshJob: Job? = null
    private var placeSearchJob: Job? = null
    private var purgeInProgress = false
    private val recomputeGate = SerializedRecompute()
    private val alarmClock = AppClock(Instant::now)
    private val alarmStatusReader = AlarmStatusReader(
        occurrences = app.container.occurrences,
        scheduler = AndroidAlarmScheduleGateway(application),
        planner = ReminderOccurrencePlanner(alarmClock),
        wakeLabel = application.getString(com.circadiano.app.R.string.alarm_wake_label),
    )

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
        viewModelScope.launch(Dispatchers.IO) { BackgroundWidgetWork.reconcile(getApplication()) }
        viewModelScope.launch {
            // Wait for both sources before selecting a forecast location. A fast signal
            // query must never start a request for the temporary fallback region.
            combine(app.container.preferences.preferences, app.container.signals.recent) { prefs, recent ->
                prefs to recent
            }.collectLatest { (prefs, recent) ->
                if (purgeInProgress) return@collectLatest
                if (prefs.forecastProvider != preferences.forecastProvider) {
                    forecastJob?.cancel()
                    marineJob?.cancel()
                    placeSearchJob?.cancel()
                    weather = null
                    marine = null
                    lastForecastLocation = null
                    _state.update {
                        it.copy(weather = null, marine = null, refreshing = false, weatherError = null,
                            weatherLoading = prefs.forecastProvider != ForecastProvider.OFFLINE,
                            marineLoading = prefs.forecastProvider.allowsMarine,
                            placeResults = emptyList(), placeSearchLoading = false, placeSearchError = null)
                    }
                    BackgroundWidgetWork.reconcile(getApplication())
                }
                preferences = prefs
                signals = recent
                withContext(Dispatchers.IO) { ReminderRescheduler.rescheduleAll(getApplication()) }
                recompute(locationOverride = prefs.savedLocation ?: fallbackLocation)
                _state.update { it.copy(preferencesLoaded = true) }
                requestWidgetRefresh()
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(60_000L - System.currentTimeMillis() % 60_000L)
                if (purgeInProgress || !_state.value.preferencesLoaded) continue
                val current = _state.value
                val now = ZonedDateTime.now(current.now.zone)
                if (foreground && now.hour != current.now.hour) refreshForecast(force = false)
                if (now.toLocalDate() != current.now.toLocalDate() || current.nextTransitionAt?.let { !now.isBefore(it) } == true) {
                    recompute()
                } else {
                    _state.update { it.copy(now = now) }
                }
            }
        }
    }

    fun onVisibilityChanged(visible: Boolean) {
        foreground = visible
        if (!visible && preferences.forecastProvider == ForecastProvider.MET_NORWAY) {
            forecastJob?.cancel()
            _state.update { it.copy(refreshing = false, weatherLoading = false) }
        } else if (visible && _state.value.preferencesLoaded) {
            refreshForecast(force = false)
        }
    }

    fun setProvider(provider: ForecastProvider) = viewModelScope.launch {
        app.container.preferences.setProvider(provider)
    }

    fun refreshForecast(force: Boolean = true) {
        val provider = preferences.forecastProvider
        if (!foreground || provider == ForecastProvider.OFFLINE || (force && !_state.value.preferencesLoaded)) return
        val location = _state.value.location
        val requestedLocation = location.identityKey()
        if (purgeInProgress || forecastJob?.isActive == true) return
        forecastJob = viewModelScope.launch {
            _state.value = _state.value.copy(refreshing = true, weatherLoading = weather == null)
            val weatherResult = withContext(Dispatchers.IO) { app.container.weather.load(location, force, provider) }
            if (_state.value.location.identityKey() != requestedLocation || provider != preferences.forecastProvider) return@launch
            weatherResult.onSuccess { snapshot ->
                weather = snapshot
                val providerZone = snapshot.providerTimeZoneId
                if (location.source == com.circadiano.core.model.LocationSource.DEVICE_APPROXIMATE &&
                    !providerZone.isNullOrBlank() && providerZone != location.timeZoneId
                ) {
                    app.container.preferences.setLocation(location.copy(timeZoneId = providerZone))
                }
            }
            if (weatherResult.isFailure) weather = null
            val forecastFailed = weatherResult.isFailure
            _state.value = _state.value.copy(
                refreshing = false,
                weatherLoading = false,
                weatherError = if (forecastFailed) "Forecast unavailable" else null,
            )
            recompute()
            requestWidgetRefresh()
        }
    }

    fun refreshMarine(force: Boolean = false) {
        val location = _state.value.location
        val requestedLocation = location.identityKey()
        if (!preferences.forecastProvider.allowsMarine || purgeInProgress || marineJob?.isActive == true) return
        marineJob = viewModelScope.launch {
            _state.value = _state.value.copy(marineLoading = marine == null)
            val result = withContext(Dispatchers.IO) { app.container.marine.load(location, force) }
            if (_state.value.location.identityKey() != requestedLocation) return@launch
            marine = result.getOrNull()
            _state.value = _state.value.copy(marineLoading = false)
            recompute()
            requestWidgetRefresh()
        }
    }

    fun updateLocation(location: LocationSnapshot) {
        val resolved = reconcileApproximateLocation(preferences.savedLocation, location)
        if (resolved == preferences.savedLocation) return
        // A response for the previous coordinates must never be applied to the new location.
        forecastJob?.cancel()
        marineJob?.cancel()
        forecastJob = null
        marineJob = null
        weather = null
        marine = null
        lastForecastLocation = null
        viewModelScope.launch {
            app.container.preferences.setLocation(resolved)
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
        recompute()
    }

    fun setAlarmSnoozeMinutes(minutes: Int) = viewModelScope.launch {
        app.container.preferences.setAlarmSnoozeMinutes(minutes)
    }

    fun reconcileAlarms() = viewModelScope.launch {
        if (!_state.value.preferencesLoaded || purgeInProgress) return@launch
        withContext(Dispatchers.IO) { ReminderRescheduler.rescheduleAll(getApplication()) }
        recompute()
    }

    fun testAlarm() = viewModelScope.launch {
        AlarmOperationLock.run {
            com.circadiano.app.alarm.AlarmCoordinator.create(getApplication()).scheduleTestAlarm(
                getApplication<Application>().getString(com.circadiano.app.R.string.alarm_test_label),
            )
        }
        recompute()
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

    fun searchPlaces(query: String, online: Boolean) {
        if (online && preferences.forecastProvider != ForecastProvider.OPEN_METEO) return
        if (query.trim().length < 2 || purgeInProgress) return
        placeSearchJob?.cancel()
        placeSearchJob = viewModelScope.launch {
            _state.value = _state.value.copy(placeResults = emptyList(), placeSearchLoading = true, placeSearchError = null)
            val result = withContext(Dispatchers.IO) {
                if (online) app.container.places.search(query)
                else com.circadiano.app.data.forecastResult { app.container.cities.search(query) }
            }
            currentCoroutineContext().ensureActive()
            _state.value = _state.value.copy(
                placeSearchLoading = false,
                placeResults = result.getOrDefault(emptyList()),
                placeSearchError = when {
                    result.isFailure && !online -> "Could not read the city list."
                    result.isFailure -> "Place search unavailable. Check your connection and try again."
                    result.getOrNull().isNullOrEmpty() -> "No places found. Try a nearby city."
                    else -> null
                },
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
            // Room's observed result drives recomputation; no timing guess or fixed sleep.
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
            if (purgeInProgress) return@launch
            purgeInProgress = true
            _state.update { it.copy(deletingData = true, deletionMessage = null) }
            try {
                forecastJob?.cancelAndJoin()
                marineJob?.cancelAndJoin()
                widgetRefreshJob?.cancelAndJoin()
                placeSearchJob?.cancelAndJoin()
                val result = com.circadiano.app.data.PurgeCoordinator(getApplication()).purge()
                check(result.satisfied) { "Personal-data purge postcondition failed: $result" }
                weather = null
                marine = null
                signals = emptyList()
                preferences = app.container.preferences.preferences.first()
                // Do not immediately refill the caches or widget snapshot the owner just deleted.
                lastForecastLocation = fallbackLocation.identityKey()
                recompute(locationOverride = fallbackLocation)
                _state.update {
                    it.copy(
                        placeResults = emptyList(), placeSearchLoading = false, placeSearchError = null,
                        refreshing = false, weatherLoading = false, marineLoading = false, weatherError = null,
                        deletionMessage = "Personal data deleted. Theme and forecast source kept.",
                    )
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.update {
                    it.copy(deletionMessage = "Could not verify complete deletion. Please try again.")
                }
            } finally {
                purgeInProgress = false
                _state.update { it.copy(deletingData = false) }
            }
        }
    }

    private suspend fun recompute(locationOverride: LocationSnapshot? = null) = recomputeGate.run {
            val preferenceSnapshot = preferences
            val signalSnapshot = signals
            val weatherSnapshot = weather
            val marineSnapshot = marine
            val location = locationOverride ?: preferenceSnapshot.savedLocation ?: fallbackLocation
            val built = withContext(Dispatchers.Default) {
                buildCircadianoState(
                    container = app.container,
                    preferences = preferenceSnapshot,
                    signals = signalSnapshot,
                    weather = weatherSnapshot,
                    marine = marineSnapshot,
                    protocolRules = protocolRules,
                    locationOverride = location,
                )
            }
            val alarmStatus = withContext(Dispatchers.IO) { alarmStatusReader.read(preferenceSnapshot) }
            val reminderOccurrences = app.container.occurrences.armed()
                .filter { it.definitionId != com.circadiano.app.alarm.ReminderScheduler.WAKE_ALARM_ID }
                .associateBy { it.definitionId }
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
                protocolDiagnostic = built.protocolDiagnostic,
                packSummary = built.packSummary,
                nextWakeAt = built.nextWakeAt,
                nextTransitionAt = built.nextTransitionAt,
                alarmStatus = alarmStatus,
                reminderOccurrences = reminderOccurrences,
            )
            val locationKey = _state.value.location.identityKey()
            if (foreground && !purgeInProgress && lastForecastLocation != locationKey) {
                lastForecastLocation = locationKey
                if (preferenceSnapshot.forecastProvider == ForecastProvider.OFFLINE) {
                    _state.update { it.copy(weatherLoading = false, refreshing = false) }
                } else refreshForecast(force = false)
            }
    }

    private fun requestWidgetRefresh() {
        if (purgeInProgress) return
        widgetRefreshPending = true
        if (widgetRefreshJob?.isActive == true) return
        widgetRefreshJob = viewModelScope.launch {
            while (widgetRefreshPending && !purgeInProgress) {
                delay(150)
                widgetRefreshPending = false
                withContext(Dispatchers.IO) {
                    WidgetRefreshCoordinator(getApplication()).refresh(allowNetwork = false)
                }
            }
        }
    }
}

/** Serializes model rebuilds so an older calculation can never commit after a newer request. */
internal class SerializedRecompute {
    private val mutex = Mutex()

    suspend fun run(block: suspend () -> Unit) = mutex.withLock { block() }
}

/** Keeps a provider-reconciled zone when Android returns the identical approximate fix again. */
internal fun reconcileApproximateLocation(previous: LocationSnapshot?, incoming: LocationSnapshot): LocationSnapshot {
    if (previous?.source != com.circadiano.core.model.LocationSource.DEVICE_APPROXIMATE ||
        incoming.source != com.circadiano.core.model.LocationSource.DEVICE_APPROXIMATE
    ) return incoming
    val sameFix = abs(previous.latitude - incoming.latitude) < 0.00001 &&
        abs(previous.longitude - incoming.longitude) < 0.00001
    return if (sameFix) previous else incoming
}

private fun LocationSnapshot.identityKey(): String = "$latitude,$longitude,$timeZoneId"
