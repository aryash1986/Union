package com.supra.launcher

import android.content.Context
import android.content.SharedPreferences

/** كل الإعدادات محفوظة محلياً على التلفاز. */
object Prefs {
    private const val FILE = "supra_prefs"
    const val DEFAULT_FEATURED_1 = "com.google.android.youtube"

    val ACCENTS = intArrayOf(
        0xFF00BFA5.toInt(), // تركواز
        0xFF2979FF.toInt(), // أزرق
        0xFFD500F9.toInt(), // بنفسجي
        0xFFFF9100.toInt(), // برتقالي
        0xFFFF1744.toInt()  // أحمر
    )
    val ACCENT_NAMES = arrayOf("تركواز", "أزرق", "بنفسجي", "برتقالي", "أحمر")

    /** أزرار الألوان في الريموت (KEYCODE_PROG_RED..BLUE). */
    val COLOR_KEYS = intArrayOf(183, 184, 185, 186)
    val COLOR_KEY_NAMES = arrayOf("الأحمر", "الأخضر", "الأصفر", "الأزرق")

    const val SORT_MANUAL = 0
    const val SORT_ALPHA = 1
    const val SORT_USAGE = 2
    val SORT_NAMES = arrayOf("ترتيبي اليدوي", "أبجدياً", "الأكثر استخداماً")

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun accent(ctx: Context): Int = prefs(ctx).getInt("accent", 0).coerceIn(0, ACCENTS.size - 1)
    fun accentColor(ctx: Context): Int = ACCENTS[accent(ctx)]
    fun setAccent(ctx: Context, index: Int) {
        prefs(ctx).edit().putInt("accent", index).apply()
    }

    fun columns(ctx: Context): Int = prefs(ctx).getInt("columns", 5)
    fun setColumns(ctx: Context, n: Int) {
        prefs(ctx).edit().putInt("columns", n).apply()
    }

    fun showClock(ctx: Context): Boolean = prefs(ctx).getBoolean("clock", true)
    fun setShowClock(ctx: Context, v: Boolean) {
        prefs(ctx).edit().putBoolean("clock", v).apply()
    }

    fun showRecent(ctx: Context): Boolean = prefs(ctx).getBoolean("recent_row", true)
    fun setShowRecent(ctx: Context, v: Boolean) {
        prefs(ctx).edit().putBoolean("recent_row", v).apply()
    }

    /** المميز الأول افتراضياً يوتيوب، والثاني يختاره المستخدم (فارغ = مخفي). */
    fun featured(ctx: Context, slot: Int): String {
        val default = if (slot == 1) DEFAULT_FEATURED_1 else ""
        return prefs(ctx).getString("feat$slot", default) ?: default
    }
    fun setFeatured(ctx: Context, slot: Int, pkg: String) {
        prefs(ctx).edit().putString("feat$slot", pkg).apply()
    }

    /** التطبيق المرتبط بزر ملوّن في الريموت (فارغ = غير مرتبط). */
    fun keyApp(ctx: Context, keyCode: Int): String =
        prefs(ctx).getString("key_$keyCode", "") ?: ""
    fun setKeyApp(ctx: Context, keyCode: Int, pkg: String) {
        prefs(ctx).edit().putString("key_$keyCode", pkg).apply()
    }

    fun sortMode(ctx: Context): Int = prefs(ctx).getInt("sort", SORT_ALPHA)
    fun setSortMode(ctx: Context, mode: Int) {
        prefs(ctx).edit().putInt("sort", mode).apply()
    }

    /** الترتيب اليدوي: قائمة الحزم بالترتيب. */
    fun order(ctx: Context): List<String> =
        (prefs(ctx).getString("order", "") ?: "").split("|").filter { it.isNotEmpty() }
    fun setOrder(ctx: Context, list: List<String>) {
        prefs(ctx).edit().putString("order", list.joinToString("|")).apply()
    }

    /** عدد مرات فتح كل تطبيق، لترتيب "الأكثر استخداماً". */
    fun usage(ctx: Context, pkg: String): Int = prefs(ctx).getInt("use_$pkg", 0)
    fun incUsage(ctx: Context, pkg: String) {
        prefs(ctx).edit().putInt("use_$pkg", usage(ctx, pkg) + 1).apply()
    }

    fun favorites(ctx: Context): Set<String> =
        prefs(ctx).getStringSet("fav", null)?.toSet() ?: emptySet()

    fun setFavorites(ctx: Context, s: Set<String>) {
        prefs(ctx).edit().putStringSet("fav", HashSet(s)).apply()
    }

    fun hidden(ctx: Context): Set<String> =
        prefs(ctx).getStringSet("hidden", null)?.toSet() ?: emptySet()

    fun setHidden(ctx: Context, s: Set<String>) {
        prefs(ctx).edit().putStringSet("hidden", HashSet(s)).apply()
    }

    fun recent(ctx: Context): List<String> =
        (prefs(ctx).getString("recent", "") ?: "").split("|").filter { it.isNotEmpty() }

    fun pushRecent(ctx: Context, pkg: String) {
        val list = (listOf(pkg) + recent(ctx).filter { it != pkg }).take(12)
        prefs(ctx).edit().putString("recent", list.joinToString("|")).apply()
    }

    fun clearRecent(ctx: Context) {
        prefs(ctx).edit().remove("recent").apply()
    }

    fun reset(ctx: Context) {
        prefs(ctx).edit().clear().apply()
    }
}
