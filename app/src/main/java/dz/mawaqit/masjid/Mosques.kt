package dz.mawaqit.masjid

import android.content.Context

class Mosque(val name: String, val commune: String) {
    val label: String get() = if (commune.isEmpty()) name else "$name - $commune"
}

object Mosques {
    /** كل سطر: رقم الولاية|الاسم|البلدية. */
    fun forWilaya(context: Context, id: Int): List<Mosque> =
        context.resources.openRawResource(R.raw.mosques).bufferedReader().useLines { lines ->
            lines.filter { it.startsWith("$id|") }.map {
                val (_, name, commune) = it.split("|")
                Mosque(name, commune)
            }.toList()
        }

    /** يتجاهل الهمزات والتشكيل حتى ينجح البحث بأي كتابة. */
    fun normalize(s: String): String = s
        .replace(Regex("[\u064B-\u0652\u0640]"), "")
        .replace(Regex("[أإآٱ]"), "ا").replace('ة', 'ه').replace('ى', 'ي')
        .replace(Regex("\\s+"), " ").trim()
}
