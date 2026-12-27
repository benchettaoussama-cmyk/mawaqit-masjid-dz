package dz.mawaqit.masjid

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** الآية المعروضة، و[progress] ما مضى منها من 0 إلى 1. */
class Verse(val title: String, val text: String, val source: String, val progress: Float, val riwaya: Riwaya)

/** يعرض الآيات بالترتيب ابتداءً من حيث توقف، مع التلاوة أو دونها. كل الدوال تُستدعى من الخيط الرئيسي. */
class QuranPlayer(
    private val context: Context,
    private val prefs: Prefs,
    private val fetch: (String, File) -> Unit = ::download,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val network = Executors.newSingleThreadExecutor()
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val dir = File(context.cacheDir, "quran")
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var running = false
    private var loading = false
    private var muted = false
    private var basmala = false
    private var shownAt = 0L
    /** تُعرض الآية دون صوت (بلا قارئ أو بلا إنترنت) حتى هذا الوقت؛ 0 أثناء التحميل والتلاوة. */
    private var until = 0L
    /** يتغير مع كل آية فتُهمل نتائج التحميل القديمة. */
    @Volatile private var turn = 0

    /** هل يُسمع صوت تلاوة أو يوشك؟ */
    val audible get() = running && !muted && prefs.reciter != null

    /** تُستدعى كل ثانية؛ تعيد الآية المعروضة أو null. */
    fun update(active: Boolean, now: Long = System.currentTimeMillis()): Verse? {
        if (!active) {
            stop()
            muted = false
            return null
        }
        val m = mushaf()
        if (m == null) {
            prepare()
            return null
        }
        if (!running) {
            running = true
            network.execute { dir.deleteRecursively() }
            requestFocus()
            show(now, basmalaFirst())
        } else if (until in 1..now) next(now)

        val pos = prefs.quranPos
        val s = m.division.surah(pos)
        val withBasmala = !basmala && prefs.reciter?.ownsBasmala == true && m.division.needsBasmala(pos)
        val text = if (basmala) m.basmala else (if (withBasmala) m.basmala + "\n" else "") + m.texts[pos]
        val p = player
        val progress = if (p != null) runCatching { p.currentPosition.toFloat() / p.duration }.getOrDefault(0f)
            else if (until > shownAt) (now - shownAt).toFloat() / (until - shownAt) else 0f
        val number = m.number(pos)
        val by = "  •  ${prefs.riwaya.label}" + (prefs.reciter?.takeIf { audible }?.let { "  •  ${it.label}" } ?: "")
        return Verse("سورة ${Quran.SURAHS[s]}", text, (if (basmala || number == 0) "البسملة" else "الآية $number") + by,
            progress.coerceIn(0f, 1f), prefs.riwaya)
    }

    /** يوقف الصوت حتى نهاية فترة اليوم، ويستمر عرض الآيات. */
    fun mute(now: Long = System.currentTimeMillis()) {
        muted = true
        releasePlayer()
        abandonFocus()
        show(now, basmala)
    }

    fun stop() {
        if (!running) return
        running = false
        turn++
        until = 0
        releasePlayer()
        abandonFocus()
    }

    fun close() {
        stop()
        network.shutdownNow()
    }

    private fun next(now: Long) {
        if (basmala) return show(now, false)
        prefs.quranPos = (prefs.quranPos + 1) % prefs.quranDivision.size
        show(now, basmalaFirst())
    }

    private fun basmalaFirst() = prefs.quranDivision.needsBasmala(prefs.quranPos) && prefs.reciter?.ownsBasmala != true

    private fun show(now: Long, withBasmala: Boolean) {
        releasePlayer()
        val mine = ++turn
        basmala = withBasmala
        shownAt = now
        until = 0
        val pos = prefs.quranPos
        val m = mushaf() ?: return
        val text = if (basmala) m.basmala else m.texts[pos]
        val reciter = prefs.reciter
        if (reciter == null || muted) return readSilently(text)
        val url = if (basmala) reciter.basmalaUrl() else reciter.url(pos)
        network.execute {
            if (mine != turn) return@execute
            val f = runCatching { get(url) }.getOrNull()
            handler.post {
                if (mine != turn || !running) return@post
                if (f == null) readSilently(text) else play(f, text, mine)
            }
            // نجهّز الآيات التالية حتى لا تنقطع التلاوة بينها
            if (f != null) for (i in 1..3) {
                if (mine != turn) break
                runCatching { get(reciter.url((pos + i - if (withBasmala) 1 else 0) % reciter.division.size)) }
            }
        }
    }

    private fun mushaf(): Mushaf? = division().let { d -> Quran.loaded(prefs.riwaya, d)?.takeIf { prefs.quranDivision == d } }
    private fun division() = prefs.reciter?.division ?: Division.KUFI

    /** يحمّل النص، ويحوّل الموضع المحفوظ إذا كان القارئ السابق بتقسيم آخر. */
    private fun prepare() {
        if (loading) return
        loading = true
        val riwaya = prefs.riwaya
        val to = division()
        val from = prefs.quranDivision
        val pos = prefs.quranPos
        network.execute {
            Quran.load(context, riwaya, to)
            val moved = if (from == to) pos else Quran.convert(context, pos, from, to)
            handler.post {
                loading = false
                // قد يغيّر المستخدم السورة أو القارئ أثناء التحميل
                if (from != to && prefs.quranDivision == from && prefs.quranPos == pos && division() == to) {
                    prefs.quranDivision = to
                    prefs.quranPos = moved
                }
            }
        }
    }

    private fun get(url: String): File {
        val f = File(dir, url.substringAfter("//").replace(Regex("[/#]"), "_"))
        if (!f.exists()) {
            dir.mkdirs()
            val part = File(dir, "part")
            fetch(url, part)
            check(part.renameTo(f))
        }
        return f
    }

    private fun play(f: File, text: String, mine: Int) {
        val p = MediaPlayer()
        player = p
        val ok = runCatching {
            p.setAudioAttributes(ATTRS)
            p.setDataSource(f.path)
            p.setOnCompletionListener {
                f.delete()
                if (mine == turn) next(System.currentTimeMillis())
            }
            p.setOnErrorListener { _, _, _ ->
                f.delete()
                if (mine == turn) { releasePlayer(); readSilently(text) }
                true
            }
            p.prepare()
            p.start()
        }.isSuccess
        if (!ok) {
            f.delete()
            releasePlayer()
            readSilently(text)
        }
    }

    private fun readSilently(text: String) {
        shownAt = System.currentTimeMillis()
        until = shownAt + readingMs(text)
    }

    private fun releasePlayer() {
        player?.release()
        player = null
    }

    private fun requestFocus() {
        if (Build.VERSION.SDK_INT < 26 || prefs.reciter == null) return
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(ATTRS)
            // مكالمة أو تطبيق آخر: نسكت ولا نتلو فوقه
            .setOnAudioFocusChangeListener({ if (it < 0 && running && !muted) mute() }, handler)
            .build().also { audioManager.requestAudioFocus(it) }
    }

    private fun abandonFocus() {
        if (Build.VERSION.SDK_INT >= 26) focus?.let { audioManager.abandonAudioFocusRequest(it) }
        focus = null
    }

    companion object {
        const val TRIAL_MS = 120_000L

        /** تجربة التلاوة من الإعدادات في أي وقت: تظهر على اللوحة حتى هذا الوقت. */
        var trialUntil = 0L

        private val ATTRS = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

        /** وقت كافٍ لقراءة الآية، والتشكيل نحو نصف الأحرف. */
        fun readingMs(text: String): Long = maxOf(8000L, text.length * 90L)

        /** ينزّل الملف، أو جزءًا منه إذا انتهى الرابط بـ «#أول بايت-آخر بايت/الحجم الكلي». */
        fun download(url: String, to: File) {
            val part = url.substringAfter('#', "")
            val con = URL(url.substringBefore('#')).openConnection() as HttpURLConnection
            con.connectTimeout = 10000
            con.readTimeout = 20000
            try {
                if (part.isNotEmpty()) con.setRequestProperty("Range", "bytes=" + part.substringBefore('/'))
                check(con.responseCode == if (part.isEmpty()) 200 else 206) { "HTTP ${con.responseCode}" }
                if (part.isNotEmpty()) check(con.getHeaderField("Content-Range") == "bytes $part") { "changed" }
                con.inputStream.use { i -> to.outputStream().use { i.copyTo(it) } }
            } finally {
                con.disconnect()
            }
        }
    }
}
