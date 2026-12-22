package io.github.stephenjoy98.pulse.ui

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** The lines behind a graph: nothing, half and [top], which is at least the highest value, with their [labels]. Plain Kotlin, unit-tested. */
data class Scale(val top: Double, val labels: List<String>) {
    companion object {
        private val STEPS = listOf(1.0, 2.0, 3.0, 4.0, 6.0, 8.0, 10.0)

        /** The first round number from [most] on. [whole]: its half must be a whole number too. */
        private fun round(most: Double, whole: Boolean = false): Double {
            if (most <= 0) return if (whole) 2.0 else 1.0
            var ten = 10.0.pow(floor(log10(most)))
            if (whole) ten = maxOf(ten, 1.0)
            while (true) {
                STEPS.firstOrNull { it * ten >= most * (1 - 1e-9) && (!whole || (it * ten / 2).let { h -> h == ceil(h) }) }?.let { return it * ten }
                ten *= 10
            }
        }

        private fun of(top: Double, unit: Double, name: String): Scale {
            fun label(v: Double) = (if (v == ceil(v)) number(v.toInt()) else String.format(Locale.getDefault(), "%.1f", v)) + name
            return Scale(top * unit, listOf("0", label(top / 2), label(top)))
        }

        fun metres(most: Double) = if (most > 1000) of(round(most / 1000), 1000.0, " km") else of(round(maxOf(most, 1.0)), 1.0, " m")

        /** [most] in ms. */
        fun time(most: Double): Scale {
            val minutes = most / 60_000
            return if (minutes > 60) of(round(minutes / 60), 3_600_000.0, " h") else of(listOf(10.0, 20.0, 40.0, 60.0).first { it >= minutes }, 60_000.0, " min")
        }

        fun count(most: Double) = of(round(most, whole = true), 1.0, "")
    }
}
