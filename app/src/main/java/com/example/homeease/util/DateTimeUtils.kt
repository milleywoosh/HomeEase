package com.example.homeease.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DateTimeUtils {

    private val isoDateFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private val utcIsoDateFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

    private val displayDateFormat: SimpleDateFormat
        get() = SimpleDateFormat("EEE, MMM d, yyyy", Locale.US)

    private val shortDateFormat: SimpleDateFormat
        get() = SimpleDateFormat("MMM d", Locale.US)

    private val dayOfWeekKeys = mapOf(
        Calendar.MONDAY to "MON",
        Calendar.TUESDAY to "TUE",
        Calendar.WEDNESDAY to "WED",
        Calendar.THURSDAY to "THU",
        Calendar.FRIDAY to "FRI",
        Calendar.SATURDAY to "SAT",
        Calendar.SUNDAY to "SUN"
    )

    val orderedDays = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")

    val dayDisplayNames = mapOf(
        "MON" to "Monday",
        "TUE" to "Tuesday",
        "WED" to "Wednesday",
        "THU" to "Thursday",
        "FRI" to "Friday",
        "SAT" to "Saturday",
        "SUN" to "Sunday"
    )

    fun todayIso(): String = isoDateFormat.format(Date())

    fun dateOffsetFromToday(days: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, days)
        return isoDateFormat.format(cal.time)
    }

    /**
     * Converts MaterialDatePicker UTC milliseconds to "yyyy-MM-dd" safely across timezones.
     */
    fun pickerMillisToIsoDate(utcMillis: Long): String {
        return utcIsoDateFormat.format(Date(utcMillis))
    }

    /**
     * Converts "yyyy-MM-dd" to UTC midnight milliseconds expected by MaterialDatePicker.
     */
    fun isoDateToPickerMillis(isoDate: String): Long {
        return try {
            utcIsoDateFormat.parse(isoDate)?.time ?: System.currentTimeMillis()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    fun millisToIsoDate(millis: Long): String = pickerMillisToIsoDate(millis)

    fun isoDateToMillis(isoDate: String): Long = isoDateToPickerMillis(isoDate)

    fun formatDisplayDate(isoDate: String): String {
        return try {
            val parsed = isoDateFormat.parse(isoDate) ?: return isoDate
            displayDateFormat.format(parsed)
        } catch (_: Exception) {
            isoDate
        }
    }

    fun formatShortDate(isoDate: String): String {
        return try {
            val parsed = isoDateFormat.parse(isoDate) ?: return isoDate
            shortDateFormat.format(parsed)
        } catch (_: Exception) {
            isoDate
        }
    }

    fun dayOfWeekKey(isoDate: String): String {
        return try {
            val cal = Calendar.getInstance()
            cal.time = isoDateFormat.parse(isoDate) ?: return "MON"
            dayOfWeekKeys[cal.get(Calendar.DAY_OF_WEEK)] ?: "MON"
        } catch (_: Exception) {
            "MON"
        }
    }

    fun parseTimeToMinutes(time24: String): Int {
        val parts = time24.trim().split(":")
        if (parts.size != 2) return 0
        val hour = parts[0].toIntOrNull() ?: 0
        val minute = parts[1].toIntOrNull() ?: 0
        return hour * 60 + minute
    }

    fun formatMinutesToTime24(minutes: Int): String {
        val clamped = minutes.coerceIn(0, 23 * 60 + 59)
        val h = clamped / 60
        val m = clamped % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun formatMinutesToDisplay(minutes: Int): String {
        val h24 = (minutes / 60) % 24
        val m = minutes % 60
        val amPm = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%d:%02d %s", h12, m, amPm)
    }

    fun formatTime24ToDisplay(time24: String): String {
        return formatMinutesToDisplay(parseTimeToMinutes(time24))
    }

    fun formatTimeRange(startTime24: String, endTime24: String): String {
        return "${formatTime24ToDisplay(startTime24)} - ${formatTime24ToDisplay(endTime24)}"
    }

    fun dateTimeToEpochMillis(isoDate: String, time24: String): Long {
        val parsed = try {
            isoDateFormat.parse(isoDate)
        } catch (_: Exception) {
            null
        } ?: return 0L
        val cal = Calendar.getInstance()
        cal.time = parsed
        val mins = parseTimeToMinutes(time24)
        cal.set(Calendar.HOUR_OF_DAY, mins / 60)
        cal.set(Calendar.MINUTE, mins % 60)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun daysFromToday(isoDate: String): Int {
        val todayCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val targetCal = Calendar.getInstance().apply {
            timeInMillis = isoDateFormat.parse(isoDate)?.time ?: System.currentTimeMillis()
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMillis = targetCal.timeInMillis - todayCal.timeInMillis
        return (diffMillis / (24L * 60L * 60L * 1000L)).toInt()
    }

    fun formatPeso(amount: Double): String {
        val formatter = NumberFormat.getNumberInstance(Locale.US)
        formatter.maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        return "\u20B1${formatter.format(amount)}"
    }
}
