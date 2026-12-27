package dz.mawaqit.masjid

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.os.Build
import java.io.File

object Fonts {
    @SuppressLint("ResourceType")
    fun load(context: Context, id: Int): Typeface {
        if (Build.VERSION.SDK_INT >= 26) return context.resources.getFont(id)
        // قبل أندرويد 8 لا يمكن تحميل الخط من المورد مباشرة
        val f = File(context.cacheDir, "font_$id.ttf")
        context.resources.openRawResource(id).use { i -> f.outputStream().use { i.copyTo(it) } }
        return Typeface.createFromFile(f)
    }
}
