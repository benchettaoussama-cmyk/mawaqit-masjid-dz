package dz.mawaqit.masjid

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import kotlin.concurrent.thread

/** تُحفظ التغييرات فورًا. كل العناصر قابلة للتحديد بجهاز تحكم التلفاز. */
class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var list: LinearLayout
    private lateinit var name: EditText

    private lateinit var pick: Button
    private var mosques = emptyList<Mosque>()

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
            // على التلفاز يبقى المحتوى في عمود مقروء وسط الشاشة
            val width = if (BuildConfig.TV) minOf(resources.displayMetrics.widthPixels * 9 / 10, dp(760)) else MATCH_PARENT
            addView(FrameLayout(context).apply {
                addView(list, FrameLayout.LayoutParams(width, WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
            })
        })

        text("الإعدادات", 26f, Color.WHITE)

        section("شكل الواجهة")
        val preview = BoardView(this).apply {
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            state = BoardState.at(System.currentTimeMillis(), prefs, TimesRepository(prefs))
            setTheme(prefs.palette, prefs.pattern)
        }
        choice("اختر الألوان", Palette.entries.map { it.label }, prefs.palette.ordinal) {
            prefs.palette = Palette.entries[it]
            preview.setTheme(prefs.palette, prefs.pattern)
        }
        choice("اختر الزخرفة", Pattern.entries.map { it.label }, prefs.pattern.ordinal) {
            prefs.pattern = Pattern.entries[it]
            preview.setTheme(prefs.palette, prefs.pattern)
        }
        list.addView(preview, LinearLayout.LayoutParams(dp(320), dp(180)).apply {
            topMargin = dp(8)
            gravity = Gravity.CENTER_HORIZONTAL
        })

        toggle("مشهد القباب والمآذن أثناء الأذان", prefs.photos) { prefs.photos = it }

        section("الولاية")
        choice("اختر الولاية", Wilayas.all.map { it.label }, Wilayas.all.indexOf(prefs.wilaya)) {
            prefs.wilayaId = Wilayas.all[it].id
            showPicker()
        }

        section("اسم المسجد")
        name = EditText(this).apply {
            setText(prefs.mosqueName)
            hint = "اكتب اسم مسجدك هنا"
            inputType = InputType.TYPE_CLASS_TEXT
            filters = arrayOf(InputFilter.LengthFilter(80))
            textDirection = View.TEXT_DIRECTION_RTL
        }
        list.addView(name, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        pick = Button(this).apply {
            text = "أو اختر من قائمة مساجد الولاية"
            textSize = 16f
            style(this)
            setOnClickListener { chooseMosque() }
        }
        list.addView(pick, LinearLayout.LayoutParams(MATCH_PARENT, dp(54)).apply { topMargin = dp(6) })
        showPicker()

        section("مدة انتظار الإقامة (بالدقائق)")
        PRAYERS.forEach { p -> stepper(PRAYER_NAMES[p], 0..60, false, prefs.iqama(p)) { prefs.setIqama(p, it) } }

        section("تعديل المواقيت لمطابقة رزنامة مسجدك (بالدقائق)")
        PRAYER_NAMES.forEachIndexed { i, n -> stepper(n, -30..30, true, prefs.adjust(i)) { prefs.setAdjust(i, it) } }

        section("تعديل التاريخ الهجري (بالأيام)")
        val hijri = TextView(this)
        fun show() { hijri.text = "اليوم: ${BoardState.hijriDate(System.currentTimeMillis(), prefs.hijriOffset)}" }
        stepper("الفرق عن تقويم أم القرى", -3..3, true, prefs.hijriOffset) { prefs.hijriOffset = it; show() }
        show()
        list.addView(hijri)

        section("الأدعية بين الصلوات")
        stepper("دعاء كل (دقيقة)، و0 للإيقاف", 0..60, false, prefs.duaEvery, 5) { prefs.duaEvery = it }

        section("أذكار بعد الصلاة")
        stepper("تظهر بعد الإقامة بـ (دقيقة)، و0 للإيقاف", 0..30, false, prefs.adhkarAfter) { prefs.adhkarAfter = it }

        section("آيات قرآنية بين العصر والمغرب")
        text("مقاطع مختارة من كل سورة، فُحص نصها وتلاوتها آليًا آية آية.", 14f, Color.WHITE)
        toggle("عرض الآيات", prefs.quranOn) { prefs.quranOn = it }
        val passages = Passages.get(this)
        val silent = Riwaya.entries
        choice("اختر الرواية والقارئ", silent.map { "رواية ${it.label} - دون صوت" } +
            Reciter.entries.map { "رواية ${it.riwaya.label} - ${it.label}" },
            prefs.reciter?.let { it.ordinal + silent.size } ?: prefs.riwaya.ordinal) {
            prefs.reciter = Reciter.entries.getOrNull(it - silent.size)
            if (it < silent.size) prefs.riwaya = silent[it]
        }
        choice("ابدأ من سورة", Quran.SURAHS.mapIndexed { i, n -> "${i + 1} - سورة $n" }, 
            passages.all[prefs.passage.coerceIn(passages.all.indices)].surah) {
            prefs.passage = passages.first(it)
        }
        stepper("المدة (دقيقة)، و0 حتى قرب المغرب", 0..180, false, prefs.quranMinutes, 10) { prefs.quranMinutes = it }
        list.addView(Button(this).apply {
            text = "تجربة التلاوة الآن (نحو دقيقتين)"
            textSize = 16f
            style(this)
            setOnClickListener {
                val now = System.currentTimeMillis()
                val phase = BoardState.at(now, prefs, TimesRepository(prefs)).phase
                if (phase == Phase.WAITING || phase == Phase.ADHKAR) {
                    QuranPlayer.trialUntil = now + QuranPlayer.TRIAL_MS
                    finish()
                } else Toast.makeText(context, "التجربة غير متاحة وقت الأذان والإقامة، أعدها بعد الصلاة", Toast.LENGTH_LONG).show()
            }
        }, LinearLayout.LayoutParams(MATCH_PARENT, dp(54)).apply { topMargin = dp(8) })

        section("الصوت عند الأذان")
        list.addView(RadioGroup(this).apply {
            listOf(Prefs.SOUND_ADHAN to "أذان كامل", Prefs.SOUND_TONE to "نغمة قصيرة", Prefs.SOUND_OFF to "بدون صوت")
                .forEach { (mode, label) ->
                    addView(RadioButton(context).apply {
                        id = 100 + mode
                        text = label
                        textSize = 17f
                        minimumHeight = dp(48)
                        background = focusable(Color.TRANSPARENT)
                    }, RadioGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                }
            check(100 + prefs.soundMode)
            setOnCheckedChangeListener { _, id -> prefs.soundMode = id - 100 }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        section("صوت المؤذن")
        val fajrNote = TextView(this).apply { textSize = 14f }
        fun note() { fajrNote.text = "أذان الفجر: ${prefs.voice.fajrLabel}" }
        choice("اختر المؤذن", AdhanVoice.entries.map { it.label }, prefs.voice.ordinal) {
            AdhanService.stop(this)
            prefs.voice = AdhanVoice.entries[it]
            note()
        }
        note()
        list.addView(fajrNote)

        section("تفعيل الأذان لكل صلاة")
        PRAYERS.forEach { p ->
            toggle(PRAYER_NAMES[p], prefs.adhanOn(p)) { prefs.setAdhanOn(p, it) }
        }

        stepper("قوة صوت الأذان %", 10..100, false, prefs.adhanVolume, 10) { prefs.adhanVolume = it }
        listOf(DHUHR to "تجربة الأذان / إيقافه", FAJR to "تجربة أذان الفجر / إيقافه").forEach { (prayer, label) ->
            list.addView(Button(this).apply {
                text = label
                textSize = 16f
                style(this)
                setOnClickListener { tryAdhan(this, prayer) }
            }, LinearLayout.LayoutParams(MATCH_PARENT, dp(54)).apply { topMargin = dp(8) })
        }

        if (BuildConfig.TV) toggle("فتح التطبيق تلقائيًا عند تشغيل التلفاز", prefs.autoStart) {
            prefs.autoStart = it
            if (it) askOverlay()
        }
        if (BuildConfig.TV) toggle("ظهور اللوحة تلقائيًا عند الأذان ثم العودة إلى ما كان معروضًا", prefs.popup) {
            prefs.popup = it
            if (it) askOverlay()
        }

        list.addView(Button(this).apply {
            style(this)
            text = "حفظ وعرض اللوحة"
            textSize = 18f
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(MATCH_PARENT, dp(60)).apply { topMargin = dp(20) })
    }

    override fun onStart() {
        super.onStart()
        AdhanPopup.visibleScreens++
    }

    override fun onStop() {
        AdhanPopup.visibleScreens--
        super.onStop()
    }

    override fun onPause() {
        prefs.mosqueName = name.text.toString()
        prefs.configured = true
        AdhanScheduler.schedule(this)
        super.onPause()
    }

    private fun showPicker() {
        mosques = Mosques.forWilaya(this, prefs.wilayaId)
        pick.visibility = if (mosques.isEmpty()) View.GONE else View.VISIBLE
        pick.text = "أو اختر من قائمة مساجد ولاية ${prefs.wilaya.name} (${mosques.size})"
    }

    private fun chooseMosque() {
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mosques.map { it.label }.toMutableList())
        val search = EditText(this).apply {
            hint = "ابحث باسم المسجد أو البلدية"
            inputType = InputType.TYPE_CLASS_TEXT
            textDirection = View.TEXT_DIRECTION_RTL
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(e: Editable) {
                    val q = Mosques.normalize(e.toString())
                    adapter.clear()
                    adapter.addAll(mosques.map { it.label }.filter { q in Mosques.normalize(it) })
                }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            })
        }
        val items = ListView(this).apply { this.adapter = adapter }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(16), dp(8), dp(16), 0)
            addView(search, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(items, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(TextView(context).apply { text = "© مساهمو OpenStreetMap و Overture Maps"; textSize = 12f })
        }
        val dialog = AlertDialog.Builder(this).setTitle("اختر المسجد").setView(box)
            .setNegativeButton("إلغاء", null).create()
        items.setOnItemClickListener { _, _, i, _ ->
            name.setText(adapter.getItem(i))
            dialog.dismiss()
        }
        dialog.show()
        items.requestFocus()
    }

    private fun tryAdhan(b: Button, prayer: Int) {
        if (AdhanService.playing) return AdhanService.stop(this)
        b.isEnabled = false
        val label = b.text
        b.text = "جارٍ التحضير…"
        thread {
            val ready = prefs.voice.ensure(applicationContext)
            runOnUiThread {
                b.isEnabled = true
                b.text = label
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (!ready) Toast.makeText(this, "تعذّر تنزيل الأذان. تأكد من الاتصال بالإنترنت", Toast.LENGTH_LONG).show()
                else AdhanService.start(this, prayer)
            }
        }
    }

    /** أندرويد 10+ يشترط إذن الظهور فوق التطبيقات لفتح التطبيق عند الإقلاع أو الأذان. */
    private fun askOverlay() {
        if (Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(this)) return
        val opened = runCatching {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }.isSuccess
        Toast.makeText(this, if (opened) "فعّل إذن الظهور فوق التطبيقات لـ«مواقيت المسجد»"
            else "فعّل «الظهور فوق التطبيقات» لهذا التطبيق من إعدادات التلفاز", Toast.LENGTH_LONG).show()
    }

    /** العنصر المحدد بجهاز التحكم يظهر بإطار ذهبي واضح. */
    private fun focusable(base: Int) = StateListDrawable().apply {
        fun shape(color: Int, border: Int) = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(color)
            setStroke(dp(2), border)
        }
        addState(intArrayOf(android.R.attr.state_pressed), shape(Color.argb(120, 228, 188, 98), GOLD_LIGHT))
        addState(intArrayOf(android.R.attr.state_focused), shape(Color.argb(90, 228, 188, 98), GOLD_LIGHT))
        addState(intArrayOf(), shape(base, Color.TRANSPARENT))
    }

    private fun style(b: Button) {
        b.background = focusable(EMERALD)
        b.setTextColor(GOLD_LIGHT)
        b.stateListAnimator = null
        b.setPadding(dp(8), 0, dp(8), 0)
    }

    private fun text(t: String, size: Float, color: Int) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
    }.also { list.addView(it) }

    private fun section(t: String) = text(t, 16f, GOLD).apply { setPadding(0, dp(18), 0, dp(4)) }

    /** قائمة اختيار؛ [save] لا تُستدعى إلا عند تغيير الاختيار. */
    private fun choice(title: String, items: List<String>, start: Int, save: (Int) -> Unit) {
        var current = start
        list.addView(Spinner(this, Spinner.MODE_DIALOG).apply {
            prompt = title
            contentDescription = title
            adapter = object : ArrayAdapter<String>(this@SettingsActivity, android.R.layout.simple_spinner_item, items) {
                override fun getView(i: Int, v: View?, p: android.view.ViewGroup) =
                    super.getView(i, v, p).also { (it as TextView).text = "${getItem(i)}   ▾" }
            }.apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            setSelection(start)
            minimumHeight = dp(52)
            background = focusable(Color.argb(60, 255, 255, 255))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, i: Int, id: Long) {
                    if (i != current) { current = i; save(i) }
                }
                override fun onNothingSelected(p: AdapterView<*>?) = Unit
            }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(8) })
    }

    private fun toggle(label: String, start: Boolean, save: (Boolean) -> Unit) = list.addView(Switch(this).apply {
        text = label
        textSize = 17f
        isChecked = start
        minimumHeight = dp(52)
        background = focusable(Color.TRANSPARENT)
        setOnCheckedChangeListener { _, v -> save(v) }
    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

    private fun stepper(label: String, range: IntRange, signed: Boolean, start: Int, step: Int = 1, save: (Int) -> Unit) {
        var v = start
        val value = TextView(this).apply { textSize = 20f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); textDirection = View.TEXT_DIRECTION_LTR }
        fun show() { value.text = if (signed && v > 0) "+$v" else "$v" }
        fun button(sym: String, desc: String, d: Int) = Button(this).apply {
            text = sym
            textSize = 20f
            style(this)
            contentDescription = "$desc $label"
            setOnClickListener { if (v + d in range) { v += d; show(); save(v) } }
        }
        show()
        list.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(context).apply { text = label; textSize = 17f; setTextColor(Color.WHITE) },
                LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(button("+", "زيادة", step), LinearLayout.LayoutParams(dp(60), dp(48)).apply { topMargin = dp(4); bottomMargin = dp(4) })
            addView(value, LinearLayout.LayoutParams(dp(56), WRAP_CONTENT))
            addView(button("−", "إنقاص", -step), LinearLayout.LayoutParams(dp(60), dp(48)))
        })
    }
}
