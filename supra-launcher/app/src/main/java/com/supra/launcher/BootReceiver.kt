package com.supra.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * يشغّل الـ Launcher عند تشغيل التلفاز.
 * كثير من أجهزة Supra تعرض في قائمة "App auto start" التطبيقات التي لها
 * مستقبِل لحدث الإقلاع، لذلك يظهر هذا التطبيق هناك ويمكن تفعيله من القائمة.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == "android.intent.action.QUICKBOOT_POWERON") {
            try {
                context.startActivity(
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e: Exception) {
                // تجاهل: بعض أجهزة الإقلاع تمنع بدء النشاط مباشرة
            }
        }
    }
}
