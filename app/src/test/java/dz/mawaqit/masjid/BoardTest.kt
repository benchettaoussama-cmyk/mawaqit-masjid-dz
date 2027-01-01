package dz.mawaqit.masjid

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
class BoardTest {
    private lateinit var ctx: Context
    private lateinit var prefs: Prefs
    private lateinit var repo: TimesRepository
    private val bouandas = Wilaya(19, "سطيف", 36.50, 5.10)

    @Before fun setUp() {
        AdhanPopup.visibleScreens = 0
        ctx = RuntimeEnvironment.getApplication()
        prefs = Prefs(ctx)
        prefs.wilayaId = 19
        prefs.mosqueName = "مسجد عمر بن الخطاب - بوعنداس مركز"
        val json = javaClass.getResource("/aladhan-2026-12.json")!!.readText()
        prefs.sp.edit().putString("cal_19_2026_12", TimesRepository.parse(json, bouandas, 2026, 12)).commit()
        repo = TimesRepository(prefs)
    }

    private fun at(d: Int, h: Int, m: Int, s: Int = 0) = BoardState.at(
        algeriaCalendar(0).apply { clear(); set(2026, Calendar.DECEMBER, d, h, m, s) }.timeInMillis, prefs, repo)

    private fun save(v: View, w: Int, h: Int, name: String) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        val dir = File("build/screenshots/${BuildConfig.FLAVOR}").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun abdulBasitIsTheDefaultReciter() {
        val context = RuntimeEnvironment.getApplication()
        val sp = context.getSharedPreferences("mawaqit", 0)
        val prefs = Prefs(context)
        assertEquals(Reciter.ABDULBASIT, prefs.reciter)
        prefs.riwaya = Riwaya.HAFS // اختيار «دون صوت» في الإصدارات السابقة
        assertEquals(null, prefs.reciter)
        prefs.reciter = Reciter.MINSHAWI
        assertEquals(Reciter.MINSHAWI, prefs.reciter)
        prefs.reciter = null
        sp.edit().remove("riwaya").commit()
        assertEquals(null, prefs.reciter)
    }

    @Test fun matchesPhoto() {
        val s = at(27, 13, 39, 49)
        assertEquals("الأحد", s.weekday)
        assertEquals("17 رجب 1448", s.hijri)
        assertEquals("27 ديسمبر 2026", s.gregorian)
        assertEquals(ASR, s.active)
        assertEquals("01:33:11", s.panelValue) // العصر 15:13
        assertEquals("17:34", BoardState.hm(s.times[MAGHRIB]))
        val v = BoardView(ctx).apply { state = s }
        save(v, 1920, 1080, "landscape")
        save(v, 1080, 2340, "portrait")
        save(BoardView(ctx).apply { state = at(27, 15, 20, 5) }, 2340, 1080, "iqama")
        save(BoardView(ctx).apply { state = at(27, 15, 20, 5) }, 1080, 2340, "iqama-portrait")
        save(BoardView(ctx).apply { state = at(27, 14, 0, 5) }, 1920, 1080, "dua")
        save(BoardView(ctx).apply { state = at(27, 14, 0, 5) }, 1080, 2340, "dua-portrait")
        save(BoardView(ctx).apply { state = at(27, 15, 13, 5) }, 1920, 1080, "adhan")
    }

    @Test fun duaEveryTenMinutesBetweenPrayers() {
        assertNotNull(at(27, 14, 0).dua)
        assertNotNull(at(27, 14, 0, 59).dua)
        assertNull(at(27, 14, 1).dua)
        assertNull(at(27, 14, 9, 59).dua)
        assertNotEquals(at(27, 14, 0).dua, at(27, 14, 10).dua)
        assertNull("أثناء انتظار الإقامة", at(27, 15, 20).dua)
        prefs.setAdjust(ASR, -2) // العصر 15:11
        assertNull("قبيل الأذان", at(27, 15, 10).dua)
        prefs.duaEvery = 0
        assertNull(at(27, 14, 0).dua)
    }

    @Test fun afterPrayerScreens() = Duas.afterPrayer.indices.forEach { i ->
        val s = at(27, 15, 33 + i)
        save(BoardView(ctx).apply { state = s }, 1920, 1080, "adhkar$i")
        save(BoardView(ctx).apply { state = s }, 1080, 1920, "adhkar$i-portrait")
    }

