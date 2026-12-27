package dz.mawaqit.masjid

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

private const val SOURCE = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/b9180a2bb769f74cff8e378ef2cc7aaf8db5cd5b/"

/**
 * أذان كامل بصوت مشاري العفاسي. لا تُنشر التسجيلات مع التطبيق لأن أصحابها لم يعلنوا رخصة لها،
 * بل تُنزَّل مرة واحدة من مصدرها وتُحفظ على الجهاز بعد التحقق من بصمتها.
 */
enum class AdhanAudio(private val path: String, private val sha256: String) {
    REGULAR(
        "Mishary_Rashid_Alafasy_2_-_Kuwait_%28%D9%85%D8%B4%D8%A7%D8%B1%D9%8A_%D8%B1%D8%A7%D8%B4%D8%" +
            "AF_%D8%A7%D9%84%D8%B9%D9%81%D8%A7%D8%B3%D9%8A_-_%D8%A7%D9%84%D9%83%D9%88%D9%8A%D8%AA%29.mp" +
            "3",
        "7161bae897a2aa49cc1f68716cb0f7cdb916fef167202ec2004dca5f5f65cb9f",
    ),

    /** أذان الفجر فيه «الصلاة خير من النوم». */
    FAJR_ADHAN(
        "Mishary_Rashid_Alafasy_4_-_Fajr_Kuwait_%28%D9%85%D8%B4%D8%A7%D8%B1%D9%8A_%D8%B1%D8%A7%D8%B" +
            "4%D8%AF_%D8%A7%D9%84%D8%B9%D9%81%D8%A7%D8%B3%D9%8A_-_%D9%81%D8%AC%D8%B1_%D8%A7%D9%84%D9%83" +
            "%D9%88%D9%8A%D8%AA%29.mp3",
        "c2e006d86ef5885848032679a2d33a3fe418342c4f571cafa0a576afd518b18f",
    );

    /** null إذا لم يُنزَّل بعد. */
    fun file(context: Context): File? = target(context).takeIf { it.exists() }

    private fun target(context: Context) = File(context.noBackupFilesDir, "adhan_${sha256.take(12)}.mp3")

    private fun download(context: Context) {
        val con = URL(SOURCE + path).openConnection() as HttpURLConnection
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
        fun ensure(context: Context): Boolean {
            val ok = entries.map { a -> a.file(context) != null || runCatching { a.download(context) }.isSuccess }.all { it }
            if (ok) { // تسجيلات الإصدارات السابقة
                val keep = entries.map { it.target(context).name }
                context.noBackupFilesDir.listFiles { f -> f.name.startsWith("adhan_") && f.name !in keep }?.forEach { it.delete() }
            }
            return ok
        }

        fun ready(context: Context) = entries.all { it.file(context) != null }
    }
}
