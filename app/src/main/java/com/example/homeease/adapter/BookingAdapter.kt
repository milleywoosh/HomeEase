package com.example.homeease.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.homeease.databinding.ItemBookingCardBinding
import com.example.homeease.model.Booking
import com.example.homeease.util.DateTimeUtils
import com.example.homeease.util.StatusUiHelper

class BookingAdapter(
    private var items: List<Booking>,
    private val showCustomerName: Boolean = false,
    private val onBookingClick: (Booking) -> Unit
) : RecyclerView.Adapter<BookingAdapter.BookingViewHolder>() {

    inner class BookingViewHolder(val binding: ItemBookingCardBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BookingViewHolder {
        val binding = ItemBookingCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return BookingViewHolder(binding)
    }

    override fun onBindViewHolder(holder: BookingViewHolder, position: Int) {
        val booking = items[position]
        with(holder.binding) {
            tvCounterparty.text = if (showCustomerName) booking.customerName else booking.providerName
            tvServiceName.text = "${booking.serviceName} \u2022 ${DateTimeUtils.formatPeso(booking.price)}"
            tvSchedule.text = "${DateTimeUtils.formatDisplayDate(booking.bookingDate)}  |  ${DateTimeUtils.formatTimeRange(booking.startTime, booking.endTime)}"
            tvAddress.text = booking.address
            StatusUiHelper.styleStatusBadge(tvStatusBadge, booking.status)
            root.setOnClickListener { onBookingClick(booking) }
        }
    }

    override fun getItemCount(): Int = items.size

    fun submitList(newItems: List<Booking>) {
        items = newItems
        notifyDataSetChanged()
    }
}
