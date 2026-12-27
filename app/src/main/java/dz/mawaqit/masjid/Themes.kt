package dz.mawaqit.masjid

import android.graphics.Color

/** ألوان الواجهة. */
enum class Palette(
    val label: String,
    /** الخلفية من الوسط إلى الأطراف. */
    val center: Int, val middle: Int, val edge: Int,
    /** لون الزخارف والإطارات. */
    val accent: Int,
    /** العناوين. */
    val title: Int,
    /** تدرج بطاقة الصلاة القادمة ولون الكتابة فوقها. */
    val activeTop: Int, val activeBottom: Int, val ink: Int,
    val light: Boolean = false,
) {
    EMERALD("زمردي وذهبي", 0xFF106860, 0xFF0A4A46, 0xFF031218, 0xFFE4BC62, 0xFFFAE6AC, 0xFFFAE6AC, 0xFFE4BC62, 0xFF142826),
    LAPIS("لازوردي وذهبي", 0xFF1F4E9E, 0xFF12306C, 0xFF050B22, 0xFFE9C46A, 0xFFFFE9B0, 0xFFFFE9B0, 0xFFE9C46A, 0xFF0E1C40),
    BURGUNDY("عنابي وذهبي", 0xFF84243C, 0xFF541426, 0xFF19050C, 0xFFE6B86A, 0xFFFFE3B4, 0xFFFFE3B4, 0xFFE6B86A, 0xFF3A0C1A),
    BLACK("أسود وذهبي", 0xFF2C2820, 0xFF16140F, 0xFF020202, 0xFFD9AE4F, 0xFFF7DE9C, 0xFFF7DE9C, 0xFFD9AE4F, 0xFF1C170B),
    TURQUOISE("فيروزي وفضي", 0xFF14889A, 0xFF0B5667, 0xFF03161F, 0xFFC9DDE2, 0xFFEAF7FA, 0xFFF2FBFC, 0xFFA9CDD5, 0xFF08303A),
    SAND("رملي فاتح", 0xFFFFFAEC, 0xFFF4E8CC, 0xFFDFC99B, 0xFF9A6B1F, 0xFF0B5A4C, 0xFF14705F, 0xFF0A4A40, 0xFFFFF6DF, true);

    constructor(label: String, center: Long, middle: Long, edge: Long, accent: Long, title: Long,
                activeTop: Long, activeBottom: Long, ink: Long, light: Boolean = false) :
        this(label, center.toInt(), middle.toInt(), edge.toInt(), accent.toInt(), title.toInt(),
            activeTop.toInt(), activeBottom.toInt(), ink.toInt(), light)

    val text = if (light) Color.rgb(34, 30, 22) else Color.WHITE
    val soft = if (light) Color.rgb(70, 54, 28) else Color.rgb(255, 248, 226)
    val status = if (light) Color.rgb(92, 74, 44) else mix(middle, Color.WHITE, .76f)
    /** خلفيات البطاقات واللوحات. */
    val glass = if (light) Color.argb(205, 255, 252, 243) else alpha(mix(edge, middle, .22f), 190)
    val panel = if (light) Color.argb(238, 255, 252, 243) else alpha(mix(edge, middle, .18f), 228)
    val mihrabTop = if (light) Color.argb(240, 255, 253, 246) else alpha(mix(edge, middle, .55f), 235)
    val mihrabBottom = if (light) Color.argb(235, 250, 240, 215) else alpha(edge, 225)
}

/** زخرفة الخلفية. */
enum class Pattern(val label: String) {
    KHATAM("نجوم ثمانية"),
    ALGERIAN("زليج جزائري ملوّن"),
    ZELLIGE("زليج مغربي"),
    GIRIH("شبكة سداسية مشرقية"),
    MUQARNAS("أقواس متراكبة"),
    ARABESQUE("توريق نباتي أندلسي"),
}

fun alpha(c: Int, a: Int) = Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))

private fun mix(a: Int, b: Int, t: Float) = Color.rgb(
    (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
    (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
    (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())