    @Test fun nextAlarm() {
        fun ms(d: Int, h: Int, m: Int) = algeriaCalendar(0).apply { clear(); set(2026, Calendar.DECEMBER, d, h, m, 0) }.timeInMillis
        assertEquals(ASR to ms(27, 15, 13), AdhanScheduler.next(ms(27, 13, 0), repo) { true })
        assertEquals(MAGHRIB to ms(27, 17, 34), AdhanScheduler.next(ms(27, 15, 13), repo) { true })
        assertEquals(FAJR, AdhanScheduler.next(ms(27, 23, 0), repo) { true }!!.first)
        assertEquals(ISHA to ms(27, 18, 58), AdhanScheduler.next(ms(27, 13, 0), repo) { it != ASR && it != MAGHRIB })
        assertEquals("غدًا", ISHA, AdhanScheduler.next(ms(27, 23, 0), repo) { it == ISHA }!!.first)
        assertNull(AdhanScheduler.next(ms(27, 13, 0), repo) { false })
    }

    @Test fun alarmIsScheduledOnlyWhenSoundIsOn() {
        prefs.configured = true
        val am = shadowOf(ctx.getSystemService(android.app.AlarmManager::class.java))
        AdhanScheduler.schedule(ctx)
        assertEquals(1, am.scheduledAlarms.size)
        AdhanScheduler.schedule(ctx)
        assertEquals("لا يتكرر", 1, am.scheduledAlarms.size)
        prefs.soundMode = Prefs.SOUND_OFF
        AdhanScheduler.schedule(ctx)
        assertEquals(0, am.scheduledAlarms.size)
    }

    @Test fun disabledPrayerIsSilent() {
        prefs.configured = true
        prefs.setAdhanOn(FAJR, false)
        val app = shadowOf(ctx as android.app.Application)
        AdhanService.adhan(ctx, FAJR, 1)
        assertNull(app.nextStartedService)
        AdhanService.adhan(ctx, DHUHR, 2)
        assertNotNull(app.nextStartedService)
        PRAYERS.forEach { prefs.setAdhanOn(it, false) }
        AdhanScheduler.schedule(ctx)
        assertEquals(0, shadowOf(ctx.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms.size)
    }

    @Test fun alarmStartsAdhanOnce() {
        prefs.configured = true
        val app = shadowOf(ctx as android.app.Application)
        val i = android.content.Intent(AdhanReceiver.ACTION).putExtra("prayer", FAJR).putExtra("at", System.currentTimeMillis())
        AdhanReceiver().onReceive(ctx, i)
        assertEquals(FAJR, app.nextStartedService.getIntExtra("prayer", -1))
        AdhanReceiver().onReceive(ctx, i)
        assertNull(app.nextStartedService)
        i.putExtra("at", System.currentTimeMillis() - 3600_000)
        AdhanReceiver().onReceive(ctx, i)
        assertNull("متأخر", app.nextStartedService)
    }

    private fun alarm(prayer: Int) = AdhanReceiver().onReceive(ctx, android.content.Intent(AdhanReceiver.ACTION)
        .putExtra("prayer", prayer).putExtra("at", System.currentTimeMillis()))

    @Test fun boardPopsUpAtAdhanOnTvOnly() {
        prefs.configured = true
        prefs.soundMode = Prefs.SOUND_OFF
        val app = shadowOf(ctx as android.app.Application)
        AdhanPopup.visibleScreens = 0
        alarm(ASR)
        assertNull("معطّل", app.nextStartedActivity)
        prefs.popup = true
        AdhanScheduler.schedule(ctx)
        assertEquals("المنبه مطلوب ولو بدون صوت", if (BuildConfig.TV) 1 else 0,
            shadowOf(ctx.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms.size)
        alarm(ASR)
        val i = app.nextStartedActivity
        assertEquals(BuildConfig.TV, i != null)
        if (i == null) return
        assertTrue(i.getBooleanExtra(AdhanPopup.EXTRA, false))
        AdhanPopup.visibleScreens = 1
        alarm(ASR)
        assertNull("اللوحة مفتوحة أصلًا", app.nextStartedActivity)
        AdhanPopup.visibleScreens = 0
        prefs.setAdhanOn(ASR, false)
        alarm(ASR)
        assertNull("أذان العصر معطّل", app.nextStartedActivity)
        prefs.setAdhanOn(ASR, true)
        shadowOf(ctx.getSystemService(android.os.PowerManager::class.java)).turnScreenOn(false)
        alarm(ASR)
        assertNull("التلفاز مطفأ", app.nextStartedActivity)
    }

    private fun popup() = Robolectric.buildActivity(MainActivity::class.java,
        android.content.Intent().putExtra(AdhanPopup.EXTRA, true)).setup().watch()

    private var hidden = false
    private fun org.robolectric.android.controller.ActivityController<MainActivity>.watch() = also { hidden = false; it.get().hide = { hidden = true } }

    private fun idle(seconds: Long) = shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(seconds))


    @Test fun popupLeavesWhenAdhanEnds() {
        prefs.configured = true
        val f = prefs.voice.regular.target(ctx).apply { writeBytes(byteArrayOf(1)) }
        val fajr = prefs.voice.of(FAJR).target(ctx).apply { writeBytes(byteArrayOf(1)) }
        org.robolectric.shadows.ShadowMediaPlayer.addMediaInfo(org.robolectric.shadows.util.DataSource.toDataSource(f.path),
            org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(257_000, 0))
        val a = popup()
        idle(2)
        assertFalse("ينتظر بدء الأذان", hidden)
        val c = Robolectric.buildService(AdhanService::class.java, android.content.Intent().putExtra("prayer", ASR))
            .create().startCommand(0, 1)
        idle(250)
        assertFalse("الأذان لم ينته", hidden)
        c.destroy()
        idle(2)
        assertTrue(hidden)
        a.pause().stop().destroy()
        f.delete(); fajr.delete()
    }

    @Test fun silentPopupLeavesAfterFourMinutes() {
        prefs.configured = true
        prefs.soundMode = Prefs.SOUND_OFF
        val a = popup()
        idle(200)
        assertFalse(hidden)
        idle(45)
        assertTrue(hidden)
        a.pause().stop().destroy()
    }

    @Test fun boardOpenedByUserStays() {
        prefs.configured = true
        prefs.soundMode = Prefs.SOUND_OFF
        val opened = Robolectric.buildActivity(MainActivity::class.java).setup().watch()
        idle(300)
        assertFalse(hidden)
        assertEquals(1, AdhanPopup.visibleScreens)
        opened.pause().stop().destroy()
        val left = popup()
        left.userLeaving()
        idle(300)
        assertFalse("تولّى المستخدم التحكم", hidden)
        left.pause().stop().destroy()
        assertEquals(0, AdhanPopup.visibleScreens)
    }

    @Test fun serviceShowsNotificationAndStops() {
        prefs.soundMode = Prefs.SOUND_TONE
        val c = Robolectric.buildService(AdhanService::class.java,
            android.content.Intent().putExtra("prayer", MAGHRIB)).create().startCommand(0, 1)
        assertTrue(AdhanService.playing)
        assertNotNull(shadowOf(c.get()).lastForegroundNotification)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(4))
        assertTrue(shadowOf(c.get()).isStoppedBySelf)
        c.destroy()
        assertFalse(AdhanService.playing)
    }

