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
        assertTrue(Mosques.forWilaya(ctx, 16).isEmpty())
    }

    @Test fun phases() {
        assertEquals(Phase.WAITING, at(27, 15, 12, 59).phase)
        assertEquals("00:00:01", at(27, 15, 12, 59).panelValue)
        assertEquals(Phase.ADHAN, at(27, 15, 13).phase)
        assertEquals(Phase.IQAMA, at(27, 15, 14).phase)
        assertEquals("14:00", at(27, 15, 14).panelValue)
        assertEquals(Phase.PRAYING, at(27, 15, 28).phase)
        val after = at(27, 15, 30)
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

    @Test @Config(qualifiers = "w411dp-h2600dp-xhdpi")
    fun settingsScreen() {
        val a = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        save(a.get().window.decorView, 822, 3000, "settings")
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
