package dz.mawaqit.masjid

import android.content.Context
import android.content.SharedPreferences

val PRAYER_NAMES = listOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء")

/** الصلوات الخمس (دون الشروق). */
val PRAYERS = listOf(FAJR, DHUHR, ASR, MAGHRIB, ISHA)

class Prefs(context: Context) {
    val sp: SharedPreferences = context.getSharedPreferences("mawaqit", Context.MODE_PRIVATE)

    var configured: Boolean
        get() = sp.getBoolean("configured", false)
        set(v) = sp.edit().putBoolean("configured", v).apply()

    var mosqueName: String
        get() = sp.getString("mosque", "") ?: ""
        set(v) = sp.edit().putString("mosque", v.trim()).apply()

    var wilayaId: Int
        get() = sp.getInt("wilaya", 16)
        set(v) = sp.edit().putInt("wilaya", v).apply()

    /** الهلال يُرى في الجزائر غالبًا بعد تقويم أم القرى بيوم، لذلك الافتراضي -1. */
    var hijriOffset: Int
        get() = sp.getInt("hijri", -1)
        set(v) = sp.edit().putInt("hijri", v).apply()

    /** الافتراضي الأذان، إلا لمن أوقف النغمة في الإصدارات السابقة. */
    var soundMode: Int
        get() = sp.getInt("soundMode", if (sp.getBoolean("sound", true)) SOUND_ADHAN else SOUND_OFF)
        set(v) = sp.edit().putInt("soundMode", v).apply()

    /** تفعيل الصوت لكل صلاة على حدة. */
    fun adhanOn(p: Int): Boolean = sp.getBoolean("adhanOn$p", true)
    fun setAdhanOn(p: Int, v: Boolean) = sp.edit().putBoolean("adhanOn$p", v).apply()

    /** هل يصدر صوت لهذه الصلاة؟ */
    fun soundFor(p: Int): Boolean = soundMode != SOUND_OFF && adhanOn(p)

    /** نسبة من أقصى صوت الجهاز؛ يعود الصوت كما كان بعد الأذان. */
    var adhanVolume: Int
        get() = sp.getInt("adhanVolume", 100)
        set(v) = sp.edit().putInt("adhanVolume", v).apply()

    /** وقت آخر أذان شُغّل. */
    var lastAdhan: Long
        get() = sp.getLong("lastAdhan", 0)
        set(v) = sp.edit().putLong("lastAdhan", v).apply()

    /** تظهر أذكار ما بعد الصلاة بعد الإقامة بهذه الدقائق، و0 لإيقافها. */
    var adhkarAfter: Int
        get() = sp.getInt("adhkarAfter", 5)
        set(v) = sp.edit().putInt("adhkarAfter", v).apply()

    /** بالدقائق، و0 لإيقاف الأدعية. */
    var duaEvery: Int
        get() = sp.getInt("dua", 10)
        set(v) = sp.edit().putInt("dua", v).apply()

    /** نسخة التلفاز فقط. */
    var autoStart: Boolean
        get() = sp.getBoolean("autostart", false)
        set(v) = sp.edit().putBoolean("autostart", v).apply()

    fun iqama(p: Int): Int = sp.getInt("iqama$p", when (p) {
        FAJR -> 20
        MAGHRIB -> 5
        ISHA -> 10
        else -> 15
    })
    fun setIqama(p: Int, v: Int) = sp.edit().putInt("iqama$p", v).apply()

    /** تعديل بالدقائق لمطابقة رزنامة المسجد. */
    fun adjust(p: Int): Int = sp.getInt("adj$p", 0)
    fun setAdjust(p: Int, v: Int) = sp.edit().putInt("adj$p", v).apply()

    companion object {
        const val SOUND_OFF = 0
        const val SOUND_TONE = 1
        const val SOUND_ADHAN = 2
    }

    val wilaya: Wilaya get() = Wilayas.byId(wilayaId)
    val title: String get() = mosqueName.ifEmpty { "مواقيت الصلاة - ولاية ${wilaya.name}" }
}
