// Port of core/.../solar/SolarCalculator.kt — deterministic NOAA-style solar
// calculation. No network or permission is required.
import { Duration, Instant, LocalDate, LocalTime, ZoneId, ZoneOffset, ZonedDateTime } from './joda';
import { PolarState, clamp, type LocationSnapshot, type SolarPosition, type SolarSnapshot } from './models';

const D2R = Math.PI / 180;
const R2D = 180 / Math.PI;

export class SolarCalculator {
  calculate(date: LocalDate, location: LocationSnapshot, now: Instant = Instant.now()): SolarSnapshot {
    const zone = ZoneId.of(location.timeZoneId);
    const noon =
      this.event(date, location.latitude, location.longitude, zone, 90.833, true, true) ??
      date.atTime(LocalTime.NOON).atZone(zone);
    const sunrise = this.event(date, location.latitude, location.longitude, zone, 90.833, true);
    const sunset = this.event(date, location.latitude, location.longitude, zone, 90.833, false);
    const dawn = this.event(date, location.latitude, location.longitude, zone, 96.0, true);
    const dusk = this.event(date, location.latitude, location.longitude, zone, 96.0, false);

    const polar =
      sunrise !== null && sunset !== null
        ? PolarState.NORMAL
        : this.position(date.atTime(LocalTime.NOON).atZone(zone).toInstant(), location.latitude, location.longitude)
            .elevationDegrees > 0
          ? PolarState.POLAR_DAY
          : PolarState.POLAR_NIGHT;
    const dayLength =
      sunrise !== null && sunset !== null
        ? Duration.between(sunrise, sunset)
        : polar === PolarState.POLAR_DAY
          ? Duration.ofHours(24)
          : Duration.ZERO;

    return {
      date,
      civilDawn: dawn,
      sunrise,
      solarNoon: noon,
      sunset,
      civilDusk: dusk,
      dayLength,
      polarState: polar,
      position: this.position(now, location.latitude, location.longitude),
    };
  }

  position(instant: Instant, latitude: number, longitude: number): SolarPosition {
    const jd = instant.epochSecond() / 86400.0 + 2440587.5;
    const century = julianCentury(jd);
    const eqTime = equationOfTime(century);
    const declination = sunDeclination(century) * D2R;
    const utc = instant.atZone(ZoneOffset.UTC);
    const utcMinutes = utc.hour() * 60.0 + utc.minute() + utc.second() / 60.0;
    const trueSolarMinutes = positiveModulo(utcMinutes + eqTime + 4.0 * longitude, 1440.0);
    const hourAngleDegrees =
      trueSolarMinutes / 4.0 < 0 ? trueSolarMinutes / 4.0 + 180.0 : trueSolarMinutes / 4.0 - 180.0;
    const hourAngle = hourAngleDegrees * D2R;
    const lat = latitude * D2R;
    const cosZenith = clamp(
      Math.sin(lat) * Math.sin(declination) + Math.cos(lat) * Math.cos(declination) * Math.cos(hourAngle),
      -1.0,
      1.0,
    );
    const zenith = Math.acos(cosZenith);
    const geometricElevation = 90.0 - zenith * R2D;
    const elevation = geometricElevation + refractionCorrection(geometricElevation);
    const azimuth = positiveModulo(
      Math.atan2(Math.sin(hourAngle), Math.cos(hourAngle) * Math.sin(lat) - Math.tan(declination) * Math.cos(lat)) * R2D +
        180.0,
      360.0,
    );
    return { elevationDegrees: elevation, azimuthDegrees: azimuth };
  }

