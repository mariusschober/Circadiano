package com.circadiano.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.circadiano.app.data.PlaceResult
import com.circadiano.app.ui.CircadianoUiState

@Composable
fun LocationScreen(
    state: CircadianoUiState,
    onBack: () -> Unit,
    onApproximate: () -> Unit,
    onSearch: (String) -> Unit,
    onChoose: (PlaceResult) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    Scaffold(topBar = { ScreenHeader("Location", onBack, "Approximate access is enough") }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Current solar anchor", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(state.location.displayName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 5.dp))
                    Text(
                        "${state.location.latitude.formatCoordinate()}, ${state.location.longitude.formatCoordinate()} • ${state.location.timeZoneId}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onApproximate, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        Icon(Icons.Outlined.LocationOn, contentDescription = null)
                        Text("Use approximate device location", modifier = Modifier.padding(start = 7.dp))
                    }
                }
            }

            Text("Or search for a place", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("City or region") },
                singleLine = true,
                trailingIcon = {
                    if (state.placeSearchLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Outlined.Search, contentDescription = "Search")
                },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSearch(query) }),
            )
            Button(onClick = { onSearch(query) }, enabled = query.isNotBlank() && !state.placeSearchLoading, modifier = Modifier.fillMaxWidth()) {
                Text("Search")
            }
            state.placeSearchError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            state.placeResults.forEach { place ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(15.dp),
                    modifier = Modifier.fillMaxWidth().clickable { onChoose(place) },
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.padding(start = 10.dp)) {
                            Text(place.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(place.timeZoneId, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Text(
                "Without permission or network, Circadiano keeps using the estimated region and still calculates the complete solar day offline.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun Double.formatCoordinate() = String.format(java.util.Locale.US, "%.2f", this)

