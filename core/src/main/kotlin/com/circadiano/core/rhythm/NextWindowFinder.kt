package com.circadiano.core.rhythm

import com.circadiano.core.model.CircadianWindows
import com.circadiano.core.model.NextWindowEvent
import com.circadiano.core.model.SpectralWindows
import com.circadiano.core.model.TimeWindow
import java.time.ZonedDateTime

object NextWindowFinder {
    /**
     * Prefer the next window that is about to **open**.
     * If every relevant window has already started, show the soonest **close**.
     */
    fun next(now: ZonedDateTime, windows: CircadianWindows, spectral: SpectralWindows): NextWindowEvent? {
        val opens = mutableListOf<NextWindowEvent>()
        val closes = mutableListOf<NextWindowEvent>()
        fun consider(window: TimeWindow?) {
            if (window == null) return
            if (now.isBefore(window.start)) {
                opens += NextWindowEvent(window.label, "opens", window.start)
            } else if (now.isBefore(window.end)) {
                closes += NextWindowEvent(window.label, "closes", window.end)
            }
        }
        consider(windows.eating)
        consider(windows.focusMorning)
        consider(windows.focusAfternoon)
        consider(windows.workoutMorning)
        consider(windows.workoutAfternoon)
        consider(windows.windDown)
        consider(windows.sleep)
        consider(spectral.dEffective?.copy(label = "Vit D"))
        consider(spectral.uva?.copy(label = "UVA"))
        consider(spectral.uvb?.copy(label = "UVB"))
        return opens.filter { it.at.isAfter(now) }.minByOrNull { it.at }
            ?: closes.filter { it.at.isAfter(now) }.minByOrNull { it.at }
    }
}
