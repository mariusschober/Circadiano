package com.circadiano.core.recommendation

import com.circadiano.core.model.ApprovalStatus
import com.circadiano.core.model.EvidenceClass
import com.circadiano.core.model.ProtocolRule
import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.LocationSource
import com.circadiano.core.model.SignalType
import com.circadiano.core.model.UserSignal
import com.circadiano.core.model.WeatherSnapshot
import com.circadiano.core.rhythm.CircadianPlanner
import com.circadiano.core.solar.SolarCalculator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecommendationEngineTest {
    private val engine = RecommendationEngine()

    @Test
    fun `public output excludes every unapproved protocol rule`() {
        val candidate = rule(
            scientific = ApprovalStatus.UNREVIEWED,
            clinical = ApprovalStatus.UNREVIEWED,
            legal = ApprovalStatus.UNREVIEWED,
            publicEnabled = true,
        )
        assertTrue(engine.visibleRules(listOf(candidate), allowUnreviewed = false).isEmpty())
        assertEquals(listOf(candidate), engine.visibleRules(listOf(candidate), allowUnreviewed = true))
    }

    @Test
    fun `public output requires all three approvals and explicit enablement`() {
        val approvedButDisabled = rule(ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, publicEnabled = false)
        val approved = approvedButDisabled.copy(id = "approved", publicEnabled = true, reviewer = "Review panel", approvalDate = LocalDate.of(2026, 7, 18))
        assertEquals(listOf(approved), engine.visibleRules(listOf(approvedButDisabled, approved), allowUnreviewed = false))
    }

    @Test
    fun `high sleepiness today produces an auditable early afternoon option`() {
        val now = ZonedDateTime.of(2026, 7, 18, 13, 0, 0, 0, ZoneId.of("Atlantic/Canary"))
        val context = dayContext(now)
        val cloudy = WeatherSnapshot(
            observedAt = Instant.now(),
            fetchedAt = Instant.now(),
            currentTemperatureC = 22.0,
            minimumTemperatureC = 18.0,
            maximumTemperatureC = 26.0,
            weatherCode = 61,
            cloudPercent = 95,
            precipitationProbabilityPercent = 80,
            hourlyCloudPercent = emptyList(),
            hourlyUvi = emptyList(),
        )
        val result = engine.next(
            now,
            context.solar,
            context.spectral,
            context.windows,
            cloudy,
            listOf(UserSignal(type = SignalType.SLEEPINESS, recordedAt = now.toInstant(), numericValue = 2.0, textValue = "high")),
        )
        assertEquals("brief-nap", result.id)
    }

    @Test
    fun `low energy at 14 with daylight prefers outdoor reset`() {
        val now = ZonedDateTime.of(2026, 7, 18, 14, 0, 0, 0, ZoneId.of("Atlantic/Canary"))
        val context = dayContext(now)
        val clear = clearWeather()
        val result = engine.next(
            now,
            context.solar,
            context.spectral,
            context.windows,
            clear,
            listOf(UserSignal(type = SignalType.ENERGY, recordedAt = now.toInstant(), numericValue = 0.0, textValue = "low")),
        )
        assertEquals("outdoor-reset-midday", result.id)
    }

    @Test
    fun `low mood at 17 with daylight prefers outdoor workout`() {
        val now = ZonedDateTime.of(2026, 7, 18, 17, 0, 0, 0, ZoneId.of("Atlantic/Canary"))
        val context = dayContext(now)
        val result = engine.next(
            now,
            context.solar,
            context.spectral,
            context.windows,
            clearWeather(),
            listOf(UserSignal(type = SignalType.MOOD, recordedAt = now.toInstant(), numericValue = 0.0, textValue = "low")),
        )
        assertEquals("outdoor-workout-pm", result.id)
    }

    @Test
    fun `active protocol rules honor wake meal window`() {
        val now = ZonedDateTime.of(2026, 7, 18, 8, 10, 0, 0, ZoneId.of("Atlantic/Canary"))
        val context = dayContext(now)
        val wake = now.minusMinutes(10)
        val rules = listOf(rule(ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, true).copy(id = "KRUSE-001"))
        val active = engine.activeProtocolRules(
            rules,
            now,
            context.solar,
            context.windows,
            listOf(UserSignal(type = SignalType.WAKE_TIME, recordedAt = wake.toInstant())),
        )
        assertEquals(listOf("KRUSE-001"), active.map { it.id })
    }

    @Test
    fun `pack summary lists active protocol when enabled`() {
        val now = ZonedDateTime.of(2026, 7, 18, 8, 10, 0, 0, ZoneId.of("Atlantic/Canary"))
        val context = dayContext(now)
        val wake = now.minusMinutes(10)
        val rules = listOf(rule(ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, true).copy(id = "KRUSE-001"))
        val summary = engine.packSummary(
            enabled = true,
            rules = rules,
            now = now,
            solar = context.solar,
            windows = context.windows,
            signals = listOf(UserSignal(type = SignalType.WAKE_TIME, recordedAt = wake.toInstant())),
        )
        assertTrue(summary.enabled)
        assertTrue(summary.active.any { it.id == "KRUSE-001" })
        assertTrue(summary.inputSnapshot.isNotEmpty())
    }

    @Test
    fun `protocol recommendation uses short display title`() {
        val now = ZonedDateTime.of(2026, 7, 18, 8, 10, 0, 0, ZoneId.of("Atlantic/Canary"))
        val context = dayContext(now)
        val rule = rule(ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, true)
            .copy(id = "KRUSE-004", actionDescription = "Cold face immersion for about 10 minutes")
        val result = engine.next(now, context.solar, context.spectral, context.windows, null, emptyList(), listOf(rule))
        assertEquals("Cold face immersion", result.title)
        assertTrue(!result.displayTitle.contains("Protocol:", ignoreCase = true))
        assertTrue(result.summaryReason.isNotBlank())
    }

    private fun clearWeather() = WeatherSnapshot(
        observedAt = Instant.now(),
        fetchedAt = Instant.now(),
        currentTemperatureC = 24.0,
        minimumTemperatureC = 18.0,
        maximumTemperatureC = 28.0,
        weatherCode = 0,
        cloudPercent = 10,
        precipitationProbabilityPercent = 0,
        hourlyCloudPercent = emptyList(),
        hourlyUvi = emptyList(),
    )

    private fun dayContext(now: ZonedDateTime): DayContext {
        val location = LocationSnapshot(
            latitude = 28.367,
            longitude = -16.722,
            timeZoneId = "Atlantic/Canary",
            source = LocationSource.SAVED_PLACE,
            displayName = "Test",
            capturedAt = Instant.EPOCH,
        )
        val solar = SolarCalculator().calculate(now.toLocalDate(), location, now.toInstant())
        val planner = CircadianPlanner()
        return DayContext(solar, planner.spectralWindows(solar, location), planner.plan(solar))
    }

    private data class DayContext(
        val solar: com.circadiano.core.model.SolarSnapshot,
        val spectral: com.circadiano.core.model.SpectralWindows,
        val windows: com.circadiano.core.model.CircadianWindows,
    )

    private fun rule(
        scientific: ApprovalStatus,
        clinical: ApprovalStatus,
        legal: ApprovalStatus,
        publicEnabled: Boolean,
    ) = ProtocolRule(
        id = "candidate",
        packVersion = "kruse_v1",
        title = "Candidate",
        triggerDescription = "Candidate trigger",
        actionDescription = "Candidate action",
        exactTimingOrQuantity = null,
        sources = listOf("attached briefing"),
        evidenceClass = EvidenceClass.EXPERT_PROTOCOL,
        contraindications = emptyList(),
        scientificStatus = scientific,
        clinicalSafetyStatus = clinical,
        legalStatus = legal,
        publicEnabled = publicEnabled,
    )
}
