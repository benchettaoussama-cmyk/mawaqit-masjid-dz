package dz.mawaqit.masjid

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager

/** يشغّل صوت الأذان مع إشعار فيه زر للإيقاف. */
class AdhanService : Service() {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prayer = intent?.getIntExtra("prayer", DHUHR) ?: DHUHR
        val n = notification(PRAYER_NAMES[prayer])
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(1, n)
        if (intent == null) stopSelf() else play(prayer)
        return START_NOT_STICKY
    }

    private fun play(prayer: Int) {
        release()
        playing = true
        val file = AdhanAudio.of(prayer).file(this)
        if (Prefs(this).soundMode != Prefs.SOUND_ADHAN || file == null) return tone()
        runCatching {
            player = MediaPlayer().apply {
                // الهاتف: قناة المنبه حتى يُسمع ولو كان صامتًا. التلفاز: قناة الوسائط لأن جهاز التحكم يضبطها
                setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(if (BuildConfig.TV) AudioAttributes.USAGE_MEDIA else AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setWakeMode(this@AdhanService, PowerManager.PARTIAL_WAKE_LOCK)
                setDataSource(file.path)
                setOnCompletionListener { stopSelf() }
                setOnErrorListener { _, _, _ -> stopSelf(); true }
                prepare()
                start()
            }
        }.onFailure { tone() }
    }

    private fun tone() {
        beep()
        handler.postDelayed({ stopSelf() }, 3000)
    }

    private fun release() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
    }

    override fun onDestroy() {
        playing = false
        release()
        super.onDestroy()
    }

    private fun notification(name: String): Notification {
        val b = if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel("adhan", "الأذان", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
            Notification.Builder(this, "adhan")
        } else @Suppress("DEPRECATION") Notification.Builder(this)
        val stop = PendingIntent.getService(this, 2, Intent(this, StopService::class.java), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return b.setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("حان الآن وقت أذان $name")
            .setContentText(Prefs(this).title)
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(Notification.Action.Builder(null, "إيقاف الصوت", stop).build())
            .build()
    }

    /** وسيط لزر الإشعار: يوقف خدمة الأذان. */
    class StopService : Service() {
        override fun onBind(intent: Intent?) = null
        override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
            stop(this)
            stopSelf()
            return START_NOT_STICKY
        }
    }

    companion object {
        @Volatile var playing = false
            private set

        /** المنبه والشاشة المفتوحة يطلبان الأذان نفسه؛ [at] يمنع تكراره. */
        fun adhan(context: Context, prayer: Int, at: Long) {
            val prefs = Prefs(context)
            if (prefs.soundMode == Prefs.SOUND_OFF || prefs.lastAdhan == at) return
            prefs.lastAdhan = at
            start(context, prayer)
        }

        fun start(context: Context, prayer: Int) {
            val i = Intent(context, AdhanService::class.java).putExtra("prayer", prayer)
            // قد يرفض النظام التشغيل من الخلفية إذا لم يكن المنبه دقيقًا
            runCatching { if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i) }
        }

        fun stop(context: Context) { context.stopService(Intent(context, AdhanService::class.java)) }

        fun beep() {
            runCatching {
                val tg = ToneGenerator(if (BuildConfig.TV) AudioManager.STREAM_MUSIC else AudioManager.STREAM_ALARM, 90)
                tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 2500)
                Handler(Looper.getMainLooper()).postDelayed({ tg.release() }, 3000)
            }
        }
    }
}
