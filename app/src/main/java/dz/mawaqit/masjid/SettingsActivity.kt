package dz.mawaqit.masjid

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*

/** تُحفظ التغييرات فورًا. كل العناصر قابلة للتحديد بجهاز تحكم التلفاز. */
class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var list: LinearLayout
    private lateinit var name: EditText

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(12), dp(20), dp(24))
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            isFillViewport = true
            addView(list)
        })

        text("الإعدادات", 26f, Color.WHITE)

        section("الولاية")
        list.addView(Spinner(this, Spinner.MODE_DIALOG).apply {
            prompt = "اختر الولاية"
            adapter = ArrayAdapter(this@SettingsActivity, android.R.layout.simple_spinner_item, Wilayas.all.map { it.label })
                .apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            setSelection(Wilayas.all.indexOf(prefs.wilaya))
            minimumHeight = dp(52)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, i: Int, id: Long) {
                    prefs.wilayaId = Wilayas.all[i].id
                }
                override fun onNothingSelected(p: AdapterView<*>?) = Unit
            }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        section("اسم المسجد")
        name = EditText(this).apply {
            setText(prefs.mosqueName)
            hint = "مثال: مسجد عمر بن الخطاب - بوعنداس"
            inputType = InputType.TYPE_CLASS_TEXT
            filters = arrayOf(InputFilter.LengthFilter(80))
            textDirection = View.TEXT_DIRECTION_RTL
        }
        list.addView(name, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        section("مدة انتظار الإقامة (بالدقائق)")
        PRAYERS.forEach { p -> stepper(PRAYER_NAMES[p], 0..60, false, prefs.iqama(p)) { prefs.setIqama(p, it) } }

        section("تعديل المواقيت لمطابقة رزنامة مسجدك (بالدقائق)")
        PRAYER_NAMES.forEachIndexed { i, n -> stepper(n, -30..30, true, prefs.adjust(i)) { prefs.setAdjust(i, it) } }

        section("تعديل التاريخ الهجري (بالأيام)")
        val preview = TextView(this)
        fun show() { preview.text = "اليوم: ${BoardState.hijriDate(System.currentTimeMillis(), prefs.hijriOffset)}" }
        stepper("الفرق عن تقويم أم القرى", -3..3, true, prefs.hijriOffset) { prefs.hijriOffset = it; show() }
        show()
        list.addView(preview)

        section("التنبيه")
        list.addView(Switch(this).apply {
            text = "نغمة عند الأذان والإقامة"
            textSize = 17f
            isChecked = prefs.sound
            minimumHeight = dp(52)
            setOnCheckedChangeListener { _, v -> prefs.sound = v }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        list.addView(Button(this).apply {
            text = "حفظ وعرض اللوحة"
            textSize = 18f
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(MATCH_PARENT, dp(60)).apply { topMargin = dp(20) })
    }

    override fun onPause() {
        prefs.mosqueName = name.text.toString()
        prefs.configured = true
        super.onPause()
    }

    private fun text(t: String, size: Float, color: Int) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
    }.also { list.addView(it) }

    private fun section(t: String) = text(t, 16f, Color.rgb(246, 222, 78)).apply { setPadding(0, dp(18), 0, dp(4)) }

    private fun stepper(label: String, range: IntRange, signed: Boolean, start: Int, save: (Int) -> Unit) {
        var v = start
        val value = TextView(this).apply { textSize = 20f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); textDirection = View.TEXT_DIRECTION_LTR }
        fun show() { value.text = if (signed && v > 0) "+$v" else "$v" }
        fun button(sym: String, desc: String, d: Int) = Button(this).apply {
            text = sym
            textSize = 20f
            contentDescription = "$desc $label"
            setOnClickListener { if (v + d in range) { v += d; show(); save(v) } }
        }
        show()
        list.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(context).apply { text = label; textSize = 17f; setTextColor(Color.WHITE) },
                LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(button("+", "زيادة", 1), LinearLayout.LayoutParams(dp(60), dp(52)))
            addView(value, LinearLayout.LayoutParams(dp(56), WRAP_CONTENT))
            addView(button("−", "إنقاص", -1), LinearLayout.LayoutParams(dp(60), dp(52)))
        })
    }
}
