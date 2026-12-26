package dev.quinton.goa.core.game.ai

internal actual fun addScaled(sum: FloatArray, x: Float, weights: FloatArray, from: Int) {
    for (j in sum.indices) sum[j] += x * weights[from + j]
}
