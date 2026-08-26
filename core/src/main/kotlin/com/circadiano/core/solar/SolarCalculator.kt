package com.circadiano.core.solar

import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.PolarState
import com.circadiano.core.model.SolarPosition
import com.circadiano.core.model.SolarSnapshot
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/** Deterministic NOAA-style solar calculation. No network or permission is required. */
class SolarCalculator {
    fun calculate(
        date: LocalDate,
        location: LocationSnapshot,
        now: Instant = Instant.now(),
    ): SolarSnapshot {
        val zone = ZoneId.of(location.timeZoneId)
        val noon = event(date, location.latitude, location.longitude, zone, 90.833, true, noonOnly = true)
            ?: date.atTime(LocalTime.NOON).atZone(zone)
        val sunrise = event(date, location.latitude, location.longitude, zone, 90.833, true)
        val sunset = event(date, location.latitude, location.longitude, zone, 90.833, false)
        val dawn = event(date, location.latitude, location.longitude, zone, 96.0, true)
        val dusk = event(date, location.latitude, location.longitude, zone, 96.0, false)

        val polar = when {
            sunrise != null && sunset != null -> PolarState.NORMAL
            position(date.atTime(LocalTime.NOON).atZone(zone).toInstant(), location.latitude, location.longitude).elevationDegrees > 0 -> PolarState.POLAR_DAY
            else -> PolarState.POLAR_NIGHT
        }
        val length = when {
            sunrise != null && sunset != null -> Duration.between(sunrise, sunset)
            polar == PolarState.POLAR_DAY -> Duration.ofHours(24)
            else -> Duration.ZERO
        }

        return SolarSnapshot(
            date = date,
            civilDawn = dawn,
            sunrise = sunrise,
            solarNoon = noon,
            sunset = sunset,
            civilDusk = dusk,
            dayLength = length,
            polarState = polar,
            position = position(now, location.latitude, location.longitude),
        )
    }

    fun position(instant: Instant, latitude: Double, longitude: Double): SolarPosition {
        val jd = instant.epochSecond / 86_400.0 + 2_440_587.5
        val century = julianCentury(jd)
        val eqTime = equationOfTime(century)
        val declination = Math.toRadians(sunDeclination(century))
        val utc = instant.atZone(ZoneOffset.UTC)
        val utcMinutes = utc.hour * 60.0 + utc.minute + utc.second / 60.0
        val trueSolarMinutes = positiveModulo(utcMinutes + eqTime + 4.0 * longitude, 1440.0)
        val hourAngleDegrees = if (trueSolarMinutes / 4.0 < 0) trueSolarMinutes / 4.0 + 180.0 else trueSolarMinutes / 4.0 - 180.0
        val hourAngle = Math.toRadians(hourAngleDegrees)
        val lat = Math.toRadians(latitude)
        val cosZenith = (sin(lat) * sin(declination) + cos(lat) * cos(declination) * cos(hourAngle)).coerceIn(-1.0, 1.0)
        val zenith = acos(cosZenith)
        val geometricElevation = 90.0 - Math.toDegrees(zenith)
        val elevation = geometricElevation + refractionCorrection(geometricElevation)
        val azimuth = positiveModulo(
            Math.toDegrees(atan2(sin(hourAngle), cos(hourAngle) * sin(lat) - tan(declination) * cos(lat))) + 180.0,
            360.0,
        )
        return SolarPosition(elevation, azimuth)
    }

    private fun event(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        zone: ZoneId,
        zenithDegrees: Double,
        rising: Boolean,
        noonOnly: Boolean = false,
    ): ZonedDateTime? {
        val utcMidnight = date.atStartOfDay(ZoneOffset.UTC)
        val jd = utcMidnight.toInstant().epochSecond / 86_400.0 + 2_440_587.5
        var noonMinutes = solarNoonUtc(jd, longitude)
        noonMinutes = solarNoonUtc(jd + noonMinutes / 1440.0, longitude)
        if (noonOnly) return utcMidnight.plusSeconds((noonMinutes * 60.0).toLong()).withZoneSameInstant(zone)

        val century = julianCentury(jd + noonMinutes / 1440.0)
        val declination = Math.toRadians(sunDeclination(century))
        val latitudeRadians = Math.toRadians(latitude)
        val argument = (
            cos(Math.toRadians(zenithDegrees)) / (cos(latitudeRadians) * cos(declination)) -
                tan(latitudeRadians) * tan(declination)
            )
        if (argument !in -1.0..1.0) return null
        val angle = Math.toDegrees(acos(argument))
        var minutes = noonMinutes + if (rising) -4.0 * angle else 4.0 * angle
        val refinedCentury = julianCentury(jd + minutes / 1440.0)
        val refinedDeclination = Math.toRadians(sunDeclination(refinedCentury))
        val refinedArgument = (
            cos(Math.toRadians(zenithDegrees)) / (cos(latitudeRadians) * cos(refinedDeclination)) -
                tan(latitudeRadians) * tan(refinedDeclination)
            ).coerceIn(-1.0, 1.0)
        val refinedAngle = Math.toDegrees(acos(refinedArgument))
        val refinedNoon = solarNoonUtc(jd + minutes / 1440.0, longitude)
        minutes = refinedNoon + if (rising) -4.0 * refinedAngle else 4.0 * refinedAngle
        return utcMidnight.plusSeconds((minutes * 60.0).toLong()).withZoneSameInstant(zone)
    }