    @Test fun adhanUsesFullVolumeThenRestoresIt() {
        // ملف وهمي في مكان الأذان: يكفي لاختبار الصوت والتوقف
        val f = prefs.voice.regular.target(ctx)
        f.writeBytes(byteArrayOf(1))
        org.robolectric.shadows.ShadowMediaPlayer.addMediaInfo(org.robolectric.shadows.util.DataSource.toDataSource(f.path),
            org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(257_000, 0))
        val am = ctx.getSystemService(android.media.AudioManager::class.java)
        val stream = if (BuildConfig.TV) android.media.AudioManager.STREAM_MUSIC else android.media.AudioManager.STREAM_ALARM
        am.setStreamVolume(stream, 2, 0)
        val c = Robolectric.buildService(AdhanService::class.java, android.content.Intent().putExtra("prayer", ASR))
            .create().startCommand(0, 1)
        assertEquals(am.getStreamMaxVolume(stream), am.getStreamVolume(stream))
        val main = shadowOf(android.os.Looper.getMainLooper())
        main.idleFor(java.time.Duration.ofSeconds(250))
        assertFalse("لا يتوقف قبل نهايته", shadowOf(c.get()).isStoppedBySelf)
        main.idleFor(java.time.Duration.ofSeconds(10))
        assertTrue(shadowOf(c.get()).isStoppedBySelf)
        c.destroy()
        assertEquals(2, am.getStreamVolume(stream))
        f.delete()
    }

    @Test fun rejectsWrongAudio() {
        assertThrows(IllegalStateException::class.java) { AdhanAudio.RABEH.save(ctx, byteArrayOf(1)) }
        assertNull(AdhanAudio.RABEH.file(ctx))
    }

