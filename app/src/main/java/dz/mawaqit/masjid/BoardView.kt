package dz.mawaqit.masjid

import android.content.Context
import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** لوحة المسجد. تُرسم على مساحة افتراضية ثم تُكبَّر لتناسب أي شاشة، أفقية كانت أو عمودية. */
class BoardView(context: Context) : View(context) {
    var state: BoardState? = null
        set(v) {
            field = v
            contentDescription = v?.let { "${it.title}، ${it.clock}، ${it.verse?.text ?: it.dua?.text ?: "${it.panelTitle} ${it.panelValue}"}" }
            invalidate()
        }
    private var th = Palette.EMERALD
    private var pattern = Pattern.KHATAM
    private var frame: Shader? = null

    fun setTheme(palette: Palette, pattern: Pattern) {
        if (palette == th && pattern == this.pattern) return
        th = palette
        skyline = null
        this.pattern = pattern
        frame = Ornaments.frame(pattern)
        onSizeChanged(width, height, width, height)
        invalidate()
    }

    var onSettings: () -> Unit = {}

    /** لمس سطر الحالة أسفل الشاشة؛ يوقف الأذان. بقية الشاشة لا توقفه حتى لا يُقطع بلمسة عابرة. */
    var onStatus: () -> Unit = {}

    private val cairo = Fonts.load(context, R.font.cairo_bold)
    private val kufi = Fonts.load(context, R.font.reem_kufi)
    private val naskh = Fonts.load(context, R.font.amiri_bold)

