package dev.arrowflow.input

import dev.arrowflow.domain.Arrow

fun interface Picking {
    fun pick(xPixels: Float, yPixels: Float): Arrow?
}