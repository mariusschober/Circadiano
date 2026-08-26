package com.circadiano.app.ui

import java.util.Locale
import kotlin.math.roundToInt

object DisplayUnits {
    private val imperialCountries = setOf("US", "LR", "MM")
    val usesImperial: Boolean get() = Locale.getDefault().country.uppercase(Locale.ROOT) in imperialCountries

    fun temperatureWhole(celsius: Double): String = "${temperatureValue(celsius).roundToInt()}°"

    fun temperature(celsius: Double, decimals: Int = 1): String {
        val value = temperatureValue(celsius)
        return String.format(Locale.getDefault(), "%.${decimals}f°%s", value, if (usesImperial) "F" else "C")
    }

    fun waveHeight(meters: Double): String = if (usesImperial) {
        String.format(Locale.getDefault(), "%.1f ft", meters * 3.28084)
    } else {
        String.format(Locale.getDefault(), "%.1f m", meters)
    }

    val label: String get() = if (usesImperial) "Imperial • follows device region" else "Metric • follows device region"

    private fun temperatureValue(celsius: Double): Double = if (usesImperial) celsius * 9.0 / 5.0 + 32.0 else celsius
}