    private val quranFonts = Riwaya.entries.associateWith { r -> lazy { Fonts.load(context, r.font) } }

    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val duaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = naskh }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private var background: Bitmap? = null
    private var duaLayout: StaticLayout? = null
    private var duaKey = ""
    private val versePaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private var versePages = emptyList<Pair<Int, StaticLayout>>()
    private var verseKey = ""
    private val gear = RectF()
    private val statusArea = RectF()
    private val r = RectF()

    init { isClickable = true }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        background?.recycle()
        background = if (w > 0 && h > 0) Ornaments.background(w, h, th, pattern) else null
    }

    override fun onDraw(canvas: Canvas) {
        r.set(0f, 0f, width.toFloat(), height.toFloat())
        background?.let { canvas.drawBitmap(it, null, r, BITMAP_PAINT) }
        val s = state ?: return
        if (s.adhanScene) photoBackground(canvas) else { photos.clear(); skyline = null }
        val portrait = height > width
        val dw = if (portrait) 1080f else 1920f
        val dh = if (portrait) 1920f else 1080f
        // بعض أجهزة التلفاز تقصّ حواف الصورة
        val scale = min(width / dw, height / dh) * if (BuildConfig.TV) 0.97f else 1f
        val dx = (width - dw * scale) / 2
        val dy = (height - dh * scale) / 2
        canvas.save()
        canvas.translate(dx, dy)
        canvas.scale(scale, scale)
        if (frame != null && !s.adhanScene) {
            // خلف السطور المكتوبة على البلاط مباشرة
            val side = dx / scale + 1
            if (portrait) { veil(canvas, 45f, 215f, side, dw); veil(canvas, 1690f, 1920f, side, dw) }
            else { veil(canvas, 0f, 148f, side, dw); veil(canvas, 1000f, 1084f, side, dw) }
        }
        if (s.adhanScene) adhan(canvas, s, dw, dh)
        else if (portrait) drawPortrait(canvas, s) else drawLandscape(canvas, s)
        canvas.restore()
        val sy = if (portrait) 1810f else 1042f
        statusArea.set(dx + (dw / 2 - 480) * scale, dy + (sy - 45) * scale, dx + (dw / 2 + 480) * scale, dy + (sy + 45) * scale)
        gear.set(dx, dy, dx + 150 * scale, dy + 150 * scale)
    }

    // ---------- مشهد الأذان ----------

    internal var photos = AdhanPhotos(resources) { invalidate() }
    private val photoPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var shade: Shader? = null
    private var shadeHeight = 0

    /** قباب ومآذن مرسومة، تظهر ما لم توجد صورة. */
    private var skyline: Bitmap? = null

    private fun photoBackground(c: Canvas) {
        if (photos.photo == null) {
            val b = skyline?.takeIf { it.width.toLong() * height == it.height.toLong() * width }
                ?: Ornaments.background(width, height, th, Pattern.SKYLINE).also { skyline = it }
            c.drawBitmap(b, null, r, BITMAP_PAINT)
        } else skyline = null
        photos.frame(width.toFloat(), height.toFloat()) { b, m, a ->
            photoPaint.alpha = a
            c.drawBitmap(b, m, photoPaint)
        }
        if (photos.photo == null) return
        // تعتيم أعلى الصورة وأسفلها حتى تُقرأ الكتابة
        if (shade == null || shadeHeight != height) {
            shadeHeight = height
            shade = LinearGradient(0f, 0f, 0f, height.toFloat(),
                intArrayOf(alpha(Color.BLACK, 170), alpha(Color.BLACK, 20), alpha(Color.BLACK, 20), alpha(Color.BLACK, 215)),
                floatArrayOf(0f, .2f, .5f, .8f), Shader.TileMode.CLAMP)
        }
        fill.color = Color.BLACK
        fill.shader = shade
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        fill.shader = null
        if (isAttachedToWindow) postInvalidateDelayed(40)
    }

    private fun adhan(c: Canvas, s: BoardState, w: Float, h: Float) {
        val wide = w > h
        val photo = photos.photo
        val title = if (photo == null) th.title else GOLD_LIGHT
        val plain = if (photo == null) th.text else Color.WHITE
        val cx = w / 2
        label(c, s.title, cx, if (wide) 74f else 235f, if (wide) 60f else 54f, title, if (wide) 1300f else 860f, kufi)
        val y = if (wide) 750f else 1400f
        label(c, if (s.adhanFor.isEmpty()) "الأذان" else "حان الآن وقت أذان ${s.adhanFor}", cx, y, if (wide) 104f else 80f, title, w - 120, kufi)
        divider(c, cx, y + 92, if (wide) 330f else 280f)
        label(c, s.clock, cx, y + 180, if (wide) 108f else 100f, plain, 700f)
        if (s.phase == Phase.IQAMA) label(c, "الإقامة بعد ${s.panelValue}", if (wide) 1560f else cx, if (wide) y + 180 else y + 275, 54f, title, 560f, kufi)
        label(c, s.status, cx, if (wide) 1042f else 1810f, 32f, plain, if (wide) 800f else 1000f)
        label(c, SIGNATURE, if (wide) 230f else cx, if (wide) 1042f else 1872f, 34f, title, 340f, kufi)
        if (photo == null) return
        label(c, photo.place, if (wide) 1650f else cx, if (wide) 1022f else 1230f, 34f, title, if (wide) 440f else 800f, kufi)
        label(c, photo.credit, if (wide) 1650f else cx, if (wide) 1056f else 1272f, 20f, plain, if (wide) 440f else 800f)
    }

    // ---------- التخطيط ----------

    private fun drawLandscape(c: Canvas, s: BoardState) {
        gearIcon(c, 72f, 72f, 26f)
        header(c, s.title, 960f, 74f, 66f, 1300f)

        if (focused(s)) {
            focusPanel(c, s, 60f, 150f, 1860f, 640f)
        } else {
            // المحراب: اليوم والساعة والتاريخ
            mihrab(c, 560f, 136f, 1360f, 640f, 200f)
            label(c, s.weekday, 960f, 262f, 58f, th.title, 420f, kufi)
            label(c, s.clock, 960f, 400f, 158f, th.text, 700f)
            divider(c, 960f, 505f, 300f)
            label(c, s.hijri, 1155f, 572f, 48f, th.soft, 360f)
            label(c, s.gregorian, 765f, 572f, 48f, th.soft, 360f)

            glass(c, 60f, 236f, 520f, 580f)
            label(c, s.panelTitle, 290f, 318f, 50f, th.title, 400f, kufi)
            divider(c, 290f, 384f, 150f)
            label(c, s.panelValue, 290f, 480f, 100f, th.text, 420f)

            glass(c, 1400f, 236f, 1860f, 580f)
            label(c, "الشروق", 1745f, 330f, 52f, th.title, 190f, kufi)
            label(c, BoardState.hm(s.times[SUNRISE]), 1530f, 330f, 74f, th.text, 220f)
            divider(c, 1630f, 408f, 150f)
            label(c, "الجمعة", 1745f, 486f, 52f, th.title, 190f, kufi)
            label(c, BoardState.hm(s.jumua), 1530f, 486f, 74f, th.text, 220f)
        }

        val w = 344f
        val gap = 20f
        PRAYERS.forEachIndexed { i, p ->
            val right = 1860f - i * (w + gap)
            card(c, s, p, right - w, 664f, right)
        }
        label(c, s.status, 960f, 1042f, 32f, th.status, 1000f)
        label(c, SIGNATURE, 230f, 1042f, 34f, th.accent, 340f, kufi)
    }

    private fun card(c: Canvas, s: BoardState, p: Int, l: Float, t: Float, rr: Float) {
        val active = p == s.active
        val b = 1000f
        val cx = (l + rr) / 2
        val path = Ornaments.arch(l, t, rr, b, 96f, 26f)
        fill.shader = if (active) LinearGradient(0f, t, 0f, b, th.activeTop, th.activeBottom, Shader.TileMode.CLAMP) else null
        fill.color = if (active) Color.BLACK else th.glass
        c.drawPath(path, fill)
        fill.shader = null
        line.strokeWidth = 3f
        line.color = if (active) th.soft else th.accent
        c.drawPath(path, line)
        val ink = if (active) th.ink else th.text
        khatam(c, cx, t + 48, 13f, if (active) th.ink else th.accent)
        label(c, prayerName(s, p), cx, t + 108, 60f, if (active) th.ink else th.title, 290f, kufi)
        label(c, BoardState.hm(s.times[p]), cx, t + 203, 112f, ink, 310f)
        label(c, iqamaText(s, p), cx, t + 296, 34f, if (active) th.ink else th.status, 300f)
    }

    private fun drawPortrait(c: Canvas, s: BoardState) {
        gearIcon(c, 72f, 72f, 28f)
        header(c, s.title, 540f, 150f, 56f, 760f)

        if (focused(s)) {
            focusPanel(c, s, 40f, 225f, 1040f, 905f)
        } else {
            mihrab(c, 100f, 220f, 980f, 700f, 200f)
            label(c, s.weekday, 540f, 340f, 56f, th.title, 420f, kufi)
            label(c, s.clock, 540f, 470f, 164f, th.text, 760f)
            divider(c, 540f, 570f, 320f)
            label(c, s.hijri, 755f, 634f, 46f, th.soft, 390f)
            label(c, s.gregorian, 325f, 634f, 46f, th.soft, 390f)

            glass(c, 40f, 724f, 1040f, 905f)
            label(c, s.panelTitle, 790f, 814f, 50f, th.title, 420f, kufi)
            label(c, s.panelValue, 310f, 814f, 104f, th.text, 480f)
        }

        PRAYERS.forEachIndexed { i, p ->
            val t = 930f + i * 152
            val active = p == s.active
            r.set(40f, t, 1040f, t + 138)
            fill.shader = if (active) LinearGradient(1040f, 0f, 40f, 0f, th.activeTop, th.activeBottom, Shader.TileMode.CLAMP) else null
            fill.color = if (active) Color.BLACK else th.glass // الشفافية تسري على التدرج أيضًا
            c.drawRoundRect(r, 34f, 34f, fill)
            fill.shader = null
            line.strokeWidth = 3f
            line.color = if (active) th.soft else th.accent
            c.drawRoundRect(r, 34f, 34f, line)
            khatam(c, 975f, t + 69, 20f, if (active) th.ink else th.accent)
            label(c, prayerName(s, p), 815f, t + 69, 62f, if (active) th.ink else th.title, 230f, kufi)
            label(c, BoardState.hm(s.times[p]), 500f, t + 69, 100f, if (active) th.ink else th.text, 340f)
            label(c, iqamaText(s, p), 180f, t + 69, 33f, if (active) th.ink else th.status, 240f)
        }
        label(c, "الشروق", 935f, 1735f, 46f, th.title, 200f, kufi)
        label(c, BoardState.hm(s.times[SUNRISE]), 735f, 1735f, 58f, th.text, 200f)
        label(c, "الجمعة", 395f, 1735f, 46f, th.title, 200f, kufi)
        label(c, BoardState.hm(s.jumua), 195f, 1735f, 58f, th.text, 200f)
        label(c, s.status, 540f, 1810f, 32f, th.status, 1000f)
        label(c, SIGNATURE, 540f, 1872f, 36f, th.accent, 500f, kufi)
    }

    // ---------- لوحة الأذان والإقامة والدعاء ----------

    private fun focused(s: BoardState) = s.phase != Phase.WAITING || s.dua != null || s.verse != null

    private fun focusPanel(c: Canvas, s: BoardState, l: Float, t: Float, rr: Float, b: Float) {
        val cx = (l + rr) / 2
        val wide = rr - l > 1200
        r.set(l, t, rr, b)
        tiled { c.drawRoundRect(r, 40f, 40f, line) }
        fill.color = th.panel
        c.drawRoundRect(r, 40f, 40f, fill)
        line.color = th.accent
        line.strokeWidth = 4f
        c.drawRoundRect(r, 40f, 40f, line)
        r.inset(14f, 14f)
        line.strokeWidth = 1.5f
        c.drawRoundRect(r, 30f, 30f, line)
        for (x in floatArrayOf(l + 62, rr - 62)) for (y in floatArrayOf(t + 62, b - 62)) khatam(c, x, y, 24f, th.accent)

        s.verse?.let { return verse(c, s, it, l, t, rr, b, wide) }

        if (s.phase == Phase.IQAMA) {
            // حلقة العدّ التنازلي؛ الساعة على يسارها والعنوان على يمينها في الشاشة العريضة
            val rad = if (wide) 205f else 215f
            val cy = if (wide) (t + b) / 2 else t + 400
            line.strokeWidth = 20f
            line.color = alpha(th.accent, 60)
            c.drawCircle(cx, cy, rad, line)
            line.color = if (s.iqamaLeft * s.iqama[s.active] <= 1f) RED else th.accent
            r.set(cx - rad, cy - rad, cx + rad, cy + rad)
            c.drawArc(r, -90f, 360 * s.iqamaLeft, false, line)
            label(c, s.panelValue, cx, cy, 128f, th.text, 340f)
            if (wide) {
                val right = (cx + rad + rr) / 2
                label(c, "الإقامة بعد", right, cy - 60, 84f, th.title, 540f, kufi)
                label(c, "صلاة ${PRAYER_NAMES[s.active]}", right, cy + 60, 72f, th.text, 540f, kufi)
                val left = (l + cx - rad) / 2
                label(c, "الساعة الآن", left, cy - 60, 52f, th.title, 540f, kufi)
                label(c, s.clock, left, cy + 50, 104f, th.text, 540f)
            } else {
                label(c, s.panelTitle, cx, t + 95, 60f, th.title, 780f, kufi)
                label(c, s.clock, l + 140, b - 130, 44f, th.soft, 200f)
            }
            return
        }

        // في الشاشة العريضة تنتقل الساعة إلى الجانب ليكبر نص الدعاء
        val duaWide = wide && s.dua != null
        label(c, s.clock, if (duaWide) l + 245 else cx, b - 62, 56f, th.soft, 500f)
        if (s.dua != null) {
            label(c, if (s.phase == Phase.ADHKAR) "أذكار بعد الصلاة" else "دعاء", cx, t + 66, 54f, th.title, 600f, kufi)
            divider(c, cx, t + 118, 170f)
            dua(c, s.dua.text, cx, t + 130, if (duaWide) b - 95 else b - 165, rr - l - if (duaWide) 130 else 190)
            label(c, s.dua.source, cx, if (duaWide) b - 60 else b - 135, 36f, th.accent, 700f)
        } else {
            label(c, s.panelTitle, cx, t + 110, 66f, th.title, 800f, kufi)
            label(c, s.panelValue, cx, (t + b) / 2 + 10, 170f, th.text, 900f, kufi)
        }
    }

    private fun verse(c: Canvas, s: BoardState, v: Verse, l: Float, t: Float, rr: Float, b: Float, wide: Boolean) {
        val cx = (l + rr) / 2
        label(c, v.title, cx, t + 58, 54f, th.title, if (wide) 600f else 520f, kufi)
        if (wide) {
            label(c, v.source, rr - 350, t + 60, 34f, th.accent, 480f)
            label(c, s.clock, l + 260, t + 60, 50f, th.soft, 300f)
        } else {
            label(c, s.clock, cx, b - 48, 46f, th.soft, 400f)
            label(c, v.source, cx, t + 122, 34f, th.accent, 760f)
        }
        val top = t + if (wide) 108 else 155
        val bottom = b - if (wide) 34 else 88
        val w = rr - l - if (wide) 130 else 100
        val key = "${v.riwaya}${v.text}$w$top"
        if (key != verseKey) {
            versePages = paginate(v.text, v.riwaya, w, bottom - top, if (wide) 56f else 48f)
            verseKey = key
        }
        val n = versePages.indexOfLast { it.first <= v.progress * v.text.length }.coerceAtLeast(0)
        val page = versePages[n].second
        versePaint.color = th.text
        c.save()
        c.translate(cx - w / 2, (top + bottom - page.height) / 2)
        page.draw(c)
        c.restore()
        if (versePages.size > 1) label(c, "${n + 1} / ${versePages.size}", l + 150, if (wide) b - 60 else b - 48, 28f, th.accent, 120f)
    }

    /**
     * أكبر خط يتسع له المكان حتى [minSize]، ثم تُقسم الآية صفحات تنتقل مع تقدم التلاوة.
     * لكل صفحة تخطيط مستقل فلا يُقصّ منها شيء. يعيد بداية كل صفحة في النص وتخطيطها.
     */
    internal fun paginate(t: String, riwaya: Riwaya, w: Float, h: Float, minSize: Float): List<Pair<Int, StaticLayout>> {
        versePaint.typeface = quranFonts.getValue(riwaya).value
        val spacing = riwaya.lineSpacing
        var size = 92f
        var whole: StaticLayout
        do {
            size -= 4
            versePaint.textSize = size
            whole = layout(t, versePaint, w, spacing)
        } while (whole.height > h && size > minSize)
        if (whole.height <= h) return listOf(0 to whole)
        val pages = mutableListOf<Pair<Int, StaticLayout>>()
        var line = 0
        while (line < whole.lineCount) {
            val start = whole.getLineStart(line)
            var end = line
            var page = layout(t.substring(start, whole.getLineEnd(end)), versePaint, w, spacing)
            while (end + 1 < whole.lineCount) {
                val more = layout(t.substring(start, whole.getLineEnd(end + 1)), versePaint, w, spacing)
                if (more.height > h) break
                page = more
                end++
            }
            pages += start to page
            line = end + 1
        }
        return pages
    }

    private fun layout(t: String, p: TextPaint, w: Float, spacing: Float): StaticLayout =
        StaticLayout.Builder.obtain(t, 0, t.length, p, w.toInt())
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(0f, spacing)
            .build()

    /** أكبر حجم خط يتسع له المكان. */
    private fun dua(c: Canvas, t: String, cx: Float, top: Float, bottom: Float, w: Float) {
        val key = "$t$w$top"
        if (key != duaKey) {
            var size = 104f
            var lay: StaticLayout
            do {
                duaPaint.textSize = size
                lay = layout(t, duaPaint, w, 0.92f)
                size -= 4
            } while (lay.height > bottom - top && size > 30)
            duaLayout = lay
            duaKey = key
        }
        val lay = duaLayout ?: return
        duaPaint.color = th.soft
        c.save()
        c.translate(cx - w / 2, (top + bottom - lay.height) / 2)
        lay.draw(c)
        c.restore()
    }

    // ---------- عناصر الرسم ----------

    private fun prayerName(s: BoardState, p: Int) = if (p == DHUHR && s.isJumua) "الجمعة" else PRAYER_NAMES[p]

    private fun iqamaText(s: BoardState, p: Int) =
        if (p == DHUHR && s.isJumua) "خطبة وصلاة الجمعة" else "الإقامة بعد ${s.iqama[p]} د"

    private fun veil(c: Canvas, t: Float, b: Float, side: Float, w: Float) {
        val color = if (th.light) th.middle else th.edge
        fill.color = Color.BLACK
        fill.shader = LinearGradient(0f, t, 0f, b, intArrayOf(alpha(color, 0), alpha(color, 228), alpha(color, 228), alpha(color, 0)),
            floatArrayOf(0f, .22f, .78f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(-side, t, w + side, b, fill)
        fill.shader = null
    }

    /** إطار من الزليج خلف حدود الشكل، للزخرفة الجزائرية فقط. */
    private fun tiled(draw: () -> Unit) {
        val shader = frame ?: return
        line.color = th.accent
        line.strokeWidth = 46f
        draw()
        line.color = Color.BLACK
        line.shader = shader
        line.strokeWidth = 40f
        draw()
        line.shader = null
    }

    private fun mihrab(c: Canvas, l: Float, t: Float, rr: Float, b: Float, rise: Float) {
        val outer = Ornaments.arch(l, t, rr, b, rise, 36f)
        tiled { c.drawPath(outer, line) }
        fill.color = Color.BLACK
        fill.shader = LinearGradient(0f, t, 0f, b, th.mihrabTop, th.mihrabBottom, Shader.TileMode.CLAMP)
        c.drawPath(outer, fill)
        fill.shader = null
        line.color = th.accent
        line.strokeWidth = 5f
        c.drawPath(outer, line)
        line.strokeWidth = 1.8f
        c.drawPath(Ornaments.arch(l + 16, t + 20, rr - 16, b - 16, rise - 6, 26f), line)
        khatam(c, (l + rr) / 2, t + 62, 19f, th.accent)
    }

    private fun glass(c: Canvas, l: Float, t: Float, rr: Float, b: Float) {
        r.set(l, t, rr, b)
        fill.color = th.glass
        c.drawRoundRect(r, 36f, 36f, fill)
        line.color = th.accent
        line.strokeWidth = 3f
        c.drawRoundRect(r, 36f, 36f, line)
    }

    private fun khatam(c: Canvas, x: Float, y: Float, rad: Float, color: Int) {
        val p = Path()
        Ornaments.star(p, x, y, rad)
        p.addCircle(x, y, rad * .36f, Path.Direction.CW)
        p.fillType = Path.FillType.EVEN_ODD
        fill.color = color
        c.drawPath(p, fill)
    }

    private fun divider(c: Canvas, x: Float, y: Float, half: Float) {
        line.color = th.accent
        line.strokeWidth = 2f
        c.drawLine(x - half, y, x - 26, y, line)
        c.drawLine(x + 26, y, x + half, y, line)
        khatam(c, x, y, 13f, th.accent)
    }

    private fun header(c: Canvas, title: String, x: Float, y: Float, size: Float, maxW: Float) {
        label(c, title, x, y, size, th.title, maxW, kufi)
        val half = text.measureText(title.replace(" ", "\u00A0 ")) / 2 + 60
        line.color = th.accent
        line.strokeWidth = 3f
        for (sg in floatArrayOf(-1f, 1f)) {
            khatam(c, x + sg * half, y, 20f, th.accent)
            if (half + 140 > x) continue // لا مكان لبقية الزخرفة
            c.drawLine(x + sg * (half + 34), y, x + sg * (half + 104), y, line)
            khatam(c, x + sg * (half + 122), y, 9f, th.accent)
        }
    }

    /** يوسّط النص أفقيًا وعموديًا ويصغّره إن تجاوز [maxW]. */
    private fun label(c: Canvas, value: String, x: Float, y: Float, size: Float, color: Int, maxW: Float, face: Typeface = cairo) {
        val t = if (face === kufi) value.replace(" ", "\u00A0 ") else value // مسافات الخط الكوفي ضيقة
        text.typeface = face
        text.textSize = size
        val w = text.measureText(t)
        if (w > maxW) text.textSize = size * maxW / w
        text.color = color
        c.drawText(t, x, y + text.textSize * if (face === kufi) 0.27f else 0.34f, text)
    }

    private fun gearIcon(c: Canvas, x: Float, y: Float, rad: Float) {
        line.color = th.accent
        line.strokeWidth = rad * .42f
        for (i in 0 until 8) {
            val a = i * Math.PI.toFloat() / 4
            c.drawLine(x + cos(a) * rad * .6f, y + sin(a) * rad * .6f, x + cos(a) * rad, y + sin(a) * rad, line)
        }
        c.drawCircle(x, y, rad * .58f, line)
    }

    private var downOnGear = false

    @Suppress("ClickableViewAccessibility") // performClick يفتح الإعدادات لقارئ الشاشة
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> downOnGear = gear.contains(e.x, e.y)
            MotionEvent.ACTION_UP ->
                if (downOnGear && gear.contains(e.x, e.y)) performClick()
                else if (statusArea.contains(e.x, e.y)) onStatus()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        onSettings()
        return true
    }

    private companion object {
        const val SIGNATURE = "بن شطة أسامة مهدي"
        val RED = Color.rgb(255, 104, 72)
        val BITMAP_PAINT = Paint(Paint.FILTER_BITMAP_FLAG)
    }
}
