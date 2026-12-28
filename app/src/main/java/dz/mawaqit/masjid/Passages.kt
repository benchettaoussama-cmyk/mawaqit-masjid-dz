package dz.mawaqit.masjid

import android.content.Context
import java.io.File
import java.security.MessageDigest

/** آيات متتالية تامة المعنى من سورة واحدة، بفهارسها في كل تقسيم. */
class Passage(val surah: Int, private val kufi: IntRange, private val madani: IntRange) {
    fun ayahs(division: Division) = if (division == Division.KUFI) kufi else madani
}

/**
 * المقاطع المختارة من كل سورة، ومعها بصمات (SHA-256) ملفات التلاوة التي فُحصت آليًا آية آية (بتسجيل كامل مستقل وبالتعرّف على الكلام).
 *
 * لا يُعرض للقارئ مقطع إلا إذا فُحصت ملفاته كلها، ولا يُشغَّل ملف تغيّر عمّا فُحص.
 */
class Passages private constructor(
    val all: List<Passage>,
    private val audio: Map<Reciter, Map<Int, List<String>>>,
    private val basmala: Map<Reciter, String>,
) {
    /** أول مقطع متاح ابتداءً من [from]، مع العودة إلى الأول بعد الأخير. */
    fun available(from: Int, reciter: Reciter?): Int {
        val start = from.coerceIn(all.indices)
        if (reciter == null) return start
        val ready = audio.getValue(reciter)
        return all.indices.map { (start + it) % all.size }.first { it in ready }
    }

    fun has(passage: Int, reciter: Reciter) = passage in audio.getValue(reciter)
    fun hash(passage: Int, index: Int, reciter: Reciter) = audio.getValue(reciter).getValue(passage)[index]
    fun basmalaHash(reciter: Reciter) = basmala.getValue(reciter)
    fun first(surah: Int) = all.indexOfFirst { it.surah == surah }

    companion object {
        private const val HASH_LENGTH = 32

        @Volatile private var loaded: Passages? = null

        @Synchronized
        fun get(context: Context): Passages = loaded ?: read(context).also { loaded = it }

        /** «P سورة أول آخر أول آخر» للمقطع في التقسيمين، ثم لكل قارئ «R اسم بصمة البسملة» و«رقم المقطع بصمة بصمة…». */
        private fun read(context: Context): Passages {
            val all = ArrayList<Passage>()
            val audio = HashMap<Reciter, HashMap<Int, List<String>>>()
            val basmala = HashMap<Reciter, String>()
            var current = HashMap<Int, List<String>>()
            context.resources.openRawResource(R.raw.passages).bufferedReader().forEachLine { line ->
                val p = line.split(' ')
                when (p[0]) {
                    "P" -> {
                        val n = p.drop(1).map { it.toInt() }
                        fun range(d: Division, a: Int, b: Int) = d.start(n[0] - 1).let { it + a - 1..it + b - 1 }
                        all += Passage(n[0] - 1, range(Division.KUFI, n[1], n[2]), range(Division.MADANI, n[3], n[4]))
                    }
                    "R" -> {
                        val r = Reciter.valueOf(p[1])
                        basmala[r] = p[2]
                        current = HashMap()
                        audio[r] = current
                    }
                    else -> current[p[0].toInt()] = p.drop(1)
                }
            }
            return Passages(all, audio, basmala)
        }

        fun hash(file: File): String = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
            .joinToString("") { "%02x".format(it) }.take(HASH_LENGTH)
    }
}
