package dz.mawaqit.masjid

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * أذان المسجد النبوي بالمدينة المنورة. لا تُنشر التسجيلات مع التطبيق لأن أصحابها لم يعلنوا رخصة لها،
 * بل تُنزَّل مرة واحدة من مصدرها وتُحفظ على الجهاز بعد التحقق من بصمتها.
 */
enum class AdhanAudio(private val url: String, private val sha256: String) {
    REGULAR(
        "https://raw.githubusercontent.com/meypod/audio_files/99f81f1d397d45d3efb111a739ed99814b63f256/adhan/masjid_an_nabawi.mp3",
        "69342662e320b5dcace867f4b3b30ab8214cfc74df384e0769c5317fb998689b",
    ),

    /** أذان الفجر فيه «الصلاة خير من النوم». */
    FAJR_ADHAN(
        "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/b9180a2bb769f74cff8e378ef2cc7aaf8db5cd5b/" +
            "Adhan_Fajr_Al_Haram_Al_Madani_%28%D8%A3%D8%B0%D8%A7%D9%86_%D8%A7%D9%84%D9%81%D8%AC%D8%B1_" +
            "%D8%A7%D9%84%D8%AD%D8%B1%D9%85_%D8%A7%D9%84%D9%85%D8%AF%D9%86%D9%8A%29.mp3",
        "0df433d909388b11a4fe556f8f76786cc2349fcab5b49b7d14df0496ed4f3f2f",
    );

    /** null إذا لم يُنزَّل بعد. */
    fun file(context: Context): File? = target(context).takeIf { it.exists() }

    private fun target(context: Context) = File(context.noBackupFilesDir, "adhan_$name.mp3")

    private fun download(context: Context) {
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 15000
        con.readTimeout = 30000
        try {
            check(con.responseCode == 200) { "HTTP ${con.responseCode}" }
            save(context, con.inputStream.use { it.readBytes() })
        } finally {
            con.disconnect()
        }
    }

    fun save(context: Context, bytes: ByteArray) {
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        check(hash == sha256) { "ملف مختلف عن المتوقع" }
        val part = File(context.noBackupFilesDir, "$name.part")
        part.writeBytes(bytes)
        check(part.renameTo(target(context)))
    }

    companion object {
        fun of(prayer: Int) = if (prayer == FAJR) FAJR_ADHAN else REGULAR

        /** يُستدعى خارج الخيط الرئيسي. */
        @Synchronized
        fun ensure(context: Context): Boolean = entries.map { a ->
            a.file(context) != null || runCatching { a.download(context) }.isSuccess
        }.all { it }
    }
}
