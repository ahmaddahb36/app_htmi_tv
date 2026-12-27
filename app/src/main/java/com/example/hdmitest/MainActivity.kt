package com.example.hdmitest

import android.content.Context
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.media.tv.TvView
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var tvView: TvView
    private lateinit var tvLog: TextView
    private val tag = "HDMI_TEST"
    private val handler = Handler(Looper.getMainLooper())
    private var gotCallback = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvView = findViewById(R.id.tvView)
        tvLog = findViewById(R.id.tvLog)

        tvView.setCallback(object : TvView.TvInputCallback() {
            override fun onConnectionFailed(inputId: String) {
                gotCallback = true
                appendLog("❌ ConnectionFailed: $inputId")
            }

            override fun onDisconnected(inputId: String) {
                gotCallback = true
                appendLog("⚠️ Disconnected: $inputId")
            }

            override fun onVideoAvailable(inputId: String) {
                gotCallback = true
                appendLog("✅ VideoAvailable! الصورة اشتغلت من: $inputId")
                try {
                    tvView.setStreamVolume(0f) // كتم صوت HDMI بعد نجاح تشغيل الصورة
                } catch (e: Exception) {
                    appendLog("⚠️ Volume error: ${e.message}")
                }
            }

            override fun onVideoUnavailable(inputId: String, reason: Int) {
                gotCallback = true
                appendLog("⚠️ VideoUnavailable ($inputId) reason code: $reason")
            }
        })

        checkAndTuneHdmi()
    }

    private fun checkAndTuneHdmi() {
        val manager = getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
        if (manager == null) {
            appendLog("❌ الجهاز لا يدعم TvInputManager")
            return
        }

        val inputs = manager.tvInputList
        if (inputs.isEmpty()) {
            appendLog("❌ القائمة فارغة (no TV inputs found)")
            return
        }

        appendLog("تم العثور على ${inputs.size} مداخل:")

        var targetHdmi: TvInputInfo? = null

        for (info in inputs) {
            val label = info.loadLabel(this)?.toString() ?: "No Label"
            val isHdmi = info.type == TvInputInfo.TYPE_HDMI
            val typeStr = if (isHdmi) "HDMI" else "TYPE_${info.type}"

            appendLog("• [$typeStr] $label\n  ID: ${info.id}")

            if (isHdmi) {
                if (targetHdmi == null || label.contains("1") || info.id.contains("HDMI1", true)) {
                    targetHdmi = info
                }
            }
        }

        if (targetHdmi != null) {
            val inputId = targetHdmi.id
            val channelUri = TvContract.buildChannelUriForPassthroughInput(inputId)

            appendLog("\n▶ جاري تجربة تشغيل: ${targetHdmi.loadLabel(this)} ($inputId)")
            try {
                gotCallback = false
                tvView.reset()
                tvView.tune(inputId, channelUri)

                // تنبيه بعد 8 ثواني إذا لم يصل أي رد من نظام الشاشة
                handler.postDelayed({
                    if (!gotCallback) {
                        appendLog("\n⏱ لا يوجد رد من النظام بعد 8 ثواني (احتمال صلاحيات DroidLogic مقفولة أو لا توجد إشارة على HDMI1)")
                    }
                }, 8000)
            } catch (e: Exception) {
                appendLog("❌ خطأ أثناء تشغيل tune: ${e.message}")
            }
        } else {
            appendLog("\n❌ لم يتم العثور على مدخل من نوع TYPE_HDMI")
        }
    }

    private fun appendLog(msg: String) {
        Log.d(tag, msg)
        runOnUiThread {
            tvLog.append("\n$msg")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        tvView.reset()
    }
}
