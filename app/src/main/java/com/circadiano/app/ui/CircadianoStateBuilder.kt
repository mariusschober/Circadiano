package com.circadiano.app.ui

import com.circadiano.app.AppContainer
import com.circadiano.app.BuildConfig
import com.circadiano.app.data.AppPreferences
import com.circadiano.core.location.TimezoneFallback
import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.MarineSnapshot
import com.circadiano.core.model.ProtocolRule
import com.circadiano.core.model.SignalType
import com.circadiano.core.model.TimeWindow
import com.circadiano.core.model.UserSignal
import com.circadiano.core.model.WeatherSnapshot
import com.circadiano.core.recommendation.RecommendationEngine
import com.circadiano.core.reminder.ReminderTimeResolver
import com.circadiano.core.rhythm.CircadianPlanner
import com.circadiano.core.rhythm.FastingProtocol
import com.circadiano.core.rhythm.NextWindowFinder
import com.circadiano.core.solar.SolarCalculator
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

fun loadProtocolRules(container: AppContainer): List<ProtocolRule> =
    RecommendationEngine().visibleRules(
        container.protocols.loadKruseV1(),
        allowUnreviewed = BuildConfig.ALLOW_UNREVIEWED_PROTOCOL,
    )

/**
 * Headless rebuild of the full UI state from repositories, used by the ViewModel while the app
 * is foregrounded and by workers when the app is closed (widget refresh, manual widget refresh).
 */
suspend fun buildCircadianoState(
    container: AppContainer,
    preferences: AppPreferences,
    signals: List<UserSignal>,
    weather: WeatherSnapshot?,
    marine: MarineSnapshot?,
    protocolRules: List<ProtocolRule>,
    locationOverride: LocationSnapshot? = null,
): CircadianoUiState {
    val location = locationOverride ?: preferences.savedLocation ?: TimezoneFallback.current()
    val zone = ZoneId.of(location.timeZoneId)
    val now = ZonedDateTime.now(zone)
    val calculator = SolarCalculator()
    val planner = CircadianPlanner(calculator)
    val recommendations = RecommendationEngine()
    val solar = calculator.calculate(now.toLocalDate(), location, now.toInstant())
    val baseSpectral = planner.spectralWindows(solar, location)
    val spectral = baseSpectral.copy(dEffective = intersectWithForecastUvi(baseSpectral.dEffective, weather, 3.0))
    val firstMeal = signals.lastOrNull {
        it.type == SignalType.FIRST_MEAL && it.recordedAt.atZone(zone).toLocalDate() == now.toLocalDate()
    }?.recordedAt?.atZone(zone)
    val protocol = runCatching { FastingProtocol(preferences.fastingHours, preferences.eatingHours) }
        .getOrDefault(FastingProtocol(18, 6))
    val windows = planner.plan(
        solar = solar,
        protocol = protocol,
        loggedFirstMeal = firstMeal,
        preferredSleepHours = preferences.preferredSleepHours,
        sleepScheduleMode = preferences.sleepScheduleMode,
        sleepWakeOffsetMinutes = preferences.sleepWakeOffsetMinutes,
        fixedBedMinuteOfDay = preferences.fixedBedMinuteOfDay,
        firstMealOffsetMinutesAfterSunrise = preferences.firstMealOffsetMinutesAfterSunrise,
    )
    val activeProtocolRules = if (preferences.protocolOptIn) {
        recommendations.activeProtocolRules(protocolRules, now, solar, windows, signals)
    } else {
        emptyList()
    }
    val recommendation = if (preferences.recommendedActionsEnabled) {
        recommendations.next(now, solar, spectral, windows, weather, signals, activeProtocolRules)
    } else {
        null
    }
    val packSummary = recommendations.packSummary(
        enabled = preferences.protocolOptIn,
        rules = protocolRules,
        now = now,
        solar = solar,
        windows = windows,
        signals = signals,
    )
    val nextWindow = NextWindowFinder.next(now, windows, spectral)
    val nextWakeAt = ReminderTimeResolver.nextWake(now, planFor = { date ->
        planner.plan(
            solar = calculator.calculate(date, location, now.toInstant()),
            protocol = protocol,
            preferredSleepHours = preferences.preferredSleepHours,
            sleepScheduleMode = preferences.sleepScheduleMode,
            sleepWakeOffsetMinutes = preferences.sleepWakeOffsetMinutes,
            fixedBedMinuteOfDay = preferences.fixedBedMinuteOfDay,
            firstMealOffsetMinutesAfterSunrise = preferences.firstMealOffsetMinutesAfterSunrise,
        )
    })
    val nextTransitionAt = buildList {
        solar.civilDawn?.let { add(it) }
        solar.sunrise?.let { add(it) }
        add(solar.solarNoon)
        solar.sunset?.let { add(it) }
        solar.civilDusk?.let { add(it) }
        spectral.uva?.start?.let { add(it) }
        spectral.uvb?.start?.let { add(it) }
        spectral.dEffective?.start?.let { add(it) }
    }.filter { it.isAfter(now) }.minOrNull()

    return CircadianoUiState(
        now = now,
        location = location,
        solar = solar,
        spectral = spectral,
        windows = windows,
        weather = weather,
        marine = marine,
        signals = signals,
        recommendation = recommendation,
        nextWindowEvent = nextWindow,
        preferences = preferences,
        protocolRules = protocolRules,
        packSummary = packSummary,
        nextWakeAt = nextWakeAt,
        nextTransitionAt = nextTransitionAt,
    )
}

private fun intersectWithForecastUvi(base: TimeWindow?, forecast: WeatherSnapshot?, minimum: Double): TimeWindow? {
    if (base == null || forecast == null || forecast.isStale || forecast.hourlyUvi.isEmpty()) return base
    val values = forecast.hourlyUvi
        .filter { it.at.toLocalDate() == base.start.toLocalDate() }
        .sortedBy { it.at }
    if (values.isEmpty()) return base
    if (values.none { it.value >= minimum }) return null
    val startCandidate = values.zipWithNext().firstOrNull { (before, after) ->
        before.value < minimum && after.value >= minimum
    }?.let { (before, after) -> interpolateThreshold(before, after, minimum) }
        ?: values.first { it.value >= minimum }.at
    val endCandidate = values.zipWithNext().lastOrNull { (before, after) ->
        before.value >= minimum && after.value < minimum
    }?.let { (before, after) -> interpolateThreshold(before, after, minimum) }
        ?: values.last { it.value >= minimum }.at.plusHours(1)
    val start = maxOf(base.start, startCandidate)
    val end = minOf(base.end, endCandidate)
    return if (start.isBefore(end)) base.copy(start = start, end = end) else null
}

private fun interpolateThreshold(
    before: com.circadiano.core.model.TimedValue,
    after: com.circadiano.core.model.TimedValue,
    threshold: Double,
): ZonedDateTime {
    val difference = after.value - before.value
    if (difference == 0.0) return after.at
    val fraction = ((threshold - before.value) / difference).coerceIn(0.0, 1.0)
    val seconds = java.time.Duration.between(before.at, after.at).seconds
    return before.at.plusSeconds((seconds * fraction).toLong()).withSecond(0).withNano(0)
}
