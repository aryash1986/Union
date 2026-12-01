package com.supra.launcher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.ScanResult
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.LayoutInflater
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.net.NetworkInterface

/** شاشة الواي فاي: حالة الاتصال، عنوان IP، البحث عن الشبكات والاتصال بها. */
class WifiActivity : Activity() {

    private lateinit var wifi: WifiManager
    private lateinit var statusList: LinearLayout
    private lateinit var networksList: LinearLayout
    private val statusValues = HashMap<String, TextView>()
    private val handler = Handler(Looper.getMainLooper())

    private val refreshTick = object : Runnable {
        override fun run() {
            updateStatus()
            handler.postDelayed(this, 3000L)
        }
    }

    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            renderNetworks(wifi.scanResults ?: emptyList())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_wifi)
        wifi = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
        statusList = findViewById(R.id.statusList)
        networksList = findViewById(R.id.networksList)
        buildStatusRows()
    }

    override fun onResume() {
        super.onResume()
        registerReceiver(scanReceiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))
        handler.post(refreshTick)
        if (hasLocationPermission()) {
            startScan()
        } else {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1)
        }
    }

    override fun onPause() {
        handler.removeCallbacks(refreshTick)
        try {
            unregisterReceiver(scanReceiver)
        } catch (e: IllegalArgumentException) {
            // المستقبل غير مسجّل
        }
        super.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startScan()
        } else {
            Toast.makeText(this, "صلاحية الموقع مطلوبة لعرض الشبكات", Toast.LENGTH_LONG).show()
        }
    }

    private fun hasLocationPermission(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    // ---------- الحالة ----------

    private fun buildStatusRows() {
        statusList.removeAllViews()
        val rows = listOf(
            "state" to "الحالة",
            "ssid" to "اسم الشبكة",
            "ip" to "عنوان IP",
            "gateway" to "البوابة (Gateway)",
            "dns" to "خادم DNS",
            "mac" to "عنوان MAC",
            "signal" to "قوة الإشارة"
        )
        for ((key, title) in rows) {
            val row = LayoutInflater.from(this).inflate(R.layout.item_setting, statusList, false)
            row.findViewById<TextView>(R.id.settingTitle).text = title
            val value = row.findViewById<TextView>(R.id.settingValue)
            value.text = "-"
            statusValues[key] = value
            statusList.addView(row)
        }
    }

    private fun updateStatus() {
        val info = wifi.connectionInfo
        val enabled = wifi.isWifiEnabled
        val connected = enabled && info != null && info.networkId != -1

        val ssid = info?.ssid?.trim('"') ?: ""
        val validSsid = connected && ssid.isNotEmpty() && ssid != "<unknown ssid>"

        statusValues["state"]?.text = when {
            !enabled -> "متوقف"
            validSsid -> "متصل"
            else -> "غير متصل"
        }
        statusValues["ssid"]?.text = if (validSsid) ssid else "-"

        val dhcp = wifi.dhcpInfo
        statusValues["ip"]?.text = if (connected && info != null) formatIp(info.ipAddress) else "-"
        statusValues["gateway"]?.text = if (connected && dhcp != null) formatIp(dhcp.gateway) else "-"
        statusValues["dns"]?.text =
            if (connected && dhcp != null) formatIp(dhcp.dns1) else "-"
        statusValues["mac"]?.text = macAddress(info?.macAddress)
        statusValues["signal"]?.text = if (connected && info != null) {
            val level = WifiManager.calculateSignalLevel(info.rssi, 5)
            "$level / 4  (${info.rssi} dBm)"
        } else "-"
    }

    /** أندرويد الحديث يعيد عنواناً وهمياً للتطبيقات، فنقرأ عنوان wlan0 مباشرة عند الحاجة. */
    private fun macAddress(reported: String?): String {
        val hidden = reported.isNullOrEmpty() || reported.startsWith("02:00:00") || reported.startsWith("00:00:00")
        if (!hidden) return reported!!
        return try {
            NetworkInterface.getByName("wlan0")?.hardwareAddress
                ?.joinToString(":") { String.format("%02X", it) } ?: "-"
        } catch (e: Exception) {
            "-"
        }
    }

    /** أندرويد يخزن عنوان IPv4 بترتيب البايتات المعكوس. */
    private fun formatIp(ip: Int): String {
        if (ip == 0) return "-"
        return "${ip and 0xff}.${(ip shr 8) and 0xff}.${(ip shr 16) and 0xff}.${(ip shr 24) and 0xff}"
    }

    // ---------- الشبكات ----------

    private fun startScan() {
        if (!hasLocationPermission()) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1)
            return
        }
        if (!wifi.isWifiEnabled) {
            Toast.makeText(this, "شغّل الواي فاي أولاً", Toast.LENGTH_SHORT).show()
            renderNetworks(emptyList())
            return
        }
        @Suppress("DEPRECATION")
        wifi.startScan()
    }

    private fun renderNetworks(results: List<ScanResult>) {
        networksList.removeAllViews()
        addActionRow("تحديث البحث") { startScan() }
        addActionRow(if (wifi.isWifiEnabled) "إيقاف الواي فاي" else "تشغيل الواي فاي") {
            toggleWifi()
        }

        val current = wifi.connectionInfo?.ssid?.trim('"') ?: ""
        val networks = results
            .filter { it.SSID.isNotEmpty() }
            .sortedByDescending { it.level }
            .distinctBy { it.SSID }

        if (networks.isEmpty()) {
            addActionRow("لا توجد شبكات، اضغط تحديث البحث") { }
            return
        }

        for (r in networks) {
            val secured = isSecured(r.capabilities)
            val title = if (r.SSID == current) "${r.SSID}  (متصل)" else r.SSID
            val signal = WifiManager.calculateSignalLevel(r.level, 5)
            val value = "$signal/4 · ${if (secured) "مؤمّنة" else "مفتوحة"}"
            addActionRow(title, value) { connectTo(r) }
        }
    }

    private fun addActionRow(title: String, value: String = "", onClick: () -> Unit) {
        val row = LayoutInflater.from(this).inflate(R.layout.item_setting, networksList, false)
        row.findViewById<TextView>(R.id.settingTitle).text = title
        row.findViewById<TextView>(R.id.settingValue).text = value
        row.setOnClickListener { onClick() }
        networksList.addView(row)
    }

    @Suppress("DEPRECATION")
    private fun toggleWifi() {
        wifi.setWifiEnabled(!wifi.isWifiEnabled)
        handler.postDelayed({ updateStatus(); startScan() }, 1500L)
    }

    private fun isSecured(caps: String): Boolean =
        caps.contains("WPA") || caps.contains("WEP") || caps.contains("SAE")

    private fun connectTo(r: ScanResult) {
        if (!isSecured(r.capabilities)) {
            saveAndConnect(r.SSID, null, false)
            return
        }
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "كلمة المرور"
        }
        AlertDialog.Builder(this)
            .setTitle(r.SSID)
            .setView(input)
            .setPositiveButton("اتصال") { _, _ ->
                saveAndConnect(r.SSID, input.text.toString(), r.capabilities.contains("WEP"))
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    /** يحفظ الشبكة ثم يتصل بها. واجهات WifiConfiguration قديمة وتعمل على أندرويد 7 هذا. */
    private fun saveAndConnect(ssid: String, password: String?, wep: Boolean) {
        val cfg = WifiConfiguration()
        cfg.SSID = "\"$ssid\""
        when {
            password.isNullOrEmpty() -> cfg.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
            wep -> {
                cfg.wepKeys[0] = "\"$password\""
                cfg.wepTxKeyIndex = 0
                cfg.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
                cfg.allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.OPEN)
            }
            else -> {
                cfg.preSharedKey = "\"$password\""
                cfg.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
            }
        }

        // إزالة الإعداد القديم لنفس الشبكة لتجنب التعارض
        wifi.configuredNetworks
            ?.filter { it.SSID == cfg.SSID }
            ?.forEach { wifi.removeNetwork(it.networkId) }

        val id = wifi.addNetwork(cfg)
        if (id == -1) {
            Toast.makeText(this, "تعذّر حفظ الشبكة", Toast.LENGTH_SHORT).show()
            return
        }
        wifi.disconnect()
        wifi.enableNetwork(id, true)
        wifi.reconnect()
        Toast.makeText(this, "جارٍ الاتصال بـ $ssid", Toast.LENGTH_SHORT).show()
        handler.postDelayed({ updateStatus() }, 4000L)
    }
}
