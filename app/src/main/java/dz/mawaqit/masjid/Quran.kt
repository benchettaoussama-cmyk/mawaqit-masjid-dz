package dz.mawaqit.masjid

import android.content.Context

enum class Riwaya(val label: String, val font: Int, val lineSpacing: Float) {
    WARSH("ورش", R.font.kfgqpc_warsh, 1f),
    HAFS("حفص", R.font.amiri_quran, .76f),
}

/** تقسيم المصحف إلى مقاطع كما في ملفات التلاوة. */
enum class Division(counts: IntArray) {
    /** 6236 آية: مصحف حفص، وتسجيلات ورش المقسّمة مثله. */
    KUFI(intArrayOf(
        7, 286, 200, 176, 120, 165, 206, 75, 129, 109, 123, 111, 43, 52, 99, 128, 111, 110, 98, 135,
        112, 78, 118, 64, 77, 227, 93, 88, 69, 60, 34, 30, 73, 54, 45, 83, 182, 88, 75, 85,
        54, 53, 89, 59, 37, 35, 38, 29, 18, 45, 60, 49, 62, 55, 78, 96, 29, 22, 24, 13,
        14, 11, 11, 18, 12, 12, 30, 52, 52, 44, 28, 28, 20, 56, 40, 31, 50, 40, 46, 42,
        29, 19, 36, 25, 22, 17, 19, 26, 30, 20, 15, 21, 11, 8, 8, 19, 5, 8, 8, 11,
        11, 8, 3, 9, 5, 4, 7, 3, 6, 3, 5, 4, 5, 6)),

    /** 6214 آية: مصحف ورش كما قسّمه تسجيل عبد الباسط (الشعراء فيه 227 مقطعًا والملك 30). */
    MADANI(intArrayOf(
        7, 285, 200, 175, 122, 167, 206, 76, 130, 109, 121, 111, 44, 54, 99, 128, 110, 105, 99, 134,
        111, 76, 119, 62, 77, 227, 95, 88, 69, 59, 33, 30, 73, 54, 46, 82, 182, 86, 72, 84,
        53, 50, 89, 56, 36, 34, 39, 29, 18, 45, 60, 47, 61, 55, 77, 99, 28, 21, 24, 13,
        14, 11, 11, 18, 12, 12, 30, 52, 52, 44, 30, 28, 18, 55, 39, 31, 50, 40, 45, 42,
        29, 19, 36, 25, 22, 17, 19, 26, 32, 20, 15, 21, 11, 8, 8, 20, 5, 8, 9, 11,
        10, 8, 3, 9, 5, 5, 6, 3, 6, 3, 5, 4, 5, 6));

    private val starts = counts.runningFold(0) { a, n -> a + n }
    val size = starts.last()

    /** فهرس السورة من 0 إلى 113 لمقطع فهرسه من 0. */
    fun surah(ayah: Int): Int = starts.indexOfLast { it <= ayah }.coerceAtMost(113)
    fun start(surah: Int): Int = starts[surah]
    fun number(ayah: Int): Int = ayah - start(surah(ayah)) + 1

    /** تسبق البسملة كل سورة عدا التوبة، وهي أول مقاطع الفاتحة في [KUFI]. */
    fun needsBasmala(ayah: Int): Boolean = surah(ayah).let { start(it) == ayah && it != 8 && (it != 0 || this == MADANI) }
}

/** نص المصحف برواية وتقسيم معيّنين. */
class Mushaf(
    val riwaya: Riwaya,
    val division: Division,
    val texts: List<String>,
    private val numbers: List<Int>?,
    val basmala: String,
) {
    /** رقم الآية كما في مصحف الرواية، و0 لبسملة الفاتحة عند ورش. */
    fun number(ayah: Int): Int = numbers?.get(ayah) ?: division.number(ayah)
}

object Quran {
    val SURAHS = listOf(
        "الفاتحة", "البقرة", "آل عمران", "النساء", "المائدة", "الأنعام", "الأعراف", "الأنفال",
        "التوبة", "يونس", "هود", "يوسف", "الرعد", "ابراهيم", "الحجر", "النحل",
        "الإسراء", "الكهف", "مريم", "طه", "الأنبياء", "الحج", "المؤمنون", "النور",
        "الفرقان", "الشعراء", "النمل", "القصص", "العنكبوت", "الروم", "لقمان", "السجدة",
        "الأحزاب", "سبإ", "فاطر", "يس", "الصافات", "ص", "الزمر", "غافر",
        "فصلت", "الشورى", "الزخرف", "الدخان", "الجاثية", "الأحقاف", "محمد", "الفتح",
        "الحجرات", "ق", "الذاريات", "الطور", "النجم", "القمر", "الرحمن", "الواقعة",
        "الحديد", "المجادلة", "الحشر", "الممتحنة", "الصف", "الجمعة", "المنافقون", "التغابن",
        "الطلاق", "التحريم", "الملك", "القلم", "الحاقة", "المعارج", "نوح", "الجن",
        "المزمل", "المدثر", "القيامة", "الانسان", "المرسلات", "النبإ", "النازعات", "عبس",
        "التكوير", "الإنفطار", "المطففين", "الإنشقاق", "البروج", "الطارق", "الأعلى", "الغاشية",
        "الفجر", "البلد", "الشمس", "الليل", "الضحى", "الشرح", "التين", "العلق",
        "القدر", "البينة", "الزلزلة", "العاديات", "القارعة", "التكاثر", "العصر", "الهمزة",
        "الفيل", "قريش", "الماعون", "الكوثر", "الكافرون", "النصر", "المسد", "الإخلاص",
        "الفلق", "الناس")

