package dz.mawaqit.masjid

import android.icu.util.IslamicCalendar
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class Phase { WAITING, ADHAN, IQAMA, PRAYING }

/** كل ما تعرضه الشاشة في لحظة معينة. */
class BoardState(
    val title: String,
    val weekday: String,
    val hijri: String,
    val gregorian: String,
    val clock: String,
    val times: DayTimes,
    val jumua: Int,
    val phase: Phase,
    /** الصلاة المعنية: القادمة عند الانتظار، والحالية فيما عداه. */
    val active: Int,
    val isJumua: Boolean,
    val panelTitle: String,
    val panelValue: String,
    val iqama: List<Int>,
    val status: String,
) {
    companion object {
        private const val ADHAN_SECONDS = 60
        private const val PRAYING_SECONDS = 120

        private val DAYS = listOf("الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
        private val MONTHS = listOf("جانفي", "فيفري", "مارس", "أفريل", "ماي", "جوان",
            "جويلية", "أوت", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
        private val HIJRI = listOf("محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
            "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")

        fun hm(min: Int): String = "%02d:%02d".format(Locale.ROOT, min / 60 % 24, min % 60)
        private fun hms(s: Int) = "%02d:%02d:%02d".format(Locale.ROOT, s / 3600, s / 60 % 60, s % 60)

        fun hijriDate(noon: Long, offset: Int): String {
            val ic = IslamicCalendar(android.icu.util.TimeZone.getTimeZone("GMT+01:00"))
            ic.calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
            ic.time = Date(noon + offset * 86400000L)
            return "${ic.get(android.icu.util.Calendar.DAY_OF_MONTH)} " +
                "${HIJRI[ic.get(android.icu.util.Calendar.MONTH)]} ${ic.get(android.icu.util.Calendar.YEAR)}"
        }

        fun at(now: Long, prefs: Prefs, repo: TimesRepository): BoardState {
            val c = algeriaCalendar(now)
            val sec = c.get(Calendar.HOUR_OF_DAY) * 3600 + c.get(Calendar.MINUTE) * 60 + c.get(Calendar.SECOND)
            val dow = c.get(Calendar.DAY_OF_WEEK)
            val friday = dow == Calendar.FRIDAY
            val today = repo.day(c)

            val nextFriday = (c.clone() as Calendar).apply {
                add(Calendar.DAY_OF_MONTH, (Calendar.FRIDAY - dow + 7) % 7)
            }

            var phase = Phase.WAITING
            var active = PRAYERS.firstOrNull { today.times[it] * 60 > sec } ?: FAJR
            var title = "الأذان بعد"
            val nextAt = if (today.times[active] * 60 > sec) today.times[active] * 60 else {
                val tomorrow = (c.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
                86400 + repo.day(tomorrow).times[FAJR] * 60
            }
            var value = hms(nextAt - sec)

            val last = PRAYERS.lastOrNull { today.times[it] * 60 <= sec }
            val jumuaNow = friday && last == DHUHR
            if (last != null) {
                val since = sec - today.times[last] * 60
                val wait = prefs.iqama(last) * 60
                when {
                    since < ADHAN_SECONDS -> {
                        phase = Phase.ADHAN
                        title = "حان الآن وقت أذان"
                        value = if (jumuaNow) "الجمعة" else PRAYER_NAMES[last]
                    }
                    jumuaNow -> Unit // خطبة الجمعة: لا عدّ للإقامة
                    since < wait -> {
                        phase = Phase.IQAMA
                        title = "الإقامة بعد"
                        value = "%02d:%02d".format(Locale.ROOT, (wait - since) / 60, (wait - since) % 60)
                    }
                    since < maxOf(wait, ADHAN_SECONDS) + PRAYING_SECONDS -> {
                        phase = Phase.PRAYING
                        title = "أقيمت الصلاة"
                        value = PRAYER_NAMES[last]
                    }
                }
                if (phase != Phase.WAITING) active = last
            }

            val noon = (c.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 12) }.timeInMillis
            val source = if (today.online) "مواقيت محدّثة من الإنترنت" else "حساب محلي دون إنترنت"
            return BoardState(
                title = prefs.title,
                weekday = DAYS[dow - 1],
                hijri = hijriDate(noon, prefs.hijriOffset),
                gregorian = "${c.get(Calendar.DAY_OF_MONTH)} ${MONTHS[c.get(Calendar.MONTH)]} ${c.get(Calendar.YEAR)}",
                clock = hms(sec),
                times = today.times,
                jumua = repo.day(nextFriday).times[DHUHR],
                phase = phase,
                active = active,
                isJumua = friday && active == DHUHR,
                panelTitle = title,
                panelValue = value,
                iqama = (0..5).map { prefs.iqama(it) },
                status = if (phase == Phase.IQAMA || phase == Phase.PRAYING) "الرجاء إغلاق الهاتف"
                    else "ولاية ${prefs.wilaya.name}  •  $source",
            )
        }
    }
}