    @Test fun longestDua() {
        val longest = Duas.all.maxBy { it.text.length }
        val s = (1..27).flatMap { d -> (0..11).map { at(d, 13 + it / 6, it % 6 * 10) } }.first { it.dua === longest }
        save(BoardView(ctx).apply { state = s }, 1920, 1080, "longest")
        save(BoardView(ctx).apply { state = s }, 1080, 1920, "longest-portrait")
    }

    @Test @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    fun settingsOnTvSize() {
        val a = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        save(a.get().window.decorView, 1920, 1080, "settings-tv")
    }

    @Test fun quranBetweenAsrAndMaghrib() {
        assertFalse(at(27, 15, 37).quranTime) // أذكار العصر
        assertTrue(at(27, 15, 38).quranTime)
        assertNull("لا يقطعها دعاء", at(27, 15, 40).dua)
        assertTrue(at(27, 17, 28, 59).quranTime)
        assertFalse("قبيل المغرب 17:34", at(27, 17, 29).quranTime)
        assertFalse(at(27, 14, 0).quranTime)
        prefs.quranMinutes = 30
        assertTrue(at(27, 16, 7).quranTime)
        assertFalse(at(27, 16, 8).quranTime)
        prefs.quranOn = false
        assertFalse(at(27, 15, 50).quranTime)
        assertNotNull(at(27, 15, 50).dua)
    }

    @Test fun quranText() {
        val a = Quran.load(ctx, Riwaya.HAFS, Division.KUFI).texts
        assertEquals(Division.KUFI.size, a.size)
        assertEquals(114, Quran.SURAHS.size)
        assertTrue(a[0].startsWith("بِسۡمِ"))
        assertEquals(113, Division.KUFI.surah(6235))
        assertEquals(6, Division.KUFI.number(6235))
        assertEquals("https://everyayah.com/data/Maher_AlMuaiqly_64kbps/002255.mp3", Reciter.MUAIQLY.url(Division.KUFI.start(1) + 254))
        assertFalse(Division.KUFI.needsBasmala(0))
        assertTrue(Division.KUFI.needsBasmala(7))
        assertFalse(Division.KUFI.needsBasmala(8))
        assertFalse("التوبة", Division.KUFI.needsBasmala(Division.KUFI.start(8)))
    }

    /** ينتظر خيط التحميل ثم ينفّذ ما أرسله. */
    private fun settle() = repeat(20) { Thread.sleep(10); shadowOf(android.os.Looper.getMainLooper()).idle() }

    /** مشغّل ينزّل ملفات وهمية ويقبل بصماتها. */
    private fun fakePlayer(urls: MutableList<String>): QuranPlayer {
        org.robolectric.shadows.ShadowMediaPlayer.setMediaInfoProvider { org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(3000, 0) }
        val p = Passages.get(ctx)
        val hashes = Reciter.entries.flatMap { r ->
            p.all.indices.filter { p.has(it, r) }.flatMap { i ->
                p.all[i].ayahs(r.division).mapIndexed { k, a -> r.url(a) to p.hash(i, k, r) }
            } + (r.basmalaUrl() to p.basmalaHash(r))
        }.toMap()
        return QuranPlayer(ctx, prefs, { hashes.getValue(it.readText()) }) { u, f -> urls += u; f.writeText(u) }
    }

