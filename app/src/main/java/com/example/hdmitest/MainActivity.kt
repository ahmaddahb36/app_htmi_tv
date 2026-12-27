package com.example.hdmitest

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            // 1. فتح إعدادات أندرويد الافتراضية
            startActivity(Intent(Settings.ACTION_SETTINGS))
            finish()
        } catch (e: Exception) {
            try {
                // 2. بديل مباشر لحزمة إعدادات أندرويد الأصلية إذا تم حجب الافتراضية
                val intent = Intent()
                intent.setClassName("com.android.settings", "com.android.settings.Settings")
                startActivity(intent)
                finish()
            } catch (ex: Exception) {
                Toast.makeText(this, "تعذر فتح الإعدادات: ${ex.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
