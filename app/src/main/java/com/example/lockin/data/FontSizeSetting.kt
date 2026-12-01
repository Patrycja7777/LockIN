package com.example.lockin.data

object FontSizeSetting {
    const val MIN_STEP = -2
    const val MAX_STEP = 3
    const val DEFAULT_STEP = 0

    fun normalize(step: Int): Int = step.coerceIn(MIN_STEP, MAX_STEP)

    fun label(step: Int): String = when (normalize(step)) {
        -2 -> "Najmniejszy"
        -1 -> "Mały"
        0 -> "Standardowy"
        1 -> "Większy"
        2 -> "Duży"
        else -> "Największy"
    }

    fun offset(step: Int): Float {
        val normalized = normalize(step)
        return if (normalized > 0) normalized * 2f else normalized.toFloat()
    }

    // Every font gets the same offset; the first larger setting turns 14/12 into 16/14.
    fun size(baseSp: Float, step: Int): Float = baseSp + offset(step)

    fun lineHeight(baseFontSp: Float, baseLineHeightSp: Float, step: Int): Float =
        baseLineHeightSp * size(baseFontSp, step) / baseFontSp
}
