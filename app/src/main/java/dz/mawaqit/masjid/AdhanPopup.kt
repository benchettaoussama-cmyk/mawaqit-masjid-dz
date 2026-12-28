package dz.mawaqit.masjid

import android.content.Context
import android.content.Intent
import android.os.PowerManager

/** نسخة التلفاز: تظهر اللوحة فوق أي تطبيق وقت الأذان، ثم تعود الشاشة إلى ما كانت عليه ([MainActivity]). */
object AdhanPopup {
    const val EXTRA = "adhanPopup"

    /** مدة البقاء إذا لم يُشغَّل أذان كامل (بدون صوت أو نغمة)، وهي قريبة من مدة الأذان. */
    const val STAY_MS = 4 * 60_000L

    /** عدد شاشات التطبيق الظاهرة: إذا كان مفتوحًا أصلًا فلا نفتحه ولا نخفيه بعد الأذان. */
    var visibleScreens = 0

    fun show(context: Context, prayer: Int) {
        if (!Prefs(context).popupFor(prayer) || visibleScreens > 0) return
        // التلفاز المطفأ يبقى مطفأ
        if (!context.getSystemService(PowerManager::class.java).isInteractive) return
        runCatching {
            context.startActivity(Intent(context, MainActivity::class.java).putExtra(EXTRA, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }
}
