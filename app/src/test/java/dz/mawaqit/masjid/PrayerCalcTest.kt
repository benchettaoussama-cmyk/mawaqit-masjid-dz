package dz.mawaqit.masjid

import org.junit.Assert.*
import org.junit.Test

class PrayerCalcTest {
    private fun t(s: String) = s.split(":").let { it[0].toInt() * 60 + it[1].toInt() }

    /** شاشة مسجد عمر بن الخطاب، بوعنداس (سطيف)، 27 ديسمبر 2026. */
    @Test fun matchesMosqueScreenInBouandas() {
        val expected = listOf("06:17", "07:50", "12:40", "15:14", "17:35", "18:59").map(::t)
        val actual = PrayerCalc.times(36.50, 5.10, 2026, 12, 27)
        println("bouandas expected=$expected actual=$actual setif=${PrayerCalc.times(36.19, 5.41, 2026, 12, 27)}")
        expected.zip(actual).forEach { (e, a) -> assertEquals(e.toDouble(), a.toDouble(), 2.0) }
    }

    @Test fun everyWilayaHasOrderedTimesAllYear() {
        assertEquals(69, Wilayas.all.map { it.id }.toSet().size)
        for (w in Wilayas.all) for (m in 1..12) {
            val x = PrayerCalc.times(w.lat, w.lon, 2027, m, 15)
            assertEquals("${w.name} $m $x", x.sorted(), x)
            assertTrue(x.last() < 1440)
        }
    }
}
