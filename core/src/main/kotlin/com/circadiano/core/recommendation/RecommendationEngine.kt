package com.circadiano.core.recommendation

import com.circadiano.core.model.CircadianWindows
import com.circadiano.core.model.PackCue
import com.circadiano.core.model.PackDaySummary
import com.circadiano.core.model.ProtocolRule
import com.circadiano.core.model.Recommendation
import com.circadiano.core.model.SignalType
import com.circadiano.core.model.SolarSnapshot
import com.circadiano.core.model.SpectralWindows
import com.circadiano.core.model.UserSignal
import com.circadiano.core.model.WeatherSnapshot
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

class RecommendationEngine {
    fun visibleRules(rules: List<ProtocolRule>, allowUnreviewed: Boolean): List<ProtocolRule> =
        rules.filter { rule -> if (allowUnreviewed) true else rule.isPubliclyApproved() }

    fun next(
        now: ZonedDateTime,
        solar: SolarSnapshot,
        spectral: SpectralWindows,
        windows: CircadianWindows,
        weather: WeatherSnapshot?,
        signals: List<UserSignal>,
        enabledProtocolRules: List<ProtocolRule> = emptyList(),
    ): Recommendation = enrich(
        computeNext(now, solar, spectral, windows, weather, signals, enabledProtocolRules),
    )

