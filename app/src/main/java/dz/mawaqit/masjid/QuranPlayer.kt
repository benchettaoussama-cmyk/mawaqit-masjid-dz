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

/** يعرض مقاطع [Passages] بالترتيب، كل مقطع كاملًا، مع التلاوة أو دونها. كل الدوال تُستدعى من الخيط الرئيسي. */
class QuranPlayer(
    private val context: Context,
    private val prefs: Prefs,
    private val hash: (File) -> String = Passages::hash,
    private val fetch: (String, File) -> Unit = ::download,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val network = Executors.newSingleThreadExecutor()
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val dir = File(context.cacheDir, "quran")
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    var running = false
        private set
    /** انتهى الوقت: يُكمل المقطع الحالي ثم يتوقف، حتى لا تنقطع الآيات. */
    private var ending = false
    private var loading = false
    private var muted = false
    private var passage = 0
    /** موضع الآية في المقطع، و-1 للبسملة قبله. */
    private var index = 0
    private var shownAt = 0L
    /** تُعرض الآية دون صوت (بلا قارئ أو بلا إنترنت) حتى هذا الوقت؛ 0 أثناء التحميل والتلاوة. */
    private var until = 0L
    /** يتغير مع كل آية فتُهمل نتائج التحميل القديمة. */
    @Volatile private var turn = 0

    /** هل يُسمع صوت تلاوة أو يوشك؟ */
    val audible get() = running && !muted && prefs.reciter != null

    /** تُستدعى كل ثانية؛ تعيد الآية المعروضة أو null. إذا انتهى الوقت و[finish] يُكمل المقطع الحالي. */
    fun update(active: Boolean, now: Long = System.currentTimeMillis(), finish: Boolean = false): Verse? {
        ending = !active
        if (!active && !(running && finish)) {
            stop()
            muted = false
            return null
        }
        val m = Quran.loaded(prefs.riwaya, division())
        if (m == null) {
            prepare()
            return null
        }
        if (!running) {
            running = true
            network.execute { dir.deleteRecursively() }
            requestFocus()
            start(now)
        } else if (until in 1..now) next(now)
        if (!running) return null

        val pos = ayahs().first + index
        val number = if (index < 0) 0 else m.number(pos)
        val p = player
        val progress = if (p != null) runCatching { p.currentPosition.toFloat() / p.duration }.getOrDefault(0f)
            else if (until > shownAt) (now - shownAt).toFloat() / (until - shownAt) else 0f
        val by = "  •  ${prefs.riwaya.label}" + (prefs.reciter?.takeIf { audible }?.let { "  •  ${it.label}" } ?: "")
        return Verse("سورة ${Quran.SURAHS[passages.all[passage].surah]}", text(m),
            (if (number == 0) "البسملة" else "الآية $number") + by, progress.coerceIn(0f, 1f), prefs.riwaya)
    }

    /** يوقف الصوت حتى نهاية فترة اليوم، ويستمر عرض الآيات. */
    fun mute(now: Long = System.currentTimeMillis()) {
        muted = true
        releasePlayer()
        abandonFocus()
        show(now)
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

    private val passages get() = Passages.get(context)
    private fun division() = prefs.reciter?.division ?: Division.KUFI
    private fun ayahs() = passages.all[passage].ayahs(division())

    private fun text(m: Mushaf): String {
        if (index < 0) return m.basmala
        val pos = ayahs().first + index
        val own = prefs.reciter?.ownsBasmala == true && m.division.needsBasmala(pos)
        return (if (own) m.basmala + "\n" else "") + m.texts[pos]
    }

    private fun start(now: Long) {
        passage = passages.available(prefs.passage, prefs.reciter)
        index = if (division().needsBasmala(ayahs().first) && prefs.reciter?.ownsBasmala != true) -1 else 0
        show(now)
    }

    private fun next(now: Long) {
        if (ayahs().first + index < ayahs().last) {
            index++
            return show(now)
        }
        prefs.passage = passages.available((passage + 1) % passages.all.size, prefs.reciter)
        if (ending) stop() else start(now)
    }

    private fun show(now: Long) {
        releasePlayer()
        val mine = ++turn
        shownAt = now
        until = 0
        val text = text(Quran.loaded(prefs.riwaya, division()) ?: return)
        val reciter = prefs.reciter
        if (reciter == null || muted) return readSilently(text)
        val files = files(reciter)
        network.execute {
            if (mine != turn) return@execute
            val f = runCatching { get(files[0]) }.getOrNull()
            handler.post {
                if (mine != turn || !running) return@post
                if (f == null) readSilently(text) else play(f, text, mine)
            }
            // نجهّز الآيات التالية حتى لا تنقطع التلاوة بينها
            if (f != null) for (next in files.drop(1).take(3)) {
                if (mine != turn) break
                runCatching { get(next) }
            }
        }
    }

    /** روابط ما بقي من المقطع مع بصماتها. */
    private fun files(r: Reciter): List<Pair<String, String>> {
        val rest = (maxOf(index, 0)..ayahs().last - ayahs().first).map { r.url(ayahs().first + it) to passages.hash(passage, it, r) }
        return if (index < 0) listOf(r.basmalaUrl() to passages.basmalaHash(r)) + rest else rest
    }

    private fun prepare() {
        if (loading) return
        loading = true
        val riwaya = prefs.riwaya
        val division = division()
        network.execute {
            Passages.get(context)
            Quran.load(context, riwaya, division)
            handler.post { loading = false }
        }
    }

    private fun get(file: Pair<String, String>): File {
        val (url, hash) = file
        val f = File(dir, url.substringAfter("//").replace('/', '_'))
        if (!f.exists()) {
            dir.mkdirs()
            val part = File(dir, "part")
            fetch(url, part)
            check(this.hash(part) == hash) { "changed" }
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
            if (prefs.reciter?.leftOnly == true) p.setVolume(1f, 0f)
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

        fun download(url: String, to: File) {
            val con = URL(url).openConnection() as HttpURLConnection
            con.connectTimeout = 10000
            con.readTimeout = 20000
            try {
                check(con.responseCode == 200) { "HTTP ${con.responseCode}" }
                con.inputStream.use { i -> to.outputStream().use { i.copyTo(it) } }
            } finally {
                con.disconnect()
            }
        }
    }
}
