package com.example.hdmitest

import android.content.Context
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.media.tv.TvView
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var tvView: TvView
    private lateinit var tvLog: TextView
    private val tag = "HDMI_TEST"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvView = findViewById(R.id.tvView)
        tvLog = findViewById(R.id.tvLog)

        tvView.setCallback(object : TvView.TvInputCallback() {
            override fun onConnectionFailed(inputId: String) {
                appendLog("❌ ConnectionFailed: $inputId")
            }

            override fun onDisconnected(inputId: String) {
                appendLog("⚠️ Disconnected: $inputId")
            }

            override fun onVideoAvailable(inputId: String) {
                appendLog("✅ VideoAvailable! الصورة اشتغلت من: $inputId")
            }

            override fun onVideoUnavailable(inputId: String, reason: Int) {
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
                tvView.setStreamVolume(0f)
                tvView.tune(inputId, channelUri)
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
        tvView.reset()
    }
}
