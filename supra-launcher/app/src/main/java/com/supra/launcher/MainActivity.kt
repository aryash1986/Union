package com.supra.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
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
    private lateinit var featRow: LinearLayout
    private lateinit var featTile1: LinearLayout
    private lateinit var featTile2: LinearLayout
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
        featRow = findViewById(R.id.featRow)
        recentLabel = findViewById(R.id.recentLabel)
        recentRow = findViewById(R.id.recentRow)
        grid = findViewById(R.id.appsGrid)

        featTile1 = makeFeaturedTile()
        featTile2 = makeFeaturedTile()
        featRow.addView(featTile1)
        featRow.addView(featTile2)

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

    private fun makeFeaturedTile(): LinearLayout {
        val tile = LayoutInflater.from(this).inflate(R.layout.item_featured, featRow, false) as LinearLayout
        val m = (10 * resources.displayMetrics.density).toInt()
        tile.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
            setMargins(m, 0, m, 0)
        }
        return tile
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

    /** أزرار الألوان في الريموت تفتح التطبيق المرتبط بها من الإعدادات. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val pkg = Prefs.keyApp(this, keyCode)
        if (pkg.isNotEmpty()) {
            val item = apps.find { it.pkg == pkg }
            if (item != null) {
                launch(item)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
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
        applySort()
        refresh()
    }

    private fun applySort() {
        when (Prefs.sortMode(this)) {
            Prefs.SORT_MANUAL -> {
                val order = Prefs.order(this)
                apps.sortWith(
                    compareBy<AppItem> { val i = order.indexOf(it.pkg); if (i < 0) Int.MAX_VALUE else i }
                        .thenBy { it.label.lowercase() }
                )
            }
            Prefs.SORT_USAGE -> apps.sortWith(
                compareByDescending<AppItem> { Prefs.usage(this, it.pkg) }
                    .thenBy { it.label.lowercase() }
            )
            else -> apps.sortBy { it.label.lowercase() }
        }
    }

    /** تحريك تطبيق خطوة واحدة. يحوّل الترتيب إلى يدوي تلقائياً. */
    private fun moveApp(item: AppItem, delta: Int) {
        val list = apps.map { it.pkg }.toMutableList()
        val from = list.indexOf(item.pkg)
        val to = from + delta
        if (from < 0 || to < 0 || to >= list.size) return
        list[from] = list[to].also { list[to] = list[from] }
        Prefs.setSortMode(this, Prefs.SORT_MANUAL)
        Prefs.setOrder(this, list)
        loadApps()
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

        refreshFeatured(byPkg)

        val showRecent = Prefs.showRecent(this) && recentItems.isNotEmpty() && filter == Filter.ALL
        val recentVis = if (showRecent) View.VISIBLE else View.GONE
        recentLabel.visibility = recentVis
        recentRow.visibility = recentVis

        val clockVis = if (Prefs.showClock(this)) View.VISIBLE else View.GONE
        clockText.visibility = clockVis
        dateText.visibility = clockVis

        grid.post { grid.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }
    }

    /** يعرض المميزين: يوتيوب افتراضياً، والثاني يختاره المستخدم من الإعدادات. */
    private fun refreshFeatured(byPkg: Map<String, AppItem>) {
        var anyVisible = false
        for (slot in 1..2) {
            val tile = if (slot == 1) featTile1 else featTile2
            val item = byPkg[Prefs.featured(this, slot)]
            if (item == null) {
                tile.visibility = View.GONE
                continue
            }
            anyVisible = true
            tile.visibility = View.VISIBLE
            tile.findViewById<ImageView>(R.id.featIcon).setImageDrawable(item.icon)
            tile.findViewById<TextView>(R.id.featLabel).text = item.label
            tile.setOnClickListener { launch(item) }
            tile.background = featuredBackground(slot, false)
            tile.setOnFocusChangeListener { v, hasFocus ->
                v.background = featuredBackground(slot, hasFocus)
                val s = if (hasFocus) 1.05f else 1f
                v.animate().scaleX(s).scaleY(s).setDuration(150).start()
            }
        }
        featRow.visibility = if (anyVisible) View.VISIBLE else View.GONE
    }

    /** ألوان هادئة داكنة مع تدرج خفيف، وإطار بلون التمييز عند التركيز. */
    private fun featuredBackground(slot: Int, focused: Boolean): GradientDrawable {
        val colors = if (slot == 1) {
            intArrayOf(Color.parseColor("#FF3A3F6E"), Color.parseColor("#FF222B4D"))
        } else {
            intArrayOf(Color.parseColor("#FF1F5A55"), Color.parseColor("#FF18363F"))
        }
        val bg = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors)
        bg.cornerRadius = 28 * resources.displayMetrics.density
        if (focused) {
            val accent = Prefs.accentColor(this)
            bg.setStroke((4 * resources.displayMetrics.density).toInt(), accent)
        }
        return bg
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
        Prefs.incUsage(this, item.pkg)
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
            "نقل قبل",
            "نقل بعد",
            "إخفاء التطبيق"
        )
        AlertDialog.Builder(this)
            .setTitle(item.label)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> toggleFavorite(item.pkg)
                    1 -> moveApp(item, -1)
                    2 -> moveApp(item, 1)
                    else -> hideApp(item.pkg)
                }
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
