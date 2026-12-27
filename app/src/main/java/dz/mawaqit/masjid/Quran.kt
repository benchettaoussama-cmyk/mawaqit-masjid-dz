package dz.mawaqit.masjid

import android.content.Context

/** نص المصحف برواية حفص، آية في كل سطر، ورقم الآية هنا من 0 إلى 6235. */
object Quran {
    const val SIZE = 6236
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
    private val COUNTS = intArrayOf(
        7, 286, 200, 176, 120, 165, 206, 75, 129, 109, 123, 111, 43, 52, 99, 128, 111, 110, 98, 135,
        112, 78, 118, 64, 77, 227, 93, 88, 69, 60, 34, 30, 73, 54, 45, 83, 182, 88, 75, 85,
        54, 53, 89, 59, 37, 35, 38, 29, 18, 45, 60, 49, 62, 55, 78, 96, 29, 22, 24, 13,
        14, 11, 11, 18, 12, 12, 30, 52, 52, 44, 28, 28, 20, 56, 40, 31, 50, 40, 46, 42,
        29, 19, 36, 25, 22, 17, 19, 26, 30, 20, 15, 21, 11, 8, 8, 19, 5, 8, 8, 11,
        11, 8, 3, 9, 5, 4, 7, 3, 6, 3, 5, 4, 5, 6)
    private val STARTS = COUNTS.runningFold(0) { a, n -> a + n }

    @Volatile private var ayahs: List<String>? = null

    /** يُستدعى خارج الخيط الرئيسي أول مرة. */
    @Synchronized
    fun load(context: Context): List<String> = ayahs ?: context.resources.openRawResource(R.raw.quran).bufferedReader()
        .useLines { l -> l.filter { it.isNotEmpty() && it[0] != '#' }.toList() }.also { ayahs = it }

    fun loaded(): List<String>? = ayahs

    /** فهرس السورة من 0 إلى 113. */
    fun surah(ayah: Int): Int = STARTS.indexOfLast { it <= ayah }
    fun start(surah: Int): Int = STARTS[surah]
    fun number(ayah: Int): Int = ayah - start(surah(ayah)) + 1

    /** تسبق البسملة أول كل سورة عدا الفاتحة (هي آيتها الأولى) والتوبة. */
    fun needsBasmala(ayah: Int): Boolean = surah(ayah).let { it != 0 && it != 8 && start(it) == ayah }
}

enum class Reciter(val label: String, private val folder: String) {
    MUAIQLY("ماهر المعيقلي", "Maher_AlMuaiqly_64kbps"),
    JUHANY("عبد الله عواد الجهني", "Abdullaah_3awwaad_Al-Juhaynee_128kbps"),
    MINSHAWI("محمد صديق المنشاوي", "Minshawy_Murattal_128kbps");

    fun file(ayah: Int) = "%03d%03d.mp3".format(java.util.Locale.ROOT, Quran.surah(ayah) + 1, Quran.number(ayah))
    fun url(ayah: Int) = "https://everyayah.com/data/$folder/${file(ayah)}"
}
