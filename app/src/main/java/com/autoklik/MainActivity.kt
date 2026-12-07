package com.autoklik

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private val bg = Color.parseColor("#0E0F13")
    private val cardColor = Color.parseColor("#171A21")
    private val line = Color.parseColor("#262A33")
    private val gold = Color.parseColor("#D4AF37")
    private val soft = Color.parseColor("#9AA0AB")

    private lateinit var prefs: SharedPreferences
    private lateinit var status: TextView

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(fill: Int, r: Int, stroke: Int = 0) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(r).toFloat()
        if (stroke != 0) setStroke(dp(1), stroke)
    }

    private fun label(t: String, sp: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t
        setTextColor(color)
        textSize = sp.toFloat()
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun card(root: LinearLayout, title: String): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
            background = shape(cardColor, 20, line)
        }
        c.addView(label(title, 12, gold, true).apply { letterSpacing = 0.15f })
        root.addView(c, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        return c
    }

    private fun button(parent: LinearLayout, t: String, filled: Boolean, f: () -> Unit): Button {
        val b = Button(this).apply {
            text = t
            isAllCaps = false
            textSize = 15f
            setTextColor(if (filled) Color.parseColor("#14161C") else gold)
            background = if (filled) shape(gold, 14) else shape(Color.TRANSPARENT, 14, gold)
            stateListAnimator = null
            setOnClickListener { f() }
        }
        parent.addView(b, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(10) })
        return b
    }

    private fun enabled(): Boolean {
        val s = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return s.contains(packageName)
    }

    private fun refresh() {
        status.text = if (enabled()) "Layanan aktif" else "Layanan belum aktif. Ketuk tombol di bawah, lalu nyalakan Auto Klik."
        status.setTextColor(if (enabled()) Color.parseColor("#7BD88F") else Color.WHITE)
    }

    private fun seek(parent: LinearLayout, name: String, min: Int, max: Int, key: String, def: Int, unit: String) {
        val cur = prefs.getInt(key, def).coerceIn(min, max)
        val head = LinearLayout(this).apply { setPadding(0, dp(14), 0, 0) }
        head.addView(label(name, 14, soft), LinearLayout.LayoutParams(0, -2, 1f))
        val value = label("$cur $unit", 14, gold, true)
        head.addView(value)
        parent.addView(head)
        parent.addView(SeekBar(this).apply {
            this.max = max - min
            progress = cur - min
            progressTintList = ColorStateList.valueOf(gold)
            thumbTintList = ColorStateList.valueOf(gold)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                    val v = min + p
                    value.text = "$v $unit"
                    if (u) prefs.edit().putInt(key, v).apply()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
    }

    private fun toggle(parent: LinearLayout, text: String, key: String, def: Boolean) {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14), 0, 0)
        }
        row.addView(label(text, 14, Color.WHITE), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(Switch(this).apply {
            isChecked = prefs.getBoolean(key, def)
            setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean(key, v).apply() }
        })
        parent.addView(row)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        prefs = getSharedPreferences("cfg", Context.MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(28))
        }
        root.addView(label("AUTO KLIK", 22, gold, true).apply { letterSpacing = 0.2f })
        root.addView(label("Pengetuk otomatis", 13, soft))

        val c1 = card(root, "STATUS")
        status = label("", 13, Color.WHITE)
        c1.addView(status, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        button(c1, "Buka pengaturan aksesibilitas", false) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        toggle(c1, "Tampilkan tombol di layar", "show", false)
        toggle(c1, "Kunci posisi titik ketuk", "locked", false)

        val c2 = card(root, "MODE KETUK")
        val group = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        val names = listOf("Jumlah tetap", "Ulangi selama ditahan", "Tekan untuk mulai/berhenti")
        val current = prefs.getInt("mode", 1)
        names.forEachIndexed { i, n ->
            val rb = RadioButton(this).apply {
                id = View.generateViewId()
                text = n
                setTextColor(Color.WHITE)
                buttonTintList = ColorStateList.valueOf(gold)
                isChecked = (i == current)
                setOnClickListener { prefs.edit().putInt("mode", i).apply() }
            }
            group.addView(rb, RadioGroup.LayoutParams(-1, dp(44)))
        }
        c2.addView(group, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        c2.addView(label("Jumlah ketukan (untuk mode jumlah tetap)", 13, soft).apply { setPadding(0, dp(10), 0, 0) })
        c2.addView(EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(prefs.getInt("count", 10).toString())
            setTextColor(Color.WHITE)
            background = shape(bg, 12, line)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    val v = s.toString().toIntOrNull() ?: return
                    if (v > 0) prefs.edit().putInt("count", v).apply()
                }
            })
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        val c3 = card(root, "WAKTU")
        seek(c3, "Interval", 20, 2000, "interval", 200, "ms")
        seek(c3, "Durasi klik", 10, 500, "dur", 50, "ms")
        toggle(c3, "Ketuk posisi acak", "random", false)

        val c4 = card(root, "TAMPILAN TOMBOL")
        seek(c4, "Ukuran tombol", 40, 100, "size", 56, "dp")

        root.addView(label("Lingkaran emas adalah titik ketuk. Geser ke posisi yang diinginkan lalu kunci. Tombol bulat di layar adalah pemicunya.", 12, soft).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
        })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(bg)
            addView(root)
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }
}
