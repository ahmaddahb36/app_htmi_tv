package com.example.hdmitest

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val log = StringBuilder()

        // 1. محاولة فتح مسارات الإعدادات الشائعة بالترتيب
        val intentsToTry = listOf(
            "com.android.tv.settings" to "com.android.tv.settings.MainSettings",
            "com.android.settings" to "com.android.settings.Settings",
            "com.android.settings" to "com.android.settings.DevelopmentSettings",
            "ACTION_DEV" to Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
            "ACTION_APPS" to Settings.ACTION_APPLICATION_SETTINGS
        )

        var opened = false
        for ((first, second) in intentsToTry) {
            try {
                val intent = if (first.startsWith("ACTION_")) {
                    Intent(second)
                } else {
                    Intent().setClassName(first, second)
                }
                startActivity(intent)
                opened = true
                log.append("✅ تم فتح: $first -> $second\n")
                break
            } catch (e: Exception) {
                log.append("❌ فشل: $first ($second)\n")
            }
        }

        // 2. إذا فشلت كلها، نطبع قائمة بكل حزم الإعدادات/النظام المثبتة
        if (!opened) {
            log.append("\n--- حزم الإعدادات والنظام الموجودة على الشاشة ---\n")
            val apps = packageManager.getInstalledApplications(0)
                .map { it.packageName }
                .filter {
                    it.contains("setting", true) ||
                    it.contains("droidlogic", true) ||
                    it.contains("tvinput", true) ||
                    it.contains("factory", true)
                }
                .sorted()

            if (apps.isEmpty()) {
                log.append("لم يتم العثور على حزم إعدادات.")
            } else {
                apps.forEach { log.append("• $it\n") }
            }
        }

        // عرض النتيجة مباشرة على الشاشة
        val scroll = ScrollView(this)
        val tv = TextView(this).apply {
            text = log.toString()
            setTextColor(0xFF00FF66.toInt())
            setBackgroundColor(0xFF000000.toInt())
            textSize = 14f
            setPadding(32, 32, 32, 32)
        }
        scroll.addView(tv)
        setContentView(scroll)
    }
}
