package com.example.camsview

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import java.util.Locale

class QuranService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private val channelId = "quran_bg_channel"
    private val tag = "QURAN_BG"

    private var isPlaylistMode = false
    private var currentSurahIndex = 0

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.getStringExtra("ACTION") ?: "PLAY"

        when (action) {
            "STOP" -> {
                isPlaylistMode = false
                stopPlayer()
                stopSelf()
                return START_NOT_STICKY
            }
            "PAUSE" -> {
                try {
                    if (mediaPlayer?.isPlaying == true) {
                        mediaPlayer?.pause()
                    }
                } catch (_: Exception) {}
                return START_STICKY
            }
            "RESUME" -> {
                try {
                    if (mediaPlayer != null) {
                        mediaPlayer?.start()
                    } else if (isPlaylistMode) {
                        playCurrentSurah()
                    }
                } catch (_: Exception) {}
                return START_STICKY
            }
            "PLAY_MAHER" -> {
                isPlaylistMode = true
                currentSurahIndex = (intent?.getIntExtra("SURAH_INDEX", 0) ?: 0)
                    .coerceIn(0, SURAHS.lastIndex)
                playCurrentSurah()
                return START_STICKY
            }
            else -> {
                isPlaylistMode = false
                val streamUrl = intent?.getStringExtra("URL")
                    ?: "http://backup.qurango.net/radio/abdulbasit_abdulsamad_mojawwad/mp3"
                startForeground(1, buildNotification("إذاعة القرآن الكريم - بث مباشر"))
                startStream(streamUrl)
                return START_STICKY
            }
        }
    }

    private fun playCurrentSurah() {
        val number = String.format(Locale.US, "%03d", currentSurahIndex + 1)
        val url = "http://server12.mp3quran.net/maher/$number.mp3"
        val title = "سورة ${SURAHS[currentSurahIndex]} - ماهر المعيقلي"

        startForeground(1, buildNotification(title))
        startStream(url)

        sendBroadcast(Intent(ACTION_SURAH_CHANGED).apply {
            setPackage(packageName)
            putExtra("TITLE", title)
            putExtra("SURAH_INDEX", currentSurahIndex)
        })
    }

    private fun startStream(streamUrl: String) {
        stopPlayer()
        try {
            mediaPlayer = MediaPlayer().apply {
                setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(streamUrl)
                setOnPreparedListener {
                    it.start()
                    Log.d(tag, "Started: $streamUrl")
                }
                setOnCompletionListener {
                    if (isPlaylistMode) {
                        currentSurahIndex = (currentSurahIndex + 1) % SURAHS.size
                        playCurrentSurah()
                    }
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(tag, "MediaPlayer error: what=$what extra=$extra")
                    if (isPlaylistMode) {
                        currentSurahIndex = (currentSurahIndex + 1) % SURAHS.size
                        playCurrentSurah()
                    }
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            Log.e(tag, "Error starting stream: ${e.message}")
        }
    }

    private fun stopPlayer() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.reset()
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Quran Background",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("مشغل شعشاعة للرديترات")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        stopPlayer()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_SURAH_CHANGED = "com.example.camsview.SURAH_CHANGED"

        val SURAHS = arrayOf(
            "الفاتحة", "البقرة", "آل عمران", "النساء", "المائدة", "الأنعام", "الأعراف", "الأنفال", "التوبة", "يونس",
            "هود", "يوسف", "الرعد", "إبراهيم", "الحجر", "النحل", "الإسراء", "الكهف", "مريم", "طه",
            "الأنبياء", "الحج", "المؤمنون", "النور", "الفرقان", "الشعراء", "النمل", "القصص", "العنكبوت", "الروم",
            "لقمان", "السجدة", "الأحزاب", "سبأ", "فاطر", "يس", "الصافات", "ص", "الزمر", "غافر",
            "فصلت", "الشورى", "الزخرف", "الدخان", "الجاثية", "الأحقاف", "محمد", "الفتح", "الحجرات", "ق",
            "الذاريات", "الطور", "النجم", "القمر", "الرحمن", "الواقعة", "الحديد", "المجادلة", "الحشر", "الممتحنة",
            "الصف", "الجمعة", "المنافقون", "التغابن", "الطلاق", "التحريم", "الملك", "القلم", "الحاقة", "المعارج",
            "نوح", "الجن", "المزمل", "المدثر", "القيامة", "الإنسان", "المرسلات", "النبأ", "النازعات", "عبس",
            "التكوير", "الانفطار", "المطففين", "الانشقاق", "البروج", "الطارق", "الأعلى", "الغاشية", "الفجر", "البلد",
            "الشمس", "الليل", "الضحى", "الشرح", "التين", "العلق", "القدر", "البينة", "الزلزلة", "العاديات",
            "القارعة", "التكاثر", "العصر", "الهمزة", "الفيل", "قريش", "الماعون", "الكوثر", "الكافرون", "النصر",
            "المسد", "الإخلاص", "الفلق", "الناس"
        )
    }
}
