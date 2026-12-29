package com.example.camsview

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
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
    private val reconnectRunnables = mutableMapOf<Int, Runnable>()
    private val animators = mutableListOf<ValueAnimator>()
    private val eqAnimators = mutableListOf<ValueAnimator>()
    private val dotAnimators = mutableListOf<ValueAnimator>()
    private val handler = Handler(Looper.getMainLooper())
    private var pinBuffer = StringBuilder()
    private val prayerTimes = mutableMapOf<String, String>()
    private var lastAdhanKey = ""
    private var isAudioPlaying = true
    private var isReleasing = false

    private lateinit var tvDay: TextView
    private lateinit var tvTime: TextView
    private lateinit var tvDate: TextView
    private lateinit var tvNextPrayerBadge: TextView
    private lateinit var tvAudioStatus: TextView
    private lateinit var tvAdhanBanner: TextView
    private lateinit var tvAzkar: TextView
    private lateinit var btnPlayPause: ImageView
    private lateinit var leftColumn: View
    private lateinit var rightColumn: View
    private lateinit var cam1Badge: TextView
    private lateinit var noSignal1Sub: TextView
    private val prayerViews = mutableMapOf<String, TextView>()

    // خريطة أرقام القنوات للوضع العادي (1 إلى 7)
    private val cameraStreams = listOf(
        "101",  // مكان 1 -> قناة 1
        "302",  // مكان 2 -> قناة 3
        "502",  // مكان 3 -> قناة 5
        "1402", // مكان 4 -> قناة 14
        "702",  // مكان 5 -> قناة 7
        "1102", // مكان 6 -> قناة 11
        "802"   // مكان 7 -> قناة 8
    )

    private val azkarList = listOf(
        "سبحان الله وبحمده، سبحان الله العظيم",
        "الحمد لله حمداً كثيراً طيباً مباركاً فيه",
        "لا إله إلا الله وحده لا شريك له، له الملك وله الحمد",
        "أستغفر الله العظيم وأتوب إليه",
        "اللهم صلِّ وسلِّم على نبينا محمد",
        "لا حول ولا قوة إلا بالله العلي العظيم",
        "سبحان الله، والحمد لله، ولا إله إلا الله، والله أكبر",
        "حسبي الله لا إله إلا هو عليه توكلت",
        "اللهم إنك عفو تحب العفو فاعفُ عنا",
        "ربنا آتنا في الدنيا حسنة وفي الآخرة حسنة وقنا عذاب النار"
    )
    private var azkarIndex = 0

    private val defaultQuranUrl = "http://backup.qurango.net/radio/abdulbasit_abdulsamad_mojawwad/mp3"
    private val prefs by lazy { getSharedPreferences("sha_tv_prefs", Context.MODE_PRIVATE) }

    private val surahReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val title = intent?.getStringExtra("TITLE") ?: return
            val index = intent.getIntExtra("SURAH_INDEX", 0)
            tvAudioStatus.text = title
            prefs.edit().putInt("surah_index", index).apply()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvDay = findViewById(R.id.tvDay)
        tvTime = findViewById(R.id.tvTime)
        tvDate = findViewById(R.id.tvDate)
        tvNextPrayerBadge = findViewById(R.id.tvNextPrayerBadge)
        tvAudioStatus = findViewById(R.id.tvAudioStatus)
        tvAdhanBanner = findViewById(R.id.tvAdhanBanner)
        tvAzkar = findViewById(R.id.tvAzkar)
        btnPlayPause = findViewById(R.id.btnPlayPause)
        leftColumn = findViewById(R.id.leftColumn)
        rightColumn = findViewById(R.id.rightColumn)
        cam1Badge = findViewById(R.id.cam1Badge)
        noSignal1Sub = findViewById(R.id.noSignal1Sub)

        prayerViews["الفجر"] = findViewById(R.id.prayerFajr)
        prayerViews["الظهر"] = findViewById(R.id.prayerDhuhr)
        prayerViews["العصر"] = findViewById(R.id.prayerAsr)
        prayerViews["المغرب"] = findViewById(R.id.prayerMaghrib)
        prayerViews["العشاء"] = findViewById(R.id.prayerIsha)

        findViewById<TextView>(R.id.btnSettings).setOnClickListener {
            showSettingsDialog()
        }

        btnPlayPause.setOnClickListener {
            toggleAudioPlayback()
        }

        val filter = IntentFilter(QuranService.ACTION_SURAH_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(surahReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(surahReceiver, filter)
        }

        startAnimations()
        startAzkarLoop()
        startCameras()
        applyAudioSource()
        fetchPrayerTimes()
        startClockLoop()
    }

    private fun startAzkarLoop() {
        tvAzkar.text = azkarList[azkarIndex]
        val runnable = object : Runnable {
            override fun run() {
                azkarIndex = (azkarIndex + 1) % azkarList.size
                tvAzkar.animate()
                    .alpha(0f)
                    .translationY(-8f)
                    .setDuration(450)
                    .withEndAction {
                        tvAzkar.text = azkarList[azkarIndex]
                        tvAzkar.translationY = 8f
                        tvAzkar.animate()
                            .alpha(1f)
                            .translationY(0f)
                            .setDuration(450)
                            .start()
                    }
                    .start()
                handler.postDelayed(this, 10000)
            }
        }
        handler.postDelayed(runnable, 10000)
    }

    private fun toggleAudioPlayback() {
        isAudioPlaying = !isAudioPlaying
        if (isAudioPlaying) {
            btnPlayPause.setImageResource(R.drawable.ic_pause)
            eqAnimators.forEach { it.resume() }
            val intent = Intent(this, QuranService::class.java).apply {
                putExtra("ACTION", "RESUME")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
            else startService(intent)
        } else {
            btnPlayPause.setImageResource(R.drawable.ic_play)
            eqAnimators.forEach { it.pause() }
            val intent = Intent(this, QuranService::class.java).apply {
                putExtra("ACTION", "PAUSE")
            }
            startService(intent)
        }
    }

    private fun startAnimations() {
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
            eqAnimators.add(anim)
            animators.add(anim)
        }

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

    private fun updateDotAnimations(isChannelZero: Boolean) {
        dotAnimators.forEach { it.cancel() }
        dotAnimators.clear()

        val dotIds = if (isChannelZero) {
            listOf(R.id.liveDot1)
        } else {
            listOf(
                R.id.liveDot1, R.id.liveDot2, R.id.liveDot3,
                R.id.liveDot4, R.id.liveDot5, R.id.liveDot6, R.id.liveDot7
            )
        }

        dotIds.forEachIndexed { idx, id ->
            val dot = findViewById<View>(id)
            val anim = ObjectAnimator.ofFloat(dot, "alpha", 1.0f, 0.45f).apply {
                duration = 950L + (idx * 60L)
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
            }
            dotAnimators.add(anim)
        }
    }

    private fun startCameras() {
        releaseCameras()
        isReleasing = false

        val displayMode = prefs.getString("display_mode", "CHANNEL_ZERO") ?: "CHANNEL_ZERO"
        val isChannelZero = displayMode == "CHANNEL_ZERO"

        val ip = prefs.getString("ip", "192.168.1.50") ?: "192.168.1.50"
        val port = prefs.getString("port", "554") ?: "554"
        val user = prefs.getString("user", "admin") ?: "admin"
        val pass = prefs.getString("pass", "Abed1970") ?: "Abed1970"

        val encUser = Uri.encode(user)
        val encPass = Uri.encode(pass)

        val options = arrayListOf(
            "--rtsp-tcp",
            "--no-audio",
            "--no-sub-autodetect-file",
            "--no-spu",
            "--no-osd",
            "--drop-late-frames",
            "--skip-frames",
            "--network-caching=450",
            "--clock-jitter=0",
            "--clock-synchro=0"
        )
        libVlc = LibVLC(this, options)
        updateDotAnimations(isChannelZero)

        if (isChannelZero) {
            // شاشة واحدة كبيرة تعرض البث المقسوم الجاهز مباشرة من الـ DVR بدون أي تقسيم في التطبيق
            leftColumn.visibility = View.GONE
            rightColumn.visibility = View.GONE
            cam1Badge.text = "CH 0"
            noSignal1Sub.text = "CHANNEL ZERO • لا توجد إشارة"

            val layout = findViewById<VLCVideoLayout>(R.id.cam1)
            val noSignalView = findViewById<View>(R.id.noSignal1)
            val liveDot = findViewById<TextView>(R.id.liveDot1)

            val chZeroStream = prefs.getString("ch_zero_stream", "001")?.trim().orEmpty().ifEmpty { "001" }
            val defaultChZeroUrl = "rtsp://$encUser:$encPass@$ip:$port/Streaming/Channels/$chZeroStream"
            val customChZeroUrl = prefs.getString("ch_zero_url", "")?.trim().orEmpty()
            val finalUrl = if (customChZeroUrl.isNotEmpty()) customChZeroUrl else defaultChZeroUrl

            startSinglePlayer(0, layout, noSignalView, liveDot, finalUrl)
        } else {
            // العرض العادي: شبكة الـ 7 كاميرات
            leftColumn.visibility = View.VISIBLE
            rightColumn.visibility = View.VISIBLE
            cam1Badge.text = "1"
            noSignal1Sub.text = "CAM 1 • لا توجد إشارة"

            val camIds = listOf(R.id.cam1, R.id.cam2, R.id.cam3, R.id.cam4, R.id.cam5, R.id.cam6, R.id.cam7)
            val noSignalIds = listOf(
                R.id.noSignal1, R.id.noSignal2, R.id.noSignal3,
                R.id.noSignal4, R.id.noSignal5, R.id.noSignal6, R.id.noSignal7
            )
            val liveDotIds = listOf(
                R.id.liveDot1, R.id.liveDot2, R.id.liveDot3,
                R.id.liveDot4, R.id.liveDot5, R.id.liveDot6, R.id.liveDot7
            )

            camIds.forEachIndexed { index, viewId ->
                val layout = findViewById<VLCVideoLayout>(viewId)
                val noSignalView = findViewById<View>(noSignalIds[index])
                val liveDot = findViewById<TextView>(liveDotIds[index])
                val slot = index + 1
                val streamId = cameraStreams[index]

                val defaultUrl = "rtsp://$encUser:$encPass@$ip:$port/Streaming/Channels/$streamId"
                val savedUrl = prefs.getString("cam_url_$slot", "")?.trim()
                val finalUrl = if (!savedUrl.isNullOrEmpty()) savedUrl else defaultUrl

                startSinglePlayer(slot, layout, noSignalView, liveDot, finalUrl)
            }
        }
    }

    private fun startSinglePlayer(
        slot: Int,
        layout: VLCVideoLayout,
        noSignalView: View,
        liveDot: TextView,
        finalUrl: String
    ) {
        setCameraStatus(noSignalView, liveDot, isLive = false)

        val mp = MediaPlayer(libVlc)
        mp.attachViews(layout, null, false, false)
        mp.setEventListener { event ->
            when (event.type) {
                MediaPlayer.Event.Playing,
                MediaPlayer.Event.Vout -> runOnUiThread {
                    cancelReconnect(slot)
                    setCameraStatus(noSignalView, liveDot, isLive = true)
                }
                MediaPlayer.Event.EncounteredError,
                MediaPlayer.Event.EndReached,
                MediaPlayer.Event.Stopped -> runOnUiThread {
                    setCameraStatus(noSignalView, liveDot, isLive = false)
                    if (!isReleasing) {
                        scheduleReconnect(slot, mp, finalUrl)
                    }
                }
            }
        }

        playStream(mp, finalUrl)
        players.add(mp)
    }

    private fun playStream(mp: MediaPlayer, url: String) {
        val vlc = libVlc ?: return
        try {
            val media = Media(vlc, Uri.parse(url))
            media.setHWDecoderEnabled(true, false)
            media.addOption(":rtsp-tcp")
            media.addOption(":network-caching=450")
            media.addOption(":clock-jitter=0")
            media.addOption(":clock-synchro=0")
            media.addOption(":drop-late-frames")
            media.addOption(":skip-frames")
            mp.media = media
            media.release()
            mp.play()
        } catch (_: Exception) {}
    }

    private fun scheduleReconnect(slot: Int, mp: MediaPlayer, url: String) {
        if (reconnectRunnables.containsKey(slot)) return
        val runnable = object : Runnable {
            override fun run() {
                reconnectRunnables.remove(slot)
                if (!isReleasing && libVlc != null) {
                    try {
                        mp.stop()
                    } catch (_: Exception) {}
                    playStream(mp, url)
                }
            }
        }
        reconnectRunnables[slot] = runnable
        handler.postDelayed(runnable, 5000)
    }

    private fun cancelReconnect(slot: Int) {
        reconnectRunnables.remove(slot)?.let { handler.removeCallbacks(it) }
    }

    private fun setCameraStatus(noSignalView: View, liveDot: TextView, isLive: Boolean) {
        if (isLive) {
            noSignalView.visibility = View.GONE
            liveDot.text = "● LIVE"
            liveDot.setTextColor(Color.parseColor("#4ADE80"))
        } else {
            noSignalView.visibility = View.VISIBLE
            liveDot.text = "● NO SIGNAL"
            liveDot.setTextColor(Color.parseColor("#EF4444"))
        }
    }

    private fun releaseCameras() {
        isReleasing = true
        reconnectRunnables.values.forEach { handler.removeCallbacks(it) }
        reconnectRunnables.clear()
        players.forEach {
            try { it.stop(); it.detachViews(); it.release() } catch (_: Exception) {}
        }
        players.clear()
        try { libVlc?.release() } catch (_: Exception) {}
        libVlc = null
    }

    private fun applyAudioSource() {
        val mode = prefs.getString("audio_mode", "MAHER") ?: "MAHER"
        val customUrl = prefs.getString("custom_audio_url", "")?.trim() ?: ""

        isAudioPlaying = true
        btnPlayPause.setImageResource(R.drawable.ic_pause)
        eqAnimators.forEach { it.resume() }

        when {
            mode == "MAHER" -> {
                val idx = prefs.getInt("surah_index", 0).coerceIn(0, QuranService.SURAHS.lastIndex)
                val intent = Intent(this, QuranService::class.java).apply {
                    putExtra("ACTION", "PLAY_MAHER")
                    putExtra("SURAH_INDEX", idx)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
                else startService(intent)
                tvAudioStatus.text = "سورة ${QuranService.SURAHS[idx]} - ماهر المعيقلي"
            }
            mode == "RADIO" -> {
                startQuranService(defaultQuranUrl)
                tvAudioStatus.text = "إذاعة القرآن الكريم - بث مباشر"
            }
            mode == "CUSTOM" && customUrl.isNotEmpty() -> {
                startQuranService(customUrl)
                tvAudioStatus.text = "بث صوتي مخصص"
            }
            else -> {
                stopQuranService()
                tvAudioStatus.text = "الصوت متوقف"
                isAudioPlaying = false
                btnPlayPause.setImageResource(R.drawable.ic_play)
                eqAnimators.forEach { it.pause() }
            }
        }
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
                    prayerTimes.forEach { (name, time) ->
                        prayerViews[name]?.text = "$name $time"
                    }
                    val hmFmt = SimpleDateFormat("HH:mm", Locale.US)
                    updateCountdownAndAdhan(hmFmt.format(Date()))
                }
            } catch (_: Exception) {}
        }
    }

    private fun startClockLoop() {
        val dayFmt = SimpleDateFormat("EEEE", Locale("ar"))
        val timeFmt = SimpleDateFormat("hh:mm a", Locale.US)
        val dateFmt = SimpleDateFormat("yyyy/MM/dd", Locale.US)
        val hmFmt = SimpleDateFormat("HH:mm", Locale.US)
        val runnable = object : Runnable {
            override fun run() {
                val now = Date()
                tvDay.text = dayFmt.format(now)
                tvTime.text = timeFmt.format(now)
                tvDate.text = dateFmt.format(now)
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

        if (nextName.isEmpty()) {
            val fajrTime = prayerTimes["الفجر"]
            if (fajrTime != null) {
                nextName = "الفجر"
                nextDiff = (24 * 60 - curMin) + toMinutes(fajrTime)
            }
        }

        tvNextPrayerBadge.text = if (nextName.isNotEmpty()) {
            "باقي لـ$nextName: ${nextDiff / 60}h ${nextDiff % 60}m"
        } else {
            "الصلاة القادمة: الفجر"
        }

        val highlightName = if (nextName.isNotEmpty()) nextName else "الفجر"
        prayerViews.forEach { (name, tv) ->
            if (name == highlightName) {
                tv.setBackgroundResource(R.drawable.bg_glass_gold)
                tv.setTextColor(Color.parseColor("#FFE082"))
            } else {
                tv.background = null
                tv.setTextColor(Color.parseColor("#E2E8F0"))
            }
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

        TextView(this).apply {
            text = "نوع عرض الكاميرات:"
            setTextColor(Color.BLACK)
            textSize = 15f
            setPadding(0, 0, 0, 8)
            layout.addView(this)
        }

        val currentMode = prefs.getString("display_mode", "CHANNEL_ZERO") ?: "CHANNEL_ZERO"
        val rgMode = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            layout.addView(this)
        }
        RadioButton(this).apply {
            id = View.generateViewId()
            text = "Channel Zero (شاشة واحدة مقسومة من الـ DVR - الأخف والأسرع)"
            isChecked = currentMode == "CHANNEL_ZERO"
            rgMode.addView(this)
        }
        val rbNormal = RadioButton(this).apply {
            id = View.generateViewId()
            text = "العادي (7 كاميرات منفصلة)"
            isChecked = currentMode == "NORMAL"
            rgMode.addView(this)
        }

        fun field(hint: String, key: String, def: String, secret: Boolean = false): EditText {
            return EditText(this).apply {
                this.hint = hint
                setText(prefs.getString(key, def))
                inputType = if (secret) {
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                } else {
                    InputType.TYPE_CLASS_TEXT
                }
                layout.addView(this)
            }
        }

        val etIp = field("DVR IP (مثال 192.168.1.50)", "ip", "192.168.1.50")
        val etPort = field("Port (554)", "port", "554")
        val etUser = field("Username (admin)", "user", "admin")
        val etPass = field("Password (Abed1970)", "pass", "Abed1970", false)

        val etChZeroStream = field("رقم قناة Channel Zero (الافتراضي 001 أو 1)", "ch_zero_stream", "001")
        val etChZeroUrl = field("رابط Channel Zero مخصص (اختياري)", "ch_zero_url", "")

        val camFields = (1..7).mapIndexed { idx, slot ->
            val streamId = cameraStreams[idx]
            field("رابط الكاميرا $slot في الوضع العادي (اختياري - افتراضي $streamId)", "cam_url_$slot", "")
        }

        Button(this).apply {
            val savedIdx = prefs.getInt("surah_index", 0).coerceIn(0, QuranService.SURAHS.lastIndex)
            text = "اختيار سورة (ماهر المعيقلي): ${savedIdx + 1}. ${QuranService.SURAHS[savedIdx]}"
            setOnClickListener {
                val labels = QuranService.SURAHS.mapIndexed { i, name -> "${i + 1}. $name" }.toTypedArray()
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("اختر السورة - ماهر المعيقلي")
                    .setItems(labels) { _, which ->
                        prefs.edit()
                            .putString("audio_mode", "MAHER")
                            .putInt("surah_index", which)
                            .apply()
                        text = "اختيار سورة (ماهر المعيقلي): ${which + 1}. ${QuranService.SURAHS[which]}"
                        applyAudioSource()
                    }
                    .show()
            }
            layout.addView(this)
        }

        val cbQuran = CheckBox(this).apply {
            text = "تشغيل إذاعة القرآن الكريم (بدل السور)"
            isChecked = prefs.getString("audio_mode", "MAHER") == "RADIO"
            layout.addView(this)
        }
        val etCustomAudio = field("رابط بث MP3 / AAC / M3U8 بديل (يعمل عند إلغاء الإذاعة)", "custom_audio_url", "")
        val etPin = field("الرقم السري للإعدادات", "pin", "2580")

        AlertDialog.Builder(this)
            .setTitle("إعدادات مشغل شعشاعة")
            .setView(scroll)
            .setPositiveButton("حفظ وتشغيل") { _, _ ->
                val customAudio = etCustomAudio.text.toString().trim()
                val newAudioMode = when {
                    cbQuran.isChecked -> "RADIO"
                    customAudio.isNotEmpty() -> "CUSTOM"
                    else -> "MAHER"
                }
                val newDisplayMode = if (rbNormal.isChecked) "NORMAL" else "CHANNEL_ZERO"

                val editor = prefs.edit()
                    .putString("display_mode", newDisplayMode)
                    .putString("ip", etIp.text.toString().trim())
                    .putString("port", etPort.text.toString().trim())
                    .putString("user", etUser.text.toString().trim())
                    .putString("pass", etPass.text.toString().trim())
                    .putString("ch_zero_stream", etChZeroStream.text.toString().trim().ifEmpty { "001" })
                    .putString("ch_zero_url", etChZeroUrl.text.toString().trim())
                    .putString("audio_mode", newAudioMode)
                    .putString("custom_audio_url", customAudio)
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
        dotAnimators.forEach { it.cancel() }
        try { unregisterReceiver(surahReceiver) } catch (_: Exception) {}
        releaseCameras()
        super.onDestroy()
    }
}
