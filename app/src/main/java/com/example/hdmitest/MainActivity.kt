package com.example.hdmitest

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.annotation.SuppressLint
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
import android.view.animation.AccelerateDecelerateInterpolator
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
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
    private val animators = mutableListOf<ValueAnimator>()
    private val handler = Handler(Looper.getMainLooper())
    private var pinBuffer = StringBuilder()
    private val prayerTimes = mutableMapOf<String, String>()
    private var lastAdhanKey = ""

    private lateinit var tvDateTime: TextView
    private lateinit var tvPrayerBar: TextView
    private lateinit var tvNextPrayerBadge: TextView
    private lateinit var tvAudioStatus: TextView
    private lateinit var tvAdhanBanner: TextView
    private lateinit var ytWebView: WebView

    private val defaultQuranUrl = "http://backup.qurango.net/radio/abdulbasit_abdulsamad_mojawwad/mp3"
    private val prefs by lazy { getSharedPreferences("sha_tv_prefs", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvDateTime = findViewById(R.id.tvDateTime)
        tvPrayerBar = findViewById(R.id.tvPrayerBar)
        tvNextPrayerBadge = findViewById(R.id.tvNextPrayerBadge)
        tvAudioStatus = findViewById(R.id.tvAudioStatus)
        tvAdhanBanner = findViewById(R.id.tvAdhanBanner)
        ytWebView = findViewById(R.id.ytWebView)

        setupYouTubeWebView()

        findViewById<TextView>(R.id.btnSettings).setOnClickListener {
            showSettingsDialog()
        }

        startAnimations()
        startCameras()
        applyAudioSource()
        fetchPrayerTimes()
        startClockLoop()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupYouTubeWebView() {
        ytWebView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
        }
        ytWebView.webChromeClient = WebChromeClient()
        ytWebView.webViewClient = WebViewClient()
    }

    private fun startAnimations() {
        // حركة أعمدة الصوت (Equalizer)
        val eqIds = listOf(R.id.eqBar1, R.id.eqBar2, R.id.eqBar3, R.id.eqBar4, R.id.eqBar5)
        val durations = listOf(420L, 580L, 360L, 510L, 460L)
        eqIds.forEachIndexed { idx, id ->
            val bar = findViewById<View>(id)
            bar.pivotY = 16f
            val anim = ObjectAnimator.ofFloat(bar, "scaleY", 0.25f, 1.0f, 0.45f, 0.9f).apply {
                duration = durations[idx]
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
                start()
            }
            animators.add(anim)
        }

        // نبض خفيف على شارات LIVE
        val dotIds = listOf(
            R.id.liveDot1, R.id.liveDot2, R.id.liveDot3,
            R.id.liveDot4, R.id.liveDot5, R.id.liveDot6, R.id.liveDot7
        )
        dotIds.forEachIndexed { idx, id ->
            val dot = findViewById<View>(id)
            val anim = ObjectAnimator.ofFloat(dot, "alpha", 1.0f, 0.45f).apply {
                duration = 950L + (idx * 60L)
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
            }
            animators.add(anim)
        }

        // نبض هادئ على شعار المحل
        val logo = findViewById<View>(R.id.ivLogo)
        val scaleAnim = ObjectAnimator.ofPropertyValuesHolder(
            logo,
            PropertyValuesHolder.ofFloat("scaleX", 1.0f, 1.05f),
            PropertyValuesHolder.ofFloat("scaleY", 1.0f, 1.05f)
        ).apply {
            duration = 2200L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
        animators.add(scaleAnim)
    }

    private fun startCameras() {
        releaseCameras()
        val ip = prefs.getString("ip", "192.168.1.50") ?: "192.168.1.50"
        val port = prefs.getString("port", "554") ?: "554"
        val user = prefs.getString("user", "admin") ?: "admin"
        val pass = prefs.getString("pass", "123456") ?: "123456"

        val camIds = listOf(R.id.cam1, R.id.cam2, R.id.cam3, R.id.cam4, R.id.cam5, R.id.cam6, R.id.cam7)
        val options = arrayListOf("--rtsp-tcp", "--network-caching=400", "--no-audio")
        libVlc = LibVLC(this, options)

        camIds.forEachIndexed { index, viewId ->
            val layout = findViewById<VLCVideoLayout>(viewId)
            val ch = index + 1
            val defaultUrl = "rtsp://$user:$pass@$ip:$port/Streaming/Channels/${if (ch == 1) "101" else "${ch}02"}"
            val savedUrl = prefs.getString("cam_url_$ch", "")?.trim()
            val finalUrl = if (!savedUrl.isNullOrEmpty()) savedUrl else defaultUrl

            val mp = MediaPlayer(libVlc)
            mp.attachViews(layout, null, false, false)
            val media = Media(libVlc, Uri.parse(finalUrl))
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

    private fun applyAudioSource() {
        val useQuran = prefs.getBoolean("use_quran_radio", true)
        val customUrl = prefs.getString("custom_audio_url", "")?.trim() ?: ""

        if (useQuran) {
            ytWebView.loadUrl("about:blank")
            startQuranService(defaultQuranUrl)
            tvAudioStatus.text = "إذاعة القرآن الكريم - بث مباشر"
        } else if (customUrl.isNotEmpty()) {
            val ytId = extractYouTubeId(customUrl)
            if (ytId != null) {
                stopQuranService()
                val embedHtml = """
                    <html><body style="margin:0;padding:0;background:#000;">
                    <iframe width="100%" height="100%" src="https://www.youtube.com/embed/$ytId?autoplay=1&playsinline=1"
                    frameborder="0" allow="autoplay; encrypted-media"></iframe>
                    </body></html>
                """.trimIndent()
                ytWebView.loadDataWithBaseURL("https://www.youtube.com", embedHtml, "text/html", "UTF-8", null)
                tvAudioStatus.text = "YouTube - تشغيل في الخلفية"
            } else {
                ytWebView.loadUrl("about:blank")
                startQuranService(customUrl)
                tvAudioStatus.text = "بث صوتي مخصص"
            }
        } else {
            ytWebView.loadUrl("about:blank")
            stopQuranService()
            tvAudioStatus.text = "الصوت متوقف"
        }
    }

    private fun extractYouTubeId(url: String): String? {
        val regex = Regex("(?:youtube\\.com/(?:watch\\?v=|embed/|live/)|youtu\\.be/)([A-Za-z0-9_-]{11})")
        return regex.find(url)?.groupValues?.get(1)
    }

    private fun startQuranService(url: String) {
        val intent = Intent(this, QuranService::class.java).apply {
            putExtra("URL", url)
            putExtra("ACTION", "PLAY")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
        else startService(intent)
    }

    private fun stopQuranService() {
        val intent = Intent(this, QuranService::class.java).apply {
            putExtra("ACTION", "STOP")
        }
        startService(intent)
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
        // أرقام إنجليزية دائماً (Locale.US)
        val fmt = SimpleDateFormat("hh:mm a - yyyy/MM/dd", Locale.US)
        val hmFmt = SimpleDateFormat("HH:mm", Locale.US)
        val runnable = object : Runnable {
            override fun run() {
                val now = Date()
                tvDateTime.text = fmt.format(now)
                updateCountdownAndAdhan(hmFmt.format(now))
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
            "باقي لـ$nextName: ${nextDiff / 60}h ${nextDiff % 60}m"
        } else {
            "الصلاة القادمة: الفجر"
        }
    }

    private fun showAdhanBanner(name: String) {
        tvAdhanBanner.text = "حان الآن موعد أذان $name"
        tvAdhanBanner.alpha = 0f
        tvAdhanBanner.visibility = View.VISIBLE
        tvAdhanBanner.animate().alpha(1f).setDuration(600).start()
        handler.postDelayed({
            tvAdhanBanner.animate().alpha(0f).setDuration(600).withEndAction {
                tvAdhanBanner.visibility = View.GONE
            }.start()
        }, 180000)
    }

    private fun toMinutes(hm: String): Int {
        val parts = hm.split(":")
        return parts[0].toInt() * 60 + parts[1].toInt()
    }

    // الإعدادات المخفية بالريموت (2580)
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
        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 16)
        }
        scroll.addView(layout)

        fun field(hint: String, key: String, def: String, secret: Boolean = false): EditText {
            return EditText(this).apply {
                this.hint = hint
                setText(prefs.getString(key, def))
                if (secret) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                layout.addView(this)
            }
        }

        val etIp = field("DVR IP (مثال 192.168.1.50)", "ip", "192.168.1.50")
        val etPort = field("Port (554)", "port", "554")
        val etUser = field("Username (admin)", "user", "admin")
        val etPass = field("Password", "pass", "123456", true)

        // روابط مستقلة لكل كاميرا (1 إلى 7)
        val camFields = (1..7).map { ch ->
            field("رابط الكاميرا $ch (اختياري - يترك فارغاً لاستخدام الـ IP أعلاه)", "cam_url_$ch", "")
        }

        // خيار إذاعة القرآن الكريم (CheckBox) + رابط يوتيوب أو بث مخصص
        val cbQuran = CheckBox(this).apply {
            text = "تشغيل إذاعة القرآن الكريم"
            isChecked = prefs.getBoolean("use_quran_radio", true)
            layout.addView(this)
        }
        val etCustomAudio = field("رابط YouTube أو بث MP3 بديل (يعمل عند إلغاء علامة القرآن)", "custom_audio_url", "")
        val etPin = field("الرقم السري للإعدادات", "pin", "2580")

        AlertDialog.Builder(this)
            .setTitle("إعدادات مشغل شعشاعة")
            .setView(scroll)
            .setPositiveButton("حفظ وتشغيل") { _, _ ->
                val editor = prefs.edit()
                    .putString("ip", etIp.text.toString().trim())
                    .putString("port", etPort.text.toString().trim())
                    .putString("user", etUser.text.toString().trim())
                    .putString("pass", etPass.text.toString().trim())
                    .putBoolean("use_quran_radio", cbQuran.isChecked)
                    .putString("custom_audio_url", etCustomAudio.text.toString().trim())
                    .putString("pin", etPin.text.toString().trim())

                camFields.forEachIndexed { idx, et ->
                    editor.putString("cam_url_${idx + 1}", et.text.toString().trim())
                }
                editor.apply()

                Toast.makeText(this, "تم الحفظ، جاري التحديث...", Toast.LENGTH_SHORT).show()
                startCameras()
                applyAudioSource()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        animators.forEach { it.cancel() }
        ytWebView.destroy()
        releaseCameras()
        super.onDestroy()
    }
}
