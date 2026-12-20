package com.example.homeease.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.homeease.R
import com.example.homeease.databinding.ItemTimeSlotBinding
import com.example.homeease.model.TimeSlotOption

class TimeSlotAdapter(
    private var items: List<TimeSlotOption>,
    private var selectedStartTime: String? = null,
    private val onSlotClicked: (TimeSlotOption) -> Unit
) : RecyclerView.Adapter<TimeSlotAdapter.SlotViewHolder>() {

    inner class SlotViewHolder(val binding: ItemTimeSlotBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SlotViewHolder {
        val binding = ItemTimeSlotBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return SlotViewHolder(binding)
    }

    override fun onBindViewHolder(holder: SlotViewHolder, position: Int) {
        val slot = items[position]
        val context = holder.itemView.context
        val isSelected = slot.isSelectable && slot.startTime == selectedStartTime

        with(holder.binding.tvSlotTime) {
            text = slot.displayTime
            when {
                isSelected -> {
                    setBackgroundResource(R.drawable.bg_slot_selected)
                    setTextColor(ContextCompat.getColor(context, R.color.slot_selected_text))
                    isEnabled = true
                }
                slot.isSelectable -> {
                    setBackgroundResource(R.drawable.bg_slot_available)
                    setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                    isEnabled = true
                }
                else -> {
                    setBackgroundResource(R.drawable.bg_slot_unavailable)
                    setTextColor(ContextCompat.getColor(context, R.color.slot_unavailable_text))
                    isEnabled = true // keep clickable to explain why unavailable via callback/toast
                }
            }

            setOnClickListener {
                if (slot.isSelectable) {
                    selectedStartTime = slot.startTime
                    notifyDataSetChanged()
                }
                onSlotClicked(slot)
            }
        }
    }

    override fun getItemCount(): Int = items.size

    fun submitList(newItems: List<TimeSlotOption>, selectedStart: String?) {
        items = newItems
        selectedStartTime = selectedStart
        notifyDataSetChanged()
    }
}
