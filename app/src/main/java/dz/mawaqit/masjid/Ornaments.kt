package dz.mawaqit.masjid

import android.graphics.*
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

val NIGHT = Color.rgb(3, 18, 24)
val EMERALD = Color.rgb(10, 74, 70)
val GOLD = Color.rgb(228, 188, 98)
val GOLD_LIGHT = Color.rgb(250, 230, 172)

/** زخارف هندسية إسلامية مرسومة برمجيًا. */
object Ornaments {
    /** نجمة منتظمة؛ للنجمة الثمانية (الخاتم) inner = 0.765. */
    fun star(p: Path, x: Float, y: Float, r: Float, points: Int = 8, inner: Float = 0.765f) {
        for (i in 0 until points * 2) {
            val rad = if (i % 2 == 0) r else r * inner
            val a = i * PI / points
            val px = x + rad * cos(a).toFloat()
            val py = y + rad * sin(a).toFloat()
            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
        }
        p.close()
    }

    /** عقد مدبب (محراب) يبدأ انحناؤه على مسافة [rise] من القمة. */
    fun arch(l: Float, t: Float, r: Float, b: Float, rise: Float, corner: Float) = Path().apply {
        val cx = (l + r) / 2
        val w = (r - l) / 2
        moveTo(l + corner, b)
        quadTo(l, b, l, b - corner)
        lineTo(l, t + rise)
        cubicTo(l, t + rise * .42f, cx - w * .42f, t + rise * .34f, cx, t)
        cubicTo(cx + w * .42f, t + rise * .34f, r, t + rise * .42f, r, t + rise)
        lineTo(r, b - corner)
        quadTo(r, b, r - corner, b)
        close()
    }

    fun background(w: Int, h: Int): Bitmap {
        // يكفي 1920 بكسل حتى على شاشات 4K، لتوفير ذاكرة أجهزة التلفاز
        val k = min(1f, 1920f / maxOf(w, h))
        val bw = (w * k).toInt().coerceAtLeast(1)
        val bh = (h * k).toInt().coerceAtLeast(1)
        val b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val fw = bw.toFloat()
        val fh = bh.toFloat()
        val u = min(fw, fh) / 1080f
        p.shader = RadialGradient(fw / 2, fh * .36f, maxOf(fw, fh) * .62f,
            intArrayOf(Color.rgb(16, 104, 96), EMERALD, NIGHT), floatArrayOf(0f, .38f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, fw, fh, p)
        p.shader = null

        // بلاط النجمة والصليب
        p.style = Paint.Style.STROKE
        val rad = 62f * u
        val tiles = Path()
        val inner = Path()
        for (i in 0..ceil(fw / rad / 2).toInt()) for (j in 0..ceil(fh / rad / 2).toInt()) {
            star(tiles, i * 2 * rad, j * 2 * rad, rad)
            star(inner, i * 2 * rad, j * 2 * rad, rad * .5f)
        }
        p.strokeWidth = 1.8f * u
        p.color = Color.argb(34, 240, 205, 120)
        c.drawPath(tiles, p)
        p.strokeWidth = 1.2f * u
        p.color = Color.argb(24, 240, 205, 120)
        c.drawPath(inner, p)

        // شمستان نصفيتان على الجانبين
        rosette(c, p, 0f, fh * .36f, 330f * u, u)
        rosette(c, p, fw, fh * .36f, 330f * u, u)

        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, fh * .6f, 0f, fh, Color.TRANSPARENT, Color.argb(200, 2, 12, 16), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, fw, fh, p)
        return b
    }

    private fun rosette(c: Canvas, p: Paint, x: Float, y: Float, r: Float, u: Float) {
        val path = Path()
        star(path, x, y, r, 16, .80f)
        star(path, x, y, r * .80f, 16, .72f)
        star(path, x, y, r * .575f, 16, .66f)
        star(path, x, y, r * .38f, 8)
        path.addCircle(x, y, r * 1.06f, Path.Direction.CW)
        path.addCircle(x, y, r * .19f, Path.Direction.CW)
        for (i in 0 until 16) {
            val a = i * PI / 8
            path.moveTo(x + r * .19f * cos(a).toFloat(), y + r * .19f * sin(a).toFloat())
            path.lineTo(x + r * cos(a).toFloat(), y + r * sin(a).toFloat())
        }
        p.strokeWidth = 2.4f * u
        p.color = Color.argb(62, 240, 205, 120)
        c.drawPath(path, p)
    }
}
