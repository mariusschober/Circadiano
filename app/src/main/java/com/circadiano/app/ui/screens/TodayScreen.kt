package com.circadiano.app.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.circadiano.app.ui.CircadianoUiState
import com.circadiano.app.alarm.AlarmReadiness
import com.circadiano.app.ui.DisplayUnits
import com.circadiano.app.R
import com.circadiano.app.ui.theme.Ink
import com.circadiano.app.ui.theme.MoonText
import com.circadiano.app.ui.theme.RhythmEating
import com.circadiano.app.ui.theme.RhythmFocus
import com.circadiano.app.ui.theme.RhythmSleep
import com.circadiano.app.ui.theme.RhythmVitD
import com.circadiano.app.ui.theme.RhythmWindDown
import com.circadiano.app.ui.theme.RhythmWorkout
import com.circadiano.app.ui.theme.Violet
import com.circadiano.core.model.SignalType
import com.circadiano.core.model.TimeWindow
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    state: CircadianoUiState,
    onDayDetails: () -> Unit,
    onFasting: () -> Unit,
    onCoast: () -> Unit,
    onRefresh: () -> Unit,
    onLocation: () -> Unit,
    onLogSignal: (SignalType, Double?, String?, Instant) -> Unit,
    onMorningComplete: () -> Unit = {},
    onMorningSkip: () -> Unit = {},
    onOfferMorningCheckIn: () -> Unit = {},
    forceOpenSignalSheet: Boolean = false,
    onSignalSheetForcedConsumed: () -> Unit = {},
    onFastingStarted: (Instant?) -> Unit = {},
    onWakeAlarm: (Boolean, String?) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit = {},
) {
    var showSignals by remember { mutableStateOf(false) }
    var signalSavedNotice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(forceOpenSignalSheet) {
        if (forceOpenSignalSheet) {
            showSignals = true
            onSignalSheetForcedConsumed()
        }
    }
    LaunchedEffect(state.preferencesLoaded, state.preferences.lastMorningCheckInDate, state.now.toLocalDate(), forceOpenSignalSheet) {
        if (state.preferencesLoaded && state.needsMorningCheckIn && !forceOpenSignalSheet && !showSignals) {
            onOfferMorningCheckIn()
        }
    }
    LaunchedEffect(signalSavedNotice) {
        if (signalSavedNotice != null) {
            kotlinx.coroutines.delay(2_200)
            signalSavedNotice = null
        }
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            SolarHero(state, onLocation, onRefresh)
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WeatherStrip(state, onRefresh)
                NextActionCard(state, onDayDetails)
                Text(
                    stringResource(R.string.today_section),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 5.dp, start = 2.dp),
                )
                RhythmBlock(state, onDayDetails)
                SpectralBlock(state)
                HomeEatingCard(state, onFasting)
                if (state.coastAvailable) CoastStrip(state, onCoast)
                HomeFastingCard(state, onFasting, onFastingStarted)
                WakeAlarmCard(state, onWakeAlarm, onOpenSettings)
                signalSavedNotice?.let { notice ->
                    Text(
                        notice,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
                run {
                    val hasTodaySignal = state.signals.any { it.recordedAt.atZone(state.now.zone).toLocalDate() == state.now.toLocalDate() }
                    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                    if (!hasTodaySignal) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                showSignals = true
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Add signal", style = MaterialTheme.typography.labelLarge)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                showSignals = true
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Add signal", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                SettingsHomeCard(onOpenSettings)
            }
        }
    }
    if (state.showMorningCheckIn) {
        MorningCheckInSheet(
            state = state,
            onLog = onLogSignal,
            onComplete = onMorningComplete,
            onSkip = onMorningSkip,
        )
    }
    if (showSignals) {
        val todaySignals = state.signals.filter {
            it.recordedAt.atZone(state.now.zone).toLocalDate() == state.now.toLocalDate()
        }
        SignalSheet(
            now = state.now,
            mealAlreadyLogged = todaySignals.any { it.type == SignalType.FIRST_MEAL },
            exerciseAlreadyLogged = todaySignals.any { it.type == SignalType.FIRST_EXERCISE },
            onDismiss = { showSignals = false },
            onLog = { type, numeric, text, at ->
                onLogSignal(type, numeric, text, at)
            },
            onFinished = {
                signalSavedNotice = state.recommendation?.displayTitle?.let { "Next · $it" } ?: "Saved · updates Next"
            },
        )
    }
}

