package com.example.lockin.data

import java.util.Locale

object AccentColor {
    const val DEFAULT = "#6750A4"

    fun normalize(value: String): String? {
        val digits = value.trim().removePrefix("#")
        if (digits.length != 6 || digits.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
        return "#${digits.uppercase(Locale.ROOT)}"
    }

    fun argb(hex: String): Int = (0xFF000000L or requireNotNull(normalize(hex)).drop(1).toLong(16)).toInt()

    fun hex(argb: Int): String = String.format(Locale.ROOT, "#%06X", argb and 0xFFFFFF)
}
