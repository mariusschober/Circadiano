package com.circadiano.core.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

enum class LocationSource { DEVICE_APPROXIMATE, DEVICE_PRECISE, SAVED_PLACE, TIMEZONE_ESTIMATE }

data class LocationSnapshot(
    val latitude: Double,
    val longitude: Double,
    val timeZoneId: String,
    val source: LocationSource,
    val accuracyMeters: Float? = null,
    val displayName: String,
    val capturedAt: Instant,
)

enum class PolarState { NORMAL, POLAR_DAY, POLAR_NIGHT }

data class SolarPosition(
    val elevationDegrees: Double,
    val azimuthDegrees: Double,
)

data class SolarSnapshot(
    val date: LocalDate,
    val civilDawn: ZonedDateTime?,
    val sunrise: ZonedDateTime?,
    val solarNoon: ZonedDateTime,
    val sunset: ZonedDateTime?,
    val civilDusk: ZonedDateTime?,
    val dayLength: Duration,
    val polarState: PolarState,
    val position: SolarPosition,
)

data class TimedValue(val at: ZonedDateTime, val value: Double)

data class WeatherSnapshot(
    val observedAt: Instant,
    val fetchedAt: Instant,
    val currentTemperatureC: Double?,
    val minimumTemperatureC: Double?,
    val maximumTemperatureC: Double?,
    val weatherCode: Int?,
    val cloudPercent: Int?,
    val precipitationProbabilityPercent: Int?,
    val hourlyCloudPercent: List<TimedValue>,
    val hourlyUvi: List<TimedValue>,
    val airQualityIndex: Int? = null,
    val airQualityScale: String? = null,
    val airQualityFetchedAt: Instant? = null,
    val providerName: String = "Open-Meteo",
    val providerTimeZoneId: String? = null,
) {
    val currentUvi: Double?
        get() = hourlyUvi.minByOrNull { kotlin.math.abs(Duration.between(it.at.toInstant(), observedAt).toMinutes()) }?.value

    val peakUvi: TimedValue?
        get() {
            val zone = hourlyUvi.firstOrNull()?.at?.zone ?: return null
            val date = observedAt.atZone(zone).toLocalDate()
            return hourlyUvi.filter { it.at.toLocalDate() == date }.maxByOrNull { it.value }
        }

    val isStale: Boolean
        get() = Duration.between(fetchedAt, Instant.now()).toMinutes() >= 180
}

enum class MarineTrend { RISING, FALLING, STEADY, UNKNOWN }

enum class TideKind { HIGH, LOW }

data class TideExtremum(
    val kind: TideKind,
    val at: ZonedDateTime,
    val levelMeters: Double,
)

data class MarineSnapshot(
    val fetchedAt: Instant,
    val modelLatitude: Double,
    val modelLongitude: Double,
    val modelDistanceKm: Double,
    val seaSurfaceTemperatureC: Double?,
    val significantWaveHeightM: Double?,
    val wavePeriodSeconds: Double?,
    val waveDirectionDegrees: Double?,
    val seaLevelMeters: Double?,
    val seaLevelTrend: MarineTrend,
    val tideExtrema: List<TideExtremum> = emptyList(),
    val nextHigh: TimedValue?,
    val nextLow: TimedValue?,
) {
    val nextExtremum: TideExtremum?
        get() = tideExtrema.filter { it.at.toInstant().isAfter(Instant.now().minusSeconds(60)) }
            .minByOrNull { it.at }
}

enum class SignalType {
    UNKNOWN,
    SLEEP_DURATION,
    WAKE_TIME,
    FIRST_MEAL,
    FIRST_EXERCISE,
    MORNING_LIGHT_EXPOSURE,
    MOOD,
    ENERGY,
    FOCUS,
    SLEEPINESS,
}

data class UserSignal(
    val id: Long = 0,
    val type: SignalType,
    val recordedAt: Instant,
    val numericValue: Double? = null,
    val textValue: String? = null,
)

enum class EvidenceClass { PUBLIC_HEALTH, PEER_REVIEWED, EXPERT_PROTOCOL, PRODUCT_HEURISTIC }
enum class ApprovalStatus { UNREVIEWED, APPROVED, REJECTED }

data class ProtocolRule(
    val id: String,
    val packVersion: String,
    val title: String,
    val triggerDescription: String,
    val actionDescription: String,
    val exactTimingOrQuantity: String?,
    val context: String? = null,
    val sources: List<String>,
    val evidenceClass: EvidenceClass,
    val contraindications: List<String>,
    val scientificStatus: ApprovalStatus,
    val clinicalSafetyStatus: ApprovalStatus,
    val legalStatus: ApprovalStatus,
    val reviewer: String? = null,
    val approvalDate: LocalDate? = null,
    val publicEnabled: Boolean = false,
) {
    fun isPubliclyApproved(): Boolean =
        publicEnabled &&
            scientificStatus == ApprovalStatus.APPROVED &&
            clinicalSafetyStatus == ApprovalStatus.APPROVED &&
            legalStatus == ApprovalStatus.APPROVED
}

data class Recommendation(
    val id: String,
    val title: String,
    val reason: String,
    val summaryReason: String = reason,
    val detailReason: String = reason,
    val contributingInputs: List<String>,
    val validFrom: ZonedDateTime,
    val validUntil: ZonedDateTime,
    val priority: Int,
    val ruleId: String? = null,
) {
    /** Short label for home/widget (no "Protocol:" prefix). */
    val displayTitle: String
        get() = title.removePrefix("Protocol: ").trim().ifBlank { title }
}

data class PackCue(
    val id: String,
    val title: String,
    val reason: String,
    val context: String = reason,
    val evidenceLabel: String,
    val contributingInputs: List<String>,
    val active: Boolean,
)

data class NextWindowEvent(
    val label: String,
    val kind: String,
    val at: ZonedDateTime,
)

data class PackDaySummary(
    val enabled: Boolean,
    val disclaimer: String = "Optional timing protocol",
    val active: List<PackCue> = emptyList(),
    val upcoming: List<PackCue> = emptyList(),
    val inputSnapshot: List<String> = emptyList(),
)

enum class ReminderAnchor {
    CIVIL_DAWN,
    SUNRISE,
    UVA_START,
    UVB_START,
    D_EFFECTIVE_START,
    SOLAR_NOON,
    SUNSET,
    CIVIL_DUSK,
    EATING_START,
    EATING_END,
    FOCUS_AM_START,
    FOCUS_PM_START,
    WORKOUT_AM_START,
    WORKOUT_PM_START,
    WIND_DOWN_START,
    CUSTOM_TIME,
}
enum class DeliveryType { NOTIFICATION, ALARM }

data class RelativeReminder(
    val id: String,
    val label: String,
    val anchor: ReminderAnchor,
    val offsetMinutes: Int,
    val customMinuteOfDay: Int? = null,
    val deliveryType: DeliveryType,
    val enabled: Boolean,
    val vibrate: Boolean = true,
    val sound: Boolean = true,
    val soundUri: String? = null,
)

data class TimeWindow(
    val label: String,
    val start: ZonedDateTime,
    val end: ZonedDateTime,
)

data class CircadianWindows(
    val eating: TimeWindow,
    val focusMorning: TimeWindow,
    val focusAfternoon: TimeWindow,
    val workoutMorning: TimeWindow,
    val workoutAfternoon: TimeWindow,
    val windDown: TimeWindow,
    val sleep: TimeWindow,
    val fastingHours: Int,
    val eatingHours: Int,
)

data class SpectralWindows(
    val uva: TimeWindow?,
    val uvb: TimeWindow?,
    val dEffective: TimeWindow?,
)