    private fun solarNoonUtc(jd: Double, longitude: Double): Double {
        val century = julianCentury(jd - longitude / 360.0)
        return 720.0 - 4.0 * longitude - equationOfTime(century)
    }

    private fun julianCentury(jd: Double) = (jd - 2_451_545.0) / 36_525.0
    private fun geomMeanLongitude(century: Double) = positiveModulo(280.46646 + century * (36_000.76983 + century * 0.0003032), 360.0)
    private fun geomMeanAnomaly(century: Double) = 357.52911 + century * (35_999.05029 - 0.0001537 * century)
    private fun eccentricity(century: Double) = 0.016708634 - century * (0.000042037 + 0.0000001267 * century)

    private fun sunEquationOfCenter(century: Double): Double {
        val anomaly = Math.toRadians(geomMeanAnomaly(century))
        return sin(anomaly) * (1.914602 - century * (0.004817 + 0.000014 * century)) +
            sin(2 * anomaly) * (0.019993 - 0.000101 * century) +
            sin(3 * anomaly) * 0.000289
    }

    private fun sunApparentLongitude(century: Double): Double {
        val trueLongitude = geomMeanLongitude(century) + sunEquationOfCenter(century)
        val omega = 125.04 - 1934.136 * century
        return trueLongitude - 0.00569 - 0.00478 * sin(Math.toRadians(omega))
    }

    private fun obliquityCorrection(century: Double): Double {
        val seconds = 21.448 - century * (46.815 + century * (0.00059 - century * 0.001813))
        val mean = 23.0 + (26.0 + seconds / 60.0) / 60.0
        val omega = 125.04 - 1934.136 * century
        return mean + 0.00256 * cos(Math.toRadians(omega))
    }

    private fun sunDeclination(century: Double): Double {
        val obliquity = Math.toRadians(obliquityCorrection(century))
        val longitude = Math.toRadians(sunApparentLongitude(century))
        return Math.toDegrees(asin(sin(obliquity) * sin(longitude)))
    }

    private fun equationOfTime(century: Double): Double {
        val epsilon = Math.toRadians(obliquityCorrection(century))
        val longitude = Math.toRadians(geomMeanLongitude(century))
        val anomaly = Math.toRadians(geomMeanAnomaly(century))
        val y = tan(epsilon / 2.0) * tan(epsilon / 2.0)
        val value = y * sin(2 * longitude) -
            2 * eccentricity(century) * sin(anomaly) +
            4 * eccentricity(century) * y * sin(anomaly) * cos(2 * longitude) -
            0.5 * y * y * sin(4 * longitude) -
            1.25 * eccentricity(century) * eccentricity(century) * sin(2 * anomaly)
        return Math.toDegrees(value) * 4.0
    }

    private fun refractionCorrection(elevation: Double): Double = when {
        elevation > 85.0 -> 0.0
        elevation > 5.0 -> {
            val tangent = tan(Math.toRadians(elevation))
            (58.1 / tangent - 0.07 / (tangent * tangent * tangent) + 0.000086 / (tangent * tangent * tangent * tangent * tangent)) / 3600.0
        }
        elevation > -0.575 -> {
            val value = 1735.0 + elevation * (-518.2 + elevation * (103.4 + elevation * (-12.79 + elevation * 0.711)))
            value / 3600.0
        }
        else -> -20.772 / tan(Math.toRadians(elevation)) / 3600.0
    }

    private fun positiveModulo(value: Double, modulus: Double): Double {
        val remainder = value - floor(value / modulus) * modulus
        return if (abs(remainder - modulus) < 1e-10) 0.0 else remainder
    }
}

