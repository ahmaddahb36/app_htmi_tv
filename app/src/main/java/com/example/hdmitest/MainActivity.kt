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

    private var inputs: List<TvInputInfo> = emptyList()
    private var currentIndex = 0
    private var gotVideo = false
    private var stepFinished = false
    private var timeoutRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvView = findViewById(R.id.tvView)
        tvLog = findViewById(R.id.tvLog)

        tvView.setCallback(object : TvView.TvInputCallback() {
            override fun onConnectionFailed(inputId: String) {
                if (gotVideo || stepFinished) return
                stepFinished = true
                appendLog("   ❌ ConnectionFailed")
                scheduleNext(1000)
            }

            override fun onDisconnected(inputId: String) {
                if (gotVideo || stepFinished) return
                stepFinished = true
                appendLog("   ⚠️ Disconnected")
                scheduleNext(1000)
            }

            override fun onVideoAvailable(inputId: String) {
                if (gotVideo) return
                gotVideo = true
                stepFinished = true
                cancelTimeout()
                appendLog("   ✅ VideoAvailable! اشتغلت الصورة على: $inputId")
                try {
                    tvView.setStreamVolume(0f) // كتم الصوت بعد نجاح الصورة
                } catch (e: Exception) {
                    appendLog("   ⚠️ Volume error: ${e.message}")
                }
            }

            override fun onVideoUnavailable(inputId: String, reason: Int) {
                if (gotVideo || stepFinished) return
                appendLog("   ⚠️ VideoUnavailable (reason: $reason)")
                // لا ننتقل فوراً لأن بعض الشاشات ترسل reason=1 لحظياً قبل ظهور الصورة
            }
        })

        loadInputsAndStart()
    }

    private fun loadInputsAndStart() {
        val manager = getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
        if (manager == null) {
            appendLog("❌ الجهاز لا يدعم TvInputManager")
            return
        }

        val allInputs = manager.tvInputList
        if (allInputs.isEmpty()) {
            appendLog("❌ القائمة فارغة (no TV inputs found)")
            return
        }

        // نرتب المداخل بحيث تبدأ بمداخل HDMI أولاً ثم الباقي
        inputs = allInputs.sortedByDescending { it.type == TvInputInfo.TYPE_HDMI }

        appendLog("تم العثور على ${inputs.size} مداخل — جاري تجربتها بالترتيب:\n")
        currentIndex = 0
        testNextInput()
    }

    private fun testNextInput() {
        if (gotVideo) return

        if (currentIndex >= inputs.size) {
            appendLog("\n🏁 انتهى فحص كل المداخل ولم يعمل أي مدخل فيديو.")
            return
        }

        val info = inputs[currentIndex]
        val label = info.loadLabel(this)?.toString() ?: "No Label"
        val typeStr = if (info.type == TvInputInfo.TYPE_HDMI) "HDMI" else "TYPE_${info.type}"
        val inputId = info.id
        val channelUri = TvContract.buildChannelUriForPassthroughInput(inputId)

        stepFinished = false
        cancelTimeout()

        appendLog("▶ [${currentIndex + 1}/${inputs.size}] $typeStr - $label")

        try {
            tvView.reset()
            tvView.tune(inputId, channelUri)
        } catch (e: Exception) {
            stepFinished = true
            appendLog("   ❌ Exception: ${e.message}")
            scheduleNext(1000)
            return
        }

        // مهلة 6 ثواني لكل مدخل
        timeoutRunnable = Runnable {
            if (!gotVideo && !stepFinished) {
                stepFinished = true
                appendLog("   ⏱ لا يوجد رد/صورة بعد 6 ثواني، جاري الانتقال للمدخل التالي...")
                scheduleNext(500)
            }
        }
        handler.postDelayed(timeoutRunnable!!, 6000)
    }

    private fun scheduleNext(delayMs: Long) {
        cancelTimeout()
        currentIndex++
        handler.postDelayed({ testNextInput() }, delayMs)
    }

    private fun cancelTimeout() {
        timeoutRunnable?.let { handler.removeCallbacks(it) }
        timeoutRunnable = null
    }

    private fun appendLog(msg: String) {
        Log.d(tag, msg)
        runOnUiThread {
            tvLog.append("\n$msg")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cancelTimeout()
        handler.removeCallbacksAndMessages(null)
        tvView.reset()
    }
}
