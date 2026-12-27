package com.example.hdmitest

import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class CameraConfig(val name: String, val url: String)
private data class CameraStream(val vlc: LibVLC, val player: MediaPlayer, val index: Int)

class MainActivity : AppCompatActivity() {
    private val cameras = MutableList(5) { CameraConfig("كاميرا ${it + 1}", "") }
    private val streams = mutableListOf<CameraStream>()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var clockView: TextView
    private lateinit var statusView: TextView
    private lateinit var facilityView: TextView
    private lateinit var mainTile: FrameLayout
    private lateinit var sideTiles: List<FrameLayout>
    private var facilityName = "مركز المراقبة"
    private var lastReconnect = 0L

    private val clockTask = object : Runnable {
        override fun run() {
            if (::clockView.isInitialized) {
                clockView.text = SimpleDateFormat("EEEE  yyyy/MM/dd  HH:mm:ss", Locale("ar")).format(Date())
            }
            handler.postDelayed(this, 1000)
        }
    }
    private val watchdogTask = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            if (now - lastReconnect > 12000 && streams.any { !it.player.isPlaying }) {
                lastReconnect = now
                streams.filter { !it.player.isPlaying }.forEach { try { it.player.play() } catch (_: Exception) {} }
            }
            handler.postDelayed(this, 12000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUi()
        loadSettings()
        buildDashboard()
        handler.post(clockTask)
        handler.postDelayed(watchdogTask, 12000)
        startStreams()
    }

