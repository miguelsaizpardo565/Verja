package com.saizpardo.portero

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class CallVideosAdapter(
    private val onItemClick: (CallVideoItem) -> Unit,
    private val onDeleteClick: (CallVideoItem) -> Unit
) : RecyclerView.Adapter<CallVideosAdapter.ViewHolder>() {

    private val items = mutableListOf<CallVideoItem>()

    fun submitList(newItems: List<CallVideoItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_call_video, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvTitle.text = item.displayLabel
        holder.tvSubtitle.text = item.name
        holder.itemView.setOnClickListener { onItemClick(item) }
        holder.btnDelete.setOnClickListener { onDeleteClick(item) }
    }

    override fun getItemCount(): Int = items.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvTitle: TextView = view.findViewById(R.id.tvCallTitle)
        val tvSubtitle: TextView = view.findViewById(R.id.tvCallFilename)
        val btnDelete: ImageButton = view.findViewById(R.id.btnDeleteCall)
    }
}