package dev.quinton.goa.core.game.ai

import dev.quinton.goa.core.domain.f32

/** The product is rounded here, the sum by the store: a `FloatArray` is a `Float32Array`. */
internal actual fun addScaled(sum: FloatArray, x: Float, weights: FloatArray, from: Int) {
    for (j in sum.indices) sum[j] = (sum[j] + f32(x.toDouble() * weights[from + j])).toFloat()
}
