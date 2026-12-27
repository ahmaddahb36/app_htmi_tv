package com.example.hdmitest

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.tv.TvContract
import android.media.tv.TvView
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var tvView: TvView
    private lateinit var tvLog: TextView
    private val hdmi1Id = "com.droidlogic.tvinput/.services.Hdmi1InputService/HW5"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // جعل خلفية النافذة شفافة حتى تظهر طبقة فيديو الـ HDMI خلفها
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setContentView(R.layout.activity_main)

        tvView = findViewById(R.id.tvView)
        tvLog = findViewById(R.id.tvLog)

        tvView.setCallback(object : TvView.TvInputCallback() {
            override fun onConnectionFailed(inputId: String) {
                tvLog.text = "❌ ConnectionFailed: $inputId"
            }

            override fun onDisconnected(inputId: String) {
                tvLog.text = "⚠️ Disconnected: $inputId"
            }

            override fun onVideoAvailable(inputId: String) {
                tvLog.text = "✅ HDMI1 شغال!"
                try {
                    tvView.setStreamVolume(0f)
                } catch (_: Exception) {}
            }

            override fun onVideoUnavailable(inputId: String, reason: Int) {
                tvLog.text = "⚠️ VideoUnavailable (reason: $reason)"
            }
        })

        val channelUri = TvContract.buildChannelUriForPassthroughInput(hdmi1Id)
        tvView.tune(hdmi1Id, channelUri)
    }

    override fun onDestroy() {
        super.onDestroy()
        tvView.reset()
    }
}
