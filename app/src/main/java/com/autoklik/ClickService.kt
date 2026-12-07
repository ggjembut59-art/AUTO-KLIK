package com.autoklik

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import java.util.Random
import kotlin.math.hypot

class ClickService : AccessibilityService() {
    private val ui = Handler(Looper.getMainLooper())
    private val rnd = Random()
    private lateinit var wm: WindowManager
    private lateinit var prefs: SharedPreferences
    private var trigger: TextView? = null
    private var marker: View? = null
    private var trigLp: WindowManager.LayoutParams? = null
    private var markLp: WindowManager.LayoutParams? = null
    private var running = false
    private var done = 0

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        ui.post { onPref(key) }
    }

    private val loop = object : Runnable {
        override fun run() {
            if (!running) return
            tapOnce()
            done++
            val mode = prefs.getInt("mode", 1)
            if (mode == 0 && done >= prefs.getInt("count", 10)) {
                stopLoop()
                return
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
        stopLoop()
        hideUi()
        try { prefs.unregisterOnSharedPreferenceChangeListener(listener) } catch (e: Throwable) {}
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun baseFlags(): Int =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

    private fun markFlags(): Int {
        val blocked = prefs.getBoolean("locked", false) || running
        return if (blocked) baseFlags() or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else baseFlags()
    }

    private fun onPref(key: String?) {
        when (key) {
            "show" -> if (prefs.getBoolean("show", false)) showUi() else hideUi()
            "locked" -> applyLock()
            "size" -> resizeTrigger()
        }
    }

    private fun showUi() {
        if (trigger != null) return
        val ring = dp(44)
        val size = dp(prefs.getInt("size", 56))
        val dm = resources.displayMetrics

        val m = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#33D4AF37"))
                setStroke(dp(2), Color.parseColor("#D4AF37"))
            }
        }
        val ml = WindowManager.LayoutParams(
            ring, ring,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            markFlags(), PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dm.widthPixels / 2 - ring / 2
            y = dm.heightPixels / 2 - ring / 2
        }

        var mx = 0f
        var my = 0f
        var mox = 0
        var moy = 0
        m.setOnTouchListener { _, e ->
            val l = markLp ?: return@setOnTouchListener false
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { mx = e.rawX; my = e.rawY; mox = l.x; moy = l.y }
                MotionEvent.ACTION_MOVE -> {
                    l.x = mox + (e.rawX - mx).toInt()
                    l.y = moy + (e.rawY - my).toInt()
                    wm.updateViewLayout(m, l)
                }
            }
            true
        }

        val t = TextView(this).apply {
            text = "▶"
            gravity = Gravity.CENTER
            textSize = 20f
            setTextColor(Color.parseColor("#14161C"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#D4AF37"))
            }
        }
        val tl = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            baseFlags(), PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(200)
        }

        val slop = dp(8)
        var tx = 0f
        var ty = 0f
        var tox = 0
        var toy = 0
        var moved = false
        t.setOnTouchListener { _, e ->
            val l = trigLp ?: return@setOnTouchListener false
            val mode = prefs.getInt("mode", 1)
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    tx = e.rawX; ty = e.rawY; tox = l.x; toy = l.y
                    moved = false
                    if (mode == 1) startLoop()
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - tx
                    val dy = e.rawY - ty
                    if (!moved && hypot(dx, dy) > slop) {
                        moved = true
                        if (mode == 1) stopLoop()
                    }
                    if (moved) {
                        l.x = tox + dx.toInt()
                        l.y = toy + dy.toInt()
                        wm.updateViewLayout(t, l)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        if (mode == 1) stopLoop()
                        else if (running) stopLoop() else startLoop()
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (mode == 1) stopLoop()
                }
            }
            true
        }

        wm.addView(m, ml)
        wm.addView(t, tl)
        marker = m
        markLp = ml
        trigger = t
        trigLp = tl
    }

    private fun hideUi() {
        stopLoop()
        marker?.let { try { wm.removeView(it) } catch (e: Throwable) {} }
        trigger?.let { try { wm.removeView(it) } catch (e: Throwable) {} }
        marker = null
        markLp = null
        trigger = null
        trigLp = null
    }

    private fun applyLock() {
        val m = marker ?: return
        val l = markLp ?: return
        l.flags = markFlags()
        wm.updateViewLayout(m, l)
    }

    private fun resizeTrigger() {
        val t = trigger ?: return
        val l = trigLp ?: return
        val s = dp(prefs.getInt("size", 56))
        l.width = s
        l.height = s
        wm.updateViewLayout(t, l)
    }

    private fun startLoop() {
        if (running) return
        running = true
        done = 0
        trigger?.text = "■"
        applyLock()
        ui.post(loop)
    }

    private fun stopLoop() {
        running = false
        ui.removeCallbacks(loop)
        trigger?.text = "▶"
        applyLock()
    }

    private fun tapOnce() {
        val m = marker ?: return
        val pos = IntArray(2)
        m.getLocationOnScreen(pos)
        var x = pos[0] + m.width / 2f
        var y = pos[1] + m.height / 2f
        if (prefs.getBoolean("random", false)) {
            x += rnd.nextInt(17) - 8
            y += rnd.nextInt(17) - 8
        }
        val dur = maxOf(1, prefs.getInt("dur", 50)).toLong()
        val p = Path().apply { moveTo(x, y) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, dur))
            .build()
        dispatchGesture(g, null, null)
    }
}
