package dz.mawaqit.masjid

import android.content.Context
import android.net.Uri
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

private const val SOURCE = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/b9180a2bb769f74cff8e378ef2cc7aaf8db5cd5b/"

/**
 * تسجيلات الأذان. لا تُنشر مع التطبيق لأن أصحابها لم يعلنوا رخصة لها، بل تُنزَّل من مصدرها عند اختيارها
 * وتُحفظ على الجهاز بعد التحقق من بصمتها. [boostMb] تقوية تجعل التسجيلات متقاربة في علوّ الصوت.
 */
enum class AdhanAudio(private val url: String, private val sha256: String, val boostMb: Int) {
    ALAFASY(
        SOURCE + "Mishary_Rashid_Alafasy_2_-_Kuwait_(مشاري_راشد_العفاسي_-_الكويت).mp3",
        "7161bae897a2aa49cc1f68716cb0f7cdb916fef167202ec2004dca5f5f65cb9f", 369,
    ),
    ALAFASY_FAJR(
        SOURCE + "Mishary_Rashid_Alafasy_4_-_Fajr_Kuwait_(مشاري_راشد_العفاسي_-_فجر_الكويت).mp3",
        "c2e006d86ef5885848032679a2d33a3fe418342c4f571cafa0a576afd518b18f", 369,
    ),
    RABEH(
        SOURCE + "Rabeh_Ibn_Darah_Al_Jazairi_(رابح_بن_دراح_الجزائري).mp3",
        "8aac52bee9c7ce19caefaf3228864d39c4d45ae05368a51778f9750e97bfd995", 300,
    ),
    RIAD(
        SOURCE + "Riad_Al_Djazairi_-_Algeria_(رياض_الجزائري_-_الجزائر).mp3",
        "1fc89abef7d19e050b579cb945676ebbf23a042bc602f04ce17625b030318f8f", 330,
    ),
    MUKHTAR(
        SOURCE + "Haj_Sulaiman_Mukhtar_-_Algeria_(حاج_سليمان_مختار_-_الجزائر).mp3",
        "ea223f4b2290a1a2c49d477cfe50993498789faee23178669d62c42e797c87a3", 440,
    ),
    ALGERIA_FAJR(
        SOURCE + "Adhan_Fajr_Algeria_(أذان_الفجر_الجزائر).mp3",
        "4e847445403cb41e530f882dd486d45903d66dd7365b09439f1f49e7dda62efd", 710,
    ),
    KAZABRI(
        SOURCE + "Omar_Al_Kazabri_(عمر_القزابري).mp3",
        "22202889003280d028a38f36ca32b4e1bf87bf51c3fb72cc0ca026065a606dbd", 0,
    ),
    TUNIS(
        SOURCE + "Adhan_Tunisia_(أذان_تونس).mp3",
        "4080245349824b5caab1af9a95f81aac422ebf257d98b9bbed27b077f111a544", 930,
    ),
    ABDULBASIT(
        SOURCE + "Abdulbasit_Abdusamad_4_-_Egypt_(عبد_الباسط_عبد_الصمد_-_مصر).mp3",
        "ae1483e797641ddd72d04c8981512e7b02107c4d3bdc2a6cb327a37b911a7537", 790,
    ),
    CAIRO_FAJR(
        SOURCE + "Adhan_Fajr_Cairo_Egypt_(أذان_الفجر_القاهرة_مصر).mp3",
        "73415aeb4b699991a1c58edb20ff126922bd603952b8ac705ce9c745612c8b5e", 1330,
    ),
    MAKKI(
        SOURCE + "Muhammad_Ramadan_Saad_-_Al_Haram_Al_Maki_(محمد_رمضان_سعد_-_الحرم_المكي).mp3",
        "dcb40ac5b74eb3a04a9433f69d0f68d8d4bdd5f3743e394679b575f2b5f1dcfd", 580,
    ),
    MAKKI_FAJR(
        SOURCE + "Adhan_Fajr_Al_Haram_Al_Maki_(أذان_الفجر_الحرم_المكي).mp3",
        "3f556c76c74af088d89afdccc13293beb320d70c7c3cbd48f2e02cd9c886fa68", 1400,
    ),
    NABAWI(
        "https://raw.githubusercontent.com/meypod/audio_files/99f81f1d397d45d3efb111a739ed99814b63f256/adhan/masjid_an_nabawi.mp3",
        "69342662e320b5dcace867f4b3b30ab8214cfc74df384e0769c5317fb998689b", 940,
    ),
    NABAWI_FAJR(
        SOURCE + "Adhan_Fajr_Al_Haram_Al_Madani_(أذان_الفجر_الحرم_المدني).mp3",
        "0df433d909388b11a4fe556f8f76786cc2349fcab5b49b7d14df0496ed4f3f2f", 730,
    ),
    QUDS(
        SOURCE + "Najee_Qazaz_-_Al_Aqsa_Jerusalem_(ناجي_قزاز_-_المسجد_الأقصى_القدس).mp3",
        "705f78b53cc9336e9ad0ce145857cbb2804d2a5956d16e8c0d9ddcf4132a90fc", 950,
    ),
    KHALFAN(
        SOURCE + "Hassan_Khalfan_-_Qatar_(حسن_خلفان_-_قطر).mp3",
        "bf43e2bfd6b239f6d33947e6c9aa7002b0d61f548bc5c946e1010f6feb4f9667", 0,
    ),
    AJMAN(
        SOURCE + "Adhan_Ajman_UAE_(أذان_عجمان_الإمارات).mp3",
        "49c648d7e86bd67970348486aa9ec5eac0f9716857c54206d879166050404221", 600,
    ),
    IRAQ(
        SOURCE + "Yaseen_Al_Aassaf_1_(ياسين_الأسف).mp3",
        "fdcd9825f4c80cdb86f7d373f76102f9621e5b35953d966242d3c4594016bdbd", 660,
    ),
    IRAQ_FAJR(
        SOURCE + "Yaseen_Al_Aassaf_2_-_Fajr_Iraq_(ياسين_الأسف_-_فجر_العراق).mp3",
        "92ba630836528f30da4647cd93d096abdb8ffd46e3afbea2fbf6276aef105c96", 459,
    );