    /** المستعمل فقط، توفيرًا للذاكرة. */
    @Volatile private var current: Mushaf? = null

    fun loaded(riwaya: Riwaya, division: Division): Mushaf? =
        current?.takeIf { it.riwaya == riwaya && it.division == division }

    /** يُستدعى خارج الخيط الرئيسي. */
    @Synchronized
    fun load(context: Context, riwaya: Riwaya, division: Division): Mushaf {
        loaded(riwaya, division)?.let { return it }
        val m = if (riwaya == Riwaya.HAFS) {
            require(division == Division.KUFI)
            val t = context.resources.openRawResource(R.raw.quran).bufferedReader()
                .useLines { l -> l.filter { it.isNotEmpty() && it[0] != '#' }.toList() }
            Mushaf(riwaya, division, t, null, t[0])
        } else {
            val texts = ArrayList<StringBuilder>(division.size)
            val numbers = ArrayList<Int>(division.size)
            var basmala = ""
            warsh(context) { flags, number, text ->
                if (basmala.isEmpty()) basmala = text
                if (flags and division.flag != 0) {
                    texts += StringBuilder(text)
                    numbers += number
                } else if (texts.isNotEmpty()) texts.last().append(' ').append(text)
            }
            Mushaf(riwaya, division, texts.map { it.toString() }, numbers, basmala)
        }
        check(m.texts.size == division.size)
        current = m
        return m
    }

    /** فهرس المقطع الذي فيه بداية [ayah] عند تغيّر التقسيم. */
    fun convert(context: Context, ayah: Int, from: Division, to: Division): Int {
        var f = -1
        var t = -1
        var found = 0
        warsh(context) { flags, _, _ ->
            if (flags and from.flag != 0) f++
            if (flags and to.flag != 0) t++
            if (flags and from.flag != 0 && f == ayah) found = t.coerceAtLeast(0)
        }
        return found
    }

    /** كل سطر: علامة بداية مقطع في كل تقسيم، ثم رقم الآية في مصحف ورش، ثم النص. */
    private inline fun warsh(context: Context, each: (Int, Int, String) -> Unit) =
        context.resources.openRawResource(R.raw.warsh).bufferedReader().useLines { lines ->
            for (l in lines) if (l.isNotEmpty()) {
                val bar = l.indexOf('|', 2)
                each(l[0] - '0', l.substring(2, bar).toInt(), l.substring(bar + 1))
            }
        }

    private val Division.flag get() = ordinal + 1
}

enum class Reciter(
    val label: String,
    val riwaya: Riwaya,
    private val folder: String,
    val division: Division = Division.KUFI,
    /** تسجيل أول السورة يبدأ بالبسملة. */
    val ownsBasmala: Boolean = false,
    /** تسجيل البسملة بصوت القارئ. */
    private val basmala: String = "$folder/001001.mp3",
) {
    HUSARY("محمود خليل الحصري", Riwaya.WARSH, ""),
    ABDULBASIT("عبد الباسط عبد الصمد", Riwaya.WARSH, "warsh/warsh_Abdul_Basit_128kbps", Division.MADANI,
        basmala = "Abdul_Basit_Murattal_64kbps/001001.mp3"),
    YASSIN("ياسين الجزائري", Riwaya.WARSH, "warsh/warsh_yassin_al_jazaery_64kbps", ownsBasmala = true),
    DOSARY("إبراهيم الدوسري", Riwaya.WARSH, "warsh/warsh_ibrahim_aldosary_128kbps"),
    MUAIQLY("ماهر المعيقلي", Riwaya.HAFS, "Maher_AlMuaiqly_64kbps"),
    JUHANY("عبد الله عواد الجهني", Riwaya.HAFS, "Abdullaah_3awwaad_Al-Juhaynee_128kbps"),
    MINSHAWI("محمد صديق المنشاوي", Riwaya.HAFS, "Minshawy_Murattal_128kbps");

    /** رابط تلاوة الآية، وقد ينتهي بجزء من الملف (انظر [QuranPlayer.download]). */
    fun url(ayah: Int): String =
        if (this == HUSARY) HusaryWarsh.url(ayah)
        else "%s%s/%03d%03d.mp3".format(java.util.Locale.ROOT, EVERY_AYAH, folder, division.surah(ayah) + 1, division.number(ayah))

    fun basmalaUrl(): String = if (this == HUSARY) url(0) else EVERY_AYAH + basmala

    private companion object {
        const val EVERY_AYAH = "https://everyayah.com/data/"
    }
}
