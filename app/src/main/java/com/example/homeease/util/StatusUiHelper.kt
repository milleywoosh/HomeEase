package com.example.homeease.util

import android.content.Context
import android.content.res.ColorStateList
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.homeease.R
import com.example.homeease.model.BookingStatus

object StatusUiHelper {

    fun styleStatusBadge(badgeView: TextView, status: BookingStatus) {
        val context = badgeView.context
        val (bgRes, textRes) = when (status) {
            BookingStatus.PENDING -> R.color.status_pending_bg to R.color.status_pending_text
            BookingStatus.CONFIRMED -> R.color.status_confirmed_bg to R.color.status_confirmed_text
            BookingStatus.DECLINED -> R.color.status_declined_bg to R.color.status_declined_text
            BookingStatus.CANCELLED -> R.color.status_cancelled_bg to R.color.status_cancelled_text
            BookingStatus.EXPIRED -> R.color.status_expired_bg to R.color.status_expired_text
            BookingStatus.COMPLETED -> R.color.status_completed_bg to R.color.status_completed_text
        }
        badgeView.text = status.displayName
        badgeView.background = ContextCompat.getDrawable(context, R.drawable.bg_badge_pill)
        badgeView.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, bgRes))
        badgeView.setTextColor(ContextCompat.getColor(context, textRes))
    }

    fun applyCategoryIcon(imageView: ImageView, category: String) {
        val iconRes = when {
            category.contains("Clean", ignoreCase = true) -> R.drawable.ic_cleaning
            category.contains("Plumb", ignoreCase = true) -> R.drawable.ic_plumbing
            category.contains("Electr", ignoreCase = true) -> R.drawable.ic_electrical
            category.contains("Aircon", ignoreCase = true) || category.contains("HVAC", ignoreCase = true) -> R.drawable.ic_aircon
            else -> R.drawable.ic_services
        }
        imageView.setImageResource(iconRes)
    }

    fun formatWorkingHoursSummary(startTime: String, endTime: String, isWorking: Boolean): String {
        return if (!isWorking) {
            "Closed"
        } else {
            DateTimeUtils.formatTimeRange(startTime, endTime)
        }
    }
}