    /** null إذا لم يُنزَّل بعد. */
    fun file(context: Context): File? = target(context).takeIf { it.exists() }

    fun target(context: Context) = File(context.noBackupFilesDir, "adhan_${sha256.take(12)}.mp3")

    fun download(context: Context) {
        val con = URL(Uri.encode(url, ":/%")).openConnection() as HttpURLConnection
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
}

/** المؤذن المختار. من لا تسجيل له لأذان الفجر يُستعمل له أقرب تسجيل فيه «الصلاة خير من النوم». */
enum class AdhanVoice(val label: String, val regular: AdhanAudio, val fajr: AdhanAudio, val fajrLabel: String) {
    ALGERIA_RABEH("الجزائر - رابح بن دراح", AdhanAudio.RABEH, AdhanAudio.ALGERIA_FAJR, "أذان جزائري"),
    ALGERIA_RIAD("الجزائر - رياض الجزائري", AdhanAudio.RIAD, AdhanAudio.ALGERIA_FAJR, "أذان جزائري"),
    ALGERIA_MUKHTAR("الجزائر - الحاج سليمان مختار", AdhanAudio.MUKHTAR, AdhanAudio.ALGERIA_FAJR, "أذان جزائري"),
    MOROCCO("المغرب - عمر القزابري", AdhanAudio.KAZABRI, AdhanAudio.ALGERIA_FAJR, "أذان جزائري"),
    TUNISIA("تونس", AdhanAudio.TUNIS, AdhanAudio.ALGERIA_FAJR, "أذان جزائري"),
    EGYPT("مصر - عبد الباسط عبد الصمد", AdhanAudio.ABDULBASIT, AdhanAudio.CAIRO_FAJR, "أذان القاهرة"),
    MAKKAH("الحرم المكي - محمد رمضان سعد", AdhanAudio.MAKKI, AdhanAudio.MAKKI_FAJR, "الحرم المكي"),
    MADINAH("المسجد النبوي - المدينة المنورة", AdhanAudio.NABAWI, AdhanAudio.NABAWI_FAJR, "المسجد النبوي"),
    QUDS("المسجد الأقصى - ناجي قزاز", AdhanAudio.QUDS, AdhanAudio.ALAFASY_FAJR, "مشاري العفاسي"),
    KUWAIT("الكويت - مشاري العفاسي", AdhanAudio.ALAFASY, AdhanAudio.ALAFASY_FAJR, "مشاري العفاسي"),
    QATAR("قطر - حسن خلفان", AdhanAudio.KHALFAN, AdhanAudio.ALAFASY_FAJR, "مشاري العفاسي"),
    UAE("الإمارات - عجمان", AdhanAudio.AJMAN, AdhanAudio.ALAFASY_FAJR, "مشاري العفاسي"),
    IRAQ("العراق - ياسين الأسف", AdhanAudio.IRAQ, AdhanAudio.IRAQ_FAJR, "ياسين الأسف");

    fun of(prayer: Int) = if (prayer == FAJR) fajr else regular

    /** ينزّل ما ينقص؛ يُستدعى خارج الخيط الرئيسي. */
    fun ensure(context: Context): Boolean = synchronized(LOCK) {
        val pair = listOf(regular, fajr)
        val ok = pair.map { a -> a.file(context) != null || runCatching { a.download(context) }.isSuccess }.all { it }
        // نحذف تسجيلات المؤذن السابق، إلا إذا تغيّر الاختيار أثناء التنزيل
        if (ok && Prefs(context).voice == this) {
            val keep = pair.map { it.target(context).name }
            context.noBackupFilesDir.listFiles { f -> f.name.startsWith("adhan_") && f.name !in keep }?.forEach { it.delete() }
        }
        ok
    }

    fun ready(context: Context) = regular.file(context) != null && fajr.file(context) != null

    private companion object { val LOCK = Any() }
}
