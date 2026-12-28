package dz.mawaqit.masjid

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import java.util.Calendar
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var repo: TimesRepository
    private lateinit var board: BoardView
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var quran: QuranPlayer
    private var lastPhase: Phase? = null
    private var nextSync = 0L
    private var asked = false
    @Volatile private var syncing = false

    private val tick = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            val s = BoardState.at(now, prefs, repo, AdhanService.playing,
                prefs.soundMode != Prefs.SOUND_ADHAN || prefs.voice.ready(this@MainActivity),
                quran.audible)
            val trial = trial(now, s)
            s.verse = quran.update((s.quranTime || trial) && !AdhanService.playing, now,
                finish = s.phase == Phase.WAITING && !AdhanService.playing)
            board.state = s
            if (lastPhase != null && lastPhase != s.phase && prefs.soundFor(s.active)) {
                if (s.phase == Phase.ADHAN) {
                    val at = algeriaCalendar(now).apply { set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                    AdhanService.adhan(this@MainActivity, s.active, at)
                } else if (s.phase == Phase.PRAYING && !AdhanService.playing) AdhanService.beep()
            }
            lastPhase = s.phase
            checkPopup()
            sync(now)
            handler.postDelayed(this, 1000 - System.currentTimeMillis() % 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        repo = TimesRepository(prefs)
        quran = QuranPlayer(this, prefs)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        board = BoardView(this).apply { onSettings = ::openSettings; onStatus = { stopSound() } }
        setContentView(board)
        if (BuildConfig.TV) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        if (!prefs.configured && savedInstanceState == null) openSettings()
        if (savedInstanceState == null) startPopup(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        startPopup(intent)
    }

    override fun onStart() {
        super.onStart()
        AdhanPopup.visibleScreens++
    }

    override fun onStop() {
        AdhanPopup.visibleScreens--
        super.onStop()
    }

    /** إذا غادر المستخدم اللوحة بنفسه أو فتح الإعدادات فلا نخفيها بعد ذلك. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        cancelPopup()
    }

    override fun onResume() {
        super.onResume()
        lastPhase = null
        board.setTheme(prefs.palette, prefs.pattern)
        nextSync = 0
        AdhanScheduler.schedule(this)
        askNotifications()
        handler.removeCallbacks(tick)
        tick.run()
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        quran.stop()
        endTrial()
        super.onPause()
    }

    override fun onDestroy() {
        quran.close()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    /** وقت إخفاء اللوحة التي ظهرت تلقائيًا للأذان، و0 إذا فتحها المستخدم. */
    private var popupUntil = 0L
    private var adhanHeard = false

    /** يعود التطبيق الذي كان معروضًا قبل الأذان. */
    internal var hide: () -> Unit = { if (!moveTaskToBack(true)) finish() }

    private fun startPopup(intent: Intent) {
        if (!intent.getBooleanExtra(AdhanPopup.EXTRA, false) || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        popupUntil = SystemClock.elapsedRealtime() + AdhanPopup.STAY_MS
        adhanHeard = false
        @Suppress("DEPRECATION") window.addFlags(OVER_SCREENSAVER)
    }

    private fun cancelPopup() {
        popupUntil = 0
        @Suppress("DEPRECATION") window.clearFlags(OVER_SCREENSAVER)
    }

    /** ينتهي الظهور بانتهاء الأذان الكامل، وإلا فبعد [AdhanPopup.STAY_MS]. */
    private fun checkPopup() {
        if (popupUntil == 0L) return
        if (AdhanService.playing) { adhanHeard = true; return }
        val adhanEnded = adhanHeard && prefs.soundMode == Prefs.SOUND_ADHAN && prefs.voice.ready(this)
        if (!adhanEnded && SystemClock.elapsedRealtime() < popupUntil) return
        cancelPopup()
        hide()
    }

    /** زر OK أو القائمة في جهاز التحكم يفتح الإعدادات. */
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MENU -> { if (!stopSound()) openSettings(); true }
        else -> { if (keyCode == KeyEvent.KEYCODE_BACK) cancelPopup(); super.onKeyUp(keyCode, event) }
    }

    /** يوقف الأذان أو التلاوة؛ false إذا لم يكن هناك صوت. */
    private fun stopSound(): Boolean {
        if (AdhanService.playing) AdhanService.stop(this)
        else if (beforeTrial != null) endTrial()
        else if (quran.audible) quran.mute()
        else return false
        return true
    }

    private var beforeTrial: Int? = null

    /** التجربة لا تغيّر الموضع الذي وصلت إليه التلاوة، ولا تغطي الأذان والإقامة. */
    private fun trial(now: Long, s: BoardState): Boolean {
        val on = now < QuranPlayer.trialUntil && (s.phase == Phase.WAITING || s.phase == Phase.ADHKAR)
        if (on && beforeTrial == null) beforeTrial = prefs.passage
        // يُكمل المقطع بعد انتهاء المدة
        if (!on && !(beforeTrial != null && quran.running && s.phase == Phase.WAITING && !s.quranTime)) endTrial()
        return on
    }

    private fun endTrial() {
        QuranPlayer.trialUntil = 0
        val passage = beforeTrial ?: return
        beforeTrial = null
        quran.stop()
        prefs.passage = passage
    }

    private fun openSettings() = startActivity(Intent(this, SettingsActivity::class.java))

    /** كل 6 ساعات عند النجاح، وكل 5 دقائق عند الفشل. */
    private fun sync(now: Long) {
        if (syncing || now < nextSync) return
        syncing = true
        nextSync = Long.MAX_VALUE
        thread {
            val times = repo.sync(now)
            val audio = prefs.soundMode != Prefs.SOUND_ADHAN || prefs.voice.ensure(this)
            val ok = times && audio
            handler.post {
                // onResume قد يكون طلب مزامنة جديدة (تغيير الولاية) أثناء هذه
                if (nextSync == Long.MAX_VALUE) nextSync = now + if (ok) 6 * 3600_000L else 5 * 60_000L
                syncing = false
                AdhanScheduler.schedule(this) // قد تكون المواقيت تغيّرت
            }
        }
    }

    /** أندرويد 13+: الإذن مطلوب ليظهر إشعار الأذان وزر إيقافه. */
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && popupUntil == 0L && prefs.configured && prefs.soundMode != Prefs.SOUND_OFF && !asked &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            asked = true
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    private companion object {
        /** تظهر اللوحة ولو كانت شاشة التوقف تعمل. */
        @Suppress("DEPRECATION")
        const val OVER_SCREENSAVER = WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
    }
}
