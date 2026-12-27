package dz.mawaqit.masjid

import android.content.Context

class Mosque(val name: String, val commune: String) {
    val label: String get() = if (commune.isEmpty()) name else "$name - $commune"
}

object Mosques {
    /** القائمة متوفرة حاليًا لولاية سطيف فقط. كل سطر: الاسم|البلدية. */
    fun forWilaya(context: Context, id: Int): List<Mosque> =
        if (id != 19) emptyList()
        else context.resources.openRawResource(R.raw.mosques_19).bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith("#") }.map {
                val (name, commune) = it.split("|")
                Mosque(name, commune)
            }.toList()
        }

    /** يتجاهل الهمزات والتشكيل حتى ينجح البحث بأي كتابة. */
    fun normalize(s: String): String = s
        .replace(Regex("[\u064B-\u0652\u0640]"), "")
        .replace(Regex("[أإآٱ]"), "ا").replace('ة', 'ه').replace('ى', 'ي')
        .replace(Regex("\\s+"), " ").trim()
}
