package com.intentlauncher.app.ui

import java.time.LocalDate
import kotlin.math.roundToInt

internal fun batteryPercent(level: Int, scale: Int): Int? =
    if (scale > 0 && level in 0..scale) (100.0 * level / scale).roundToInt() else null

/** Today counts as remaining until local midnight. Only completed days are lit. */
internal data class YearProgress(val date: LocalDate) {
    val days = date.lengthOfYear()
    val elapsed = date.dayOfYear - 1
    val remaining = days - elapsed
}