    private fun computeNext(
        now: ZonedDateTime,
        solar: SolarSnapshot,
        spectral: SpectralWindows,
        windows: CircadianWindows,
        weather: WeatherSnapshot?,
        signals: List<UserSignal>,
        enabledProtocolRules: List<ProtocolRule>,
    ): Recommendation {
        enabledProtocolRules.firstOrNull()?.let { rule ->
            val summary = rule.triggerDescription
            val detail = buildString {
                append(rule.context?.takeIf { it.isNotBlank() } ?: rule.triggerDescription)
                append(" Local solar timing and your logged signals decide when this cue shows up.")
            }
            return Recommendation(
                id = "protocol-${rule.id}",
                title = shortProtocolTitle(rule),
                reason = summary,
                summaryReason = summary,
                detailReason = detail,
                contributingInputs = listOf("Protocol ${rule.packVersion}", rule.id),
                validFrom = now,
                validUntil = now.plusMinutes(30),
                priority = 80,
                ruleId = rule.id,
            )
        }

        val todaySignals = signals.today(now)
        fun latest(type: SignalType) = todaySignals.lastOrNull { it.type == type }

        val energy = latest(SignalType.ENERGY)?.numericValue
        val mood = latest(SignalType.MOOD)?.numericValue
        val focus = latest(SignalType.FOCUS)?.numericValue
        val sleepiness = latest(SignalType.SLEEPINESS)?.numericValue
        val lowPhysio = energy == 0.0 || mood == 0.0 || focus == 0.0
        val daylight = isDaylight(now, solar)
        val outdoorFriendly = isOutdoorFriendly(weather)
        val exerciseLogged = latest(SignalType.FIRST_EXERCISE) != null
        val mealLogged = latest(SignalType.FIRST_MEAL) != null
        val elev = solar.position.elevationDegrees
        val freshFeel = listOf(
            latest(SignalType.MOOD),
            latest(SignalType.ENERGY),
            latest(SignalType.FOCUS),
            latest(SignalType.SLEEPINESS),
        ).any { signal ->
            signal != null && Duration.between(signal.recordedAt, now.toInstant()).toMinutes() in 0..20
        }

        // Bed approaching within 2h
        val untilSleep = Duration.between(now, windows.sleep.start)
        if (!untilSleep.isNegative && untilSleep.toMinutes() in 1..120) {
            return Recommendation(
                id = "approach-sleep",
                title = "Head toward bed · ${windows.sleep.start.format(clockFormat)}",
                reason = "Recommended sleep window is within the next two hours.",
                contributingInputs = listOf("Sleep ${windows.sleep.start.format(clockFormat)}", solarPhase(now, solar)),
                validFrom = now,
                validUntil = windows.sleep.start,
                priority = if (freshFeel) 74 else 68,
            )
        }

        if (lowPhysio && daylight && outdoorFriendly && !exerciseLogged && now.hour in 16..19) {
            val workout = windows.workoutAfternoon
            return Recommendation(
                id = "outdoor-workout-pm",
                title = "Do an outdoor workout now",
                reason = "Low mood, energy, or focus in late-afternoon daylight favors outdoor movement while the sun is still available.",
                contributingInputs = feelInputs(energy, mood, focus) + listOf(solarPhase(now, solar), "Workout PM ${workout.start.format(clockFormat)}"),
                validFrom = now,
                validUntil = minOf(workout.end.plusMinutes(30), solar.sunset ?: now.plusHours(2)),
                priority = 72,
            )
        }

        if (lowPhysio && daylight && outdoorFriendly && now.hour in 12..15) {
            return Recommendation(
                id = "outdoor-reset-midday",
                title = "Get outside for a daylight reset",
                reason = "A low midday check-in is best met with outdoor light and light movement.",
                contributingInputs = feelInputs(energy, mood, focus) + listOf(solarPhase(now, solar)),
                validFrom = now,
                validUntil = now.plusMinutes(45),
                priority = 70,
            )
        }

        if (sleepiness != null && sleepiness >= 2.0 && now.hour in 12..15 && !outdoorFriendly) {
            return Recommendation(
                id = "brief-nap",
                title = "Consider a short early-afternoon nap",
                reason = "Higher sleepiness in early afternoon with limited outdoor light.",
                contributingInputs = listOf("Sleepiness: high", "Local time ${now.format(clockFormat)}"),
                validFrom = now,
                validUntil = now.plusMinutes(30),
                priority = 65,
            )
        }
        if (sleepiness != null && sleepiness >= 2.0 && daylight) {
            return Recommendation(
                id = "light-reset",
                title = if (outdoorFriendly) "Take an outdoor daylight break" else "Take a daylight break",
                reason = "Higher sleepiness while daylight is available.",
                contributingInputs = listOf("Sleepiness check-in", solarPhase(now, solar)),
                validFrom = now,
                validUntil = now.plusMinutes(30),
                priority = 60,
            )
        }

        val morningExposure = latest(SignalType.MORNING_LIGHT_EXPOSURE)?.numericValue
        if ((morningExposure == 0.0 || (morningExposure == null && latest(SignalType.WAKE_TIME) != null)) &&
            now.isBefore(solar.solarNoon) && daylight
        ) {
            val earlyVisible = elev > 0.0 && elev <= 10.0
            return Recommendation(
                id = "morning-light",
                title = if (earlyVisible) "Outdoor morning light session" else "Get outdoor morning light",
                reason = "Morning outdoor light is the primary daily timing cue after waking.",
                contributingInputs = listOf(
                    if (morningExposure == 0.0) "Morning light: no" else "Wake logged",
                    solarPhase(now, solar),
                    "Elevation ${"%.0f".format(elev)}°",
                ),
                validFrom = now,
                validUntil = solar.solarNoon,
                priority = 58,
            )
        }

        if ((energy == 0.0 || mood == 0.0) && daylight && elev > 10.0 && elev <= 35.0) {
            return Recommendation(
                id = "uva-outdoor",
                title = "Short outdoor light session",
                reason = "Low mood or energy during the UVA-rich elevation band favors time outdoors.",
                contributingInputs = feelInputs(energy, mood, null) + listOf("Elevation ${"%.0f".format(elev)}°"),
                validFrom = now,
                validUntil = now.plusMinutes(30),
                priority = 56,
            )
        }

        if ((energy == 0.0 || mood == 0.0) && daylight) {
            return Recommendation(
                id = "daylight-walk",
                title = "Take a brief daylight walk",
                reason = "A low energy or mood check-in can be answered with a simple outdoor reset.",
                contributingInputs = feelInputs(energy, mood, null) + listOf(solarPhase(now, solar)),
                validFrom = now,
                validUntil = now.plusMinutes(30),
                priority = 54,
            )
        }

        val activeFocus = listOf(windows.focusMorning, windows.focusAfternoon)
            .firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }
        if (focus == 0.0 && activeFocus != null) {
            return Recommendation(
                id = "focus-reset",
                title = if (daylight && outdoorFriendly) "Step outside briefly, then begin one focus task" else "Reset briefly, then begin one focus task",
                reason = "Low focus inside a projected focus window.",
                contributingInputs = listOf("Focus: low", activeFocus.label),
                validFrom = now,
                validUntil = activeFocus.end,
                priority = 52,
            )
        }

