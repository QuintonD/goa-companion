package dev.quinton.goa.core.game.ai

/**
 * `sum[j] += x * weights[from + j]` for every `j`, in 32-bit float arithmetic with the same bits on every target:
 * each product and each sum rounded once ([dev.quinton.goa.core.domain.f32]). The learned evaluation's inner
 * loop, by platform: the JVM does it in `Float`, which its compiler turns into vector instructions (no order of
 * additions changes, since every `j` has its own sum); the browser rounds each step itself.
 */
internal expect fun addScaled(sum: FloatArray, x: Float, weights: FloatArray, from: Int)
