package dz.mawaqit.masjid

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var repo: TimesRepository
    private lateinit var board: BoardView
    private val handler = Handler(Looper.getMainLooper())
    private var lastPhase: Phase? = null
    private var nextSync = 0L
    @Volatile private var syncing = false

    private val tick = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            val s = BoardState.at(now, prefs, repo)
            board.state = s
            if (lastPhase != null && lastPhase != s.phase && prefs.sound &&
                (s.phase == Phase.ADHAN || s.phase == Phase.PRAYING)) beep()
            lastPhase = s.phase
            sync(now)
            handler.postDelayed(this, 1000 - System.currentTimeMillis() % 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        repo = TimesRepository(prefs)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        board = BoardView(this).apply { onSettings = ::openSettings }
        setContentView(board)
        if (BuildConfig.TV) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        if (!prefs.configured && savedInstanceState == null) openSettings()
    }

    override fun onResume() {
        super.onResume()
        lastPhase = null
        nextSync = 0
        handler.removeCallbacks(tick)
        tick.run()
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    /** زر OK أو القائمة في جهاز التحكم يفتح الإعدادات. */
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MENU -> { openSettings(); true }
        else -> super.onKeyUp(keyCode, event)
    }

    private fun openSettings() = startActivity(Intent(this, SettingsActivity::class.java))

    /** كل 6 ساعات عند النجاح، وكل 5 دقائق عند الفشل. */
    private fun sync(now: Long) {
        if (syncing || now < nextSync) return
        syncing = true
        nextSync = Long.MAX_VALUE
        thread {
            val ok = repo.sync(now)
            handler.post {
                // onResume قد يكون طلب مزامنة جديدة (تغيير الولاية) أثناء هذه
                if (nextSync == Long.MAX_VALUE) nextSync = now + if (ok) 6 * 3600_000L else 5 * 60_000L
                syncing = false
            }
        }
    }

    private fun beep() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 90)
            tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 2500)
            handler.postDelayed({ tg.release() }, 3000)
        }
    }
}