        val sleptHours = latest(SignalType.SLEEP_DURATION)?.numericValue
        if (sleptHours != null && sleptHours < 7.0 && !now.isBefore(windows.windDown.start.minusMinutes(60))) {
            return Recommendation(
                id = "protect-wind-down",
                title = "Keep tonight's wind-down window",
                reason = "Shorter logged sleep and approaching wind-down.",
                contributingInputs = listOf("Sleep ${sleptHours} h", "Wind-down ${windows.windDown.start.format(clockFormat)}"),
                validFrom = now,
                validUntil = windows.windDown.end,
                priority = 50,
            )
        }

        if (!daylight && (sleepiness == 0.0 || focus == 2.0) && solar.sunset != null && now.isAfter(solar.sunset)) {
            return Recommendation(
                id = "evening-light-hygiene",
                title = "Protect darkness for wind-down",
                reason = "After sunset, reducing bright screen light supports the wind-down window.",
                contributingInputs = listOf(solarPhase(now, solar), windows.windDown.label),
                validFrom = now,
                validUntil = windows.windDown.end.plusHours(2),
                priority = 48,
            )
        }

        if (!exerciseLogged && energy == 0.0 && !now.isBefore(windows.workoutAfternoon.start.minusMinutes(30)) &&
            now.isBefore(windows.workoutAfternoon.end) && daylight
        ) {
            return Recommendation(
                id = "prefer-pm-workout",
                title = "Afternoon outdoor workout window is open",
                reason = "With lower energy earlier, the afternoon solar window is the better training slot today.",
                contributingInputs = listOf("Energy: low", windows.workoutAfternoon.label),
                validFrom = now,
                validUntil = windows.workoutAfternoon.end,
                priority = 47,
            )
        }

        val candidates = buildList {
            if (!mealLogged) add(windows.eating to "Eating window")
            add(windows.focusMorning to "Morning focus")
            if (!exerciseLogged) add(windows.workoutMorning to "Morning workout")
            add(windows.focusAfternoon to "Afternoon focus")
            if (!exerciseLogged) add(windows.workoutAfternoon to "Afternoon workout")
            add(windows.windDown to "Wind-down")
            add(windows.sleep to "Sleep")
        }
        // Prefer feeling-driven Next when check-in is fresh (skip generic open-window default)
        val active = if (freshFeel && lowPhysio) {
            null
        } else {
            candidates.firstOrNull { (window, _) -> !now.isBefore(window.start) && now.isBefore(window.end) }
        }
        if (freshFeel && lowPhysio && daylight) {
            return Recommendation(
                id = "fresh-checkin-outdoor",
                title = if (outdoorFriendly) "Get outside now" else "Take a brief daylight break now",
                reason = "Your latest check-in points to a simple outdoor reset right now.",
                contributingInputs = feelInputs(energy, mood, focus) + listOf(solarPhase(now, solar)),
                validFrom = now,
                validUntil = now.plusMinutes(30),
                priority = 73,
            )
        }
        if (freshFeel && sleepiness != null && sleepiness >= 2.0) {
            return Recommendation(
                id = "fresh-sleepiness",
                title = if (daylight && outdoorFriendly) "Outdoor light, then rest if needed" else "Rest briefly if you can",
                reason = "You just logged high sleepiness.",
                contributingInputs = listOf("Sleepiness: high", solarPhase(now, solar)),
                validFrom = now,
                validUntil = now.plusMinutes(30),
                priority = 73,
            )
        }
        if (active != null) {
            val (window, _) = active
            return Recommendation(
                id = "active-${window.label}",
                title = when (window.label) {
                    "Eating" -> "Eating window is open"
                    "Focus AM", "Focus PM" -> "Use this focus window"
                    "Workout AM", "Workout PM" -> "Workout window is open"
                    else -> "Begin winding down"
                },
                reason = "This window is anchored to today's local solar timing.",
                contributingInputs = listOf("Local ${solar.sunrise?.format(clockFormat) ?: "solar day"}"),
                validFrom = window.start,
                validUntil = window.end,
                priority = 40,
            )
        }