    private fun afterAyah() { shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(3100)); settle() }

    @Test fun recitationMovesThroughAyahs() {
        Quran.load(ctx, Riwaya.HAFS, Division.KUFI)
        val p = Passages.get(ctx)
        prefs.reciter = Reciter.MINSHAWI
        prefs.passage = p.first(111)
        val urls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val q = fakePlayer(urls)
        val a = q.update(true)!!
        assertEquals("سورة الإخلاص", a.title)
        assertTrue(a.source, a.source.startsWith("البسملة"))
        settle()
        assertTrue(urls[0], urls[0].endsWith("Minshawy_Murattal_128kbps/001001.mp3"))
        assertTrue(urls[1], urls[1].endsWith("Minshawy_Murattal_128kbps/112001.mp3"))
        for (n in 1..3) { afterAyah(); assertTrue(q.update(true)!!.source.startsWith("الآية $n")) }
        assertTrue(q.audible)
        // انتهى الوقت في منتصف السورة: تُكمل ثم يتوقف
        assertTrue(q.update(false, finish = true)!!.source.startsWith("الآية 3"))
        afterAyah()
        assertTrue(q.update(false, finish = true)!!.source.startsWith("الآية 4"))
        assertEquals("لا يتقدم قبل إتمام المقطع", p.first(111), prefs.passage)
        afterAyah()
        assertNull(q.update(false, finish = true))
        assertFalse(q.running)
        assertEquals(p.first(112), prefs.passage)
        // إيقاف فوري للأذان، ثم يعود من أول المقطع
        assertNotNull(q.update(true)); settle(); afterAyah(); afterAyah()
        assertNull(q.update(false))
        assertEquals(p.first(112), prefs.passage)
        assertTrue(q.update(true)!!.source.startsWith("البسملة"))
        q.mute()
        assertFalse(q.audible)
        assertNotNull(q.update(true))
        q.close()
    }

    @Test fun changedAudioIsNeverPlayed() {
        Quran.load(ctx, Riwaya.HAFS, Division.KUFI)
        prefs.reciter = Reciter.MINSHAWI
        val q = QuranPlayer(ctx, prefs) { _, f -> f.writeText("ملف آخر") }
        q.update(true); settle()
        assertTrue(File(ctx.cacheDir, "quran").list()!!.none { it.endsWith(".mp3") })
        assertNotNull("يُعرض النص دون صوت", q.update(true, System.currentTimeMillis() + 60_000))
        q.close()
    }

    @Test fun passages() {
        val p = Passages.get(ctx)
        assertEquals("كل السور", (0..113).toList(), p.all.map { it.surah }.distinct())
        for (riwaya in Riwaya.entries) {
            val m = Quran.load(ctx, riwaya, Division.KUFI)
            for (x in p.all) for (a in x.ayahs(Division.KUFI)) { assertEquals(x.surah, m.division.surah(a)); assertTrue(m.texts[a].isNotBlank()) }
        }
        val kufi = Quran.load(ctx, Riwaya.WARSH, Division.KUFI).texts
        val madani = Quran.load(ctx, Riwaya.WARSH, Division.MADANI).texts
        for (x in p.all.drop(1)) assertEquals("حدود المقطع واحدة في التقسيمين",
            x.ayahs(Division.KUFI).joinToString(" ") { kufi[it] }, x.ayahs(Division.MADANI).joinToString(" ") { madani[it] })
        for (r in Reciter.entries) {
            val mine = p.all.indices.filter { p.has(it, r) }
            println("PASSAGES $r ${mine.size} " + mine.map { p.all[it].surah }.distinct().size)
            assertTrue("$r", mine.map { p.all[it].surah }.distinct().size >= 100)
            for (i in mine) for (k in p.all[i].ayahs(r.division).toList().indices) assertEquals(32, p.hash(i, k, r).length)
            assertEquals(32, p.basmalaHash(r).length)
        }
    }

    @Test fun recitationFallsBackToTextOffline() {
        Quran.load(ctx, Riwaya.HAFS, Division.KUFI)
        prefs.reciter = Reciter.MINSHAWI
        val q = QuranPlayer(ctx, prefs) { _, _ -> error("offline") }
        assertTrue(q.update(true)!!.source.startsWith("الآية 1")); settle()
        assertTrue("ينتقل للآية التالية دون صوت", q.update(true, System.currentTimeMillis() + 60_000)!!.source.startsWith("الآية 2"))
        q.close()
    }

    @Test fun verseScreens() {
        val a = Quran.load(ctx, Riwaya.HAFS, Division.KUFI).texts
        fun shot(i: Int, p: Float, w: Int, h: Int, n: String, pal: Palette = Palette.EMERALD, pat: Pattern = Pattern.KHATAM) {
            val s = at(27, 16, 0)
            s.verse = Verse("سورة ${Quran.SURAHS[Division.KUFI.surah(i)]}", a[i], "الآية ${Division.KUFI.number(i)}  •  محمد صديق المنشاوي", p, Riwaya.HAFS)
            save(BoardView(ctx).apply { setTheme(pal, pat); state = s }, w, h, n)
        }
        val kursi = Division.KUFI.start(1) + 254
        shot(kursi, 0f, 1920, 1080, "verse-long", Palette.LAPIS, Pattern.GIRIH)
        shot(kursi, .99f, 1920, 1080, "verse-long-end")
        shot(kursi, 0f, 1080, 2340, "verse-portrait", Palette.SAND, Pattern.ARABESQUE)
        shot(Division.KUFI.start(1) + 281, .5f, 1080, 1920, "verse-longest-portrait")
        shot(Division.KUFI.start(1) + 1, 0f, 1920, 1080, "verse-short", Palette.BLACK, Pattern.MUQARNAS)
    }

    @Test fun versePagesKeepEveryLetter() {
        val v = BoardView(ctx)
        val a = Quran.load(ctx, Riwaya.HAFS, Division.KUFI).texts
        for ((w, h, min) in listOf(Triple(1670f, 348f, 56f), Triple(900f, 437f, 48f)))
            for (t in a.sortedByDescending { it.length }.take(150) + a.take(50)) {
                val p = v.paginate(t, Riwaya.HAFS, w, h, min)
                assertEquals(t, p.joinToString("") { it.second.text })
                assertTrue(p.all { it.second.height <= h })
            }
    }

    @Test fun warshText() {
        val m = Quran.load(ctx, Riwaya.WARSH, Division.KUFI)
        val a = m.texts
        assertEquals(Division.KUFI.size, a.size)
        assertTrue(a[3], a[3].startsWith("مَلِكِ يَوْمِ"))
        assertTrue(a.none { t -> t.isBlank() || t.any { it in "|#0123456789" } })
        assertEquals("بسملة الفاتحة لا تُعدّ آية عند ورش", 0, m.number(0))
        assertEquals(1, m.number(1))
        assertEquals("«ذلك الكتاب» من الآية الأولى", 1, m.number(8))
        assertEquals(285, m.number(Division.KUFI.start(2) - 1))
        val v = BoardView(ctx)
        for ((w, h, min) in listOf(Triple(1670f, 348f, 56f), Triple(900f, 437f, 48f))) for (t in a.sortedByDescending { it.length }.take(150)) {
            val p = v.paginate(t, Riwaya.WARSH, w, h, min)
            assertEquals(t, p.joinToString("") { it.second.text })
            assertTrue(p.all { it.second.height <= h })
        }
        fun shot(t: String, p: Float, w: Int, h: Int, n: String, pal: Palette) {
            val s = at(27, 16, 0)
            s.verse = Verse("سورة البقرة", t, "الآية 253  •  ورش  •  ياسين الجزائري", p, Riwaya.WARSH)
            save(BoardView(ctx).apply { setTheme(pal, Pattern.ZELLIGE); state = s }, w, h, n)
        }
        val kursi = Division.KUFI.start(1) + 254
        shot(a[kursi], 0f, 1920, 1080, "warsh", Palette.EMERALD)
        shot(a[0] + "\n" + a[7], 0f, 1920, 1080, "warsh-basmala", Palette.LAPIS)
        shot(a[kursi], 0f, 1080, 2340, "warsh-portrait", Palette.SAND)
        shot(a[8] + " " + a[9], 0f, 1920, 1080, "warsh-short", Palette.BLACK)
    }

    @Test fun warshReciterStartsSurahWithItsOwnBasmala() {
        val a = Quran.load(ctx, Riwaya.WARSH, Division.KUFI).texts
        prefs.reciter = Reciter.YASSIN
        prefs.passage = Passages.get(ctx).first(111)
        val urls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val q = fakePlayer(urls)
        val v = q.update(true)!!
        assertEquals(a[0] + "\n" + a[Division.KUFI.start(111)], v.text)
        assertEquals(Riwaya.WARSH, v.riwaya)
        settle()
        assertTrue(urls[0], urls[0].endsWith("/warsh/warsh_yassin_al_jazaery_64kbps/112001.mp3"))
        q.close()
        prefs.reciter = null
        assertEquals("الافتراضي دون صوت", Riwaya.WARSH, prefs.riwaya)
    }

    @Test fun abdulBasitFollowsWarshNumbering() {
        val m = Quran.load(ctx, Riwaya.WARSH, Division.MADANI)
        val d = Division.MADANI
        val r = Reciter.ABDULBASIT
        assertEquals(6214, m.texts.size)
        assertTrue(m.texts[0].startsWith("اِ۬لْحَمْدُ لِلهِ"))
        assertTrue(m.basmala.startsWith("بِسْمِ"))
        val kufi = Quran.load(ctx, Riwaya.WARSH, Division.KUFI).texts
        assertEquals("«ألم» و«ذلك الكتاب» آية واحدة", kufi[7] + " " + kufi[8], m.texts[7])
        assertTrue(r.url(7), r.url(7).endsWith("Abdul_Basit_128kbps/002001.mp3"))
        assertTrue(r.url(d.start(1) + 284).endsWith("/002285.mp3"))
        assertTrue(r.url(d.start(113) + 5).endsWith("/114006.mp3"))
        // مواضع يختلف فيها تقسيم التسجيل عن المصحف
        val sh = d.start(25)
        fun bare(t: String) = t.filter { it.isLetter() || it == ' ' }
        assertTrue(bare(m.texts[sh + 209]).endsWith("به الشيطين"))
        assertEquals(210, m.number(sh + 210))
        assertEquals(226, m.number(sh + 226))
        val mu = d.start(66)
        assertTrue(bare(m.texts[mu + 8]).let { it.startsWith("قالوا") && it.endsWith("كبير") })
        assertEquals(31, m.number(mu + 29))
        assertEquals("لا ينقص حرف", kufi.drop(1).joinToString(" "), m.texts.joinToString(" "))
        assertTrue(d.needsBasmala(0) && d.needsBasmala(7) && !d.needsBasmala(d.start(8)))
    }

    @Test fun husaryUsesTheRightSource() {
        val r = Reciter.HUSARY
        fun u(s: Int, a: Int) = r.url(Division.KUFI.start(s - 1) + a - 1)
        assertTrue(r.basmalaUrl().endsWith("/01.zip/001001.mp3"))
        assertTrue(u(2, 141).endsWith("/01.zip/002141.mp3"))
        assertTrue(u(2, 142).endsWith("/02.zip/002142.mp3"))
        assertTrue(u(114, 6).endsWith("/30.zip/114006.mp3"))
    }

    @Test fun changingReciterKeepsThePlace() {
        prefs.passage = Passages.get(ctx).first(104) // الفيل
        prefs.reciter = Reciter.ABDULBASIT
        val urls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val q = fakePlayer(urls)
        q.update(true) // يبدأ تحميل النص إن لم يحمّله اختبار سابق
        repeat(100) { if (Quran.loaded(Riwaya.WARSH, Division.MADANI) == null) settle() }
        settle()
        val v = q.update(true)!!
        assertEquals("سورة الفيل", v.title)
        assertTrue(v.source, v.source.startsWith("البسملة  •  ورش  •  عبد الباسط"))
        settle()
        assertTrue(urls[0], urls[0].endsWith("/Abdul_Basit_Murattal_64kbps/001001.mp3"))
        assertTrue(urls[1], urls[1].endsWith("/warsh/warsh_Abdul_Basit_128kbps/105001.mp3"))
        q.close()
    }

    @Test fun trialShowsVersesAndKeepsThePlace() {
        prefs.configured = true
        prefs.soundMode = Prefs.SOUND_OFF
        PRAYERS.forEach { prefs.setIqama(it, 0) } // حتى لا يصادف وقت إقامة
        Quran.load(ctx, Riwaya.WARSH, Division.KUFI)
        prefs.passage = 20
        QuranPlayer.trialUntil = System.currentTimeMillis() + QuranPlayer.TRIAL_MS
        val a = Robolectric.buildActivity(MainActivity::class.java).setup()
        prefs.passage = 25
        a.pause()
        assertEquals(0L, QuranPlayer.trialUntil)
        if (BoardState.at(System.currentTimeMillis(), prefs, repo).phase == Phase.WAITING) assertEquals(20, prefs.passage)
        a.destroy()
    }

    @Test fun themes() = Palette.entries.forEachIndexed { i, p ->
        val pat = Pattern.entries[i % Pattern.entries.size]
        save(BoardView(ctx).apply { setTheme(p, pat); state = at(27, 13, 39, 49) }, 1920, 1080, "theme-$p")
        save(BoardView(ctx).apply { setTheme(p, pat); state = at(27, 15, 20, 5) }, 1920, 1080, "theme-$p-iqama")
    }

    @Test fun algerianZellij() = Palette.entries.forEach { p ->
        val v = BoardView(ctx).apply { setTheme(p, Pattern.ALGERIAN); state = at(27, 13, 39, 49) }
        save(v, 1920, 1080, "zellij-$p")
        if (p == Palette.EMERALD || p == Palette.SAND) save(v, 1080, 2340, "zellij-$p-portrait")
        v.state = at(27, 14, 0, 5)
        if (p == Palette.LAPIS) save(v, 1920, 1080, "zellij-dua")
    }

    @Test fun adhanScene() {
        assertTrue(at(27, 15, 13, 20).adhanScene)
        assertEquals("العصر", at(27, 15, 13, 20).adhanFor)
        assertFalse(at(27, 15, 20).adhanScene)
        save(BoardView(ctx).apply { state = at(27, 15, 13, 20) }, 1080, 1920, "adhan-portrait")
        for (p in Palette.entries)
            save(BoardView(ctx).apply { setTheme(p, Pattern.KHATAM); state = at(27, 15, 13, 20) }, 1920, 1080, "adhan-$p")
        for ((n, p) in AdhanPhotos.ALL.withIndex()) {
            val v = BoardView(ctx).apply { state = at(27, 15, 13, 20); photos = AdhanPhotos(resources, listOf(p)) { } }
            save(v, 1920, 1080, "photo$n") // الأول يبدأ التحميل
            var tries = 0
            while (v.photos.photo == null && tries++ < 100) { Thread.sleep(30); shadowOf(android.os.Looper.getMainLooper()).idle() }
            assertEquals(p.place, p, v.photos.photo)
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
            save(v, 1920, 1080, "photo$n")
            save(v, 1080, 1920, "photo$n-portrait")
        }
        prefs.photos = false
        assertFalse(at(27, 15, 13, 20).adhanScene)
    }

    @Test fun setifMosques() {
        val m = Mosques.forWilaya(ctx, 19)
        assertTrue(m.size > 100)
        assertEquals(m.size, m.map { it.label }.toSet().size)
        assertTrue(m.any { it.label == "مسجد عمر بن الخطاب - بوعنداس" })
        assertTrue(Mosques.normalize("مسجد الأوريسيا") == Mosques.normalize("مسجد الاوريسيا"))
        assertTrue(Mosques.forWilaya(ctx, 16).size > 200)
        assertTrue(Wilayas.all.count { Mosques.forWilaya(ctx, it.id).isNotEmpty() } >= 67)
    }

    @Test fun phases() {
        assertEquals(Phase.WAITING, at(27, 15, 12, 59).phase)
        assertEquals("00:00:01", at(27, 15, 12, 59).panelValue)
        assertEquals(Phase.ADHAN, at(27, 15, 13).phase)
        assertEquals(Phase.IQAMA, at(27, 15, 14).phase)
        assertEquals("14:00", at(27, 15, 14).panelValue)
        assertEquals(Phase.PRAYING, at(27, 15, 28).phase)
        assertEquals(Phase.PRAYING, at(27, 15, 32, 59).phase)
        val dhikr = at(27, 15, 33) // 5 دقائق بعد إقامة 15:28
        assertEquals(Phase.ADHKAR, dhikr.phase)
        assertSame(Duas.afterPrayer[0], dhikr.dua)
        assertSame(Duas.afterPrayer[1], at(27, 15, 34).dua)
        assertEquals(Phase.ADHKAR, at(27, 15, 37, 59).phase)
        prefs.adhkarAfter = 0
        val after = at(27, 15, 31)
        assertEquals(Phase.WAITING, after.phase)
        assertEquals(MAGHRIB, after.active)
        prefs.setIqama(ASR, 0)
        assertEquals(Phase.PRAYING, at(27, 15, 14).phase)
        assertEquals(Phase.WAITING, at(27, 15, 16).phase)
    }

    @Test fun nightCountsToTomorrowAndCrossesYear() {
        val s = at(31, 23, 0)
        assertEquals(FAJR, s.active)
        assertTrue(s.panelValue, s.panelValue.startsWith("07:"))
    }

    @Test fun fridayHasNoIqamaCountdown() {
        assertEquals(Phase.ADHAN, at(25, 12, 40).phase)
        assertTrue(at(25, 12, 40).isJumua)
        assertEquals(Phase.WAITING, at(25, 12, 45).phase)
    }

    @Test fun adjustmentsApply() {
        prefs.setAdjust(ASR, 1)
        assertEquals("15:14", BoardState.hm(at(27, 13, 0).times[ASR]))
    }

    @Test fun rejectsTimesForAnotherPlace() {
        val json = javaClass.getResource("/aladhan-2026-12.json")!!.readText()
        assertThrows(IllegalArgumentException::class.java) {
            TimesRepository.parse(json, Wilayas.byId(37), 2026, 12)
        }
    }

    @Test @Config(qualifiers = "w411dp-h3700dp-xhdpi")
    fun settingsScreen() {
        val a = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        save(a.get().window.decorView, 822, 7200, "settings")
        a.pause()
        assertTrue(prefs.configured)
        assertEquals("مسجد عمر بن الخطاب - بوعنداس مركز", prefs.mosqueName)
    }

    @Test fun mainScreenStarts() {
        prefs.configured = true
        val a = Robolectric.buildActivity(MainActivity::class.java).setup()
        a.pause().destroy()
    }
}