@Composable
private fun SolarHero(state: CircadianoUiState, onLocation: () -> Unit, onRefresh: () -> Unit) {
    val dark = MaterialTheme.colorScheme.background.red < 0.2f
    val heroText = if (dark) MoonText else Ink
    var showImage by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        showImage = true
    }
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 210.dp)
            .background(if (dark) Color(0xFF2D2115) else Color(0xFFE7C78A)),
    ) {
        if (showImage) {
            Image(
                painter = painterResource(R.drawable.circadiano_canary_sunrise),
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Box(
            Modifier
                .matchParentSize()
                .background(
                    if (dark) {
                        Brush.verticalGradient(
                            listOf(
                                Color(0xAA0A0B0B),
                                Color(0x8845240A),
                                Color(0xCC090A09),
                            ),
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.04f),
                                Color.Transparent,
                                Color.White.copy(alpha = 0.12f),
                            ),
                        )
                    },
                ),
        )
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = heroText, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Column(Modifier.weight(1f).clickable(onClick = onLocation)) {
                    Text(
                        state.location.displayName,
                        color = heroText,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        locationStatus(state),
                        color = heroText.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.now_section),
                style = MaterialTheme.typography.labelLarge,
                color = heroText.copy(alpha = 0.78f),
            )
            Text(
                state.now.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(LocalConfiguration.current.locales[0])),
                style = MaterialTheme.typography.labelMedium,
                color = heroText.copy(alpha = 0.78f),
                maxLines = 1,
            )
            Text(
                state.phaseName,
                style = MaterialTheme.typography.headlineLarge,
                color = heroText,
            )
            Row(
                modifier = Modifier.clickable(onClick = onRefresh).padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.CloudQueue, contentDescription = null, tint = heroText, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    weatherHeaderLine(state),
                    style = MaterialTheme.typography.bodySmall,
                    color = heroText.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val next = state.nextMeaningfulTransition
            val isNight = state.phaseName == "Night" || state.phaseName == "Polar night"
            Text(
                when {
                    next != null -> "Next · ${next.first} ${next.second.format(clockFormat)}"
                    isNight -> com.circadiano.core.astro.MoonPhase.name(state.now.toLocalDate())
                    else -> "Solar day complete"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (next?.first?.contains("UV") == true) MaterialTheme.colorScheme.tertiary else heroText.copy(alpha = 0.88f),
            )
            state.weather?.airQualityIndex?.let { aqi ->
                Spacer(Modifier.height(4.dp))
                AqiChip(aqi = aqi, scale = state.weather.airQualityScale, heroText = heroText)
            }
            Spacer(Modifier.height(8.dp))
            SolarRail(state)
            Spacer(Modifier.height(7.dp))
        }
    }
}

