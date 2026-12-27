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
        val f = AdhanAudio::class.java.getDeclaredMethod("target", Context::class.java).apply { isAccessible = true }
            .invoke(AdhanAudio.REGULAR, ctx) as File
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
        assertThrows(IllegalStateException::class.java) { AdhanAudio.REGULAR.save(ctx, byteArrayOf(1)) }
        assertNull(AdhanAudio.REGULAR.file(ctx))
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

    @Test @Config(qualifiers = "w411dp-h2900dp-xhdpi")
    fun settingsScreen() {
        val a = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        save(a.get().window.decorView, 822, 5200, "settings")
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
