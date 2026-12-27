package com.shieldlauncher.tv.data

import java.util.Calendar

object LithuanianTimeHelper {

    private val weekdays = arrayOf(
        "Sekmadienis",
        "Pirmadienis",
        "Antradienis",
        "Trečiadienis",
        "Ketvirtadienis",
        "Penktadienis",
        "Šeštadienis",
    )

    private val monthsGenitive = arrayOf(
        "sausio",
        "vasario",
        "kovo",
        "balandžio",
        "gegužės",
        "birželio",
        "liepos",
        "rugpjūčio",
        "rugsėjo",
        "spalio",
        "lapkričio",
        "gruodžio",
    )

    fun greetingForHour(hourOfDay: Int): String = when (hourOfDay) {
        in 5..11 -> "Labas rytas"
        in 12..17 -> "Laba diena"
        in 18..22 -> "Labas vakaras"
        else -> "Labanakt"
    }

    fun formatDate(calendar: Calendar): String {
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK) // 1 = Sunday .. 7 = Saturday
        val month = calendar.get(Calendar.MONTH) // 0 = Jan .. 11 = Dec
        val dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH)

        val weekdayName = weekdays.getOrElse(dayOfWeek - 1) { "" }
        val monthName = monthsGenitive.getOrElse(month) { "" }
        return "$weekdayName, $monthName $dayOfMonth d."
    }

    fun formatClock(calendar: Calendar): String {
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        return "%02d:%02d".format(hour, minute)
    }
}
