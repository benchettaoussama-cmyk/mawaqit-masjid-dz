package dz.mawaqit.masjid

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

/** يضبط منبهًا للأذان القادم حتى يُسمع والتطبيق مغلق. */
object AdhanScheduler {
    /** الصلاة القادمة بعد [now] ووقتها. */
    fun next(now: Long, repo: TimesRepository): Pair<Int, Long> {
        val midnight = algeriaCalendar(now).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        for (d in 0..1) {
            val times = repo.day(midnight).times
            PRAYERS.forEach { p ->
                val at = midnight.timeInMillis + times[p] * 60_000L
                if (at > now) return p to at
            }
            midnight.add(Calendar.DAY_OF_MONTH, 1)
        }
        error("لا توجد صلاة قادمة")
    }

    fun schedule(context: Context) {
        val prefs = Prefs(context)
        val am = context.getSystemService(AlarmManager::class.java)
        val (prayer, at) = next(System.currentTimeMillis(), TimesRepository(prefs))
        val pi = PendingIntent.getBroadcast(context, 1,
            Intent(context, AdhanReceiver::class.java).setAction(AdhanReceiver.ACTION)
                .putExtra("prayer", prayer).putExtra("at", at),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (prefs.soundMode == Prefs.SOUND_OFF || !prefs.configured) return am.cancel(pi)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }
}

class AdhanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION -> {
                val at = intent.getLongExtra("at", 0)
                // منبه تأخر كثيرًا (الجهاز كان مطفأ) لا يؤذَّن له
                if (System.currentTimeMillis() - at in 0..LATE) AdhanService.adhan(context, intent.getIntExtra("prayer", DHUHR), at)
            }
            Intent.ACTION_BOOT_COMPLETED -> if (BuildConfig.TV && Prefs(context).autoStart)
                context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        AdhanScheduler.schedule(context)
    }

    companion object {
        const val ACTION = "dz.mawaqit.masjid.ADHAN"
        private const val LATE = 5 * 60_000L
    }
}
