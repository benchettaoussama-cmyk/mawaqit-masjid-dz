package dz.mawaqit.masjid

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** لوحة المسجد. تُرسم على مساحة افتراضية ثم تُكبَّر لتناسب أي شاشة، أفقية كانت أو عمودية. */
class BoardView(context: Context) : View(context) {
    var state: BoardState? = null
        set(v) {
            field = v
            contentDescription = v?.let { "${it.title}، ${it.clock}، ${it.panelTitle} ${it.panelValue}" }
            invalidate()
        }
    var onSettings: () -> Unit = {}

    private val font: Typeface = resources.getFont26(context)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; textAlign = Paint.Align.CENTER }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 5f; color = GOLD_LIGHT; strokeCap = Paint.Cap.ROUND
    }
    private var background: Bitmap? = null
    private val gear = RectF()
    private val r = RectF()

    init { isClickable = true }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        background?.recycle()
        background = if (w > 0 && h > 0) makeBackground(w, h) else null
    }

    private fun makeBackground(w: Int, h: Int): Bitmap {
        // نصف الدقة يكفي لخلفية ناعمة ويوفر ذاكرة أجهزة التلفاز.
        val bw = (w / 2).coerceAtLeast(1)
        val bh = (h / 2).coerceAtLeast(1)
        val b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(TEAL)
        val rnd = Random(7)
        val unit = min(bw, bh).toFloat()
        repeat(90) {
            val x = rnd.nextFloat() * bw
            val y = rnd.nextFloat() * bh
            val rad = unit * (0.05f + rnd.nextFloat() * 0.2f)
            val col = if (rnd.nextBoolean()) Color.argb(26, 60, 220, 225) else Color.argb(30, 0, 40, 50)
            p.shader = RadialGradient(x, y, rad, col, col and 0xFFFFFF, Shader.TileMode.CLAMP)
            c.drawCircle(x, y, rad, p)
        }
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1f
        repeat(260) {
            val x = rnd.nextFloat() * bw
            val y = rnd.nextFloat() * bh
            val a = rnd.nextFloat() * 6.28f
            val l = unit * rnd.nextFloat() * 0.05f
            p.color = Color.argb(10 + rnd.nextInt(18), 190, 255, 255)
            c.drawLine(x, y, x + cos(a) * l, y + sin(a) * l, p)
        }
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(bw / 2f, bh / 2f, maxOf(bw, bh) * 0.68f,
            intArrayOf(0, 0, Color.argb(190, 0, 25, 30)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), p)
        return b
    }

    override fun onDraw(canvas: Canvas) {
        r.set(0f, 0f, width.toFloat(), height.toFloat())
        background?.let { canvas.drawBitmap(it, null, r, BITMAP_PAINT) }
        val s = state ?: return
        val portrait = height > width
        val dw = if (portrait) 1080f else 1920f
        val dh = if (portrait) 1920f else 1080f
        val scale = min(width / dw, height / dh)
        val dx = (width - dw * scale) / 2
        val dy = (height - dh * scale) / 2
        canvas.save()
        canvas.translate(dx, dy)
        canvas.scale(scale, scale)
        if (portrait) drawPortrait(canvas, s) else drawLandscape(canvas, s)
        canvas.restore()
        // منطقة لمس الترس بإحداثيات الشاشة
        val g = if (portrait) RectF(20f, 20f, 170f, 170f) else RectF(0f, 0f, 150f, 150f)
        gear.set(g.left * scale + dx, g.top * scale + dy, g.right * scale + dx, g.bottom * scale + dy)
    }

    private fun drawLandscape(c: Canvas, s: BoardState) {
        gearIcon(c, 62f, 72f, 30f)
        banner(c, 340f, 36f, 1580f, 146f, s.title, 62f, 190f)

        val rows = listOf(s.weekday, s.hijri, s.gregorian)
        rows.forEachIndexed { i, t ->
            val top = 190f + i * 100
            box(c, 630f, top, 1290f, top + 88)
            label(c, t, 960f, top + 44, 54f, Color.WHITE, 620f)
        }
        box(c, 630f, 490f, 1290f, 660f)
        label(c, s.clock, 960f, 575f, 142f, GREEN, 600f)

        // يمين: الشروق والجمعة
        label(c, "الشروق", 1735f, 300f, 62f, Color.WHITE, 260f)
        label(c, BoardState.hm(s.times[SUNRISE]), 1470f, 300f, 78f, GOLD, 280f)
        label(c, "الجمعة", 1735f, 440f, 62f, Color.WHITE, 260f)
        label(c, BoardState.hm(s.jumua), 1470f, 440f, 78f, GOLD, 280f)

        // يسار: العدّ التنازلي
        label(c, s.panelTitle, 325f, 300f, 62f, Color.WHITE, 540f)
        label(c, s.panelValue, 325f, 435f, if (s.phase == Phase.IQAMA) 130f else 96f,
            if (s.phase == Phase.WAITING) GOLD else RED, 540f)

        val w = 352f
        val gap = 24f
        PRAYERS.forEachIndexed { i, p ->
            val right = 1920f - 32 - i * (w + gap)
            val left = right - w
            box(c, left, 716f, left + 112, 812f)
            label(c, "${s.iqama[p]}د", left + 56, 764f, 44f, Color.WHITE, 100f)
            box(c, left + 120, 716f, right, 812f)
            label(c, prayerName(s, p), left + 236, 764f, 56f, Color.WHITE, 216f)
            box(c, left, 822f, right, 990f)
            label(c, BoardState.hm(s.times[p]), left + w / 2, 906f, 118f, if (p == s.active) RED else CREAM, 330f)
        }
        label(c, s.status, 960f, 1036f, 38f, STATUS, 1800f)
    }

    private fun drawPortrait(c: Canvas, s: BoardState) {
        gearIcon(c, 90f, 90f, 32f)
        banner(c, 130f, 170f, 950f, 280f, s.title, 56f, 95f)
        box(c, 160f, 320f, 920f, 400f)
        label(c, s.weekday, 540f, 360f, 50f, Color.WHITE, 700f)
        box(c, 40f, 412f, 535f, 502f)
        label(c, s.gregorian, 287f, 457f, 46f, Color.WHITE, 470f)
        box(c, 545f, 412f, 1040f, 502f)
        label(c, s.hijri, 792f, 457f, 46f, Color.WHITE, 470f)
        box(c, 160f, 516f, 920f, 706f)
        label(c, s.clock, 540f, 611f, 160f, GREEN, 720f)

        label(c, s.panelTitle, 540f, 765f, 54f, Color.WHITE, 1000f)
        label(c, s.panelValue, 540f, 865f, 100f, if (s.phase == Phase.WAITING) GOLD else RED, 1000f)

        PRAYERS.forEachIndexed { i, p ->
            val top = 955f + i * 146
            box(c, 720f, top, 1040f, top + 130)
            label(c, prayerName(s, p), 880f, top + 65, 66f, Color.WHITE, 300f)
            box(c, 250f, top, 710f, top + 130)
            label(c, BoardState.hm(s.times[p]), 480f, top + 65, 104f, if (p == s.active) RED else CREAM, 430f)
            box(c, 40f, top, 240f, top + 130)
            label(c, "${s.iqama[p]}د", 140f, top + 65, 56f, Color.WHITE, 180f)
        }
        label(c, "الشروق", 950f, 1745f, 50f, Color.WHITE, 200f)
        label(c, BoardState.hm(s.times[SUNRISE]), 740f, 1745f, 62f, GOLD, 200f)
        label(c, "الجمعة", 410f, 1745f, 50f, Color.WHITE, 200f)
        label(c, BoardState.hm(s.jumua), 200f, 1745f, 62f, GOLD, 200f)
        label(c, s.status, 540f, 1845f, 36f, STATUS, 1000f)
    }

    private fun prayerName(s: BoardState, p: Int) = if (p == DHUHR && s.isJumua) "الجمعة" else PRAYER_NAMES[p]

    private fun box(c: Canvas, l: Float, t: Float, rr: Float, b: Float) {
        r.set(l, t, rr, b)
        c.drawRoundRect(r, 14f, 14f, fill)
        c.drawRoundRect(r, 14f, 14f, stroke)
    }

    private fun label(c: Canvas, t: String, x: Float, y: Float, size: Float, color: Int, maxW: Float) {
        text.textSize = size
        val w = text.measureText(t)
        if (w > maxW) text.textSize = size * maxW / w
        text.color = color
        // توسيط على ارتفاع الأرقام، فالخط العربي ينزل تحت السطر
        c.drawText(t, x, y + text.textSize * 0.34f, text)
    }

    private fun banner(c: Canvas, l: Float, t: Float, rr: Float, b: Float, title: String, size: Float, wing: Float) {
        r.set(l, t, rr, b)
        c.drawRect(r, fill)
        stroke.color = GOLD
        c.drawLine(l, t, rr, t, stroke)
        c.drawLine(l, b, rr, b, stroke)
        wing(c, l, (t + b) / 2, (b - t) / 2, -wing)
        wing(c, rr, (t + b) / 2, (b - t) / 2, wing)
        stroke.color = GOLD_LIGHT
        stroke.strokeWidth = 5f
        label(c, title, (l + rr) / 2, (t + b) / 2, size, Color.WHITE, rr - l - 70)
    }

    /** زخرفة نباتية متناظرة على طرفي العنوان. */
    private fun wing(c: Canvas, x: Float, cy: Float, h: Float, len: Float) {
        for (sg in floatArrayOf(-1f, 1f)) {
            val p = Path()
            fun q(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) =
                p.cubicTo(x + len * x1, cy + sg * h * y1, x + len * x2, cy + sg * h * y2, x + len * x3, cy + sg * h * y3)
            fun m(a: Float, b: Float) = p.moveTo(x + len * a, cy + sg * h * b)
            m(0f, 1f); q(.2f, 1.1f, .35f, .55f, .55f, .4f); q(.7f, .3f, .8f, .08f, 1f, 0f)
            m(-.12f, 0f); q(.0f, .75f, .25f, .9f, .32f, .5f); q(.36f, .2f, .16f, .15f, .16f, .42f)
            m(0f, 1f); q(-.05f, .5f, .1f, .1f, .3f, 0f); q(.42f, .0f, .6f, .35f, .5f, .42f)
            m(.3f, 0f); q(.45f, .5f, .62f, .3f, .72f, 0f)
            stroke.strokeWidth = 5f
            c.drawPath(p, stroke)
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD }
        c.drawCircle(x + len * .3f, cy, 7f, dot)
        c.drawCircle(x + len * .72f, cy, 6f, dot)
    }

    private fun gearIcon(c: Canvas, x: Float, y: Float, rad: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = rad * .42f; strokeCap = Paint.Cap.ROUND }
        for (i in 0 until 8) {
            val a = i * Math.PI.toFloat() / 4
            c.drawLine(x + cos(a) * rad * .5f, y + sin(a) * rad * .5f, x + cos(a) * rad, y + sin(a) * rad, p)
        }
        p.style = Paint.Style.STROKE
        c.drawCircle(x, y, rad * .58f, p)
    }

    private var downOnGear = false

    @Suppress("ClickableViewAccessibility") // performClick يفتح الإعدادات لقارئ الشاشة
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> downOnGear = gear.contains(e.x, e.y)
            MotionEvent.ACTION_UP -> if (downOnGear && gear.contains(e.x, e.y)) performClick()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        onSettings()
        return true
    }

    private companion object {
        val TEAL = Color.rgb(8, 128, 138)
        val GOLD = Color.rgb(246, 222, 78)
        val GOLD_LIGHT = Color.rgb(240, 232, 150)
        val CREAM = Color.rgb(255, 246, 196)
        val GREEN = Color.rgb(52, 224, 92)
        val RED = Color.rgb(255, 88, 52)
        val STATUS = Color.rgb(206, 238, 238)
        val BITMAP_PAINT = Paint(Paint.FILTER_BITMAP_FLAG)
    }
}

@android.annotation.SuppressLint("ResourceType")
private fun android.content.res.Resources.getFont26(context: Context): Typeface =
    if (android.os.Build.VERSION.SDK_INT >= 26) getFont(R.font.cairo_bold)
    else {
        // قبل أندرويد 8 لا يمكن تحميل الخط من المورد مباشرة
        val f = java.io.File(context.cacheDir, "cairo.ttf")
        openRawResource(R.font.cairo_bold).use { i -> f.outputStream().use { i.copyTo(it) } }
        Typeface.createFromFile(f)
    }
