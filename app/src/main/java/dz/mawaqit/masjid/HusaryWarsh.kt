package dz.mawaqit.masjid

/** تلاوة محمود خليل الحصري برواية ورش، آية آية، من أرشيف الإنترنت. */
object HusaryWarsh {
    private const val ARCHIVE =
        "https://archive.org/download/64kb---ayat--alhosary---warsh---full-quran---mp3-----verse--by--verse---6236--"

    /** أول آية في كل جزء، فالملفات مجموعة في ملف مضغوط لكل جزء. */
    private val JUZ = intArrayOf(0, 148, 259, 385, 516, 640, 750, 899, 1041, 1200, 1327, 1478, 1648, 1802, 2029, 2214, 2483,
        2673, 2875, 3214, 3385, 3563, 3732, 4089, 4264, 4510, 4705, 5104, 5241, 5672)

    fun url(ayah: Int): String {
        val juz = JUZ.indexOfLast { it <= ayah } + 1
        return "%s/%02d.zip/%03d%03d.mp3".format(java.util.Locale.ROOT, ARCHIVE, juz,
            Division.KUFI.surah(ayah) + 1, Division.KUFI.number(ayah))
    }
}
