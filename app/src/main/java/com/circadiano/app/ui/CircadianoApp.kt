package com.circadiano.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.circadiano.app.ui.screens.CoastScreen
import com.circadiano.app.ui.screens.DayDetailsScreen
import com.circadiano.app.ui.screens.FastingScreen
import com.circadiano.app.ui.screens.LocationScreen
import com.circadiano.app.ui.screens.RemindersScreen
import com.circadiano.app.ui.screens.SettingsScreen
import com.circadiano.app.ui.screens.TodayScreen
import com.circadiano.app.ui.theme.CircadianoTheme

object Routes {
    const val Today = "today"
    const val Settings = "settings"
    const val Fasting = "fasting"
    const val Day = "day"
    const val Reminders = "reminders"
    const val Coast = "coast"
    const val Location = "location"
}

@Composable
fun CircadianoApp(
    viewModel: AppViewModel,
    requestApproximateLocation: () -> Unit,
    cancelLocationRequest: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val todayScroll = androidx.compose.foundation.lazy.rememberLazyListState()
    val settingsScroll = androidx.compose.foundation.rememberScrollState()
    var route by rememberSaveable { mutableStateOf(Routes.Today) }
    var backStack by rememberSaveable { mutableStateOf(listOf(Routes.Today)) }
    var sectionRequest by rememberSaveable { mutableStateOf<String?>(null) }
    var forceSignalSheet by rememberSaveable { mutableStateOf(false) }

    fun navigate(destination: String) {
        if (destination != route) {
            backStack = backStack + destination
            route = destination
        }
    }

    fun goBack() {
        if (backStack.size > 1) {
            backStack = backStack.dropLast(1)
            route = backStack.last()
        } else {
            route = Routes.Today
        }
    }

    LaunchedEffect(route, state.preferencesLoaded, state.location, state.preferences.forecastProvider) {
        if (route == Routes.Coast && state.preferencesLoaded) viewModel.refreshMarine()
    }

    LaunchedEffect(state.openRouteRequest, state.preferencesLoaded) {
        val requested = state.openRouteRequest ?: return@LaunchedEffect
        when (requested) {
            "coast" -> {
                if (!state.preferencesLoaded) return@LaunchedEffect
                if (!state.preferences.forecastProvider.allowsMarine) settingsScroll.scrollTo(0)
                navigate(if (state.preferences.forecastProvider.allowsMarine) Routes.Coast else Routes.Settings)
            }
            "uv", "rhythm" -> {
                if (!state.preferencesLoaded) return@LaunchedEffect
                backStack = listOf(Routes.Today)
                route = Routes.Today
                sectionRequest = requested
            }
            "settings" -> {
                settingsScroll.scrollTo(0)
                navigate(Routes.Settings)
            }
            "day" -> navigate(Routes.Day)
            "fasting" -> navigate(Routes.Fasting)
            else -> {
                backStack = listOf(Routes.Today)
                route = Routes.Today
                todayScroll.scrollToItem(0)
            }
        }
        viewModel.clearRouteRequest()
    }

    LaunchedEffect(state.openSignalSheetRequest) {
        if (state.openSignalSheetRequest) {
            backStack = listOf(Routes.Today)
            route = Routes.Today
            forceSignalSheet = true
            viewModel.clearSignalSheetRequest()
        }
    }

    BackHandler(enabled = route != Routes.Today, onBack = ::goBack)
    CircadianoTheme(state.preferences.theme) {
        AnimatedContent(
            targetState = route,
            transitionSpec = {
                (fadeIn() + slideInHorizontally { it / 6 }) togetherWith
                    (fadeOut() + slideOutHorizontally { -it / 6 })
            },
            label = "route",
        ) { currentRoute ->
            when (currentRoute) {
            Routes.Today -> TodayScreen(
                scroll = todayScroll,
                sectionRequest = sectionRequest,
                onSectionShown = { sectionRequest = null },
                state = state,
                onDayDetails = { navigate(Routes.Day) },
                onFasting = { navigate(Routes.Fasting) },
                onCoast = { navigate(Routes.Coast) },
                onRefresh = { viewModel.refreshForecast() },
                onLocation = { navigate(Routes.Location) },
                onLogSignal = viewModel::logSignal,
                onMorningComplete = viewModel::completeMorningCheckIn,
                onMorningSkip = viewModel::skipMorningCheckIn,
                onOfferMorningCheckIn = viewModel::offerMorningCheckInIfNeeded,
                forceOpenSignalSheet = forceSignalSheet,
                onSignalSheetForcedConsumed = { forceSignalSheet = false },
                onFastingStarted = viewModel::setFastingStarted,
                onWakeAlarm = viewModel::setWakeAlarm,
                onOpenSettings = { navigate(Routes.Settings) },
            )

            Routes.Settings -> SettingsScreen(
                scroll = settingsScroll,
                state = state,
                canShowInternalProtocol = com.circadiano.app.BuildConfig.ALLOW_UNREVIEWED_PROTOCOL,
                onBack = ::goBack,
                onTheme = viewModel::setTheme,
                onProvider = viewModel::setProvider,
                onLocation = { navigate(Routes.Location) },
                onFasting = { navigate(Routes.Fasting) },
                onReminders = { navigate(Routes.Reminders) },
                onRecommendations = viewModel::setRecommendationsEnabled,
                onProtocol = viewModel::setProtocolEnabled,
                onSleepSchedule = viewModel::setSleepSchedule,
                onWakeAlarm = viewModel::setWakeAlarm,
                onAlarmSnoozeMinutes = viewModel::setAlarmSnoozeMinutes,
                onTestAlarm = viewModel::testAlarm,
                onAlarmCapabilitiesChanged = viewModel::reconcileAlarms,
                onApplyRecommendedSleep = viewModel::applyRecommendedSleepSchedule,
                onDelete = {
                    cancelLocationRequest()
                    viewModel.deletePersonalData()
                },
            )

            Routes.Fasting -> FastingScreen(
                state = state,
                onBack = ::goBack,
                onProtocol = viewModel::setFastingProtocol,
                onFastingStarted = viewModel::setFastingStarted,
                onFirstMealOffset = viewModel::setFirstMealOffsetMinutesAfterSunrise,
            )

            Routes.Day -> DayDetailsScreen(
                state = state,
                onBack = ::goBack,
                onFastingStarted = viewModel::setFastingStarted,
            )
            Routes.Reminders -> RemindersScreen(
                state = state,
                onBack = ::goBack,
                onSave = viewModel::saveReminder,
                onDelete = viewModel::deleteReminder,
                onCapabilitiesChanged = viewModel::reconcileAlarms,
            )

            Routes.Coast -> CoastScreen(state, ::goBack) { viewModel.refreshMarine(force = true) }
            Routes.Location -> LocationScreen(
                state = state,
                onBack = ::goBack,
                onApproximate = requestApproximateLocation,
                onSearch = viewModel::searchPlaces,
                onChoose = {
                    cancelLocationRequest()
                    viewModel.choosePlace(it)
                    goBack()
                },
            )

            else -> route = Routes.Today
            }
        }
    }
}
