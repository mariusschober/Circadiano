package com.circadiano.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Water
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.circadiano.app.R
import com.circadiano.app.ui.CircadianoUiState
import com.circadiano.app.ui.DisplayUnits
import java.time.Duration
import java.time.format.DateTimeFormatter

@Composable
fun CoastScreen(state: CircadianoUiState, onBack: () -> Unit, onRetry: () -> Unit) {
    Scaffold(topBar = {
        ScreenHeader(
            stringResource(R.string.coast_title),
            onBack,
            stringResource(R.string.coast_subtitle, state.location.displayName),
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            if (!state.coastAvailable) {
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.Water, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        val message = when {
                            state.marineLoading -> R.string.coast_loading
                            state.marine == null -> R.string.coast_unavailable
                            else -> R.string.coast_no_data
                        }
                        Text(stringResource(message), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 10.dp))
                        if (!state.marineLoading && state.marine == null) {
                            androidx.compose.material3.TextButton(onClick = onRetry) {
                                Text(stringResource(R.string.retry_forecast))
                            }
                        }
                        Text(stringResource(R.string.coast_availability_explanation), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                return@Column
            }
            val marine = state.marine ?: return@Column
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                CoastPanelBody(
                    marine = marine,
                    solar = state.solar,
                    now = state.now,
                    showHeader = true,
                    detailsLabel = null,
                    compactMetrics = true,
                )
            }
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.coast_tide_extrema), style = MaterialTheme.typography.titleMedium)
                    val today = marine.tideExtrema.filter { it.at.toLocalDate() == state.now.toLocalDate() }
                    if (today.isEmpty()) {
                        Text(stringResource(R.string.coast_no_extrema), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        today.forEach { ext ->
                            val label = stringResource(if (ext.kind.name == "HIGH") R.string.coast_high else R.string.coast_low)
                            DetailLine(
                                label,
                                stringResource(R.string.coast_extremum_value, ext.at.format(DateTimeFormatter.ofPattern("HH:mm")), ext.levelMeters),
                            )
                        }
                    }
                    marine.seaLevelMeters?.let {
                        Text(
                            stringResource(R.string.coast_sea_level_now, it),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
            Text(
                stringResource(
                    R.string.coast_freshness,
                    marine.modelDistanceKm,
                    Duration.between(marine.fetchedAt, java.time.Instant.now()).toMinutes().coerceAtLeast(0),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SourceLink("Open-Meteo · Marine model credits", "https://open-meteo.com/en/docs/marine-weather-api")
            Text(stringResource(R.string.coast_attribution), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MarineMetric(label: String, value: String, detail: String, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp), modifier = modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 4.dp))
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
