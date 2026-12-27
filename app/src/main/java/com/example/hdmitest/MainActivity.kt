package com.example.hdmitest

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private var libVlc: LibVLC? = null
    private val players = mutableListOf<MediaPlayer>()
    private val handler = Handler(Looper.getMainLooper())
    private var pinBuffer = StringBuilder()
    private val prayerTimes = mutableMapOf<String, String>()
    private var lastAdhanKey = ""

    private lateinit var tvDateTime: TextView
    private lateinit var tvPrayerBar: TextView
    private lateinit var tvNextPrayerBadge: TextView
    private lateinit var tvPortBadge: TextView
    private lateinit var tvDvrStatus: TextView
    private lateinit var tvAdhanBanner: TextView

    private val prefs by lazy { getSharedPreferences("sha_tv_prefs", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvDateTime = findViewById(R.id.tvDateTime)
        tvPrayerBar = findViewById(R.id.tvPrayerBar)
        tvNextPrayerBadge = findViewById(R.id.tvNextPrayerBadge)
        tvPortBadge = findViewById(R.id.tvPortBadge)
        tvDvrStatus = findViewById(R.id.tvDvrStatus)
        tvAdhanBanner = findViewById(R.id.tvAdhanBanner)
        findViewById<TextView>(R.id.btnSettings).setOnClickListener {
    showSettingsDialog()
}


        startCameras()
        startQuranService()
        fetchPrayerTimes()
        startClockLoop()
    }

    private fun startCameras() {
        releaseCameras()
        val ip = prefs.getString("ip", "192.168.1.50") ?: "192.168.1.50"
        val port = prefs.getString("port", "554") ?: "554"
        val user = prefs.getString("user", "admin") ?: "admin"
        val pass = prefs.getString("pass", "123456") ?: "123456"

        tvPortBadge.text = "RTSP: $port"
        tvDvrStatus.text = "● $ip"

        val camIds = listOf(R.id.cam1, R.id.cam2, R.id.cam3, R.id.cam4, R.id.cam5, R.id.cam6, R.id.cam7)
        val options = arrayListOf("--rtsp-tcp", "--network-caching=400", "--no-audio")
        libVlc = LibVLC(this, options)

        camIds.forEachIndexed { index, viewId ->
            val layout = findViewById<VLCVideoLayout>(viewId)
            val ch = index + 1
            // الكاميرا الأولى بث أساسي (01)، والبقية بث فرعي (02) لتخفيف الحمل على الشاشة
            val streamCode = if (ch == 1) "101" else "${ch}02"
            val url = "rtsp://$user:$pass@$ip:$port/Streaming/Channels/$streamCode"

            val mp = MediaPlayer(libVlc)
            mp.attachViews(layout, null, false, false)
            val media = Media(libVlc, Uri.parse(url))
            media.setHWDecoderEnabled(true, false)
            media.addOption(":network-caching=400")
            media.addOption(":rtsp-tcp")
            mp.media = media
            media.release()
            mp.play()
            players.add(mp)
        }
    }

    private fun releaseCameras() {
        players.forEach {
            try { it.stop(); it.detachViews(); it.release() } catch (_: Exception) {}
        }
        players.clear()
        try { libVlc?.release() } catch (_: Exception) {}
        libVlc = null
    }

    private fun startQuranService() {
        val radioUrl = prefs.getString(
            "audio_url",
            "http://backup.qurango.net/radio/abdulbasit_abdulsamad_mojawwad/mp3"
        )
        val intent = Intent(this, QuranService::class.java).apply {
            putExtra("URL", radioUrl)
            putExtra("ACTION", "PLAY")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
        else startService(intent)
    }

    private fun fetchPrayerTimes() {
        val city = prefs.getString("city", "Jerash") ?: "Jerash"
        thread {
            try {
                val res = URL("https://api.aladhan.com/v1/timingsByCity?city=$city&country=Jordan&method=4").readText()
                val timings = JSONObject(res).getJSONObject("data").getJSONObject("timings")
                prayerTimes["الفجر"] = timings.getString("Fajr").take(5)
                prayerTimes["الظهر"] = timings.getString("Dhuhr").take(5)
                prayerTimes["العصر"] = timings.getString("Asr").take(5)
                prayerTimes["المغرب"] = timings.getString("Maghrib").take(5)
                prayerTimes["العشاء"] = timings.getString("Isha").take(5)
                runOnUiThread {
                    tvPrayerBar.text =
                        "الفجر ${prayerTimes["الفجر"]}  |  الظهر ${prayerTimes["الظهر"]}  |  العصر ${prayerTimes["العصر"]}  |  المغرب ${prayerTimes["المغرب"]}  |  العشاء ${prayerTimes["العشاء"]}"
                }
            } catch (_: Exception) {}
        }
    }

    private fun startClockLoop() {
        val fmt = SimpleDateFormat("hh:mm a - yyyy/MM/dd", Locale("ar"))
        val hmFmt = SimpleDateFormat("HH:mm", Locale.US)
        val runnable = object : Runnable {
            override fun run() {
                val now = Date()
                tvDateTime.text = fmt.format(now)
                val curHm = hmFmt.format(now)
                updateCountdownAndAdhan(curHm)
                handler.postDelayed(this, 10000)
            }
        }
        handler.post(runnable)
    }

    private fun updateCountdownAndAdhan(curHm: String) {
        if (prayerTimes.isEmpty()) return
        val curMin = toMinutes(curHm)
        var nextName = ""
        var nextDiff = Int.MAX_VALUE

        for ((name, time) in prayerTimes) {
            if (curHm == time && lastAdhanKey != "$name-$curHm") {
                lastAdhanKey = "$name-$curHm"
                showAdhanBanner(name)
            }
            val diff = toMinutes(time) - curMin
            if (diff in 1 until nextDiff) {
                nextDiff = diff
                nextName = name
            }
        }
        tvNextPrayerBadge.text = if (nextName.isNotEmpty()) {
            "باقي لـ$nextName: ${nextDiff / 60}س ${nextDiff % 60}د"
        } else {
            "الصلاة القادمة: الفجر"
        }
    }

    private fun showAdhanBanner(name: String) {
        tvAdhanBanner.text = "حان الآن موعد أذان $name"
        tvAdhanBanner.visibility = View.VISIBLE
        handler.postDelayed({ tvAdhanBanner.visibility = View.GONE }, 180000)
    }

    private fun toMinutes(hm: String): Int {
        val parts = hm.split(":")
        return parts[0].toInt() * 60 + parts[1].toInt()
    }

    // الإعدادات المخفية بالريموت (اكتب 2580)
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
            pinBuffer.append(keyCode - KeyEvent.KEYCODE_0)
            if (pinBuffer.length > 4) pinBuffer.deleteCharAt(0)
            val savedPin = prefs.getString("pin", "2580") ?: "2580"
            if (pinBuffer.toString() == savedPin) {
                pinBuffer.clear()
                showSettingsDialog()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun showSettingsDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        fun field(hint: String, key: String, def: String, secret: Boolean = false): EditText {
            return EditText(this).apply {
                this.hint = hint
                setText(prefs.getString(key, def))
                if (secret) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                layout.addView(this)
            }
        }

        val etIp = field("DVR IP (مثال 192.168.1.50)", "ip", "192.168.1.50")
        val etPort = field("RTSP Port (554)", "port", "554")
        val etUser = field("Username (admin)", "user", "admin")
        val etPass = field("Password", "pass", "123456", true)
        val etAudio = field("رابط إذاعة القرآن أو الصوت", "audio_url", "http://backup.qurango.net/radio/abdulbasit_abdulsamad_mojawwad/mp3")
        val etPin = field("الرقم السري للإعدادات", "pin", "2580")

        AlertDialog.Builder(this)
            .setTitle("إعدادات مشغل شعشاعة")
            .setView(layout)
            .setPositiveButton("حفظ وتشغيل") { _, _ ->
                prefs.edit()
                    .putString("ip", etIp.text.toString().trim())
                    .putString("port", etPort.text.toString().trim())
                    .putString("user", etUser.text.toString().trim())
                    .putString("pass", etPass.text.toString().trim())
                    .putString("audio_url", etAudio.text.toString().trim())
                    .putString("pin", etPin.text.toString().trim())
                    .apply()
                Toast.makeText(this, "تم الحفظ، جاري إعادة الاتصال...", Toast.LENGTH_SHORT).show()
                startCameras()
                startQuranService()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        releaseCameras()
        super.onDestroy()
    }
}
