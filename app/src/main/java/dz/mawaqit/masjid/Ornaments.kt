package dz.mawaqit.masjid

import android.graphics.*
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// ألوان شاشة الإعدادات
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

    fun background(w: Int, h: Int, colors: Palette, pattern: Pattern): Bitmap {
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
            intArrayOf(colors.center, colors.middle, colors.edge), floatArrayOf(0f, .38f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, fw, fh, p)
        p.shader = null

        if (pattern == Pattern.ALGERIAN) {
            algerian(c, fw, fh, 58f * u)
            // طبقة بلون الواجهة تهدّئ البلاط، أكثف في الوسط
            val veil = if (colors.light) colors.middle else colors.edge
            p.shader = RadialGradient(fw / 2, fh * .36f, maxOf(fw, fh) * .6f,
                alpha(colors.middle, 225), alpha(veil, if (colors.light) 150 else 120), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, fw, fh, p)
            return b
        }

        p.style = Paint.Style.STROKE
        p.strokeJoin = Paint.Join.ROUND
        val strong = Path()
        val faint = Path()
        when (pattern) {
            Pattern.KHATAM -> khatamTiles(strong, faint, fw, fh, 62f * u)
            Pattern.ALGERIAN -> Unit // رُسم أعلاه
            Pattern.ZELLIGE -> zellige(strong, faint, fw, fh, 105f * u)
            Pattern.GIRIH -> girih(strong, faint, fw, fh, 74f * u)
            Pattern.MUQARNAS -> muqarnas(strong, faint, fw, fh, 66f * u)
            Pattern.ARABESQUE -> arabesque(strong, faint, fw, fh, 92f * u)
            Pattern.DOME -> dome(strong, faint, fw, fh)
            Pattern.MASHRABIYA -> mashrabiya(strong, faint, fw, fh, 46f * u)
            Pattern.SKYLINE -> Unit
            Pattern.LANTERNS -> khatamTiles(faint, faint, fw, fh, 80f * u)
        }
        val boost = if (colors.light) 1.9f else 1f
        p.strokeWidth = 1.8f * u
        p.color = alpha(colors.accent, (40 * boost).toInt())
        c.drawPath(strong, p)
        p.strokeWidth = 1.2f * u
        p.color = alpha(colors.accent, (28 * boost).toInt())
        c.drawPath(faint, p)

        // شمستان نصفيتان على الجانبين
        p.color = alpha(colors.accent, (66 * boost).toInt())
        when (pattern) {
            Pattern.SKYLINE -> skyline(c, fw, fh, u, colors)
            Pattern.LANTERNS -> lanterns(c, fw, fh, u, colors)
            Pattern.DOME -> Unit
            else -> for (x in floatArrayOf(0f, fw)) medallion(c, p, pattern, x, fh * .36f, 330f * u, u)
        }

        if (!colors.light) {
            p.style = Paint.Style.FILL
            p.shader = LinearGradient(0f, fh * .6f, 0f, fh, Color.TRANSPARENT, alpha(colors.edge, 200), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, fw, fh, p)
        }
        return b
    }

    private fun Path.poly(vararg v: Float) {
        moveTo(v[0], v[1])
        for (i in 2 until v.size step 2) lineTo(v[i], v[i + 1])
    }

    /** بلاط النجمة والصليب. */
    private fun khatamTiles(a: Path, b: Path, w: Float, h: Float, r: Float) {
        for (i in 0..ceil(w / r / 2).toInt()) for (j in 0..ceil(h / r / 2).toInt()) {
            star(a, i * 2 * r, j * 2 * r, r)
            star(b, i * 2 * r, j * 2 * r, r * .5f)
        }
    }

    private val CREAM_TILE = Color.rgb(246, 238, 218)
    private val COBALT = Color.rgb(28, 74, 150)
    private val GREEN = Color.rgb(24, 116, 78)
    private val OCHRE = Color.rgb(218, 148, 40)
    private val TURQUOISE = Color.rgb(38, 152, 162)
    private val AUBERGINE = Color.rgb(44, 34, 52)

    /** بلاط ملوّن على طراز زليج تلمسان: خواتم ثمانية وصلبان بيضاء بينها فواصل، وفي قلب كل قطعة قطعة أصغر. */
    private fun algerian(c: Canvas, w: Float, h: Float, r: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(CREAM_TILE)
        val stars = listOf(COBALT, GREEN, COBALT, TURQUOISE)
        val hearts = listOf(OCHRE, CREAM_TILE, OCHRE, CREAM_TILE)
        fun shape(color: Int, build: Path.() -> Unit) {
            p.color = color
            c.drawPath(Path().apply(build), p)
        }
        for (i in 0..ceil(w / r / 2).toInt()) for (j in 0..ceil(h / r / 2).toInt()) {
            val x = i * 2 * r
            val y = j * 2 * r
            val k = (i + 2 * (j % 2)) % 4
            shape(stars[k]) { star(this, x, y, r * .95f) }
            shape(CREAM_TILE) { star(this, x, y, r * .62f) }
            shape(if (k % 2 == 0) AUBERGINE else OCHRE) { star(this, x, y, r * .55f) }
            shape(hearts[k]) { star(this, x, y, r * .3f, 8, .5f) }
            // قلب الصليب: معيّن كبير حوله أربع قطع صغيرة
            val cx = x + r
            val cy = y + r
            val d = r * .36f
            shape(if ((i + j) % 2 == 0) GREEN else TURQUOISE) { poly(cx, cy - d, cx + d, cy, cx, cy + d, cx - d, cy); close() }
            shape(CREAM_TILE) { star(this, cx, cy, d * .42f) }
            for (a in 0 until 4) {
                val dx = cos(a * PI / 2).toFloat() * r * .56f
                val dy = sin(a * PI / 2).toFloat() * r * .56f
                val e = r * .13f
                shape(OCHRE) { poly(cx + dx, cy + dy - e, cx + dx + e, cy + dy, cx + dx, cy + dy + e, cx + dx - e, cy + dy); close() }
            }
        }
    }

    /** بلاطة متكررة لإطار المحراب واللوحات، أو null للزخارف الأخرى. */
    fun frame(pattern: Pattern): Shader? {
        if (pattern != Pattern.ALGERIAN) return null
        val r = 12f
        val scale = 3f // دقة كافية عند التكبير
        val size = (r * 8 * scale).toInt()
        val tile = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        algerian(Canvas(tile), size.toFloat(), size.toFloat(), r * scale)
        return BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
            setLocalMatrix(Matrix().apply { setScale(1 / scale, 1 / scale) })
        }
    }

    /** نجوم كبيرة من 12 رأسًا تصلها أشرطة ومعيّنات. */
    private fun zellige(a: Path, b: Path, w: Float, h: Float, r: Float) {
        for (i in 0..ceil(w / r / 2).toInt()) for (j in 0..ceil(h / r / 2).toInt()) {
            val x = i * 2 * r
            val y = j * 2 * r
            star(a, x, y, r, 12, .62f)
            star(b, x, y, r * .62f, 12, .72f)
            star(b, x, y, r * .3f, 6, .58f)
            star(a, x + r, y + r, r * .46f, 8, .6f)
            star(b, x + r, y + r, r * .2f)
        }
    }

    /** نجوم سداسية داخل مسدسات متلاصقة. */
    private fun girih(a: Path, b: Path, w: Float, h: Float, r: Float) {
        val dx = r * 1.7320508f
        val dy = r * 1.5f
        for (j in 0..ceil(h / dy).toInt()) for (i in 0..ceil(w / dx).toInt()) {
            val x = i * dx + if (j % 2 == 1) dx / 2 else 0f
            val y = j * dy
            for (k in 0 until 6) {
                val t0 = PI / 6 + k * PI / 3
                val t1 = t0 + PI / 3
                val m = t0 + PI / 6
                a.poly(x + r * cos(t0).toFloat(), y + r * sin(t0).toFloat(), x + r * cos(t1).toFloat(), y + r * sin(t1).toFloat())
                val e = dx / 2 // منتصف الضلع
                val m2 = m + 2 * PI / 3
                b.poly(x + e * cos(m).toFloat(), y + e * sin(m).toFloat(), x + e * cos(m2).toFloat(), y + e * sin(m2).toFloat())
            }
        }
    }

    /** صفوف أقواس مدببة متراكبة كحراشف المقرنصات. */
    private fun muqarnas(a: Path, b: Path, w: Float, h: Float, r: Float) {
        for (j in 0..ceil(h / r).toInt() + 1) for (i in -1..ceil(w / r / 2).toInt()) {
            val x = i * 2 * r + if (j % 2 == 1) r else 0f
            val y = j * r
            for ((path, k) in listOf(a to 1f, b to .68f, b to .36f)) {
                path.moveTo(x - r * k, y)
                path.cubicTo(x - r * k, y - r * .62f * k, x - r * .35f * k, y - r * .82f * k, x, y - r * 1.25f * k)
                path.cubicTo(x + r * .35f * k, y - r * .82f * k, x + r * k, y - r * .62f * k, x + r * k, y)
            }
        }
    }

    /** أغصان متموجة تتفرع منها لفائف وأوراق. */
    private fun arabesque(a: Path, b: Path, w: Float, h: Float, r: Float) {
        for (j in 0..ceil(h / r / 2).toInt()) for (i in 0..ceil(w / r / 2).toInt()) {
            val x = i * 2 * r
            val y = j * 2 * r + if (i % 2 == 1) r else 0f
            val s = if (i % 2 == 0) 1f else -1f
            // الغصن
            a.moveTo(x, y - r)
            a.cubicTo(x + r * .9f * s, y - r * .5f, x - r * .9f * s, y + r * .5f, x, y + r)
            for (d in floatArrayOf(1f, -1f)) {
                // اللفيفة
                val ox = x + r * .36f * s * d
                val oy = y - r * .42f * d
                a.moveTo(ox, oy)
                a.cubicTo(ox + r * .75f * s * d, oy - r * .1f * d, ox + r * .8f * s * d, oy + r * .75f * d, ox + r * .25f * s * d, oy + r * .7f * d)
                a.cubicTo(ox - r * .06f * s * d, oy + r * .66f * d, ox + r * .02f * s * d, oy + r * .26f * d, ox + r * .3f * s * d, oy + r * .36f * d)
                leaf(b, ox + r * .62f * s * d, oy + r * .1f * d, r * .42f, if (s * d > 0) -.7 else PI + .7)
                leaf(b, ox + r * .3f * s * d, oy + r * .72f * d, r * .36f, if (s * d > 0) 2.2 else PI - 2.2)
            }
            for (k in 0 until 5) leaf(b, x, y - r, r * .26f, -PI / 2 + k * 2 * PI / 5)
        }
    }

    /** باطن قبة: طبقات من البتلات المدببة تتسع من المركز. */
    private fun dome(a: Path, b: Path, w: Float, h: Float) {
        val x = w / 2
        val y = h * .36f
        val n = 32
        var r = min(w, h) * .09f
        star(a, x, y, r, 16, .72f)
        var ring = 0
        while (r < maxOf(w, h) * .8f) {
            val next = r * 1.34f
            for (i in 0 until n) {
                val t0 = (i + ring % 2 * .5) * 2 * PI / n
                val t1 = t0 + 2 * PI / n
                val m = (t0 + t1) / 2
                fun px(d: Float, t: Double) = x + d * cos(t).toFloat()
                fun py(d: Float, t: Double) = y + d * sin(t).toFloat()
                for ((path, k) in listOf(a to 1f, b to .6f)) {
                    val s0 = m + (t0 - m) * k
                    val s1 = m + (t1 - m) * k
                    val tip = r + (next - r) * 1.15f * k
                    path.moveTo(px(r, s0), py(r, s0))
                    path.quadTo(px(r + (tip - r) * .75f, s0), py(r + (tip - r) * .75f, s0), px(tip, m), py(tip, m))
                    path.quadTo(px(r + (tip - r) * .75f, s1), py(r + (tip - r) * .75f, s1), px(r, s1), py(r, s1))
                }
            }
            r = next
            ring++
        }
    }

    /** شبكة من الخرط: كرات تصلها قضبان. */
    private fun mashrabiya(a: Path, b: Path, w: Float, h: Float, r: Float) {
        for (i in 0..ceil(w / r / 2).toInt()) for (j in 0..ceil(h / r / 2).toInt()) {
            val x = i * 2 * r
            val y = j * 2 * r
            a.addCircle(x, y, r * .42f, Path.Direction.CW)
            b.addCircle(x, y, r * .22f, Path.Direction.CW)
            b.addCircle(x + r, y + r, r * .3f, Path.Direction.CW)
            for ((dx, dy) in listOf(1f to 0f, 0f to 1f)) {
                // قضيب منتفخ الوسط
                a.moveTo(x + dx * r * .42f, y + dy * r * .42f)
                a.quadTo(x + dx * r + dy * r * .24f, y + dy * r + dx * r * .24f, x + dx * r * 1.58f, y + dy * r * 1.58f)
                a.quadTo(x + dx * r - dy * r * .24f, y + dy * r - dx * r * .24f, x + dx * r * .42f, y + dy * r * .42f)
            }
        }
    }

    private fun crescent(x: Float, y: Float, r: Float) = Path().apply {
        addCircle(x, y, r, Path.Direction.CW)
        op(Path().apply { addCircle(x + r * .42f, y - r * .12f, r * .82f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
    }

    /** مئذنة مربعة على الطراز المغاربي: برج وشرفة وجوسق وقبة صغيرة. */
    private fun minaret(p: Path, x: Float, base: Float, top: Float, w: Float) {
        val h = base - top
        p.addRect(x - w / 2, top + h * .3f, x + w / 2, base, Path.Direction.CW)
        p.addRect(x - w * .6f, top + h * .28f, x + w * .6f, top + h * .31f, Path.Direction.CW)
        p.addRect(x - w * .28f, top + h * .14f, x + w * .28f, top + h * .3f, Path.Direction.CW)
        p.addPath(domeShape(x, top + h * .145f, w * .33f))
        p.addRect(x - w * .03f, top, x + w * .03f, top + h * .1f, Path.Direction.CW)
    }

    private fun domeShape(x: Float, base: Float, r: Float) = Path().apply {
        moveTo(x - r, base)
        cubicTo(x - r * 1.25f, base - r * .75f, x - r * .45f, base - r * 1.05f, x, base - r * 1.5f)
        cubicTo(x + r * .45f, base - r * 1.05f, x + r * 1.25f, base - r * .75f, x + r, base)
        close()
    }

    private fun skyline(c: Canvas, w: Float, h: Float, u: Float, colors: Palette) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val random = java.util.Random(7)
        repeat(130) {
            p.color = alpha(colors.accent, 50 + random.nextInt(120))
            c.drawCircle(random.nextFloat() * w, random.nextFloat() * h * .62f, (1 + random.nextFloat() * 2.2f) * u, p)
        }
        val mx = if (w > h) w * .9f else w * .84f
        val my = h * if (w > h) .115f else .06f
        p.shader = RadialGradient(mx, my, 190f * u, alpha(colors.accent, 90), alpha(colors.accent, 0), Shader.TileMode.CLAMP)
        c.drawCircle(mx, my, 190f * u, p)
        p.shader = null
        p.color = alpha(colors.title, 235)
        c.drawPath(crescent(mx, my, 52f * u), p)

        val ground = h * .97f
        fun layer(color: Int, build: Path.() -> Unit) {
            p.color = color
            c.drawPath(Path().apply { addRect(0f, ground, w, h, Path.Direction.CW); build() }, p)
        }
        val dark = if (colors.light) colors.accent else colors.edge
        layer(alpha(mix(dark, colors.accent, if (colors.light) 0f else .34f), if (colors.light) 60 else 235)) {
            for ((x, r) in listOf(.2f to 150f, .36f to 110f, .64f to 110f, .8f to 150f)) {
                addRect(w * x - r * u, h * .62f, w * x + r * u, h, Path.Direction.CW)
                addPath(domeShape(w * x, h * .625f, r * u))
            }
            for ((x, t) in listOf(.12f to .2f, .28f to .26f, .72f to .26f, .88f to .24f)) minaret(this, w * x, h, h * t, 62f * u)
        }
        layer(alpha(mix(dark, colors.accent, if (colors.light) 0f else .2f), if (colors.light) 85 else 255)) {
            addRect(w * .5f - 330 * u, h * .6f, w * .5f + 330 * u, h, Path.Direction.CW)
            addPath(domeShape(w * .5f, h * .605f, 290f * u))
            for (x in floatArrayOf(.035f, .965f)) minaret(this, w * x, h, h * .14f, 84f * u)
        }
    }

    private fun lanterns(c: Canvas, w: Float, h: Float, u: Float, colors: Palette) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
        val wide = w > h
        val spots = if (wide) listOf(.085f to .06f, .15f to .02f, .29f to .15f, .71f to .15f, .85f to .02f, .915f to .06f, .972f to .24f)
            else listOf(.05f to .2f, .17f to .03f, .83f to .03f, .95f to .2f)
        for ((fx, fy) in spots) {
            val x = w * fx
            val y = h * fy
            val r = (if (wide) 40f else 36f) * u
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(x, y + r * 2.1f, r * 3.6f, alpha(colors.accent, 90), alpha(colors.accent, 0), Shader.TileMode.CLAMP)
            c.drawCircle(x, y + r * 2.1f, r * 3.6f, p)
            p.shader = null
            val body = Path().apply {
                moveTo(x - r * .55f, y + r * .95f); lineTo(x + r * .55f, y + r * .95f)
                lineTo(x + r, y + r * 1.9f); lineTo(x + r * .55f, y + r * 3.1f)
                lineTo(x - r * .55f, y + r * 3.1f); lineTo(x - r, y + r * 1.9f); close()
            }
            p.color = alpha(colors.accent, 80)
            c.drawPath(body, p)
            p.color = alpha(colors.accent, 220)
            c.drawPath(domeShape(x, y + r * .95f, r * .55f), p)
            c.drawRect(x - r * .62f, y + r * 3.1f, x + r * .62f, y + r * 3.35f, p)
            c.drawPath(Path().apply { star(this, x, y + r * 1.95f, r * .42f) }, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 3f * u
            c.drawPath(body, p)
            c.drawLine(x, 0f, x, y + r * .2f, p)
            c.drawLine(x - r, y + r * 1.9f, x + r, y + r * 1.9f, p)
        }
    }

    private fun leaf(p: Path, x: Float, y: Float, len: Float, angle: Double) {
        val c = cos(angle).toFloat() * len
        val s = sin(angle).toFloat() * len
        p.moveTo(x, y)
        p.quadTo(x + c * .5f - s * .38f, y + s * .5f + c * .38f, x + c, y + s)
        p.quadTo(x + c * .5f + s * .38f, y + s * .5f - c * .38f, x, y)
    }

    private fun medallion(c: Canvas, p: Paint, pattern: Pattern, x: Float, y: Float, r: Float, u: Float) {
        val path = Path()
        path.addCircle(x, y, r * 1.06f, Path.Direction.CW)
        path.addCircle(x, y, r * .19f, Path.Direction.CW)
        when (pattern) {
            Pattern.ARABESQUE -> for ((n, d, len) in listOf(Triple(16, .58f, .46f), Triple(12, .34f, .3f), Triple(8, .19f, .2f)))
                for (i in 0 until n) {
                    val t = i * 2 * PI / n
                    leaf(path, x + r * d * cos(t).toFloat(), y + r * d * sin(t).toFloat(), r * len, t)
                }
            Pattern.MUQARNAS -> for ((n, d) in listOf(24 to 1f, 18 to .74f, 12 to .5f)) for (i in 0 until n) {
                // بتلات مدببة
                val t0 = i * 2 * PI / n
                val t1 = t0 + 2 * PI / n
                val m = (t0 + t1) / 2
                path.moveTo(x + r * d * .8f * cos(t0).toFloat(), y + r * d * .8f * sin(t0).toFloat())
                path.quadTo(x + r * d * .98f * cos(t0).toFloat(), y + r * d * .98f * sin(t0).toFloat(), x + r * d * 1.02f * cos(m).toFloat(), y + r * d * 1.02f * sin(m).toFloat())
                path.quadTo(x + r * d * .98f * cos(t1).toFloat(), y + r * d * .98f * sin(t1).toFloat(), x + r * d * .8f * cos(t1).toFloat(), y + r * d * .8f * sin(t1).toFloat())
            }
            else -> {
                val n = when (pattern) { Pattern.ZELLIGE -> 24; Pattern.GIRIH -> 12; else -> 16 }
                star(path, x, y, r, n, .80f)
                star(path, x, y, r * .80f, n, .72f)
                star(path, x, y, r * .575f, n, .66f)
                star(path, x, y, r * .38f, n / 2)
                for (i in 0 until n) {
                    val a = i * 2 * PI / n
                    path.moveTo(x + r * .19f * cos(a).toFloat(), y + r * .19f * sin(a).toFloat())
                    path.lineTo(x + r * cos(a).toFloat(), y + r * sin(a).toFloat())
                }
            }
        }
        p.strokeWidth = 2.4f * u
        c.drawPath(path, p)
    }
}
