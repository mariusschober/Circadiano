package com.circadiano.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import com.circadiano.app.ui.CircadianoUiState
import com.circadiano.app.ui.DisplayUnits
import java.time.Duration
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CoastScreen(state: CircadianoUiState, onBack: () -> Unit) {
    Scaffold(topBar = { ScreenHeader("Coast", onBack, "Marine model near ${state.location.displayName}") }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            if (!state.coastAvailable) {
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.Water, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(if (state.marineLoading) "Loading nearby marine model…" else "No nearby marine data", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 10.dp))
                        Text("Coast appears when a marine model point within 30 km returns sea temperature, waves, or tide.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    Text("Tide extrema today", style = MaterialTheme.typography.titleMedium)
                    if (marine.tideExtrema.isEmpty()) {
                        Text("No clear high/low in the forecast series.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        marine.tideExtrema.forEach { ext ->
                            val label = if (ext.kind.name == "HIGH") "High" else "Low"
                            DetailLine(
                                label,
                                "${ext.at.format(DateTimeFormatter.ofPattern("HH:mm"))} • ${String.format(Locale.getDefault(), "%.2f m", ext.levelMeters)}",
                            )
                        }
                    }
                    marine.seaLevelMeters?.let {
                        Text(
                            String.format(Locale.getDefault(), "Modeled sea level now %.2f m", it),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
            Text("Model grid ${String.format(Locale.getDefault(), "%.1f", marine.modelDistanceKm)} km away • refreshed ${Duration.between(marine.fetchedAt, java.time.Instant.now()).toMinutes().coerceAtLeast(0)} min ago", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Model estimate—not for navigation. Marine data: Open-Meteo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
