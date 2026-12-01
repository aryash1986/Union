package com.supra.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    enum class Filter { ALL, FAVORITES, RECENT }

    private val apps = mutableListOf<AppItem>()
    private var filter = Filter.ALL
    private val handler = Handler(Looper.getMainLooper())
    private val clockTick = object : Runnable {
        override fun run() {
            updateClock()
            handler.postDelayed(this, 30_000L)
        }
    }

    private lateinit var railTitle: TextView
    private lateinit var railAll: TextView
    private lateinit var railFav: TextView
    private lateinit var railRecent: TextView
    private lateinit var settingsBtn: TextView
    private lateinit var clockText: TextView
    private lateinit var dateText: TextView
    private lateinit var recentLabel: TextView
    private lateinit var recentRow: RecyclerView
    private lateinit var grid: RecyclerView

    private val gridAdapter = AppAdapter(R.layout.item_app, ::launch, ::showOptions)
    private val recentAdapter = AppAdapter(R.layout.item_app_compact, ::launch, ::showOptions)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        railTitle = findViewById(R.id.railTitle)
        railAll = findViewById(R.id.railAll)
        railFav = findViewById(R.id.railFav)
        railRecent = findViewById(R.id.railRecent)
        settingsBtn = findViewById(R.id.settingsBtn)
        clockText = findViewById(R.id.clock)
        dateText = findViewById(R.id.date)
        recentLabel = findViewById(R.id.recentLabel)
        recentRow = findViewById(R.id.recentRow)
        grid = findViewById(R.id.appsGrid)

        recentRow.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        recentRow.adapter = recentAdapter
        grid.adapter = gridAdapter

        railAll.setOnClickListener { setFilter(Filter.ALL) }
        railFav.setOnClickListener { setFilter(Filter.FAVORITES) }
        railRecent.setOnClickListener { setFilter(Filter.RECENT) }
        settingsBtn.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        loadApps()
        applyTheme()
        handler.post(clockTick)
    }

    override fun onPause() {
        handler.removeCallbacks(clockTick)
        super.onPause()
    }

    private fun setFilter(f: Filter) {
        filter = f
        refresh()
        applyTheme()
    }

    private fun loadApps() {
        val pm = packageManager
        val hidden = Prefs.hidden(this)
        val infos: List<ResolveInfo> =
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        apps.clear()
        for (ri in infos) {
            val pkg = ri.activityInfo.packageName
            if (pkg == packageName || pkg in hidden || apps.any { it.pkg == pkg }) continue
            val intent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(pkg, ri.activityInfo.name)
            apps.add(AppItem(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm), intent))
        }
        apps.sortBy { it.label.lowercase() }
        refresh()
    }

    private fun refresh() {
        val favs = Prefs.favorites(this)
        val byPkg = apps.associateBy { it.pkg }
        val recentItems = Prefs.recent(this).mapNotNull { byPkg[it] }

        val visible = when (filter) {
            Filter.ALL -> apps
            Filter.FAVORITES -> apps.filter { it.pkg in favs }
            Filter.RECENT -> recentItems
        }
        grid.layoutManager = GridLayoutManager(this, Prefs.columns(this))
        gridAdapter.submit(visible)
        recentAdapter.submit(recentItems.take(10))

        val showRecent = Prefs.showRecent(this) && recentItems.isNotEmpty() && filter == Filter.ALL
        val recentVis = if (showRecent) View.VISIBLE else View.GONE
        recentLabel.visibility = recentVis
        recentRow.visibility = recentVis

        val clockVis = if (Prefs.showClock(this)) View.VISIBLE else View.GONE
        clockText.visibility = clockVis
        dateText.visibility = clockVis

        grid.post { grid.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }
    }

    private fun applyTheme() {
        val accent = Prefs.accentColor(this)
        railTitle.setTextColor(accent)
        recentLabel.setTextColor(accent)
        styleRail(railAll, filter == Filter.ALL, accent)
        styleRail(railFav, filter == Filter.FAVORITES, accent)
        styleRail(railRecent, filter == Filter.RECENT, accent)
        gridAdapter.notifyDataSetChanged()
        recentAdapter.notifyDataSetChanged()
    }

    private fun styleRail(tv: TextView, selected: Boolean, accent: Int) {
        tv.setTextColor(if (selected) accent else Color.argb(170, 255, 255, 255))
        tv.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun updateClock() {
        val now = Date()
        clockText.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        dateText.text = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now)
    }

    private fun launch(item: AppItem) {
        Prefs.pushRecent(this, item.pkg)
        try {
            startActivity(item.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(this, "تعذّر فتح التطبيق", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showOptions(item: AppItem) {
        val isFav = item.pkg in Prefs.favorites(this)
        val options = arrayOf<CharSequence>(
            if (isFav) "إزالة من المفضلة" else "إضافة إلى المفضلة",
            "إخفاء التطبيق"
        )
        AlertDialog.Builder(this)
            .setTitle(item.label)
            .setItems(options) { _, which ->
                if (which == 0) toggleFavorite(item.pkg) else hideApp(item.pkg)
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun toggleFavorite(pkg: String) {
        val s = Prefs.favorites(this).toMutableSet()
        if (!s.add(pkg)) s.remove(pkg)
        Prefs.setFavorites(this, s)
        refresh()
    }

    private fun hideApp(pkg: String) {
        val h = Prefs.hidden(this).toMutableSet()
        h.add(pkg)
        Prefs.setHidden(this, h)
        loadApps()
    }
}