    private fun securePrefs() = EncryptedSharedPreferences.create(
        this, "ha_cctv_secure",
        MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    private fun loadSettings() {
        try {
            val prefs = securePrefs()
            facilityName = prefs.getString("facility", facilityName) ?: facilityName
            val arr = JSONArray(prefs.getString("cameras", "[]") ?: "[]")
            for (i in 0 until minOf(arr.length(), cameras.size)) {
                val item = arr.getJSONObject(i)
                cameras[i] = CameraConfig(item.optString("name", "كاميرا ${i + 1}"), item.optString("url", ""))
            }
        } catch (_: Exception) { }
    }

    private fun saveSettings() {
        val arr = JSONArray()
        cameras.forEach { arr.put(JSONObject().put("name", it.name).put("url", it.url)) }
        securePrefs().edit().putString("facility", facilityName).putString("cameras", arr.toString()).apply()
    }

    private fun hideSystemUi() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun buildDashboard() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(10))
            setBackgroundColor(0xFF07111D.toInt())
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL }
        facilityView = TextView(this).apply {
            text = facilityName; textSize = 24f; setTextColor(0xFFF3F7FC.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        clockView = TextView(this).apply {
            textSize = 17f; setTextColor(0xFFB7C9DA.toInt()); gravity = Gravity.CENTER
        }
        val settings = Button(this).apply {
            text = "الإعدادات"; textSize = 15f; isFocusable = true
            setOnClickListener { showSettings() }
        }
        header.addView(facilityView, LinearLayout.LayoutParams(0, -2, 1.2f))
        header.addView(clockView, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(settings)
        root.addView(header)

        statusView = TextView(this).apply {
            text = "نظام مراقبة الكاميرات"; textSize = 13f
            setTextColor(0xFF59D6AE.toInt()); setPadding(0, dp(5), 0, dp(8))
        }
        root.addView(statusView)

        val body = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_LTR }
        mainTile = createTile(0)
        body.addView(mainTile, LinearLayout.LayoutParams(0, -1, 1.65f).apply { setMargins(dp(4), dp(3), dp(8), dp(3)) })
        val side = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sideTiles = (1..4).map { createTile(it) }
        val tiles = sideTiles
        row1.addView(tiles[0], LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(6)) })
        row1.addView(tiles[1], LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(6)) })
        row2.addView(tiles[2], LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(3), dp(6), dp(3), dp(3)) })
        row2.addView(tiles[3], LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(3), dp(6), dp(3), dp(3)) })
        side.addView(row1, LinearLayout.LayoutParams(-1, 0, 1f))
        side.addView(row2, LinearLayout.LayoutParams(-1, 0, 1f))
        body.addView(side, LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))

        val footer = TextView(this).apply {
            text = "HA AUTO CCTV  •  البث المحلي متاح دون إنترنت خارجي"
            textSize = 11f; setTextColor(0xFF73869B.toInt()); gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, 0)
        }
        root.addView(footer)
        setContentView(root)
    }

    private fun createTile(index: Int): FrameLayout {
        val tile = FrameLayout(this).apply {
            setBackgroundColor(0xFF132337.toInt())
            isFocusable = true
            isFocusableInTouchMode = true
            contentDescription = "كاميرا ${index + 1}"
        }
        val placeholder = TextView(this).apply {
            text = "لا يوجد بث"; textSize = 17f; setTextColor(0xFF91A5BA.toInt())
            gravity = Gravity.CENTER
        }
        tile.addView(placeholder, FrameLayout.LayoutParams(-1, -1))
        val label = TextView(this).apply {
            text = cameras[index].name; textSize = 14f; setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xCC07111D.toInt()); setPadding(dp(9), dp(6), dp(9), dp(6))
        }
        tile.addView(label, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        tile.tag = "tile_${index}"
        return tile
    }

    private fun refreshLabels() {
        val tiles = mutableListOf(mainTile)
        sideTiles.forEach { tiles.add(it) }
        tiles.forEachIndexed { i, tile ->
            val label = tile.getChildAt(tile.childCount - 1) as? TextView
            label?.text = cameras[i].name
        }
    }

    private fun startStreams() {
        stopStreams()
        val tiles = listOf(mainTile) + sideTiles
        cameras.forEachIndexed { index, camera ->
            if (camera.url.isBlank()) return@forEachIndexed
            try {
                val vlc = LibVLC(this, arrayListOf("--rtsp-tcp", "--network-caching=700", "--clock-jitter=0"))
                val player = MediaPlayer(vlc)
                val video = VLCVideoLayout(this)
                val tile = tiles[index]
                tile.addView(video, 0, FrameLayout.LayoutParams(-1, -1))
                player.attachViews(video, null, false, false)
                val media = Media(vlc, android.net.Uri.parse(camera.url))
                media.setHWDecoderEnabled(true, false)
                media.addOption(":rtsp-tcp")
                media.addOption(":network-caching=700")
                player.media = media
                media.release()
                player.play()
                streams.add(CameraStream(vlc, player, index))
            } catch (_: Exception) {
                statusView.text = "تعذر بدء بث إحدى الكاميرات — راجع رابط RTSP"
            }
        }
        val count = streams.size
        statusView.text = if (count == 0) "جاهز — أضف روابط RTSP من الإعدادات" else "عدد الكاميرات المضافة: $count  •  إعادة اتصال تلقائية"
    }

    private fun stopStreams() {
        streams.forEach {
            try { it.player.stop(); it.player.detachViews(); it.player.release(); it.vlc.release() } catch (_: Exception) {}
        }
        streams.clear()
        if (::mainTile.isInitialized) {
            (listOf(mainTile) + sideTiles).forEach { tile ->
                for (i in tile.childCount - 1 downTo 0) {
                    if (tile.getChildAt(i) is VLCVideoLayout) tile.removeViewAt(i)
                }
            }
        }
    }

    private fun showSettings() {
        val choices = arrayOf("اسم المنشأة", "الكاميرا الرئيسية", "الكاميرا 2", "الكاميرا 3", "الكاميرا 4", "الكاميرا 5", "إعادة تحميل البث")
        AlertDialog.Builder(this).setTitle("إعدادات النظام").setItems(choices) { _, which ->
            when (which) {
                0 -> editFacility()
                1 -> editCamera(0)
                in 2..5 -> editCamera(which - 1)
                6 -> startStreams()
            }
        }.setNegativeButton("إغلاق", null).show()
    }

    private fun editFacility() {
        val field = EditText(this).apply { setText(facilityName); hint = "اسم المنشأة" }
        AlertDialog.Builder(this).setTitle("اسم المنشأة").setView(field)
            .setPositiveButton("حفظ") { _, _ ->
                facilityName = field.text.toString().trim().ifBlank { "مركز المراقبة" }
                facilityView.text = facilityName
                saveSettings()
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun editCamera(index: Int) {
        val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val name = EditText(this).apply { hint = "اسم الكاميرا"; setText(cameras[index].name) }
        val url = EditText(this).apply {
            hint = "rtsp://user:password@192.168.1.10:554/stream"
            setText(cameras[index].url)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        form.addView(name)
        form.addView(url)
        AlertDialog.Builder(this).setTitle("إعداد الكاميرا ${index + 1}").setView(form)
            .setPositiveButton("حفظ") { _, _ ->
                cameras[index] = CameraConfig(name.text.toString().trim().ifBlank { "كاميرا ${index + 1}" }, url.text.toString().trim())
                saveSettings()
                refreshLabels()
                startStreams()
            }
            .setNeutralButton("حذف الرابط") { _, _ ->
                cameras[index] = CameraConfig("كاميرا ${index + 1}", "")
                saveSettings()
                refreshLabels()
                startStreams()
            }.setNegativeButton("إلغاء", null).show()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) { showSettings(); return true }
        return super.onKeyDown(keyCode, event)
    }

    override fun onResume() { super.onResume(); hideSystemUi() }
    override fun onDestroy() {
        handler.removeCallbacks(clockTask)
        handler.removeCallbacks(watchdogTask)
        stopStreams()
        super.onDestroy()
    }
}
