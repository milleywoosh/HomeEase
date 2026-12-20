package com.example.homeease.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.homeease.databinding.ItemProviderCardBinding
import com.example.homeease.model.ProviderProfile
import com.example.homeease.util.DateTimeUtils
import com.example.homeease.util.StatusUiHelper

class ProviderAdapter(
    private var items: List<ProviderProfile>,
    private var startingPrices: Map<String, Double> = emptyMap(),
    private val onProviderClick: (ProviderProfile) -> Unit
) : RecyclerView.Adapter<ProviderAdapter.ProviderViewHolder>() {

    class ProviderViewHolder(val binding: ItemProviderCardBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProviderViewHolder {
        val binding = ItemProviderCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ProviderViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ProviderViewHolder, position: Int) {
        val provider = items[position]
        val startingPrice = startingPrices[provider.providerId] ?: 0.0

        with(holder.binding) {
            tvBusinessName.text = provider.businessName
            tvCategory.text = provider.category
            tvServiceArea.text = provider.serviceArea
            tvPriceFrom.text = if (startingPrice > 0) {
                "From ${DateTimeUtils.formatPeso(startingPrice)} / job"
            } else {
                "View services"
            }
            StatusUiHelper.applyCategoryIcon(ivCategoryIcon, provider.category)
            btnView.setOnClickListener { onProviderClick(provider) }
            root.setOnClickListener { onProviderClick(provider) }
        }
    }

    override fun getItemCount(): Int = items.size

    fun submitList(newItems: List<ProviderProfile>, prices: Map<String, Double> = startingPrices) {
        items = newItems
        startingPrices = prices
        notifyDataSetChanged()
    }
}
