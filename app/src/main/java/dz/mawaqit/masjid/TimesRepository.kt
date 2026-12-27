package dz.mawaqit.masjid

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

val ALGERIA: TimeZone = TimeZone.getTimeZone("GMT+01:00")

fun algeriaCalendar(millis: Long): Calendar =
    Calendar.getInstance(ALGERIA, Locale.ROOT).apply { timeInMillis = millis }

/**
 * يجلب مواقيت الشهر من AlAdhan ويحفظها على الجهاز؛ وعند غياب الإنترنت
 * يستعمل المحفوظ، وإلا فالحساب المحلي [PrayerCalc].
 */
class TimesRepository(private val prefs: Prefs) {

    class Day(val times: DayTimes, val online: Boolean)

    private fun key(w: Int, y: Int, m: Int) = "cal_${w}_${y}_$m"

    fun day(c: Calendar): Day {
        val y = c.get(Calendar.YEAR)
        val m = c.get(Calendar.MONTH) + 1
        val d = c.get(Calendar.DAY_OF_MONTH)
        val w = prefs.wilaya
        val cached = prefs.sp.getString(key(w.id, y, m), null)
            ?.split(";")?.getOrNull(d - 1)?.split(",")?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.size == 6 }
        val base = cached ?: PrayerCalc.times(w.lat, w.lon, y, m, d)
        return Day(base.mapIndexed { i, t -> t + prefs.adjust(i) }, cached != null)
    }

    fun has(c: Calendar): Boolean =
        prefs.sp.contains(key(prefs.wilayaId, c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1))

    /** يُستدعى خارج الخيط الرئيسي. يعيد true إذا توفرت مواقيت الشهر الحالي والقادم. */
    fun sync(now: Long): Boolean {
        val w = prefs.wilaya
        val c = algeriaCalendar(now).apply { set(Calendar.DAY_OF_MONTH, 1) }
        return (0..1).map {
            val y = c.get(Calendar.YEAR)
            val m = c.get(Calendar.MONTH) + 1
            c.add(Calendar.MONTH, 1)
            if (prefs.sp.contains(key(w.id, y, m))) true
            else runCatching {
                val parsed = parse(fetch(w, y, m), w, y, m)
                prefs.sp.edit().putString(key(w.id, y, m), parsed).apply()
            }.isSuccess
        }.all { it }
    }

    private fun fetch(w: Wilaya, y: Int, m: Int): String {
        val url = "https://api.aladhan.com/v1/calendar/$y/$m?latitude=${w.lat}&longitude=${w.lon}" +
            "&method=19&timezonestring=Africa/Algiers"
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 15000
        con.readTimeout = 20000
        try {
            check(con.responseCode == 200) { "HTTP ${con.responseCode}" }
            return con.inputStream.bufferedReader().use { it.readText() }
        } finally {
            con.disconnect()
        }
    }

    companion object {
        private val KEYS = listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Sunset", "Isha")
        private const val MAX_DIFFERENCE = 10

        /** يرفض أي رد ناقص أو بعيد عن الحساب الفلكي المحلي. */
        fun parse(json: String, w: Wilaya, y: Int, m: Int): String {
            val data = JSONObject(json).getJSONArray("data")
            val days = Calendar.getInstance(ALGERIA, Locale.ROOT)
                .apply { clear(); set(y, m - 1, 1) }.getActualMaximum(Calendar.DAY_OF_MONTH)
            require(data.length() == days) { "days=${data.length()}" }
            return (0 until days).joinToString(";") { i ->
                val t = data.getJSONObject(i).getJSONObject("timings")
                val times = KEYS.mapIndexed { k, name ->
                    val (h, min) = t.getString(name).substring(0, 5).split(":").map { it.toInt() }
                    // الخدمة تعيد الغروب الفلكي، والوزارة تضيف دقائق احتياط للمغرب.
                    h * 60 + min + if (k == MAGHRIB) PrayerCalc.MAGHRIB_MARGIN else 0
                }
                val local = PrayerCalc.times(w.lat, w.lon, y, m, i + 1)
                require(times.zip(local).all { (a, b) -> abs(a - b) <= MAX_DIFFERENCE }) { "$times / $local" }
                times.joinToString(",")
            }
        }
    }
}
