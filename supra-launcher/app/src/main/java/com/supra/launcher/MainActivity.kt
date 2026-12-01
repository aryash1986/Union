package com.supra.launcher

import android.app.Activity
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : Activity() {

    private lateinit var recycler: RecyclerView
    private lateinit var adapter: AppAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        recycler = findViewById(R.id.appsGrid)
        recycler.layoutManager = GridLayoutManager(this, COLUMNS)
        adapter = AppAdapter { launch(it) }
        recycler.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        loadApps()
    }

    private fun loadApps() {
        val pm = packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

        val apps: List<AppItem> = pm.queryIntentActivities(launcherIntent, 0)
            .filter { it.activityInfo.packageName != packageName } // لا نعرض هذا التطبيق نفسه
            .map { it.toAppItem(pm) }
            .sortedBy { it.label.lowercase() }

        adapter.submit(apps)

        // تحديد أول عنصر تلقائياً حتى يعمل الريموت من البداية
        recycler.post {
            recycler.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus()
        }
    }

    private fun ResolveInfo.toAppItem(pm: android.content.pm.PackageManager): AppItem {
        val launchIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(activityInfo.packageName, activityInfo.name)
        return AppItem(
            label = loadLabel(pm).toString(),
            icon = loadIcon(pm),
            intent = launchIntent
        )
    }

    private fun launch(item: AppItem) {
        try {
            item.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(item.intent)
        } catch (e: Exception) {
            Toast.makeText(this, "تعذّر فتح التطبيق", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val COLUMNS = 6
    }
}

data class AppItem(
    val label: String,
    val icon: Drawable,
    val intent: Intent
)

class AppAdapter(private val onClick: (AppItem) -> Unit) :
    RecyclerView.Adapter<AppAdapter.ViewHolder>() {

    private val items = mutableListOf<AppItem>()

    fun submit(newItems: List<AppItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.appIcon)
        val label: TextView = view.findViewById(R.id.appLabel)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.icon.setImageDrawable(item.icon)
        holder.label.text = item.label
        holder.itemView.setOnClickListener { onClick(item) }
    }

    override fun getItemCount(): Int = items.size
}
