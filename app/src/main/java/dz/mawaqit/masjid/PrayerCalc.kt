package dz.mawaqit.masjid

import kotlin.math.*

/** أوقات اليوم بالدقائق منذ منتصف الليل: الفجر، الشروق، الظهر، العصر، المغرب، العشاء. */
typealias DayTimes = List<Int>

const val FAJR = 0
const val SUNRISE = 1
const val DHUHR = 2
const val ASR = 3
const val MAGHRIB = 4
const val ISHA = 5

/**
 * حساب فلكي محلي يعمل دون إنترنت، وفق طريقة وزارة الشؤون الدينية الجزائرية:
 * الفجر 18°، العشاء 17°، العصر بظل المثل، والمغرب بعد الغروب بـ 3 دقائق احتياطًا.
 */
object PrayerCalc {
    private const val UTC_OFFSET = 1.0 // الجزائر UTC+1 طوال السنة
    const val MAGHRIB_MARGIN = 3

    private fun sinD(x: Double) = sin(Math.toRadians(x))
    private fun cosD(x: Double) = cos(Math.toRadians(x))
    private fun norm(x: Double, m: Double) = ((x % m) + m) % m

    fun julianDay(y: Int, m: Int, d: Int): Double {
        val yy = if (m <= 2) y - 1 else y
        val mm = if (m <= 2) m + 12 else m
        val b = 2 - yy / 100 + yy / 400
        return floor(365.25 * (yy + 4716)) + floor(30.6001 * (mm + 1)) + d + b - 1524.5
    }

    /** ميل الشمس (درجات) ومعادلة الزمن (ساعات). */
    private fun sun(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = norm(357.529 + 0.98560028 * d, 360.0)
        val q = norm(280.459 + 0.98564736 * d, 360.0)
        val l = q + 1.915 * sinD(g) + 0.020 * sinD(2 * g)
        val e = 23.439 - 0.00000036 * d
        val ra = norm(Math.toDegrees(atan2(cosD(e) * sinD(l), cosD(l))) / 15, 24.0)
        var eqt = q / 15 - ra
        if (eqt > 12) eqt -= 24
        if (eqt < -12) eqt += 24
        return Math.toDegrees(asin(sinD(e) * sinD(l))) to eqt
    }

    fun times(lat: Double, lon: Double, y: Int, m: Int, d: Int): DayTimes {
        val jd0 = julianDay(y, m, d)

        // يُعاد الحساب بموضع الشمس عند لحظة الصلاة نفسها لتحسين الدقة.
        fun solve(guess: Double, sign: Int, altitude: (Double) -> Double): Double {
            var t = guess
            repeat(3) {
                val (dec, eqt) = sun(jd0 + (t - UTC_OFFSET) / 24)
                val noon = 12 + UTC_OFFSET - lon / 15 - eqt
                t = if (sign == 0) noon else {
                    val c = (sinD(altitude(dec)) - sinD(lat) * sinD(dec)) / (cosD(lat) * cosD(dec))
                    noon + sign * Math.toDegrees(acos(c.coerceIn(-1.0, 1.0))) / 15
                }
            }
            return t
        }

        val asrAltitude = { dec: Double ->
            Math.toDegrees(atan(1 / (1 + tan(Math.toRadians(abs(lat - dec))))))
        }
        fun min(h: Double) = (h * 60).roundToInt()
        return listOf(
            min(solve(6.0, -1) { -18.0 }),
            min(solve(7.0, -1) { -0.833 }),
            min(solve(13.0, 0) { 0.0 }),
            min(solve(16.0, 1, asrAltitude)),
            min(solve(18.0, 1) { -0.833 }) + MAGHRIB_MARGIN,
            min(solve(19.0, 1) { -17.0 }),
        )
    }
}
