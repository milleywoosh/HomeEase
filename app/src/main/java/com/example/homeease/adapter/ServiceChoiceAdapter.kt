package com.example.homeease.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.homeease.R
import com.example.homeease.databinding.ItemServiceChoiceBinding
import com.example.homeease.model.Service
import com.example.homeease.util.DateTimeUtils

class ServiceChoiceAdapter(
    private val items: List<Service>,
    private var selectedServiceId: String?,
    private val onServiceSelected: (Service) -> Unit
) : RecyclerView.Adapter<ServiceChoiceAdapter.ServiceViewHolder>() {

    inner class ServiceViewHolder(val binding: ItemServiceChoiceBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ServiceViewHolder {
        val binding = ItemServiceChoiceBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ServiceViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ServiceViewHolder, position: Int) {
        val service = items[position]
        val isSelected = service.serviceId == selectedServiceId
        val context = holder.itemView.context

        with(holder.binding) {
            val hrLabel = if (service.durationHours == 1) "1 hr" else "${service.durationHours} hrs"
            tvServiceTitle.text = "${service.name} ($hrLabel)"
            tvServiceDesc.text = service.description
            tvServicePrice.text = DateTimeUtils.formatPeso(service.price)
            rbService.isChecked = isSelected

            cardService.strokeColor = ContextCompat.getColor(
                context,
                if (isSelected) R.color.text_primary else R.color.divider
            )
            cardService.strokeWidth = if (isSelected) 4 else 2
            cardService.setCardBackgroundColor(
                ContextCompat.getColor(
                    context,
                    if (isSelected) R.color.primary_light else R.color.surface
                )
            )

            cardService.setOnClickListener {
                selectedServiceId = service.serviceId
                notifyDataSetChanged()
                onServiceSelected(service)
            }
        }
    }

    override fun getItemCount(): Int = items.size
}
