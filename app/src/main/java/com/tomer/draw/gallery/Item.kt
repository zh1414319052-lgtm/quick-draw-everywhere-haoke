package com.tomer.draw.gallery

import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.squareup.picasso.Picasso
import com.tomer.draw.R
import com.tomer.draw.utils.UiFeedback
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class Item(
    val uri: Uri,
    val name: String,
    val modified: Long,
    val legacyFile: File? = null,
    val mimeType: String = "image/jpeg"
) {
    val isPng: Boolean get() = mimeType.equals("image/png", true) || name.endsWith(".png", true)
}

sealed class GalleryEntry {
    data class DateHeader(val label: String) : GalleryEntry()
    data class DrawingItem(val item: Item) : GalleryEntry()
}

class GalleryAdapter(
    private val entries: List<GalleryEntry>,
    private val isSelectionMode: () -> Boolean,
    private val isSelected: (Item) -> Boolean,
    private val onClick: (Item) -> Unit,
    private val onLongClick: (Item) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

    companion object {
        const val TYPE_HEADER = 0
        const val TYPE_ITEM = 1

        fun groupByDate(
            items: List<Item>,
            todayLabel: String,
            yesterdayLabel: String
        ): List<GalleryEntry> {
            val result = mutableListOf<GalleryEntry>()
            val cal = Calendar.getInstance()
            val todayYear = cal.get(Calendar.YEAR)
            val todayDay = cal.get(Calendar.DAY_OF_YEAR)
            val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            var lastHeader: String? = null

            for (item in items) {
                val c = Calendar.getInstance().apply { timeInMillis = item.modified }
                val y = c.get(Calendar.YEAR)
                val d = c.get(Calendar.DAY_OF_YEAR)
                val header = when {
                    y == todayYear && d == todayDay -> todayLabel
                    y == todayYear && d == todayDay - 1 -> yesterdayLabel
                    else -> dateFmt.format(Date(item.modified))
                }
                if (header != lastHeader) {
                    result.add(GalleryEntry.DateHeader(header))
                    lastHeader = header
                }
                result.add(GalleryEntry.DrawingItem(item))
            }
            return result
        }
    }

    class HeaderHolder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.date_header_title)
    }

    class ItemHolder(view: View) : RecyclerView.ViewHolder(view) {
        val image: ImageView = view.findViewById(R.id.image)
        val formatBadge: TextView = view.findViewById(R.id.format_badge)
        val selectionOverlay: View = view.findViewById(R.id.selection_overlay)
        val checkIcon: ImageView = view.findViewById(R.id.selection_check)
        val itemLabel: TextView = view.findViewById(R.id.item_label)
        val itemTime: TextView = view.findViewById(R.id.item_time)
    }

    override fun getItemViewType(position: Int): Int = when (entries[position]) {
        is GalleryEntry.DateHeader -> TYPE_HEADER
        is GalleryEntry.DrawingItem -> TYPE_ITEM
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderHolder(inflater.inflate(R.layout.gallery_date_header, parent, false))
        } else {
            ItemHolder(inflater.inflate(R.layout.gallery_item, parent, false))
        }
    }

    override fun getItemCount() = entries.size

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val entry = entries[position]) {
            is GalleryEntry.DateHeader -> {
                (holder as HeaderHolder).title.text = entry.label
            }
            is GalleryEntry.DrawingItem -> {
                val h = holder as ItemHolder
                val item = entry.item
                h.image.contentDescription = item.name
                h.formatBadge.text = if (item.isPng) "PNG" else "JPG"
                h.formatBadge.setBackgroundResource(if (item.isPng) R.drawable.bg_badge_png else R.drawable.bg_badge_jpg)

                val base = item.name.substringBeforeLast('.')
                h.itemLabel.text = if (base.startsWith("drawing-") && base.length > 24) {
                    h.itemView.context.getString(R.string.drawing_default_label)
                } else base
                h.itemTime.text = timeFmt.format(Date(item.modified))

                Picasso.get().load(item.uri).resize(480, 480).centerInside()
                    .placeholder(R.drawable.ic_gallery_compat)
                    .error(R.drawable.ic_gallery_compat)
                    .into(h.image)

                val selecting = isSelectionMode()
                val checked = selecting && isSelected(item)
                h.selectionOverlay.visibility = if (checked) View.VISIBLE else View.GONE
                h.checkIcon.visibility = if (selecting) View.VISIBLE else View.GONE
                h.checkIcon.alpha = if (checked) 1f else 0.35f

                UiFeedback.bindClick(h.itemView, scaleDown = 0.96f) { onClick(item) }
                h.itemView.setOnLongClickListener {
                    UiFeedback.tapFeedback(h.itemView)
                    onLongClick(item)
                    true
                }
            }
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (holder is ItemHolder) {
            Picasso.get().cancelRequest(holder.image)
            holder.image.setImageDrawable(null)
        }
    }
}
