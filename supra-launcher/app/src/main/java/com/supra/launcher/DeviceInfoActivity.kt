package com.supra.launcher

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * تقرير قراءة فقط عن النظام المثبت: إصدار أندرويد وتاريخ البناء ورقعة الأمان
 * وخصائص النظام وحجم الذاكرة والتخزين والتطبيقات المثبتة.
 * لا يعدّل أي إعداد في النظام.
 */
class DeviceInfoActivity : Activity() {

    private lateinit var reportText: TextView
    private var pendingSave = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_device_info)
        reportText = findViewById(R.id.reportText)
        findViewById<TextView>(R.id.saveBtn).setOnClickListener { requestSave() }
        reportText.text = buildReport()
    }

    private fun fmt(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ms))

    private fun section(sb: StringBuilder, title: String) {
        sb.append("\n== ").append(title).append(" ==\n")
    }

    private fun line(sb: StringBuilder, key: String, value: String?) {
        sb.append(key).append(": ").append(value ?: "-").append('\n')
    }

    /** يقرأ خصائص النظام المتعلقة بالبناء والمنتج فقط، ويتجاهل الرقم التسلسلي. */
    private fun systemProperties(): List<String> {
        val wanted = listOf("ro.build.", "ro.product.", "ro.board.", "ro.hardware", "ro.bootloader", "ro.vendor.build.", "ro.bootimage.")
        return try {
            Runtime.getRuntime().exec(arrayOf("getprop")).inputStream.bufferedReader().readLines()
                .filter { l -> wanted.any { l.contains("[$it") } && !l.contains("serialno", ignoreCase = true) }
        } catch (e: Exception) {
            listOf("تعذّر قراءة خصائص النظام")
        }
    }

    private fun buildReport(): String {
        val sb = StringBuilder()
        sb.append("تقرير الجهاز - ").append(fmt(System.currentTimeMillis())).append('\n')

        section(sb, "النظام المثبت")
        line(sb, "الشركة المصنعة", Build.MANUFACTURER)
        line(sb, "العلامة", Build.BRAND)
        line(sb, "الموديل", Build.MODEL)
        line(sb, "الجهاز (Device)", Build.DEVICE)
        line(sb, "المنتج (Product)", Build.PRODUCT)
        line(sb, "اللوحة (Board)", Build.BOARD)
        line(sb, "الهاردوير", Build.HARDWARE)
        line(sb, "إصدار أندرويد", Build.VERSION.RELEASE)
        line(sb, "مستوى SDK", Build.VERSION.SDK_INT.toString())
        line(sb, "رقم البناء", Build.DISPLAY)
        line(sb, "معرّف البناء", Build.ID)
        line(sb, "نوع البناء", Build.TYPE)
        line(sb, "وسوم البناء", Build.TAGS)
        line(sb, "الإصدار الإضافي", Build.VERSION.INCREMENTAL)
        line(sb, "تاريخ البناء", fmt(Build.TIME))
        line(sb, "رقعة الأمان", Build.VERSION.SECURITY_PATCH)
        line(sb, "البصمة (Fingerprint)", Build.FINGERPRINT)
        line(sb, "المحمّل (Bootloader)", Build.BOOTLOADER)
        line(sb, "Radio", try { Build.getRadioVersion() } catch (e: Exception) { null })
        line(sb, "معماريات المعالج", Build.SUPPORTED_ABIS.joinToString())

        section(sb, "خصائص النظام (getprop)")
        systemProperties().forEach { sb.append(it).append('\n') }

        section(sb, "الذاكرة")
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        line(sb, "الذاكرة الكلية", mb(mi.totalMem))
        line(sb, "الذاكرة المتاحة", mb(mi.availMem))
        line(sb, "منخفضة الذاكرة", mi.lowMemory.toString())

        section(sb, "التخزين")
        val data = StatFs(Environment.getDataDirectory().path)
        line(sb, "تخزين النظام (data)", "${mb(data.totalBytes)} كلي، ${mb(data.availableBytes)} متاح")
        val usb = usbMount()
        line(sb, "فلاشة USB", usb?.path ?: "غير موجودة")

        section(sb, "الشاشة والوقت")
        val dm = resources.displayMetrics
        line(sb, "دقة الشاشة", "${dm.widthPixels} x ${dm.heightPixels}")
        line(sb, "الكثافة (density)", dm.density.toString())
        line(sb, "المنطقة الزمنية", TimeZone.getDefault().id)
        line(sb, "اللغة", Locale.getDefault().toString())
        val upMin = SystemClock.elapsedRealtime() / 60000
        line(sb, "مدة التشغيل منذ آخر إقلاع", "${upMin / 60} ساعة ${upMin % 60} دقيقة")

        val pm = packageManager
        val all = pm.getInstalledPackages(0)
        val system = all.filter { (it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 }
        val user = all.filter { (it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
        section(sb, "الحزم المثبتة")
        line(sb, "تطبيقات النظام", system.size.toString())
        line(sb, "تطبيقات المستخدم", user.size.toString())
        user.sortedBy { it.packageName }.forEach {
            sb.append("- ").append(it.applicationInfo.loadLabel(pm)).append(" (")
                .append(it.packageName).append(") v").append(it.versionName)
                .append(", مثبّت: ").append(fmt(it.firstInstallTime)).append('\n')
        }
        return sb.toString()
    }

    private fun mb(bytes: Long): String = "%.0f MB".format(bytes / 1024.0 / 1024.0)

    /** يبحث عن فلاشة USB المثبتة في /storage، وليس التخزين الداخلي. */
    private fun usbMount(): File? {
        return File("/storage").listFiles()?.firstOrNull {
            it.isDirectory && it.canWrite() && it.name != "emulated" && it.name != "self"
        }
    }

    private fun requestSave() {
        if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingSave = true
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 2)
        } else {
            saveReport()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 2 && pendingSave) {
            pendingSave = false
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                saveReport()
            } else {
                Toast.makeText(this, "صلاحية التخزين مطلوبة للحفظ", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun saveReport() {
        val dir = usbMount() ?: Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        try {
            dir.mkdirs()
            val file = File(dir, "supra_device_report.txt")
            file.writeText(reportText.text.toString())
            Toast.makeText(this, "تم الحفظ: ${file.path}", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "تعذّر الحفظ: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