  private event(
    date: LocalDate,
    latitude: number,
    longitude: number,
    zone: ZoneId,
    zenithDegrees: number,
    rising: boolean,
    noonOnly = false,
  ): ZonedDateTime | null {
    const utcMidnight = date.atStartOfDay(ZoneOffset.UTC);
    const jd = utcMidnight.toInstant().epochSecond() / 86400.0 + 2440587.5;
    let noonMinutes = solarNoonUtc(jd, longitude);
    noonMinutes = solarNoonUtc(jd + noonMinutes / 1440.0, longitude);
    if (noonOnly) return utcMidnight.plusSeconds(Math.trunc(noonMinutes * 60.0)).withZoneSameInstant(zone);

    const century = julianCentury(jd + noonMinutes / 1440.0);
    const declination = sunDeclination(century) * D2R;
    const latitudeRadians = latitude * D2R;
    const argument =
      Math.cos(zenithDegrees * D2R) / (Math.cos(latitudeRadians) * Math.cos(declination)) -
      Math.tan(latitudeRadians) * Math.tan(declination);
    if (argument < -1.0 || argument > 1.0) return null;
    const angle = Math.acos(argument) * R2D;
    let minutes = noonMinutes + (rising ? -4.0 * angle : 4.0 * angle);
    const refinedCentury = julianCentury(jd + minutes / 1440.0);
    const refinedDeclination = sunDeclination(refinedCentury) * D2R;
    const refinedArgument =
      Math.cos(zenithDegrees * D2R) / (Math.cos(latitudeRadians) * Math.cos(refinedDeclination)) -
      Math.tan(latitudeRadians) * Math.tan(refinedDeclination);
    const refinedAngle = Math.acos(refinedArgument) * R2D;
    const refinedNoon = solarNoonUtc(jd + minutes / 1440.0, longitude);
    minutes = refinedNoon + (rising ? -4.0 * refinedAngle : 4.0 * refinedAngle);
    return utcMidnight.plusSeconds(Math.trunc(minutes * 60.0)).withZoneSameInstant(zone);
  }
}

function solarNoonUtc(jd: number, longitude: number): number {
  const century = julianCentury(jd - longitude / 360.0);
  return 720.0 - 4.0 * longitude - equationOfTime(century);
}

function julianCentury(jd: number) {
  return (jd - 2451545.0) / 36525.0;
}
function geomMeanLongitude(century: number) {
  return positiveModulo(280.46646 + century * (36000.76983 + century * 0.0003032), 360.0);
}
function geomMeanAnomaly(century: number) {
  return 357.52911 + century * (35999.05029 - 0.0001537 * century);
}
function eccentricity(century: number) {
  return 0.016708634 - century * (0.000042037 + 0.0000001267 * century);
}

function sunEquationOfCenter(century: number): number {
  const anomaly = geomMeanAnomaly(century) * D2R;
  return (
    Math.sin(anomaly) * (1.914602 - century * (0.004817 + 0.000014 * century)) +
    Math.sin(2 * anomaly) * (0.019993 - 0.000101 * century) +
    Math.sin(3 * anomaly) * 0.000289
  );
}

function sunApparentLongitude(century: number): number {
  const trueLongitude = geomMeanLongitude(century) + sunEquationOfCenter(century);
  const omega = 125.04 - 1934.136 * century;
  return trueLongitude - 0.00569 - 0.00478 * Math.sin(omega * D2R);
}

function obliquityCorrection(century: number): number {
  const seconds = 21.448 - century * (46.815 + century * (0.00059 - century * 0.001813));
  const mean = 23.0 + (26.0 + seconds / 60.0) / 60.0;
  const omega = 125.04 - 1934.136 * century;
  return mean + 0.00256 * Math.cos(omega * D2R);
}

function sunDeclination(century: number): number {
  const obliquity = obliquityCorrection(century) * D2R;
  const longitude = sunApparentLongitude(century) * D2R;
  return Math.asin(Math.sin(obliquity) * Math.sin(longitude)) * R2D;
}

function equationOfTime(century: number): number {
  const epsilon = obliquityCorrection(century) * D2R;
  const longitude = geomMeanLongitude(century) * D2R;
  const anomaly = geomMeanAnomaly(century) * D2R;
  const y = Math.tan(epsilon / 2.0) * Math.tan(epsilon / 2.0);
  const value =
    y * Math.sin(2 * longitude) -
    2 * eccentricity(century) * Math.sin(anomaly) +
    4 * eccentricity(century) * y * Math.sin(anomaly) * Math.cos(2 * longitude) -
    0.5 * y * y * Math.sin(4 * longitude) -
    1.25 * eccentricity(century) * eccentricity(century) * Math.sin(2 * anomaly);
  return value * R2D * 4.0;
}

function refractionCorrection(elevation: number): number {
  if (elevation > 85.0) return 0.0;
  if (elevation > 5.0) {
    const tangent = Math.tan(elevation * D2R);
    return (58.1 / tangent - 0.07 / (tangent * tangent * tangent) + 0.000086 / (tangent ** 5)) / 3600.0;
  }
  if (elevation > -0.575) {
    const value = 1735.0 + elevation * (-518.2 + elevation * (103.4 + elevation * (-12.79 + elevation * 0.711)));
    return value / 3600.0;
  }
  return -20.772 / Math.tan(elevation * D2R) / 3600.0;
}

function positiveModulo(value: number, modulus: number): number {
  const remainder = value - Math.floor(value / modulus) * modulus;
  return Math.abs(remainder - modulus) < 1e-10 ? 0.0 : remainder;
}
