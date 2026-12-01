package com.example.lockin.data

data class ReminderSettings(
    val enabled: Boolean = false,
    val dayBefore: Boolean = true,
    val weekBefore: Boolean = false,
    val customEnabled: Boolean = false,
    val customDays: Int = 14,
) {
    fun selectedDays(): List<Int> = buildSet {
        if (dayBefore) add(1)
        if (weekBefore) add(7)
        if (customEnabled && customDays > 0) add(customDays)
    }.sorted()

    fun isValid(): Boolean = !enabled ||
        (selectedDays().isNotEmpty() && (!customEnabled || customDays > 0))
}
