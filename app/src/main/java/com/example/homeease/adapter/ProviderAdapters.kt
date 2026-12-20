package com.example.homeease.adapter

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.homeease.R
import com.example.homeease.databinding.ItemAvailabilityRowBinding
import com.example.homeease.databinding.ItemConfirmedJobCompactBinding
import com.example.homeease.databinding.ItemManageServiceBinding
import com.example.homeease.databinding.ItemProviderRequestBinding
import com.example.homeease.databinding.ItemScheduleEntryBinding
import com.example.homeease.model.Availability
import com.example.homeease.model.Booking
import com.example.homeease.model.ScheduleTimelineItem
import com.example.homeease.model.Service
import com.example.homeease.util.DateTimeUtils
import com.example.homeease.util.StatusUiHelper

class ProviderRequestAdapter(
    private var items: List<Booking>,
    private val onAccept: (Booking) -> Unit,
    private val onDecline: (Booking) -> Unit,
    private val onCardClick: (Booking) -> Unit
) : RecyclerView.Adapter<ProviderRequestAdapter.RequestViewHolder>() {

    class RequestViewHolder(val binding: ItemProviderRequestBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RequestViewHolder {
        return RequestViewHolder(
            ItemProviderRequestBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        )
    }

    override fun onBindViewHolder(holder: RequestViewHolder, position: Int) {
        val booking = items[position]
        val startMin = DateTimeUtils.parseTimeToMinutes(booking.startTime)
        val endMin = DateTimeUtils.parseTimeToMinutes(booking.endTime)
        val hours = ((endMin - startMin) / 60).coerceAtLeast(1)
        val hrLabel = if (hours == 1) "1 hr" else "$hours hrs"

        with(holder.binding) {
            tvCustomerName.text = booking.customerName
            tvServiceInfo.text = "${booking.serviceName} ($hrLabel) \u2022 ${DateTimeUtils.formatPeso(booking.price)}"
            tvDateTime.text = "${DateTimeUtils.formatDisplayDate(booking.bookingDate)}  |  ${DateTimeUtils.formatTimeRange(booking.startTime, booking.endTime)}"
            tvAddress.text = booking.address
            StatusUiHelper.styleStatusBadge(tvStatusBadge, booking.status)

            btnAccept.setOnClickListener { onAccept(booking) }
            btnDecline.setOnClickListener { onDecline(booking) }
            root.setOnClickListener { onCardClick(booking) }
        }
    }

    override fun getItemCount(): Int = items.size

    fun submitList(newItems: List<Booking>) {
        items = newItems
        notifyDataSetChanged()
    }
}

class ConfirmedJobAdapter(
    private var items: List<Booking>,
    private val onClick: (Booking) -> Unit
) : RecyclerView.Adapter<ConfirmedJobAdapter.JobViewHolder>() {

    class JobViewHolder(val binding: ItemConfirmedJobCompactBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): JobViewHolder {
        return JobViewHolder(
            ItemConfirmedJobCompactBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        )
    }

    override fun onBindViewHolder(holder: JobViewHolder, position: Int) {
        val booking = items[position]
        with(holder.binding) {
            tvJobTime.text = "${DateTimeUtils.formatShortDate(booking.bookingDate)}   ${DateTimeUtils.formatTimeRange(booking.startTime, booking.endTime)}"
            tvJobSubtitle.text = "${booking.customerName} - ${booking.serviceName}"
            StatusUiHelper.styleStatusBadge(tvStatusBadge, booking.status)
            root.setOnClickListener { onClick(booking) }
        }
    }

    override fun getItemCount(): Int = items.size

    fun submitList(newItems: List<Booking>) {
        items = newItems
        notifyDataSetChanged()
    }
}

class ScheduleTimelineAdapter(
    private var items: List<ScheduleTimelineItem>,
    private val onItemClick: (Booking) -> Unit
) : RecyclerView.Adapter<ScheduleTimelineAdapter.TimelineViewHolder>() {

    class TimelineViewHolder(val binding: ItemScheduleEntryBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TimelineViewHolder {
        return TimelineViewHolder(
            ItemScheduleEntryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        )
    }

    override fun onBindViewHolder(holder: TimelineViewHolder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context

        val (bgRes, titleColorRes) = when (item.type) {
            ScheduleTimelineItem.Type.CONFIRMED_BOOKING -> R.color.status_confirmed_bg to R.color.status_confirmed_text
            ScheduleTimelineItem.Type.PENDING_BOOKING -> R.color.status_pending_bg to R.color.status_pending_text
            ScheduleTimelineItem.Type.TRAVEL_BUFFER -> R.color.slot_buffer_bg to R.color.slot_buffer_text
            ScheduleTimelineItem.Type.INFO -> R.color.surface_muted to R.color.text_secondary
        }

        with(holder.binding) {
            tvTimelineTime.text = item.timeLabel
            tvBlockTitle.text = item.title
            tvBlockTitle.setTextColor(ContextCompat.getColor(context, titleColorRes))
            tvBlockSubtitle.text = item.subtitle
            containerBlock.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, bgRes))

            root.setOnClickListener {
                item.booking?.let { onItemClick(it) }
            }
        }
    }

    override fun getItemCount(): Int = items.size

    fun submitList(newItems: List<ScheduleTimelineItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}

class ManageServiceAdapter(
    private var items: List<Service>,
    private val onEditClick: (Service) -> Unit,
    private val onToggleActive: (Service, Boolean) -> Unit
) : RecyclerView.Adapter<ManageServiceAdapter.ManageServiceViewHolder>() {

    class ManageServiceViewHolder(val binding: ItemManageServiceBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ManageServiceViewHolder {
        return ManageServiceViewHolder(
            ItemManageServiceBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        )
    }

    override fun onBindViewHolder(holder: ManageServiceViewHolder, position: Int) {
        val service = items[position]
        val hrLabel = if (service.durationHours == 1) "1 hr" else "${service.durationHours} hrs"
        with(holder.binding) {
            tvServiceName.text = service.name
            tvServiceMeta.text = "${DateTimeUtils.formatPeso(service.price)} \u2022 $hrLabel"
            tvServiceDesc.text = service.description.ifBlank { "No description" }

            switchActive.setOnCheckedChangeListener(null)
            switchActive.isChecked = service.isActive
            root.alpha = if (service.isActive) 1f else 0.55f

            switchActive.setOnCheckedChangeListener { _, checked ->
                onToggleActive(service, checked)
            }
            root.setOnClickListener { onEditClick(service) }
        }
    }

    override fun getItemCount(): Int = items.size

    fun submitList(newItems: List<Service>) {
        items = newItems
        notifyDataSetChanged()
    }
}

class AvailabilityAdapter(
    private var items: List<Availability>,
    private val onEditClick: (Availability) -> Unit
) : RecyclerView.Adapter<AvailabilityAdapter.AvailabilityViewHolder>() {

    class AvailabilityViewHolder(val binding: ItemAvailabilityRowBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AvailabilityViewHolder {
        return AvailabilityViewHolder(
            ItemAvailabilityRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        )
    }

    override fun onBindViewHolder(holder: AvailabilityViewHolder, position: Int) {
        val availability = items[position]
        with(holder.binding) {
            tvDayName.text = DateTimeUtils.dayDisplayNames[availability.dayOfWeek] ?: availability.dayOfWeek
            tvDayHours.text = StatusUiHelper.formatWorkingHoursSummary(
                availability.startTime,
                availability.endTime,
                availability.isWorkingDay
            )
            btnEditDay.setOnClickListener { onEditClick(availability) }
            root.setOnClickListener { onEditClick(availability) }
        }
    }

    override fun getItemCount(): Int = items.size

    fun submitList(newItems: List<Availability>) {
        items = newItems
        notifyDataSetChanged()
    }
}
