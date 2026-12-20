package com.circadiano.app.data

enum class ForecastProvider(val label: String, val explanation: String) {
    OPEN_METEO("Open-Meteo", "Weather, UV, air quality and optional Coast. Widgets can refresh online every three hours."),
    MET_NORWAY("MET Norway", "Weather and UV where available. Only connects while the app is open. Widgets use saved forecasts."),
    OFFLINE("Offline", "Solar times, rhythms, alarms and city search stay available. No forecast or place requests.");

    val allowsMarine get() = this == OPEN_METEO
    val allowsBackgroundNetwork get() = this == OPEN_METEO

    companion object {
        fun restore(value: String?) = if (value == null) OPEN_METEO else entries.find { it.name == value } ?: OFFLINE
    }
}
