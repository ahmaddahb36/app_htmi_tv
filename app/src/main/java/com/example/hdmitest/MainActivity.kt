package com.example.hdmitest

import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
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

data class CameraConfig(var name: String, var url: String)

class MainActivity : AppCompatActivity() {
    private val cameras = mutableListOf<CameraConfig>()
    private val players = mutableListOf<Pair<LibVLC, MediaPlayer>>()
    private lateinit var cameraGrid: LinearLayout
    private lateinit var clock: TextView
    private lateinit var status: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            if (::clock.isInitialized) clock.text = SimpleDateFormat("yyyy/MM/dd   HH:mm:ss", Locale("ar")).format(Date())
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUi()
        loadCameras()
        buildDashboard()
        handler.post(tick)
        startStreams()
    }

    private fun hideSystemUi() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
    }

    private fun buildDashboard() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 14, 22, 14)
            setBackgroundColor(0xFF07111F.toInt())
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val brand = TextView(this).apply {
            text = "مركز المراقبة الذكي"
            textSize = 25f; setTextColor(0xFFFFFFFF.toInt()); typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        clock = TextView(this).apply { textSize = 17f; setTextColor(0xFFB7C9DA.toInt()); gravity = Gravity.CENTER }
        val settings = Button(this).apply { text = "الإعدادات"; setOnClickListener { showSettings() } }
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(clock, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(settings)
        root.addView(header)

        status = TextView(this).apply {
            text = "جاهز — أضف روابط RTSP من الإعدادات"
            textSize = 14f; setTextColor(0xFF55D6A5.toInt()); setPadding(4, 8, 4, 10)
        }
        root.addView(status)
        cameraGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_LTR }
        root.addView(cameraGrid, LinearLayout.LayoutParams(-1, 0, 1f))
        val footer = TextView(this).apply {
            text = "البث المحلي يعمل دون إنترنت خارجي • اضغط الإعدادات لإدارة الكاميرات"
            textSize = 12f; setTextColor(0xFF71869C.toInt()); gravity = Gravity.CENTER; setPadding(0, 8, 0, 0)
        }
        root.addView(footer)
        setContentView(root)
        renderTiles()
    }

    private fun renderTiles() {
        cameraGrid.removeAllViews()
        for (rowIndex in 0..1) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (col in 0..1) {
                val index = rowIndex * 2 + col
                val tile = FrameLayout(this).apply {
                    setBackgroundColor(0xFF142438.toInt())
                    setPadding(3, 3, 3, 3)
                }
                val label = TextView(this).apply {
                    text = cameras.getOrNull(index)?.name ?: "كاميرا ${index + 1} — غير مضافة"
                    textSize = 15f; setTextColor(0xFFFFFFFF.toInt())
                    setBackgroundColor(0x9907111F.toInt()); setPadding(10, 7, 10, 7)
                    layoutParams = FrameLayout.LayoutParams(-1, -2, Gravity.TOP)
                }
                tile.addView(label)
                row.addView(tile, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(5, 5, 5, 5) })
                tile.tag = "camera_$index"
            }
            cameraGrid.addView(row, LinearLayout.LayoutParams(-1, 0, 1f))
        }
    }

    private fun startStreams() {
        stopStreams()
        var active = 0
        cameras.take(4).forEachIndexed { index, camera ->
            if (camera.url.isBlank()) return@forEachIndexed
            try {
                val vlc = LibVLC(this, arrayListOf("--rtsp-tcp", "--network-caching=500", "--clock-jitter=0"))
                val player = MediaPlayer(vlc)
                val tile = findViewByTag(cameraGrid, "camera_$index") as? FrameLayout ?: return@forEachIndexed
                val video = VLCVideoLayout(this)
                tile.addView(video, 0, FrameLayout.LayoutParams(-1, -1))
                player.attachViews(video, null, false, false)
                val media = Media(vlc, android.net.Uri.parse(camera.url))
                media.setHWDecoderEnabled(true, false)
                media.addOption(":rtsp-tcp")
                media.addOption(":network-caching=500")
                player.media = media
                media.release()
                player.play()
                players.add(vlc to player)
                active++
            } catch (e: Exception) {
                status.text = "تعذر تشغيل بعض الكاميرات: تحقق من رابط RTSP والشبكة"
            }
        }
        if (active > 0) status.text = "يتم تشغيل $active كاميرا"
        else status.text = "لا توجد روابط كاميرات مضافة — افتح الإعدادات"
    }

    private fun findViewByTag(view: android.view.ViewGroup, tag: String): View? {
        for (i in 0 until view.childCount) {
            val child = view.getChildAt(i)
            if (child.tag == tag) return child
            if (child is android.view.ViewGroup) findViewByTag(child, tag)?.let { return it }
        }
        return null
    }

    private fun stopStreams() {
        players.forEach { (vlc, player) ->
            try { player.stop(); player.detachViews(); player.release(); vlc.release() } catch (_: Exception) {}
        }
        players.clear()
        if (::cameraGrid.isInitialized) {
            for (i in 0 until cameraGrid.childCount) {
                val row = cameraGrid.getChildAt(i) as? LinearLayout ?: continue
                for (j in 0 until row.childCount) {
                    val tile = row.getChildAt(j) as? FrameLayout ?: continue
                    for (k in tile.childCount - 1 downTo 0) {
                        if (tile.getChildAt(k) is VLCVideoLayout) tile.removeViewAt(k)
                    }
                }
            }
        }
    }

    private fun showSettings() {
        val options = arrayOf("إعداد الكاميرا 1", "إعداد الكاميرا 2", "إعداد الكاميرا 3", "إعداد الكاميرا 4", "إعادة تحميل البث", "تشغيل إذاعة القرآن", "إيقاف إذاعة القرآن")
        AlertDialog.Builder(this).setTitle("إعدادات لوحة المراقبة")
            .setItems(options) { _, which ->
                when (which) {
                    in 0..3 -> editCamera(which)
                    4 -> { renderTiles(); startStreams() }
                    5 -> startService(android.content.Intent(this, QuranService::class.java).also { it.action = "START" })
                    6 -> stopService(android.content.Intent(this, QuranService::class.java))
                }
            }.setNegativeButton("إغلاق", null).show()
    }

    private fun editCamera(index: Int) {
        val current = cameras.getOrNull(index) ?: CameraConfig("كاميرا ${index + 1}", "")
        val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 8, 24, 0) }
        val name = EditText(this).apply { hint = "اسم الكاميرا"; setText(current.name); textDirection = View.TEXT_DIRECTION_RTL }
        val url = EditText(this).apply { hint = "rtsp://username:password@IP:554/stream"; setText(current.url); inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI }
        form.addView(name); form.addView(url)
        AlertDialog.Builder(this).setTitle("بيانات الكاميرا ${index + 1}").setView(form)
            .setPositiveButton("حفظ") { _, _ ->
                while (cameras.size <= index) cameras.add(CameraConfig("كاميرا ${cameras.size + 1}", ""))
                cameras[index] = CameraConfig(name.text.toString().ifBlank { "كاميرا ${index + 1}" }, url.text.toString().trim())
                saveCameras(); renderTiles(); startStreams()
            }.setNeutralButton("حذف") { _, _ ->
                if (index < cameras.size) cameras[index] = CameraConfig("كاميرا ${index + 1}", "")
                saveCameras(); renderTiles(); startStreams()
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun securePrefs() = EncryptedSharedPreferences.create(
        this, "ha_cctv_secure",
        MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    private fun saveCameras() {
        val array = JSONArray()
        cameras.forEach { array.put(JSONObject().put("name", it.name).put("url", it.url)) }
        securePrefs().edit().putString("cameras", array.toString()).apply()
    }

    private fun loadCameras() {
        try {
            val raw = securePrefs().getString("cameras", "[]") ?: "[]"
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                cameras.add(CameraConfig(item.optString("name"), item.optString("url")))
            }
        } catch (_: Exception) { cameras.clear() }
    }

    override fun onResume() { super.onResume(); hideSystemUi() }
    override fun onDestroy() { handler.removeCallbacks(tick); stopStreams(); super.onDestroy() }
}