@Composable
private fun SolarRail(state: CircadianoUiState) {
    val dark = MaterialTheme.colorScheme.background.red < 0.2f
    val railColor = if (dark) Color(0xFFE6A62C) else Color(0xFFC47B00)
    val labelColor = if (dark) MoonText else Ink
    val events = listOfNotNull(
        state.solar.civilDawn?.let { "Dawn" to it },
        state.solar.sunrise?.let { "Sunrise" to it },
        "Noon" to state.solar.solarNoon,
        state.solar.sunset?.let { "Sunset" to it },
        state.solar.civilDusk?.let { "Dusk" to it },
    )
    if (events.size < 2) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                state.solar.polarState.name.replace('_', ' ').lowercase().replaceFirstChar(Char::uppercase),
                color = labelColor,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (state.solar.polarState == com.circadiano.core.model.PolarState.POLAR_DAY) "24 h daylight • no sunrise or sunset today" else "0 h daylight • no sunrise or sunset today",
                color = labelColor.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelSmall,
            )
        }
        return
    }
    val start = events.first().second
    val end = events.last().second
    val total = Duration.between(start, end).toMinutes().coerceAtLeast(1)
    val labelEvents = if (LocalDensity.current.fontScale > 1.5f) {
        listOf(events.first(), events[events.size / 2], events.last()).distinctBy { it.second }
    } else {
        events
    }
    Column(Modifier.fillMaxWidth().semantics { contentDescription = "Solar timeline" }) {
        Canvas(Modifier.fillMaxWidth().height(24.dp)) {
            val y = size.height * 0.50f
            drawLine(railColor.copy(alpha = 0.78f), Offset(7f, y), Offset(size.width - 7f, y), 2.dp.toPx(), StrokeCap.Round)
            events.forEach { (_, time) ->
                val fraction = (Duration.between(start, time).toMinutes().toFloat() / total).coerceIn(0f, 1f)
                drawCircle(railColor, radius = 3.2.dp.toPx(), center = Offset(7f + fraction * (size.width - 14f), y))
            }
            val nowFraction = (Duration.between(start, state.now).toMinutes().toFloat() / total).coerceIn(0f, 1f)
            val x = 7f + nowFraction * (size.width - 14f)
            drawCircle(labelColor, radius = 6.dp.toPx(), center = Offset(x, y), style = Stroke(width = 2.dp.toPx()))
            drawCircle(railColor, radius = 2.dp.toPx(), center = Offset(x, y))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labelEvents.forEach { (label, time) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, color = labelColor.copy(alpha = 0.76f), fontSize = 11.sp, lineHeight = 13.sp)
                    Text(time.format(clockFormat), color = labelColor, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        val daylightMinutes = state.solar.dayLength.toMinutes()
        Text(
            "Daylight ${daylightMinutes / 60} h ${daylightMinutes % 60} min",
            color = labelColor.copy(alpha = 0.82f),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        )
    }
}

@Composable
private fun WeatherStrip(state: CircadianoUiState, onRefresh: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        shape = RoundedCornerShape(13.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 9.dp, bottom = 9.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CloudQueue, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(9.dp))
            if (state.weather != null) {
                Column(Modifier.weight(1f)) {
                    Text(
                        weatherLine(state),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val weatherAge = Duration.between(state.weather.fetchedAt, Instant.now()).toMinutes().coerceAtLeast(0)
                    val aqiAge = state.weather.airQualityFetchedAt?.let { Duration.between(it, Instant.now()).toMinutes().coerceAtLeast(0) }
                    Text(
                        stringResource(R.string.weather_provider_age, state.weather.providerName, weatherAge) +
                            (aqiAge?.let { stringResource(R.string.weather_aqi_age, it) } ?: ""),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Text(
                    stringResource(if (state.weatherLoading) R.string.weather_loading else R.string.weather_unavailable_solar_works),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
            IconButton(onClick = onRefresh, modifier = Modifier.size(48.dp)) {
                if (state.refreshing) CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.weather_refresh), modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun SpectralBlock(state: CircadianoUiState) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 11.dp, vertical = 9.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.light_details), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.light_details_summary), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(
                    if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = stringResource(if (expanded) R.string.light_details_collapse else R.string.light_details_expand),
                    tint = MaterialTheme.colorScheme.tertiary,
                )
            }
            if (expanded) {
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SpectralCell(
                        label = stringResource(R.string.uv_index_label),
                        main = state.weather?.currentUvi?.let { oneDecimal(it) } ?: "—",
                        detail = state.weather?.peakUvi?.let {
                            stringResource(
                                if (state.weather.isStale) R.string.uv_peak_cached else R.string.uv_peak,
                                oneDecimal(it.value),
                                it.at.format(clockFormat),
                            )
                        } ?: stringResource(R.string.forecast_offline),
                        color = Violet,
                        modifier = Modifier.weight(1f),
                    )
                    SpectralCell(stringResource(R.string.anchor_uva), windowStart(state.spectral.uva), windowEnd(state.spectral.uva), MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SpectralCell(stringResource(R.string.anchor_uvb), windowStart(state.spectral.uvb), windowEnd(state.spectral.uvb), MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                    SpectralCell(stringResource(R.string.vitamin_d_uv_label), windowStart(state.spectral.dEffective), windowEnd(state.spectral.dEffective), MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SpectralCell(label: String, main: String, detail: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Box(Modifier.width(22.dp).height(3.dp).clip(CircleShape).background(color))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(main, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, minLines = 2)
    }
}

@Composable
private fun RhythmBlock(state: CircadianoUiState, onDayDetails: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 11.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("TODAY'S RHYTHMS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDayDetails, modifier = Modifier.height(36.dp)) { Text("Day details", style = MaterialTheme.typography.labelSmall) }
            }
            val vitD = state.spectral.dEffective
            if (vitD != null) {
                RhythmRow("Vit D", listOf(vitD.copy(label = "Vit D")), RhythmVitD, state.now, onClick = onDayDetails)
            } else {
                RhythmRow("Vit D", emptyList(), RhythmVitD, state.now, tag = "not today", onClick = onDayDetails)
            }
            RhythmRow("Eating", listOf(state.windows.eating), RhythmEating, state.now, onClick = onDayDetails)
            RhythmRow("Focus", listOf(state.windows.focusMorning, state.windows.focusAfternoon), RhythmFocus, state.now, onClick = onDayDetails)
            RhythmRow("Workout", listOf(state.windows.workoutMorning, state.windows.workoutAfternoon), RhythmWorkout, state.now, onClick = onDayDetails)
            RhythmRow("Wind-down", listOf(state.windows.windDown), RhythmWindDown, state.now, onClick = onDayDetails)
            RhythmRow(
                "Sleep",
                listOf(state.windows.sleep),
                RhythmSleep,
                state.now,
                tag = sleepCountdownTag(state),
                onClick = onDayDetails,
            )
        }
    }
}

@Composable
private fun CoastStrip(state: CircadianoUiState, onCoast: () -> Unit) {
    val marine = state.marine ?: return
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onCoast),
    ) {
        CoastPanelBody(
            marine = marine,
            solar = state.solar,
            now = state.now,
            detailsLabel = "Details",
        )
    }
}

@Composable
private fun fastingStatusTag(state: CircadianoUiState): String? {
    val started = state.preferences.fastingStartedAt ?: return null
    var tick by remember(started) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(started) {
        while (true) {
            tick = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000)
        }
    }
    val target = Duration.ofHours(state.preferences.fastingHours.toLong())
    val elapsed = Duration.between(started, Instant.ofEpochMilli(tick)).coerceAtLeast(Duration.ZERO)
    val remaining = (target - elapsed).coerceAtLeast(Duration.ZERO)
    val totalSeconds = remaining.seconds
    return if (totalSeconds <= 0L) {
        "Fast done"
    } else {
        "Fast %d:%02d".format(totalSeconds / 3600, (totalSeconds % 3600) / 60)
    }
}

private fun sleepCountdownTag(state: CircadianoUiState): String? {
    val bed = state.windows.sleep.start
    val until = Duration.between(state.now, bed)
    if (until.isNegative || until.isZero) return "Bed ${bed.format(clockFormat)}"
    if (until.toMinutes() > 120) return "Bed ${bed.format(clockFormat)}"
    val mins = until.toMinutes()
    val h = mins / 60
    val m = mins % 60
    val relative = if (h > 0) "${h}h ${m}m till sleep" else "${m} min till sleep"
    return relative
}

@Composable
private fun RhythmRow(label: String, windows: List<TimeWindow>, color: Color, now: ZonedDateTime, tag: String? = null, onClick: () -> Unit) {
    val outline = MaterialTheme.colorScheme.outline
    val onSurface = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(63.dp), maxLines = 1)
        Box(
            Modifier
                .weight(1f)
                .height(14.dp)
                .padding(start = 10.dp, end = 14.dp),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val y = size.height / 2
                drawLine(outline.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round)
                windows.forEach { window ->
                    drawWindowSegment(window, color.copy(alpha = 0.85f), y)
                }
                val marker = minuteFraction(now)
                drawLine(onSurface, Offset(size.width * marker, 0f), Offset(size.width * marker, size.height), 1.dp.toPx())
            }
        }
        Spacer(Modifier.width(7.dp))
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(min = 92.dp, max = 116.dp)) {
            if (windows.isEmpty()) {
                Text("—", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            } else {
                windows.forEachIndexed { index, window ->
                    val prefix = if (windows.size > 1) if (index == 0) "AM " else "PM " else ""
                    Text(
                        "$prefix${window.start.format(clockFormat)}–${window.end.format(clockFormat)}",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }
            if (tag != null) Text(tag, style = MaterialTheme.typography.labelSmall, color = color, lineHeight = 13.sp)
        }
    }
}

private fun DrawScope.drawWindowSegment(window: TimeWindow, color: Color, y: Float) {
    val start = minuteFraction(window.start)
    val end = minuteFraction(window.end)
    if (end >= start) {
        drawLine(color, Offset(size.width * start, y), Offset(size.width * end, y), 7.dp.toPx(), StrokeCap.Round)
    } else {
        // Overnight wrap (e.g. sleep 20:40 → 04:40)
        drawLine(color, Offset(size.width * start, y), Offset(size.width, y), 7.dp.toPx(), StrokeCap.Round)
        drawLine(color, Offset(0f, y), Offset(size.width * end, y), 7.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
private fun NextActionCard(state: CircadianoUiState, onDayDetails: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val title = state.recommendation?.displayTitle
        ?: state.nextSolarTransition?.let { "${it.first} at ${it.second.format(clockFormat)}" }
        ?: "Tomorrow's solar day"
    val summary = state.recommendation?.summaryReason
        ?: "Projected from today's local solar timing. Open Day details for the full breakdown."
    val event = state.nextWindowEvent
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(event?.at) {
        while (event != null) {
            tick = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000)
        }
    }
    val countdownText = event?.let {
        val remaining = Duration.between(Instant.ofEpochMilli(tick).atZone(state.now.zone), it.at).coerceAtLeast(Duration.ZERO)
        val mins = remaining.toMinutes()
        if (mins >= 60) "${mins / 60}h ${mins % 60}m · ${it.label.lowercase()} ${it.kind}"
        else "${mins} min · ${it.label.lowercase()} ${it.kind}"
    }
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(15.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier
                        .weight(1f)
                        .clickable { expanded = !expanded },
                ) {
                    Text("NEXT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = if (expanded) 3 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Collapse why" else "Expand why",
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                }
                IconButton(onClick = onDayDetails, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = "Day details",
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            countdownText?.let {
                HorizontalDivider(
                    modifier = Modifier.padding(top = 8.dp),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.12f),
                )
                Row(
                    Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("NEXT WINDOW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f))
                    Spacer(Modifier.weight(1f))
                    Text(it, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (expanded) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(top = 6.dp),
                )
                state.recommendation?.contributingInputs?.takeIf { it.isNotEmpty() }?.let { inputs ->
                    Text(
                        inputs.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun NextWindowCountdown(state: CircadianoUiState) {
    val event = state.nextWindowEvent ?: return
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(event.at) {
        while (true) {
            tick = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000)
        }
    }
    val remaining = Duration.between(state.now.withNano(0), event.at).let {
        // recompute from wall clock for smooth tick
        Duration.between(Instant.ofEpochMilli(tick).atZone(state.now.zone), event.at)
    }.coerceAtLeast(Duration.ZERO)
    val mins = remaining.toMinutes()
    val text = when {
        mins >= 60 -> "${mins / 60}h ${mins % 60}m · ${event.label.lowercase()} ${event.kind}"
        else -> "${mins} min · ${event.label.lowercase()} ${event.kind}"
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("NEXT WINDOW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun WakeAlarmCard(
    state: CircadianoUiState,
    onWakeAlarm: (Boolean, String?) -> Unit,
    onOpenSettings: () -> Unit,
) {
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.preferences.wakeAlarmEnabled, state.windows.sleep.end) {
        while (true) {
            tick = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000)
        }
    }
    val enabled = state.alarmStatus.userEnabled
    val nextWake = state.alarmStatus.armedOccurrence?.let { armed ->
        runCatching { armed.triggerAt.atZone(java.time.ZoneId.of(armed.scheduleZoneId)) }.getOrNull()
    } ?: state.nextWakeAt ?: state.windows.sleep.end.plusDays(1)
    val remaining = Duration.between(Instant.ofEpochMilli(tick).atZone(state.now.zone), nextWake).coerceAtLeast(Duration.ZERO)
    val untilText = when {
        !enabled -> nextWake.format(clockFormat)
        remaining.toHours() >= 1 -> "in ${remaining.toHours()}h ${remaining.toMinutes() % 60}m · ${nextWake.format(clockFormat)}"
        else -> "in ${remaining.toMinutes().coerceAtLeast(0)}m · ${nextWake.format(clockFormat)}"
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenSettings),
            ) {
                Text("WAKE ALARM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    when (state.alarmStatus.readiness) {
                        AlarmReadiness.OFF -> stringResource(R.string.status_off)
                        AlarmReadiness.READY -> stringResource(R.string.status_ready)
                        AlarmReadiness.DEGRADED -> stringResource(R.string.status_approximate)
                        AlarmReadiness.NEEDS_ATTENTION -> stringResource(R.string.status_needs_attention)
                        AlarmReadiness.SCHEDULING_ERROR -> stringResource(R.string.status_scheduling_error)
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(
                        R.string.wake_status_detail,
                        untilText,
                        nextWake.format(DateTimeFormatter.ofPattern("EEE d MMM")),
                        nextWake.zone.id,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { onWakeAlarm(it, state.preferences.wakeAlarmSoundUri) },
            )
        }
    }
}

@Composable
private fun HomeEatingCard(state: CircadianoUiState, onOpen: () -> Unit) {
    val eating = state.windows.eating
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text("EATING WINDOW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "First meal ${eating.start.format(clockFormat)}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 2.dp),
            )
            Text(
                "Eating until ${eating.end.format(clockFormat)} · ${state.windows.eatingHours} h",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val outline = MaterialTheme.colorScheme.outline
            val onSurface = MaterialTheme.colorScheme.onSurface
            Canvas(Modifier.fillMaxWidth().height(18.dp).padding(top = 8.dp)) {
                val y = size.height / 2
                drawLine(outline.copy(alpha = 0.28f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round)
                drawWindowSegment(eating, RhythmEating.copy(alpha = 0.9f), y)
                val marker = minuteFraction(state.now)
                drawLine(onSurface, Offset(size.width * marker, 0f), Offset(size.width * marker, size.height), 1.dp.toPx())
            }
        }
    }
}

@Composable
private fun SettingsHomeCard(onOpen: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Settings", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 10.dp).weight(1f))
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HomeFastingCard(
    state: CircadianoUiState,
    onOpenFasting: () -> Unit,
    onFastingStarted: (Instant?) -> Unit,
) {
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.preferences.fastingStartedAt) {
        while (true) {
            tick = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000)
        }
    }
    val started = state.preferences.fastingStartedAt
    val target = Duration.ofHours(state.preferences.fastingHours.toLong())
    val elapsed = started?.let { Duration.between(it, Instant.ofEpochMilli(tick)).coerceAtLeast(Duration.ZERO) }
    val remaining = elapsed?.let { (target - it).coerceAtLeast(Duration.ZERO) }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(onClick = onOpenFasting)) {
                    Text("FASTING TIMER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${state.preferences.fastingHours}:${state.preferences.eatingHours}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (started == null) {
                    Button(onClick = { onFastingStarted(Instant.now()) }, modifier = Modifier.height(48.dp)) {
                        Text("Start")
                    }
                } else {
                    val done = remaining?.isZero == true
                    Text(
                        if (done) "Done" else formatHms(remaining ?: Duration.ZERO),
                        style = MaterialTheme.typography.titleMedium,
                        color = RhythmEating,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    OutlinedButton(onClick = { onFastingStarted(null) }, modifier = Modifier.height(48.dp)) {
                        Text("Stop")
                    }
                }
            }
            if (started != null && remaining != null && !remaining.isZero) {
                val finish = started.plus(target).atZone(state.now.zone)
                Text(
                    "Ends ${finish.format(clockFormat)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

private fun formatHms(value: Duration): String {
    val s = value.seconds.coerceAtLeast(0)
    return "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}

private fun minuteFraction(time: ZonedDateTime): Float = ((time.hour * 60 + time.minute) / 1440f).coerceIn(0f, 1f)
private fun windowStart(window: TimeWindow?) = window?.start?.format(clockFormat) ?: "—"
private fun windowEnd(window: TimeWindow?) = window?.end?.format(clockFormat)?.let { "until $it" } ?: "not today"
private fun oneDecimal(value: Double) = String.format(Locale.ROOT, "%.1f", value)
private fun locationStatus(state: CircadianoUiState) = when (state.location.source) {
    com.circadiano.core.model.LocationSource.TIMEZONE_ESTIMATE -> "Estimated region"
    com.circadiano.core.model.LocationSource.DEVICE_APPROXIMATE -> "Approximate location"
    com.circadiano.core.model.LocationSource.DEVICE_PRECISE -> "Precise location"
    com.circadiano.core.model.LocationSource.SAVED_PLACE -> "Saved place"
}

private fun weatherLine(state: CircadianoUiState): String {
    val weather = state.weather ?: return ""
    val current = weather.currentTemperatureC?.let(DisplayUnits::temperatureWhole) ?: "—"
    val range = if (weather.minimumTemperatureC != null && weather.maximumTemperatureC != null) {
        "${DisplayUnits.temperatureWhole(weather.minimumTemperatureC!!).removeSuffix("°")}–${DisplayUnits.temperatureWhole(weather.maximumTemperatureC!!)}"
    } else ""
    val condition = when (weather.weatherCode ?: -1) {
        0 -> "Clear"
        1, 2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        in 51..67 -> "Rain"
        in 71..77 -> "Snow"
        in 80..82 -> "Showers"
        in 95..99 -> "Thunderstorms"
        else -> "Forecast"
    }
    val timing = cloudTiming(state)
    return listOf(current, range, condition, timing).filter { it.isNotBlank() }.joinToString("  •  ")
}

@Composable
private fun AqiChip(aqi: Int, scale: String?, heroText: Color) {
    val color = aqiColor(aqi, scale)
    Row(
        Modifier
            .background(color.copy(alpha = 0.92f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).background(Color.White.copy(alpha = 0.9f), CircleShape))
        Spacer(Modifier.width(5.dp))
        Text("AQI $aqi", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}

private fun aqiColor(aqi: Int, scale: String?): Color {
    // European AQI 0–100+ bands; US AQI uses wider scale — treat US roughly by same thresholds when scale is US
    val value = if (scale?.contains("US", ignoreCase = true) == true) aqi / 2 else aqi
    return when {
        value <= 20 -> Color(0xFF2E7D32)
        value <= 40 -> Color(0xFF9E9D24)
        value <= 60 -> Color(0xFFF9A825)
        value <= 80 -> Color(0xFFEF6C00)
        value <= 100 -> Color(0xFFC62828)
        else -> Color(0xFF6A1B9A)
    }
}

private fun weatherHeaderLine(state: CircadianoUiState): String {
    val weather = state.weather ?: return if (state.weatherLoading) "Loading forecast…" else "Forecast unavailable"
    val current = weather.currentTemperatureC?.let(DisplayUnits::temperatureWhole) ?: "—"
    val range = if (weather.minimumTemperatureC != null && weather.maximumTemperatureC != null) {
        "${DisplayUnits.temperatureWhole(weather.minimumTemperatureC!!)}/${DisplayUnits.temperatureWhole(weather.maximumTemperatureC!!)}"
    } else ""
    val condition = when (weather.weatherCode ?: -1) {
        0 -> "Clear"
        1, 2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        in 51..82 -> "Rain"
        in 95..99 -> "Thunderstorms"
        else -> "Forecast"
    }
    val timing = cloudTiming(state)
    val freshness = "cached".takeIf { weather.isStale }.orEmpty()
    return listOf(current, condition, range, timing, freshness).filter { it.isNotBlank() }.joinToString(" · ")
}

private fun cloudTiming(state: CircadianoUiState): String {
    val values = state.weather?.hourlyCloudPercent.orEmpty().filter { it.at.toLocalDate() == state.now.toLocalDate() }
    if (values.isEmpty()) return ""
    val morning = values.filter { it.at.hour in 7..11 }.map { it.value }.average()
    val afternoon = values.filter { it.at.hour in 13..18 }.map { it.value }.average()
    if (morning.isNaN() || afternoon.isNaN()) return ""
    return when {
        afternoon > morning + 15 -> "brighter morning"
        morning > afternoon + 15 -> "brighter afternoon"
        else -> "similar through day"
    }
}
