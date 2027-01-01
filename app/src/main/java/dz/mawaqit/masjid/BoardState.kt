package dz.mawaqit.masjid

import android.icu.util.IslamicCalendar
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class Phase { WAITING, ADHAN, IQAMA, PRAYING, ADHKAR }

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
    /** الجزء المتبقي من مدة انتظار الإقامة، من 1 إلى 0. */
    val iqamaLeft: Float,
    val dua: Dua?,
    /** فترة عرض الآيات بين العصر والمغرب. */
    val quranTime: Boolean,
    /** صور المساجد تملأ الشاشة أثناء الأذان. */
    val adhanScene: Boolean,
    /** الصلاة التي يُؤذَّن لها الآن، أو فارغ عند تجربة الصوت. */
    val adhanFor: String,
) {
    /** يملؤها [QuranPlayer] أثناء [quranTime]. */
    var verse: Verse? = null

    companion object {
        private const val ADHAN_SECONDS = 60
        private const val PRAYING_SECONDS = 120
        /** أطول أذان أقل من ستّ دقائق. */
        private const val ADHAN_LONGEST = 360
        const val DUA_SECONDS = 60
        private const val QUIET_BEFORE_ADHAN = 120
        /** تتوقف التلاوة قبل المغرب بخمس دقائق. */
        private const val QURAN_ENDS_BEFORE = 300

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

        fun at(now: Long, prefs: Prefs, repo: TimesRepository, playing: Boolean = false,
               audioReady: Boolean = true,
               reciting: Boolean = false): BoardState {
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
            var title = if (friday && active == DHUHR) "الجمعة بعد" else "أذان ${PRAYER_NAMES[active]} بعد"
            val nextAt = if (today.times[active] * 60 > sec) today.times[active] * 60 else {
                val tomorrow = (c.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
                86400 + repo.day(tomorrow).times[FAJR] * 60
            }
            var value = hms(nextAt - sec)

            var iqamaLeft = 0f
            var dua: Dua? = null
            val last = PRAYERS.lastOrNull { today.times[it] * 60 <= sec }
            val jumuaNow = friday && last == DHUHR
            if (last != null) {
                val since = sec - today.times[last] * 60
                val wait = prefs.iqama(last) * 60
                val prayed = maxOf(wait, ADHAN_SECONDS) +
                    if (prefs.adhkarAfter > 0) prefs.adhkarAfter * 60 else PRAYING_SECONDS
                when {
                    since < ADHAN_SECONDS -> {
                        phase = Phase.ADHAN
                        title = "حان الآن وقت أذان"
                        value = if (jumuaNow) "الجمعة" else PRAYER_NAMES[last]
                    }
                    jumuaNow -> Unit // خطبة الجمعة: لا عدّ للإقامة
                    since < wait -> {
                        phase = Phase.IQAMA
                        title = "إقامة صلاة ${PRAYER_NAMES[last]} بعد"
                        iqamaLeft = (wait - since).toFloat() / wait
                        value = "%02d:%02d".format(Locale.ROOT, (wait - since) / 60, (wait - since) % 60)
                    }
                    since < prayed -> {
                        phase = Phase.PRAYING
                        title = "أقيمت الصلاة"
                        value = PRAYER_NAMES[last]
                    }
                    prefs.adhkarAfter > 0 && since < prayed + Duas.afterPrayer.size * DUA_SECONDS -> {
                        phase = Phase.ADHKAR
                        dua = Duas.afterPrayer[(since - prayed) / DUA_SECONDS]
                    }
                }
                if (phase != Phase.WAITING && phase != Phase.ADHKAR) active = last
            }

            // تبدأ الآيات بعد أذكار العصر
            val asrEnd = today.times[ASR] * 60 + maxOf(prefs.iqama(ASR) * 60, ADHAN_SECONDS) +
                if (prefs.adhkarAfter > 0) prefs.adhkarAfter * 60 + Duas.afterPrayer.size * DUA_SECONDS else PRAYING_SECONDS
            val quranTime = prefs.quranOn && phase == Phase.WAITING && last == ASR && nextAt - sec > QURAN_ENDS_BEFORE &&
                (prefs.quranMinutes == 0 || sec < asrEnd + prefs.quranMinutes * 60)

            // دعاء جديد لمدة دقيقة كل duaEvery دقيقة، ولا يظهر قبيل الأذان
            val every = prefs.duaEvery * 60
            if (every > 0 && !quranTime && phase == Phase.WAITING && sec % every < DUA_SECONDS &&
                nextAt - sec > QUIET_BEFORE_ADHAN) {
                val day = Math.floorDiv(now, 86400000L)
                dua = Duas.all[((day * 7 + sec / every) % Duas.all.size).toInt()]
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
                status = if (playing) (if (BuildConfig.TV) "اضغط OK لإيقاف صوت الأذان" else "◼  المس هنا لإيقاف صوت الأذان")
                    else if (reciting) (if (BuildConfig.TV) "اضغط OK لإيقاف صوت التلاوة" else "◼  المس هنا لإيقاف صوت التلاوة")
                    else if (phase == Phase.IQAMA || phase == Phase.PRAYING) "الرجاء إغلاق الهاتف"
                    else if (!audioReady) "صوت الأذان لم يُنزَّل بعد، تأكد من الاتصال بالإنترنت"
                    else "ولاية ${prefs.wilaya.name}  •  $source",
                iqamaLeft = iqamaLeft,
                dua = dua,
                quranTime = quranTime,
                adhanScene = prefs.photos && (playing || phase == Phase.ADHAN),
                adhanFor = if (last == null || sec - today.times[last] * 60 >= ADHAN_LONGEST) ""
                    else if (jumuaNow) "الجمعة" else PRAYER_NAMES[last],
            )
        }
    }
}