        val next = candidates.filter { !it.first.start.isBefore(now) }.minByOrNull { it.first.start }
        if (next != null) {
            val (window, title) = next
            return Recommendation(
                id = "next-${window.label}",
                title = "$title · ${window.start.format(clockFormat)}",
                reason = "Projected from today's sunrise, solar noon, and sunset.",
                contributingInputs = listOf("Solar timing", "${windows.fastingHours}:${windows.eatingHours} protocol"),
                validFrom = now,
                validUntil = window.start,
                priority = 20,
            )
        }

        return Recommendation(
            id = "night-reset",
            title = "Next: civil dawn tomorrow",
            reason = "Today's projected action windows have ended.",
            contributingInputs = listOf("Local solar day"),
            validFrom = now,
            validUntil = solar.civilDawn?.plusDays(1) ?: now.plusHours(8),
            priority = 10,
        )
    }

    fun activeProtocolRules(
        rules: List<ProtocolRule>,
        now: ZonedDateTime,
        solar: SolarSnapshot,
        windows: CircadianWindows,
        signals: List<UserSignal>,
    ): List<ProtocolRule> {
        val ctx = SignalContext(now, solar, windows, signals)
        return rules.mapNotNull { rule ->
            val state = evaluateRule(rule, ctx)
            rule.takeIf { state == RuleState.ACTIVE }
        }.sortedByDescending { it.priorityHint() }
    }

    fun packSummary(
        enabled: Boolean,
        rules: List<ProtocolRule>,
        now: ZonedDateTime,
        solar: SolarSnapshot,
        windows: CircadianWindows,
        signals: List<UserSignal>,
    ): PackDaySummary {
        if (!enabled) {
            return PackDaySummary(
                enabled = false,
                inputSnapshot = inputSnapshot(now, solar, windows, signals),
                upcoming = emptyList(),
            )
        }
        val ctx = SignalContext(now, solar, windows, signals)
        val active = mutableListOf<PackCue>()
        val upcoming = mutableListOf<PackCue>()
        rules.forEach { rule ->
            when (evaluateRule(rule, ctx)) {
                RuleState.ACTIVE -> active += rule.toCue(ctx, active = true)
                RuleState.UPCOMING -> upcoming += rule.toCue(ctx, active = false)
                RuleState.INACTIVE -> Unit
            }
        }
        return PackDaySummary(
            enabled = true,
            active = active.sortedByDescending { rules.first { r -> r.id == it.id }.priorityHint() },
            upcoming = upcoming,
            inputSnapshot = inputSnapshot(now, solar, windows, signals),
        )
    }

    private enum class RuleState { ACTIVE, UPCOMING, INACTIVE }

    private data class SignalContext(
        val now: ZonedDateTime,
        val solar: SolarSnapshot,
        val windows: CircadianWindows,
        val signals: List<UserSignal>,
    ) {
        val today = signals.today(now)
        fun latest(type: SignalType) = today.lastOrNull { it.type == type }
        val wake = latest(SignalType.WAKE_TIME)?.recordedAt?.atZone(now.zone)
        val firstMeal = latest(SignalType.FIRST_MEAL)
        val exercise = latest(SignalType.FIRST_EXERCISE)
        val energy = latest(SignalType.ENERGY)?.numericValue
        val morningLight = latest(SignalType.MORNING_LIGHT_EXPOSURE)?.numericValue
        val elev = solar.position.elevationDegrees
        val mealDelayMinutes: Long? = if (wake != null && firstMeal != null) {
            Duration.between(wake, firstMeal.recordedAt.atZone(now.zone)).toMinutes()
        } else null
    }

    private fun evaluateRule(rule: ProtocolRule, ctx: SignalContext): RuleState {
        val now = ctx.now
        return when (rule.id) {
            "KRUSE-001" -> when {
                ctx.wake != null && ctx.firstMeal == null && !now.isBefore(ctx.wake) && now.isBefore(ctx.wake.plusMinutes(30)) -> RuleState.ACTIVE
                ctx.wake != null && ctx.firstMeal == null && now.isBefore(ctx.wake.plusMinutes(30)) -> RuleState.UPCOMING
                ctx.wake == null && now.hour in 5..11 -> RuleState.UPCOMING
                else -> RuleState.INACTIVE
            }
            "KRUSE-002" -> when {
                ctx.firstMeal != null && !now.isBefore(ctx.windows.eating.start) && now.isBefore(ctx.windows.eating.start.plusMinutes(90)) -> RuleState.ACTIVE
                ctx.firstMeal == null && now.hour in 6..12 -> RuleState.UPCOMING
                else -> RuleState.INACTIVE
            }
            "KRUSE-003" -> when {
                ctx.exercise == null &&
                    (ctx.energy == 0.0 || now.hour < 12 || now.hour in 13..18) &&
                    !now.isBefore(ctx.windows.workoutAfternoon.start.minusMinutes(90)) &&
                    now.isBefore(ctx.windows.workoutAfternoon.end) -> RuleState.ACTIVE
                ctx.exercise == null && now.isBefore(ctx.windows.workoutAfternoon.end) -> RuleState.UPCOMING
                else -> RuleState.INACTIVE
            }
            "KRUSE-004" -> when {
                ctx.wake != null && now.hour in 5..11 && (ctx.energy == 0.0 || ctx.latest(SignalType.SLEEPINESS)?.numericValue == 2.0 || now.hour in 6..10) -> RuleState.ACTIVE
                now.hour in 5..11 -> RuleState.UPCOMING
                else -> RuleState.INACTIVE
            }
            "KRUSE-005" -> {
                val delayed = ctx.mealDelayMinutes != null && ctx.mealDelayMinutes > 60
                val shortDay = ctx.now.monthValue in 10..3
                when {
                    (delayed || (shortDay && ctx.firstMeal != null)) && now.isBefore(ctx.windows.eating.end.plusHours(8)) -> RuleState.ACTIVE
                    delayed || shortDay -> RuleState.UPCOMING
                    else -> RuleState.INACTIVE
                }
            }
            "KRUSE-006" -> when {
                ctx.morningLight != 1.0 && isDaylight(now, ctx.solar) && now.isBefore(ctx.solar.solarNoon) && ctx.elev in 0.0..15.0 -> RuleState.ACTIVE
                now.isBefore(ctx.solar.solarNoon) && ctx.morningLight != 1.0 -> RuleState.UPCOMING
                else -> RuleState.INACTIVE
            }
            else -> RuleState.INACTIVE
        }
    }

    private fun ProtocolRule.toCue(ctx: SignalContext, active: Boolean) = PackCue(
        id = id,
        title = shortProtocolTitle(this),
        reason = triggerDescription,
        context = context?.takeIf { it.isNotBlank() }
            ?: PROTOCOL_CONTEXT[id]
            ?: "$triggerDescription Timed from your solar day and today's logs.",
        evidenceLabel = "Optional protocol",
        contributingInputs = buildList {
            add(id)
            ctx.wake?.let { add("Wake ${it.format(clockFormat)}") }
            ctx.firstMeal?.let { add("First meal logged") }
            ctx.exercise?.let { add("Exercise logged") }
            ctx.energy?.let { add("Energy signal") }
        },
        active = active,
    )

    private fun enrich(rec: Recommendation): Recommendation {
        if (rec.id.startsWith("protocol-")) return rec
        val pair = REASON_COPY[rec.id]
        return if (pair != null) {
            rec.copy(reason = pair.first, summaryReason = pair.first, detailReason = pair.second)
        } else {
            rec.copy(
                summaryReason = rec.reason,
                detailReason = "${rec.reason} Timing follows your local solar day and any check-ins you logged.",
            )
        }
    }

    private fun shortProtocolTitle(rule: ProtocolRule): String = when (rule.id) {
        "KRUSE-001" -> "Eat after waking"
        "KRUSE-002" -> "Protein breakfast"
        "KRUSE-003" -> "Afternoon training"
        "KRUSE-004" -> "Cold face immersion"
        "KRUSE-005" -> "Later carbs lower"
        "KRUSE-006" -> "Dawn outdoor light"
        else -> rule.actionDescription
            .removePrefix("Protocol: ")
            .split(Regex("\\s+"))
            .take(4)
            .joinToString(" ")
            .replaceFirstChar { it.uppercase() }
    }

    private fun inputSnapshot(
        now: ZonedDateTime,
        solar: SolarSnapshot,
        windows: CircadianWindows,
        signals: List<UserSignal>,
    ): List<String> {
        val today = signals.today(now)
        fun latest(type: SignalType) = today.lastOrNull { it.type == type }
        return buildList {
            val wake = latest(SignalType.WAKE_TIME)?.recordedAt?.atZone(now.zone)
            if (wake != null && solar.sunrise != null) {
                val delta = Duration.between(solar.sunrise, wake).toMinutes()
                add(
                    when {
                        delta < -20 -> "Woke before sunrise (${-delta} min)"
                        delta > 20 -> "Woke after sunrise (+$delta min)"
                        else -> "Woke around sunrise"
                    },
                )
            } else add("Wake not logged")
            when (latest(SignalType.MORNING_LIGHT_EXPOSURE)?.numericValue) {
                1.0 -> add("Morning light: yes")
                0.0 -> add("Morning light: no")
                else -> add("Morning light: —")
            }
            if (latest(SignalType.FIRST_MEAL) != null) add("First meal logged") else add("First meal: —")
            if (latest(SignalType.FIRST_EXERCISE) != null) add("Exercise logged") else add("Exercise: —")
            latest(SignalType.MOOD)?.textValue?.let { add("Mood: $it") }
            latest(SignalType.ENERGY)?.textValue?.let { add("Energy: $it") }
            latest(SignalType.FOCUS)?.textValue?.let { add("Focus: $it") }
            latest(SignalType.SLEEPINESS)?.textValue?.let { add("Sleepiness: $it") }
            add("Eating ${windows.fastingHours}:${windows.eatingHours}")
        }
    }

    private fun ProtocolRule.priorityHint(): Int = when (id) {
        "KRUSE-001" -> 95
        "KRUSE-006" -> 92
        "KRUSE-004" -> 88
        "KRUSE-003" -> 85
        "KRUSE-002" -> 80
        "KRUSE-005" -> 70
        else -> 50
    }

    private fun feelInputs(energy: Double?, mood: Double?, focus: Double?) = buildList {
        if (energy == 0.0) add("Energy: low")
        if (mood == 0.0) add("Mood: low")
        if (focus == 0.0) add("Focus: low")
    }

    private fun solarPhase(now: ZonedDateTime, solar: SolarSnapshot): String = when {
        solar.polarState == com.circadiano.core.model.PolarState.POLAR_DAY -> "Polar daylight"
        solar.polarState == com.circadiano.core.model.PolarState.POLAR_NIGHT -> "Polar night"
        solar.civilDawn != null && now.isBefore(solar.civilDawn) -> "Night"
        solar.sunrise != null && now.isBefore(solar.sunrise) -> "Civil dawn"
        solar.solarNoon.isAfter(now) -> "Morning daylight"
        solar.sunset != null && now.isBefore(solar.sunset) -> "Afternoon daylight"
        solar.civilDusk != null && now.isBefore(solar.civilDusk) -> "Civil dusk"
        else -> "Night"
    }

    private fun isDaylight(now: ZonedDateTime, solar: SolarSnapshot): Boolean {
        val sunrise = solar.sunrise ?: return solar.polarState == com.circadiano.core.model.PolarState.POLAR_DAY
        val sunset = solar.sunset ?: return solar.polarState == com.circadiano.core.model.PolarState.POLAR_DAY
        return !now.isBefore(sunrise) && now.isBefore(sunset)
    }

    private fun isOutdoorFriendly(weather: WeatherSnapshot?): Boolean {
        if (weather == null || weather.isStale) return true
        val clouds = weather.cloudPercent
        val code = weather.weatherCode ?: return clouds == null || clouds < 85
        if (code >= 51) return false
        return clouds == null || clouds < 90
    }

    private companion object {
        val clockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        fun List<UserSignal>.today(now: ZonedDateTime) = filter {
            it.recordedAt.atZone(now.zone).toLocalDate() == now.toLocalDate()
        }

        /** summary (2–3 sentences) to detail (longer context). */
        val REASON_COPY: Map<String, Pair<String, String>> = mapOf(
            "outdoor-workout-pm" to (
                "Late afternoon is one of the strongest outdoor training windows on a solar day. Your energy or mood is low and daylight is still available—so move the workout outside now while the sun can still drive alertness and performance."
                    to "The body often handles harder physical work better after the morning cortisol peak has settled and afternoon light is still strong. Outdoor training couples movement with the light signal that keeps peripheral clocks in step with the day. Your check-in pushed this ahead of a generic “window is open” cue. Finish before deep dusk so wind-down can still begin near sunset."
                ),
            "outdoor-reset-midday" to (
                "A low midday check-in is answered best with outdoor light and easy movement—not another hour indoors. Take a short daylight break while the sun is high."
                    to "Around midday the eye still receives a powerful daytime light signal that supports alertness through the non-visual light pathway to the brain’s master clock. A walk or outdoor pause is usually enough to lift sluggish mood or focus without a long nap. If cloud or rain blocks outdoor light, use the brightest indoor spot you can, then get outside later when the sky opens."
                ),
            "brief-nap" to (
                "You logged high sleepiness in the early afternoon and outdoor light is limited. A short nap of about 10–30 minutes can clear sleep pressure without stealing tonight’s sleep."
                    to "Early afternoon is a natural dip in alertness for many people. When daylight is weak, a brief nap is cleaner than stacking stimulants. Keep it short and not too late so the evening wind-down and night sleep still have room. If the sky clears, pair the nap with outdoor light afterward."
                ),
            "light-reset" to (
                "Sleepiness is high and daylight is still on the clock. Get outdoor light first—that is the fastest way to tell the brain it is daytime."
                    to "Bright outdoor light is the main daily cue that sets the central clock and lifts alertness. A few minutes outside usually beats more indoor screen time or another coffee. Save deep rest for the solar night; use light now so tonight’s darkness can do its job."
                ),
            "morning-light" to (
                "Morning outdoor light is the strongest timing cue of the day. Get outside soon while the solar morning is still open and lock today’s rhythm."
                    to "Light at the eyes after waking tells the master clock that the day has started. That signal cascades into hormone timing, focus windows, and how easily you sleep later. Prefer real outdoor light when you can—look toward the bright sky, not into the sun. Missing this window makes the rest of the day compass harder to hold."
                ),
            "morning-light-default" to (
                "You logged waking but not morning light. An outdoor morning session still sets the day better than waiting until noon."
                    to "After wake, outdoor light is the main signal that daytime has begun. Even a short outdoor stretch before solar noon helps phase the day. Log morning light when you have done it so the compass stops nudging you."
                ),
            "uva-outdoor" to (
                "The sun is high enough for a richer outdoor light mix, and your check-in is low. A short outdoor session fits this part of the day."
                    to "The app marks this band from solar elevation (a model of when UVA-rich light is more available), not from a spectrometer on your wrist. Brief outdoor time couples light exposure with movement. It describes timing availability—not a measured UV dose or a claim that you produced vitamin D."
                ),
            "daylight-walk" to (
                "Low energy or mood in daylight often lifts with a simple outdoor walk. Keep it short and outside if the weather allows."
                    to "Daylight plus gentle movement is the default answer when a check-in is low and the sun is up. You do not need a long session—ten minutes of outdoor walking is enough to change state. If you cannot go out, use the brightest indoor light you have and try again at the next clear window."
                ),
            "focus-reset" to (
                "You are inside a projected focus window but logged low focus. Reset briefly—ideally with outdoor light—then start one clear task."
                    to "Focus bands are drawn from local sunrise and solar noon so deep work sits on the brighter half of the day. Low focus inside that band usually means a short reset beats forcing the task. Step outside if you can, then return to a single priority until the window closes."
                ),
            "protect-wind-down" to (
                "Sleep was shorter and wind-down is approaching. Protect tonight’s wind-down so the sleep window can still open on time."
                    to "Wind-down is anchored near sunset to bridge bright day into darker evening. Guarding that stretch—dimmer screens, fewer intense tasks—makes the planned bedtime easier to hit. Your shorter sleep log raises the value of that bridge tonight."
                ),
            "evening-light-hygiene" to (
                "The sun is down. Dim bright screens and indoor light so wind-down and overnight recovery can start."
                    to "After sunset, strong indoor light—especially from screens—keeps the brain in daytime mode. Softening light now supports melatonin timing and makes sleep onset smoother. Match the compass: darkness after dusk is part of the day model, not an optional extra."
                ),
            "prefer-pm-workout" to (
                "Energy was low earlier and the afternoon outdoor workout window is open. Train now rather than forcing a morning session you already missed."
                    to "When morning energy is weak, the afternoon solar band is usually the better place for harder work: light is still useful and the body is often more ready. Outdoor training doubles as a light cue. Log exercise when done so the compass stops offering the slot."
                ),
            "approach-sleep" to (
                "Your planned sleep window opens within two hours. Start winding down so you can be in bed near the time on the sleep bar."
                    to "Bedtime is computed from your sleep schedule settings and preferred duration—often yoked to dawn or sunrise, or to a fixed lights-out. The last stretch before bed is when light hygiene and calmer activity matter most. Protect it so wake time stays aligned with the solar morning you chose."
                ),
            "fresh-checkin-outdoor" to (
                "Your latest check-in just changed the next step: get outside briefly if you can. Outdoor light and easy movement are the default answer in daylight."
                    to "Fresh mood, energy, or focus inputs act as a switch on the day compass. During daylight the first response is almost always outdoor light plus light movement, because that pair updates both how you feel and the light signal to the clock. Come back inside once the reset is done."
                ),
            "fresh-sleepiness" to (
                "You just logged high sleepiness. Prefer outdoor light while daylight lasts; if you cannot, rest briefly and keep it short."
                    to "A high sleepiness check-in should change the next action immediately. Daylight first when available; otherwise a short rest. Avoid long late naps so the evening sleep window still works."
                ),
            "night-reset" to (
                "Today’s action windows are closed. Keep the evening dark and quiet until civil dawn reopens the compass."
                    to "Night is recovery time in the solar model. Bright screens push alertness later and fight the sleep bar you set. Let darkness hold until the next dawn and sunrise cues restart the day."
                ),
        )

        val PROTOCOL_CONTEXT: Map<String, String> = mapOf(
            "KRUSE-001" to "First food soon after waking is meant to yoke gut and metabolic timing to the solar morning after light has started the day. Log wake and first meal so the cue can appear when the window is real. Protein- and fat-forward breakfasts are the usual protocol style; adjust to what you actually eat.",
            "KRUSE-002" to "A protein-forward first meal is a core Leptin-Reset style cue: denser morning protein supports satiety signaling and morning structure. The 50–75 g range is a protocol target to aim at, not a lab result. Use it when the first-meal window is open.",
            "KRUSE-003" to "When morning energy is low or training is still open, the protocol prefers the afternoon solar workout band for outdoor work. That band sits on the day compass from local sunset-relative timing. You can still train earlier—this only changes the suggested next step.",
            "KRUSE-004" to "Cold face immersion is an optional advanced morning step some people pair with wake and light. About ten minutes is the usual protocol length. Skip it whenever it does not feel right; the rest of the day compass still works without it.",
            "KRUSE-005" to "If the first meal lands late or the season is short-day, the protocol may suggest holding carbohydrates later in the eating window. That is a timing heuristic for this pack when breakfast is delayed—not a label on your metabolism.",
            "KRUSE-006" to "A short outdoor dawn session uses morning light as the master daily signal. Face the bright sky near the horizon without staring into the sun. A few minutes outside after sunrise is enough to mark the day as started.",
        )
    }
}
