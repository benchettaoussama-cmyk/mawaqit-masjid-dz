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
        val dir = File("build/screenshots").apply { mkdirs() }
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
