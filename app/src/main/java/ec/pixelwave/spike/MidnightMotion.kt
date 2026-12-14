package ec.pixelwave.spike

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/** Small local effects over the approved art, never over the controls. */
internal class MidnightRain(context: Context) : View(context) {
    private val paint = Paint().apply { isAntiAlias = false }
    var phase: Float = 0f
        set(value) { field = value; invalidate() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.save()
        canvas.scale(width / 110f, height / 297f)
        val columns = arrayOf(1f to 51f, 59f to 109f)
        val rows = arrayOf(0f to 81f, 90f to 229f, 238f to 297f)
        for ((left, right) in columns) for ((top, bottom) in rows) {
            canvas.save()
            canvas.clipRect(left, top, right, bottom)
            for (i in 0 until 8) {
                val x = left + 2f + ((i * 17 + (top.toInt() * 3)) % 45)
                val span = bottom - top + 14f
                val y = top - 7f + ((i * 31f + phase * span * (1 + i % 2)) % span)
                paint.color = Color.argb(42 + i % 3 * 12, 174, 184, 255)
                canvas.drawRect(x, y, x + 0.85f, y + 4f + i % 4 * 2f, paint)
            }
            canvas.restore()
        }
        canvas.restore()
    }
}
internal class MidnightLamp(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        if (w > 0 && h > 0) {
            paint.shader = RadialGradient(w/2f, h*.43f, maxOf(w,h)*.49f,
                intArrayOf(Color.argb(115,255,205,118), Color.argb(35,255,155,65), Color.TRANSPARENT),
                floatArrayOf(0f,.52f,1f), Shader.TileMode.CLAMP)
        }
    }
    override fun onDraw(canvas: Canvas) { canvas.drawRect(0f,0f,width.toFloat(),height.toFloat(),paint) }
}
internal class MidnightVinyl(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var phase: Float = 0f
        set(value) { field = value; invalidate() }
    override fun onDraw(canvas: Canvas) {
        val angle = phase * (Math.PI * 2).toFloat()
        val cx = width * .49f
        val cy = height * .48f
        val x = cx + cos(angle) * width * .36f
        val y = cy + sin(angle) * height * .25f
        paint.color = Color.argb(100, 248, 211, 154)
        canvas.drawOval(RectF(x-width*.034f,y-height*.028f,x+width*.034f,y+height*.028f),paint)
    }
}
