package com.circadiano.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.circadiano.app.data.ForecastProvider

@Composable
internal fun SourceLink(title: String, url: String) {
    val handler = LocalUriHandler.current
    val context = androidx.compose.ui.platform.LocalContext.current
    TextButton(onClick = {
        runCatching { handler.openUri(url) }.onFailure {
            android.widget.Toast.makeText(context, url, android.widget.Toast.LENGTH_LONG).show()
        }
    }) { Text(title) }
}

@Composable
internal fun ForecastSettings(selected: ForecastProvider, onSelect: (ForecastProvider) -> Unit) {
    SectionLabel("FORECAST SOURCE")
    Surface(shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(8.dp)) {
            Column(Modifier.selectableGroup()) {
                ForecastProvider.entries.forEach { provider ->
                    val chosen = selected == provider
                    Surface(
                        color = if (chosen) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().selectable(
                                selected = chosen, role = Role.RadioButton, onClick = { onSelect(provider) },
                            ).padding(12.dp),
                        ) {
                            RadioButton(selected = chosen, onClick = null)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(provider.label, style = MaterialTheme.typography.titleMedium)
                                Text(provider.explanation, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            Text(
                when (selected) {
                    ForecastProvider.OFFLINE -> "Your city list and day plan work without a connection."
                    ForecastProvider.MET_NORWAY -> "MET Norway receives your IP address and rounded coordinates. UV assumes clear skies. Air quality and Coast require Open-Meteo."
                    ForecastProvider.OPEN_METEO -> "Open-Meteo receives your IP address and rounded coordinates. City search stays on your device unless you choose Online."
                },
                modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall,
            )
            if (selected == ForecastProvider.OPEN_METEO) SourceLink("Open-Meteo terms and privacy", "https://open-meteo.com/en/terms")
            if (selected == ForecastProvider.MET_NORWAY) SourceLink("MET Norway terms and privacy", "https://api.met.no/doc/TermsOfService")
        }
    }
}
