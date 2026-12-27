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

    @Test fun recitationMovesThroughAyahs() {
        Quran.load(ctx, Riwaya.HAFS, Division.KUFI).texts
        org.robolectric.shadows.ShadowMediaPlayer.setMediaInfoProvider { org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(3000, 0) }
        prefs.reciter = Reciter.JUHANY
        prefs.quranPos = 6 // آخر الفاتحة
        val urls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val q = QuranPlayer(ctx, prefs, { u, f -> urls += u; f.writeText("x") })
        assertEquals("سورة الفاتحة", q.update(true)!!.title)
        settle()
        assertTrue(urls.toString(), urls[0].endsWith("Abdullaah_3awwaad_Al-Juhaynee_128kbps/001007.mp3"))
        assertTrue(urls.any { it.endsWith("/002001.mp3") })
        val main = shadowOf(android.os.Looper.getMainLooper())
        main.idleFor(java.time.Duration.ofMillis(3100)); settle()
        val b = q.update(true)!!
        assertEquals("سورة البقرة", b.title)
        assertTrue(b.source, b.source.startsWith("البسملة"))
        main.idleFor(java.time.Duration.ofMillis(3100)); settle()
        assertTrue(q.update(true)!!.source.startsWith("الآية 1"))
        assertEquals(7, prefs.quranPos)
        assertTrue(q.audible)
        q.mute()
        assertFalse(q.audible)
        assertNotNull(q.update(true))
        assertNull(q.update(false))
        assertEquals("يحفظ الموضع", 7, prefs.quranPos)
        q.close()
    }

    @Test fun recitationFallsBackToTextOffline() {
        Quran.load(ctx, Riwaya.HAFS, Division.KUFI).texts
        prefs.reciter = Reciter.MINSHAWI
        val q = QuranPlayer(ctx, prefs, { _, _ -> error("offline") })
        q.update(true); settle()
        assertNotNull(q.update(true, System.currentTimeMillis() + 60_000))
        assertEquals("ينتقل للآية التالية دون صوت", 1, prefs.quranPos)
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
        val m = Quran.load(ctx, Riwaya.WARSH, Division.KUFI)
        val a = m.texts
        prefs.reciter = Reciter.YASSIN
        prefs.quranPos = 7
        val urls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val q = QuranPlayer(ctx, prefs, { u, f -> urls += u; f.writeText("x") })
        val v = q.update(true)!!
        assertEquals(a[0] + "\n" + a[7], v.text)
        assertEquals(Riwaya.WARSH, v.riwaya)
        settle()
        assertTrue(urls[0], urls[0].endsWith("/warsh/warsh_yassin_al_jazaery_64kbps/002001.mp3"))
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
        assertEquals(7, Quran.convert(ctx, 8, Division.KUFI, d))
        assertEquals(7, Quran.convert(ctx, 7, d, Division.KUFI))
        assertEquals(d.start(66), Quran.convert(ctx, Division.KUFI.start(66), Division.KUFI, d))
        assertEquals(6235, Quran.convert(ctx, 6213, d, Division.KUFI))
    }

    @Test fun husaryUsesTheRightSource() {
        val d = Division.KUFI
        val r = Reciter.HUSARY
        fun u(s: Int, a: Int) = r.url(d.start(s - 1) + a - 1)
        assertTrue(r.basmalaUrl().endsWith("/01.zip/001001.mp3"))
        assertTrue(u(2, 141).endsWith("/01.zip/002141.mp3"))
        assertTrue(u(2, 142).endsWith("/02.zip/002142.mp3"))
        assertTrue(u(114, 5).endsWith("/30.zip/114005.mp3"))
        // الأحقاف 15: ملفها برواية حفص، فتُقتطع من التسجيل الكامل
        assertTrue(u(46, 15).endsWith("/r3/046.mp3#3647920-4451360/11254242"))
        assertEquals(37, HusaryWarsh.REPLACED.size)
        for ((k, cut) in HusaryWarsh.REPLACED) {
            assertTrue("$k", k % 1000 in 1..d.start(k / 1000).let { it - d.start(k / 1000 - 1) })
            assertTrue("$k", cut.last - cut.first in 4000..110000)
            assertTrue(u(k / 1000, k % 1000).contains("/r3/%03d.mp3#".format(k / 1000)))
        }
    }

    @Test fun changingReciterKeepsThePlace() {
        prefs.quranPos = Division.KUFI.start(17) // الكهف
        prefs.reciter = Reciter.ABDULBASIT
        val urls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val q = QuranPlayer(ctx, prefs, { u, f -> urls += u; f.writeText("x") })
        assertNull(q.update(true))
        repeat(100) { if (prefs.quranDivision != Division.MADANI) settle() }
        val v = q.update(true)!!
        assertEquals("سورة الكهف", v.title)
        assertTrue(v.source, v.source.startsWith("البسملة  •  ورش  •  عبد الباسط"))
        settle()
        assertTrue(urls[0], urls[0].endsWith("/Abdul_Basit_Murattal_64kbps/001001.mp3"))
        assertTrue(urls[1], urls[1].endsWith("/warsh/warsh_Abdul_Basit_128kbps/018001.mp3"))
        q.close()
    }

    @Test fun trialShowsVersesAndKeepsThePlace() {
        prefs.configured = true
        prefs.soundMode = Prefs.SOUND_OFF
        PRAYERS.forEach { prefs.setIqama(it, 0) } // حتى لا يصادف وقت إقامة
        Quran.load(ctx, Riwaya.WARSH, Division.KUFI)
        prefs.quranPos = 20
        QuranPlayer.trialUntil = System.currentTimeMillis() + QuranPlayer.TRIAL_MS
        val a = Robolectric.buildActivity(MainActivity::class.java).setup()
        prefs.quranPos = 25
        a.pause()
        assertEquals(0L, QuranPlayer.trialUntil)
        if (BoardState.at(System.currentTimeMillis(), prefs, repo).phase == Phase.WAITING) assertEquals(20, prefs.quranPos)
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
