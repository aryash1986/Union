package com.supra.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

data class AppItem(
    val pkg: String,
    val label: String,
    val icon: Drawable,
    val intent: Intent
)

/** شبكة التطبيقات. عند التركيز تكبر البطاقة وتظهر بإطار بلون التمييز. */
class AppAdapter(
    private val layoutRes: Int,
    private val onClick: (AppItem) -> Unit,
    private val onLong: (AppItem) -> Unit
) : RecyclerView.Adapter<AppAdapter.VH>() {

    private val items = ArrayList<AppItem>()

    fun submit(list: List<AppItem>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val card: LinearLayout = view as LinearLayout
        val icon: ImageView = view.findViewById(R.id.appIcon)
        val label: TextView = view.findViewById(R.id.appLabel)
        val star: TextView = view.findViewById(R.id.favStar)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(layoutRes, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        val ctx = holder.card.context
        holder.icon.setImageDrawable(item.icon)
        holder.label.text = item.label
        holder.star.visibility =
            if (item.pkg in Prefs.favorites(ctx)) View.VISIBLE else View.GONE
        holder.card.setOnClickListener { onClick(item) }
        holder.card.setOnLongClickListener {
            onLong(item)
            true
        }
        holder.card.setOnFocusChangeListener { v, hasFocus -> applyFocus(v, hasFocus, ctx) }
        applyFocus(holder.card, holder.card.isFocused, ctx)
    }

    private fun applyFocus(v: View, focused: Boolean, ctx: Context) {
        val accent = Prefs.accentColor(ctx)
        val density = ctx.resources.displayMetrics.density
        val bg = GradientDrawable()
        bg.cornerRadius = 22 * density
        if (focused) {
            bg.setColor(Color.argb(70, Color.red(accent), Color.green(accent), Color.blue(accent)))
            bg.setStroke((3 * density).toInt(), accent)
        } else {
            bg.setColor(Color.argb(26, 255, 255, 255))
        }
        v.background = bg
        val scale = if (focused) 1.08f else 1f
        v.animate().scaleX(scale).scaleY(scale).setDuration(150).start()
        v.elevation = if (focused) 12 * density else 0f
    }

    override fun getItemCount(): Int = items.size
}
