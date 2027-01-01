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

    var voice: AdhanVoice
        get() = stored("voice", AdhanVoice.KUWAIT)
        set(v) = sp.edit().putString("voice", v.name).apply()

    var palette: Palette
        get() = stored("palette", Palette.EMERALD)
        set(v) = sp.edit().putString("palette", v.name).apply()

    var pattern: Pattern
        get() = stored("pattern", Pattern.KHATAM)
        set(v) = sp.edit().putString("pattern", v.name).apply()

    /** عرض الآيات بين العصر والمغرب. */
    var quranOn: Boolean
        get() = sp.getBoolean("quranOn", true)
        set(v) = sp.edit().putBoolean("quranOn", v).apply()

    /** null لعرض الآيات دون صوت. الافتراضي عبد الباسط، إلا لمن اختار «دون صوت» قبل 1.9.1 (حُفظت الرواية وحدها). */
    var reciter: Reciter?
        get() = sp.getString("reciter", null).let { name ->
            if (name == null && !sp.contains("riwaya")) Reciter.ABDULBASIT else Reciter.entries.find { it.name == name }
        }
        set(v) = sp.edit().putString("reciter", v?.name ?: "").apply()

    /** رواية النص: رواية القارئ، أو المختارة للعرض دون صوت (الافتراضي ورش لأنها رواية أهل الجزائر). */
    var riwaya: Riwaya
        get() = reciter?.riwaya ?: stored("riwaya", Riwaya.WARSH)
        set(v) = sp.edit().putString("riwaya", v.name).apply()

    /** مدة العرض بالدقائق، و0 حتى قرب المغرب. */
    var quranMinutes: Int
        get() = sp.getInt("quranMinutes", 0)
        set(v) = sp.edit().putInt("quranMinutes", v).apply()

    /** المقطع التالي من [Passages]. */
    var passage: Int
        get() = sp.getInt("passage", 0)
        set(v) = sp.edit().putInt("passage", v).apply()

    private inline fun <reified T : Enum<T>> stored(key: String, default: T): T =
        enumValues<T>().find { it.name == sp.getString(key, null) } ?: default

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

    /** صور المساجد أثناء الأذان. */
    var photos: Boolean
        get() = sp.getBoolean("photos", true)
        set(v) = sp.edit().putBoolean("photos", v).apply()

    /** نسخة التلفاز فقط: ظهور اللوحة تلقائيًا وقت الأذان. */
    var popup: Boolean
        get() = sp.getBoolean("popup", false)
        set(v) = sp.edit().putBoolean("popup", v).apply()

    /** تظهر اللوحة ولو كان الأذان بدون صوت، إلا إذا عُطّل أذان هذه الصلاة. */
    fun popupFor(p: Int): Boolean = BuildConfig.TV && popup && adhanOn(p)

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
