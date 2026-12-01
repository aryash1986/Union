package com.supra.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {

    private lateinit var list: LinearLayout
    private var buildTaps = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        list = findViewById(R.id.settingsList)
        build()
    }

    private fun build() {
        list.removeAllViews()

        addRow("اللون المميز", Prefs.ACCENT_NAMES[Prefs.accent(this)]) {
            Prefs.setAccent(this, (Prefs.accent(this) + 1) % Prefs.ACCENTS.size)
            build()
        }
        addRow("عدد الأعمدة", Prefs.columns(this).toString()) {
            val c = Prefs.columns(this)
            Prefs.setColumns(this, if (c >= 6) 4 else c + 1)
            build()
        }
        addRow("المميز الأول (بطاقة كبيرة)", labelOf(Prefs.featured(this, 1))) {
            pickFeatured(1)
        }
        addRow("المميز الثاني (بطاقة كبيرة)", labelOf(Prefs.featured(this, 2))) {
            pickFeatured(2)
        }
        addRow("إظهار الساعة والتاريخ", onOff(Prefs.showClock(this))) {
            Prefs.setShowClock(this, !Prefs.showClock(this))
            build()
        }
        addRow("إظهار الأخيرة المستخدمة", onOff(Prefs.showRecent(this))) {
            Prefs.setShowRecent(this, !Prefs.showRecent(this))
            build()
        }
        addRow("التطبيقات المخفية", Prefs.hidden(this).size.toString()) {
            showHidden()
        }
        addRow("مسح المفضلة", "") {
            Prefs.setFavorites(this, emptySet())
            Toast.makeText(this, "تم مسح المفضلة", Toast.LENGTH_SHORT).show()
            build()
        }
        addRow("مسح السجل", "") {
            Prefs.clearRecent(this)
            Toast.makeText(this, "تم مسح السجل", Toast.LENGTH_SHORT).show()
            build()
        }
        addRow("إعادة الضبط الكاملة", "") {
            Prefs.reset(this)
            build()
        }

        // ---- قسم النظام ----
        addRow("إعدادات النظام", "فتح") { openSystemSettings() }
        addRow("اسم الجهاز", Build.MODEL) { }
        addRow("إصدار أندرويد", Build.VERSION.RELEASE) { }
        addRow("رقم البناء", Build.DISPLAY) { onBuildTapped() }
        addRow("الإصدار", "1.3") { }
    }

    private fun addRow(title: String, value: String, onClick: () -> Unit) {
        val row = LayoutInflater.from(this).inflate(R.layout.item_setting, list, false)
        row.findViewById<TextView>(R.id.settingTitle).text = title
        row.findViewById<TextView>(R.id.settingValue).text = value
        row.setOnClickListener { onClick() }
        list.addView(row)
    }

    /** الضغط على رقم البناء سبع مرات يفتح خيارات المطور، إن كانت مفعّلة على الجهاز. */
    private fun onBuildTapped() {
        buildTaps++
        if (buildTaps < 7) {
            val left = 7 - buildTaps
            if (buildTaps >= 3) {
                Toast.makeText(this, "بقي $left ضغطات لتفتح خيارات المطور", Toast.LENGTH_SHORT).show()
            }
            return
        }
        buildTaps = 0
        try {
            startActivity(Intent("android.settings.APPLICATION_DEVELOPMENT_SETTINGS"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(
                this,
                "خيارات المطور غير مفعّلة على هذا الجهاز، وتفعيلها يتطلب ADB أو الجذر",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun openSystemSettings() {
        try {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "تعذّر فتح إعدادات النظام", Toast.LENGTH_SHORT).show()
        }
    }

    private fun onOff(on: Boolean): String = if (on) "مفعّل" else "معطّل"

    private fun label(pkg: String): String = try {
        val pm = packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }

    private fun labelOf(pkg: String): String = if (pkg.isEmpty()) "بدون" else label(pkg)

    /** قائمة بكل التطبيقات المثبتة لاختيار المميز. */
    private fun pickFeatured(slot: Int) {
        val pm = packageManager
        val infos = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        )
        val pairs = infos
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != packageName }
            .map { it to label(it) }
            .sortedBy { it.second.lowercase() }

        val names = arrayOf<CharSequence>("بدون") +
            pairs.map { it.second as CharSequence }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("اختر التطبيق")
            .setItems(names) { _, which ->
                val pkg = if (which == 0) "" else pairs[which - 1].first
                Prefs.setFeatured(this, slot, pkg)
                build()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun showHidden() {
        val hidden = Prefs.hidden(this).toList()
        if (hidden.isEmpty()) {
            Toast.makeText(this, "لا توجد تطبيقات مخفية", Toast.LENGTH_SHORT).show()
            return
        }
        val labels: Array<CharSequence> = hidden.map { label(it) as CharSequence }.toTypedArray()
        val checked = BooleanArray(hidden.size)
        AlertDialog.Builder(this)
            .setTitle("اختر التطبيقات لاستعادتها")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton("استعادة") { _, _ ->
                val h = Prefs.hidden(this).toMutableSet()
                hidden.forEachIndexed { i, pkg -> if (checked[i]) h.remove(pkg) }
                Prefs.setHidden(this, h)
                build()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }
}
