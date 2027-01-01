package dz.mawaqit.masjid

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.concurrent.thread

/** [focus] موضع أهم ما في الصورة أفقيًا (0 إلى 1)، حتى يظهر في الشاشات العمودية. */
class Photo(val res: Int, val place: String, val credit: String, val focus: Float = .5f)

/** عرض متتابع للصور بتقريب بطيء وتلاشٍ بينها. صورتان على الأكثر في الذاكرة. */
class AdhanPhotos(private val resources: Resources, private val photos: List<Photo> = ALL, private val changed: () -> Unit) {
    private class Shown(val photo: Photo, val bitmap: Bitmap, val since: Long)

    private var current: Shown? = null
    private var previous: Shown? = null
    private var index = -1
    private var loading = false
    private var session = 0
    private val main = Handler(Looper.getMainLooper())

    val photo get() = current?.photo

    /** [draw] تُستدعى لكل صورة ظاهرة مع شفافيتها (0 إلى 255). */
    fun frame(w: Float, h: Float, draw: (Bitmap, Matrix, Int) -> Unit) {
        val now = SystemClock.uptimeMillis()
        val c = current
        if (c == null || now - c.since >= EACH_MS) load()
        val fade = if (c == null) 0f else ((now - c.since) / FADE_MS).coerceIn(0f, 1f)
        if (fade >= 1f) previous = null
        previous?.let { draw(it.bitmap, place(it, w, h, now), 255) }
        c?.let { draw(it.bitmap, place(it, w, h, now), (255 * fade).toInt()) }
    }

    private fun place(s: Shown, w: Float, h: Float, now: Long): Matrix {
        val zoom = 1f + .08f * (now - s.since) / EACH_MS
        val k = maxOf(w / s.bitmap.width, h / s.bitmap.height) * zoom
        val x = (w / 2 - s.photo.focus * s.bitmap.width * k).coerceIn(w - s.bitmap.width * k, 0f)
        return Matrix().apply { setScale(k, k); postTranslate(x, (h - s.bitmap.height * k) / 2) }
    }

    private fun load() {
        if (loading || photos.isEmpty()) return
        loading = true
        index = if (index < 0) photos.indices.random() else (index + 1) % photos.size
        val p = photos[index]
        val mine = session
        thread {
            // RGB_565 يكفي للصور ويوفر نصف الذاكرة على أجهزة التلفاز الضعيفة
            val b = runCatching {
                BitmapFactory.decodeResource(resources, p.res, BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                    inScaled = false
                })
            }.getOrNull()
            main.post {
                if (mine != session) return@post
                loading = false
                if (b == null) return@post
                previous = current
                current = Shown(p, b, SystemClock.uptimeMillis())
                changed()
            }
        }
    }

    fun clear() {
        if (current == null && !loading) return
        session++
        loading = false
        current = null
        previous = null
    }

    companion object {
        private const val EACH_MS = 14_000L
        private const val FADE_MS = 1_500f

        val ALL = listOf<Photo>()
    }
}
