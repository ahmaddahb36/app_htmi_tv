package com.example.hdmitest

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xFF111111.toInt())
            setPadding(64, 64, 64, 64)
        }

        val status = TextView(this).apply {
            text = "اضغط تشغيل، ثم حوّل بالريموت إلى HDMI 1"
            setTextColor(0xFF00FF66.toInt())
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 48)
        }

        val btnStart = Button(this).apply {
            text = "▶ تشغيل القرآن بالخلفية"
            textSize = 18f
            setOnClickListener {
                val intent = Intent(this@MainActivity, QuranService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
                status.text = "✅ شغال بالخلفية الآن — حوّل إلى HDMI 1 بالريموت"
            }
        }

        val btnStop = Button(this).apply {
            text = "⏹ إيقاف"
            textSize = 18f
            setOnClickListener {
                stopService(Intent(this@MainActivity, QuranService::class.java))
                status.text = "تم إيقاف التشغيل"
            }
        }

        val btnParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(0, 16, 0, 16)
        }

        layout.addView(status)
        layout.addView(btnStart, btnParams)
        layout.addView(btnStop, btnParams)

        setContentView(layout)
    }
}
