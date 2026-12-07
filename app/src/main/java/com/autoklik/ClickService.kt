package com.autoklik

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Random

class ClickService : AccessibilityService() {
    private class Pt(val v: TextView, val lp: WindowManager.LayoutParams)

    private val ui = Handler(Looper.getMainLooper())
    private val rnd = Random()
    private lateinit var wm: WindowManager
    private lateinit var prefs: SharedPreferences
    private var bar: LinearLayout? = null
    private var barLp: WindowManager.LayoutParams? = null
    private var playBtn: TextView? = null
    private val pts = mutableListOf<Pt>()
    private var running = false
    private var idx = 0
    private var rounds = 0

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        ui.post { onPref(key) }
    }

    private val loop = object : Runnable {
        override fun run() {
            if (!running || pts.isEmpty()) {
                stopLoop()
                return
            }
            if (idx >= pts.size) idx = 0
            tap(pts[idx])
            idx++
            if (idx >= pts.size) {
                idx = 0
                rounds++
                if (prefs.getInt("mode", 1) == 0 && rounds >= prefs.getInt("count", 10)) {
                    stopLoop()
                    return
                }
            }
            val dur = prefs.getInt("dur", 50)
            val gap = maxOf(prefs.getInt("interval", 200), dur + 20)
            ui.postDelayed(this, gap.toLong())
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = getSharedPreferences("cfg", Context.MODE_PRIVATE)
        prefs.registerOnSharedPreferenceChangeListener(listener)
        if (prefs.getBoolean("show", false)) showUi()
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}

    override fun onInterrupt() {
        stopLoop()
    }

    override fun onDestroy() {
        hideUi()
        try { prefs.unregisterOnSharedPreferenceChangeListener(listener) } catch (e: Throwable) {}
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun baseFlags(): Int =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

    private fun pointFlags(): Int {
        val blocked = prefs.getBoolean("locked", false) || running
        return if (blocked) baseFlags() or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else baseFlags()
    }

    private fun onPref(key: String?) {
        when (key) {
            "show" -> if (prefs.getBoolean("show", false)) showUi() else hideUi()
            "locked" -> applyLock()
            "size" -> if (bar != null) {
                hideUi()
                showUi()
            }
        }
    }

    private fun save() {
        val s = pts.joinToString(";") { "${it.lp.x},${it.lp.y}" }
        prefs.edit().putString("pts", s).apply()
    }

    private fun addPoint(x: Int, y: Int) {
        val d = dp(44)
        val n = pts.size + 1
        val v = TextView(this).apply {
            text = n.toString()
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#66D4AF37"))
                setStroke(dp(2), Color.parseColor("#D4AF37"))
            }
        }
        val lp = WindowManager.LayoutParams(
            d, d,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            pointFlags(), PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }
        var sx = 0f
        var sy = 0f
        var ox = 0
        var oy = 0
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = ox + (e.rawX - sx).toInt()
                    lp.y = oy + (e.rawY - sy).toInt()
                    try { wm.updateViewLayout(v, lp) } catch (t: Throwable) {}
                }
                MotionEvent.ACTION_UP -> save()
            }
            true
        }
        wm.addView(v, lp)
        pts.add(Pt(v, lp))
        save()
    }

    private fun removeLast() {
        if (running || pts.isEmpty()) return
        val p = pts.removeAt(pts.size - 1)
        try { wm.removeView(p.v) } catch (e: Throwable) {}
        save()
    }

    private fun item(t: String, color: Int): TextView = TextView(this).apply {
        text = t
        gravity = Gravity.CENTER
        textSize = 20f
        setTextColor(color)
    }

    private fun showUi() {
        if (bar != null) return
        val dm = resources.displayMetrics
        val gold = Color.parseColor("#D4AF37")
        val white = Color.WHITE
        val btn = dp(prefs.getInt("size", 56)).coerceIn(dp(40), dp(64))

        val b = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE171A21"))
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), Color.parseColor("#262A33"))
            }
        }
        val bl = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            baseFlags(), PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(160)
        }

        val handle = item("☰", gold)
        var hx = 0f
        var hy = 0f
        var hox = 0
        var hoy = 0
        handle.setOnTouchListener { _, e ->
            val l = barLp ?: return@setOnTouchListener false
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { hx = e.rawX; hy = e.rawY; hox = l.x; hoy = l.y }
                MotionEvent.ACTION_MOVE -> {
                    l.x = hox + (e.rawX - hx).toInt()
                    l.y = hoy + (e.rawY - hy).toInt()
                    try { wm.updateViewLayout(b, l) } catch (t: Throwable) {}
                }
            }
            true
        }

        val play = item("▶", Color.parseColor("#14161C")).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(gold)
            }
        }
        var moved = false
        var px = 0f
        var py = 0f
        val slop = dp(10)
        play.setOnTouchListener { _, e ->
            val mode = prefs.getInt("mode", 1)
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    px = e.rawX; py = e.rawY; moved = false
                    if (mode == 1) startLoop()
                }
                MotionEvent.ACTION_MOVE -> {
                    if (Math.hypot((e.rawX - px).toDouble(), (e.rawY - py).toDouble()) > slop) moved = true
                }
                MotionEvent.ACTION_UP -> {
                    if (mode == 1) stopLoop()
                    else if (running) stopLoop() else startLoop()
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (mode == 1) stopLoop()
                }
            }
            true
        }

        val add = item("+", white).apply {
            setOnClickListener {
                if (!running) {
                    val o = pts.size * dp(14)
                    addPoint(dm.widthPixels / 2 - dp(22) + o, dm.heightPixels / 2 - dp(22) + o)
                }
            }
        }
        val del = item("−", white).apply { setOnClickListener { removeLast() } }
        val set = item("⚙", white).apply {
            setOnClickListener {
                try {
                    startActivity(Intent(this@ClickService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Throwable) {}
            }
        }
        val close = item("✕", Color.parseColor("#9AA0AB")).apply {
            setOnClickListener { prefs.edit().putBoolean("show", false).apply() }
        }

        val small = dp(40)
        b.addView(handle, LinearLayout.LayoutParams(small, small))
        b.addView(play, LinearLayout.LayoutParams(btn, btn).apply { leftMargin = dp(4); rightMargin = dp(4) })
        b.addView(add, LinearLayout.LayoutParams(small, small))
        b.addView(del, LinearLayout.LayoutParams(small, small))
        b.addView(set, LinearLayout.LayoutParams(small, small))
        b.addView(close, LinearLayout.LayoutParams(small, small))

        wm.addView(b, bl)
        bar = b
        barLp = bl
        playBtn = play

        val saved = prefs.getString("pts", "") ?: ""
        val list = saved.split(";").filter { it.contains(",") }
        if (list.isEmpty()) {
            addPoint(dm.widthPixels / 2 - dp(22), dm.heightPixels / 2 - dp(22))
        } else {
            list.forEach {
                val a = it.split(",")
                val x = a[0].toIntOrNull() ?: 0
                val y = a[1].toIntOrNull() ?: 0
                addPoint(x, y)
            }
        }
    }

    private fun hideUi() {
        stopLoop()
        pts.forEach { try { wm.removeView(it.v) } catch (e: Throwable) {} }
        pts.clear()
        bar?.let { try { wm.removeView(it) } catch (e: Throwable) {} }
        bar = null
        barLp = null
        playBtn = null
    }

    private fun applyLock() {
        pts.forEach {
            it.lp.flags = pointFlags()
            try { wm.updateViewLayout(it.v, it.lp) } catch (e: Throwable) {}
        }
    }

    private fun startLoop() {
        if (running || pts.isEmpty()) return
        running = true
        idx = 0
        rounds = 0
        playBtn?.text = "■"
        applyLock()
        ui.post(loop)
    }

    private fun stopLoop() {
        running = false
        ui.removeCallbacks(loop)
        playBtn?.text = "▶"
        applyLock()
    }

    private fun tap(p: Pt) {
        val pos = IntArray(2)
        p.v.getLocationOnScreen(pos)
        var x = pos[0] + p.v.width / 2f
        var y = pos[1] + p.v.height / 2f
        if (prefs.getBoolean("random", false)) {
            x += rnd.nextInt(17) - 8
            y += rnd.nextInt(17) - 8
        }
        val dur = maxOf(1, prefs.getInt("dur", 50)).toLong()
        val path = Path().apply { moveTo(x, y) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, dur))
            .build()
        dispatchGesture(g, null, null)
    }
}
