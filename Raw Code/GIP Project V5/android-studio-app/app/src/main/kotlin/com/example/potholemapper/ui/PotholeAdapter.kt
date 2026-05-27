package com.example.potholemapper.ui

import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.potholemapper.data.PotholeRecord
import com.example.potholemapper.databinding.ItemPotholeBinding
import java.io.File

class PotholeAdapter(
    private val onSelect: (PotholeRecord) -> Unit,
    private val onDelete: (PotholeRecord) -> Unit
) : ListAdapter<PotholeRecord, PotholeAdapter.PotholeViewHolder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PotholeViewHolder {
        val binding = ItemPotholeBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return PotholeViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PotholeViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class PotholeViewHolder(
        private val binding: ItemPotholeBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(report: PotholeRecord) {
            binding.thumbnailImage.setImageURI(Uri.fromFile(File(report.imagePath)))
            binding.titleText.text = "Pothole ${report.id.take(8)}"
            binding.roadTypeText.text = "${report.roadType.uppercase()} | ${report.displayRoadLabel}"
            binding.priorityText.text = "${report.priorityLabel} priority | Severity ${report.severityScore} | ${report.syncStateLabel}"
            binding.coordinatesText.text = "${report.latitudeText}, ${report.longitudeText}"
            binding.timeText.text = report.capturedAt
            binding.notesText.text = buildString {
                append("Tags: ")
                append(
                    if (report.smartTags.isEmpty()) "none"
                    else report.smartTags.joinToString(", ")
                )
            }
            binding.root.setOnClickListener { onSelect(report) }
            binding.deleteButton.setOnClickListener { onDelete(report) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<PotholeRecord>() {
        override fun areItemsTheSame(oldItem: PotholeRecord, newItem: PotholeRecord): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: PotholeRecord, newItem: PotholeRecord): Boolean = oldItem == newItem
    }
}
