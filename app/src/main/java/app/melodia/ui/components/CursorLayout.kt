package app.melodia.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import kotlin.math.min

/**
 * Экранный курсор для пульта: стрелки двигают курсор (с ускорением при удержании),
 * OK — нажатие в точке курсора. Нужен для веб-страниц (вход в Яндекс), где не все
 * кнопки доступны обычной навигацией с пульта. Когда курсор у края — страница прокручивается.
 */
class CursorLayout(context: Context) : FrameLayout(context) {

    var cursorEnabled = true
        set(value) { field = value; invalidate() }

    private val density = resources.displayMetrics.density
    private var cx = -1f
    private var cy = -1f
    private var downTime = 0L

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF7A45"); style = Paint.Style.FILL
    }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2.5f * density
    }
    private val arrow = Path()

    init {
        setWillNotDraw(false)
        isFocusable = true
        isFocusableInTouchMode = true
    }

    private val target: View? get() = if (childCount > 0) getChildAt(0) else null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!cursorEnabled || width == 0) return super.dispatchKeyEvent(event)
        if (cx < 0) { cx = width / 2f; cy = height / 2f }

        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (event.action == KeyEvent.ACTION_DOWN) move(event.keyCode, event.repeatCount)
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> {
                when {
                    event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 -> touch(MotionEvent.ACTION_DOWN)
                    event.action == KeyEvent.ACTION_UP -> touch(MotionEvent.ACTION_UP)
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun move(keyCode: Int, repeat: Int) {
        val step = (10 + min(repeat, 15) * 4) * density
        val edge = 24 * density
        var dx = 0f
        var dy = 0f
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> dx = -step
            KeyEvent.KEYCODE_DPAD_RIGHT -> dx = step
            KeyEvent.KEYCODE_DPAD_UP -> dy = -step
            KeyEvent.KEYCODE_DPAD_DOWN -> dy = step
        }
        cx = (cx + dx).coerceIn(0f, width - 1f)
        val ny = cy + dy
        // У верхнего/нижнего края — прокручиваем страницу вместо курсора
        when {
            ny < edge && dy < 0 -> { target?.scrollBy(0, dy.toInt()); cy = edge }
            ny > height - edge && dy > 0 -> { target?.scrollBy(0, dy.toInt()); cy = height - edge }
            else -> cy = ny.coerceIn(0f, height - 1f)
        }
        // Колёсико мыши для прокручиваемых блоков внутри страницы
        if (cy == edge || cy == height - edge) scrollWheel(-dy / step)
        invalidate()
    }

    private fun touch(action: Int) {
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) downTime = now
        val ev = MotionEvent.obtain(downTime, now, action, cx, cy, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        target?.dispatchTouchEvent(ev)
        ev.recycle()
    }

    private fun scrollWheel(amount: Float) {
        val props = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0; toolType = MotionEvent.TOOL_TYPE_MOUSE
        })
        val coords = arrayOf(MotionEvent.PointerCoords().apply {
            x = cx; y = cy; setAxisValue(MotionEvent.AXIS_VSCROLL, amount)
        })
        val now = SystemClock.uptimeMillis()
        val ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_SCROLL, 1, props, coords,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0)
        target?.dispatchGenericMotionEvent(ev)
        ev.recycle()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (!cursorEnabled || cx < 0) return
        val s = density
        arrow.reset()
        arrow.moveTo(cx, cy)
        arrow.lineTo(cx, cy + 26 * s)
        arrow.lineTo(cx + 7 * s, cy + 19 * s)
        arrow.lineTo(cx + 12 * s, cy + 29 * s)
        arrow.lineTo(cx + 17 * s, cy + 27 * s)
        arrow.lineTo(cx + 12 * s, cy + 17 * s)
        arrow.lineTo(cx + 21 * s, cy + 17 * s)
        arrow.close()
        canvas.drawPath(arrow, fill)
        canvas.drawPath(arrow, outline)
    }
}
