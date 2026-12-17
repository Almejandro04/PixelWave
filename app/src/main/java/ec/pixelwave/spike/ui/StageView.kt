package ec.pixelwave.spike.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import ec.pixelwave.spike.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Suco's record shop. Background, rain and mascot share one pixel grid. */
class StageView(context: Context) : View(context) {
    var mood = StageMood.WAITING
        set(value) = update(field != value) { field = value }

    /** -1 (left) to 1 (right): how close the current tilt is to changing the track. */
    var lean = 0f
        set(value) = update(field != value) { field = value }

    var covered = false
        set(value) = update(field != value) { field = value }

    var showTiltCues = false
        set(value) = update(field != value) { field = value }

    var moving = true
        set(value) = update(field != value) { field = value }

    var ambient = true
        set(value) = update(field != value) { field = value }

    private val scene = loadArt(R.drawable.shop_scene)
    private val suco = loadArt(R.drawable.suco_sheet)
    private val frames = FRAME_SLOTS.map(::frameBounds)
    private val referenceHeight = frames[SucoPose.STAND.ordinal].height().coerceAtLeast(1)
    private val paint = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val source = Rect()
    private val target = Rect()

    private var sucoX = StageModel.CENTER_X
    private var facingLeft = false
    private var light = StageModel.light(mood, covered)
    private var reactionDirection = 0
    private var reactionStartedAt: Long? = null

    init {
        minimumHeight = (MIN_HEIGHT_DP * resources.displayMetrics.density).toInt()
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Suco acknowledges an accepted command: -1 previous, 0 play or pause, 1 next. */
    fun react(direction: Int) {
        if (!moving) return
        reactionDirection = direction
        reactionStartedAt = SystemClock.uptimeMillis()
        invalidate()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthSpec),
            resolveSize(suggestedMinimumHeight, heightSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val pixel = StageModel.pixelSize(width, height)
        val visibleHalf = StageModel.visibleHalf(width, pixel)
        canvas.save()
        canvas.clipRect(0, 0, width, height)
        // Anchored to the floor: short screens lose ceiling, never Suco.
        canvas.translate(
            ((width - StageModel.ART_WIDTH * pixel) / 2).toFloat(),
            (height - StageModel.ART_HEIGHT * pixel).toFloat()
        )
        canvas.scale(pixel.toFloat(), pixel.toFloat())
        target.set(0, 0, StageModel.ART_WIDTH, StageModel.ART_HEIGHT)
        canvas.drawBitmap(scene, null, target, paint)
        val animated = moving && ambient
        if (animated) drawRain(canvas, now)
        if (animated && mood == StageMood.PLAYING) drawVinylGlint(canvas, now)
        drawNight(canvas)
        if (showTiltCues) drawTiltCues(canvas, visibleHalf)
        drawSuco(canvas, now, visibleHalf)
        canvas.restore()
        if (moving && isShown) {
            val reacting = reactionStartedAt?.let { now - it < StageModel.WALK_OUT_MS + StageModel.HOP_MS } == true
            val settling = abs(light - StageModel.light(mood, covered)) > 0.004f ||
                abs(sucoX - StageModel.targetX(lean, reactionDirection, null, visibleHalf)) > 0.5f
            when {
                mood == StageMood.PLAYING || reacting || settling -> postInvalidateDelayed(FRAME_MS)
                mood == StageMood.PAUSED -> postInvalidateDelayed(if (ambient) 250L else 1_600L)
                ambient -> postInvalidateDelayed(250L)
            }
        }
    }

    private fun drawRain(canvas: Canvas, now: Long) {
        paint.color = 0x709AA4E8
        for (pane in PANES) {
            canvas.save()
            canvas.clipRect(pane)
            for (drop in 0 until 7) {
                val span = pane.height() + 8
                val y = pane.top - 6 + ((drop * 23 + now / (26 - drop % 3 * 5)) % span).toInt()
                val x = pane.left + 1 + (drop * 11 + pane.top) % (pane.width() - 1)
                canvas.drawRect(x.toFloat(), y.toFloat(), x + 1f, y + 4f + drop % 3, paint)
            }
            canvas.restore()
        }
    }

    private fun drawVinylGlint(canvas: Canvas, now: Long) {
        val angle = (now % VINYL_TURN_MS) * 2 * PI / VINYL_TURN_MS
        val x = (VINYL_X + cos(angle) * 13).roundToInt().toFloat()
        val y = (VINYL_Y + sin(angle) * 3).roundToInt().toFloat()
        paint.color = 0xB0F6EBDD.toInt()
        canvas.drawRect(x, y, x + 2f, y + 1f, paint)
    }

    private fun drawNight(canvas: Canvas) {
        val goal = StageModel.light(mood, covered)
        light = if (moving) light + (goal - light) * 0.2f else goal
        paint.color = (((1f - light) * 225).toInt().coerceIn(0, 225) shl 24) or 0x120E24
        canvas.drawRect(target, paint)
    }

    private fun drawTiltCues(canvas: Canvas, visibleHalf: Float) {
        drawArrow(canvas, visibleHalf, left = true, strength = -lean)
        drawArrow(canvas, visibleHalf, left = false, strength = lean)
    }

    private fun drawArrow(canvas: Canvas, visibleHalf: Float, left: Boolean, strength: Float) {
        val center = StageModel.CENTER_X.toInt()
        val edge = visibleHalf.toInt()
        val progress = strength.coerceIn(0f, 1f)
        paint.color = ((140 + progress * 115).toInt() shl 24) or if (progress > 0.1f) 0xF2B263 else 0xF6EBDD
        for (row in 0 until 9) {
            val inset = abs(row - 4)
            val x = if (left) center - edge + 8 + inset else center + edge - 11 - inset
            val y = CUE_Y + row
            canvas.drawRect(x.toFloat(), y.toFloat(), x + 3f, y + 1f, paint)
        }
    }

    private fun drawSuco(canvas: Canvas, now: Long, visibleHalf: Float) {
        val elapsed = reactionStartedAt?.let { now - it }
        val goal = StageModel.targetX(lean, reactionDirection, elapsed, visibleHalf)
        val distance = goal - sucoX
        if (abs(distance) > 1f) facingLeft = distance < 0f
        sucoX = if (moving) sucoX + distance * FOLLOW else goal
        val hop = StageModel.hopOffset(reactionDirection, elapsed)
        val pose = if (moving) StageModel.pose(mood, distance, lean, hop > 0, now)
        else StageModel.pose(mood, 0f, lean, hopping = false, clock = 0L)

        val x = sucoX.roundToInt()
        val floor = StageModel.FLOOR_Y
        paint.color = 0x60120E24
        canvas.drawRect(x - 13f, floor - 1f, x + 13f, floor + 2f, paint)
        paint.color = OPAQUE
        val frame = frames[pose.ordinal]
        source.set(frame)
        // The approved original atlas already contains the headphones in each pose.
        // Shared scale + foot anchor preserves their proportions while walking/turning.
        val frameWidth = (frame.width() * SUCO_HEIGHT.toFloat() / referenceHeight).roundToInt().coerceAtLeast(1)
        val frameHeight = (frame.height() * SUCO_HEIGHT.toFloat() / referenceHeight).roundToInt().coerceAtLeast(1)
        val breath = if (moving && mood == StageMood.PAUSED && pose == SucoPose.SIT)
            StageModel.breathOffset(now) else 0
        val left = x - frameWidth / 2
        target.set(left, floor - hop - frameHeight - breath, left + frameWidth, floor - hop)
        canvas.save()
        if (facingLeft && pose in TURNING_POSES) canvas.scale(-1f, 1f, x.toFloat(), 0f)
        canvas.drawBitmap(suco, source, target, paint)
        canvas.restore()
    }

    /** Alpha bounds of a cell in the original 4 x 2 atlas. Computed once, not per frame. */
    private fun frameBounds(slot: Int): Rect {
        val x0 = slot % 4 * suco.width / 4
        val x1 = (slot % 4 + 1) * suco.width / 4
        val y0 = slot / 4 * suco.height / 2
        val y1 = (slot / 4 + 1) * suco.height / 2
        val w = x1 - x0
        val h = y1 - y0
        val pixels = IntArray(w * h)
        suco.getPixels(pixels, 0, w, x0, y0, w, h)
        var left = w
        var top = h
        var right = 0
        var bottom = 0
        for (y in 0 until h) for (x in 0 until w) {
            if (pixels[y * w + x] ushr 24 >= 64) {
                left = minOf(left, x); top = minOf(top, y)
                right = maxOf(right, x + 1); bottom = maxOf(bottom, y + 1)
            }
        }
        return if (right > left && bottom > top) Rect(x0 + left, y0 + top, x0 + right, y0 + bottom)
        else Rect(x0, y0, x1, y1)
    }
    private fun loadArt(id: Int): Bitmap =
        BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inScaled = false })

    private inline fun update(changed: Boolean, assign: () -> Unit) {
        assign()
        if (changed) invalidate()
    }

    private companion object {
        const val MIN_HEIGHT_DP = 200
        const val FRAME_MS = 33L
        const val FOLLOW = 0.28f
        const val VINYL_TURN_MS = 1_800L
        const val VINYL_X = 42
        const val VINYL_Y = 149
        const val CUE_Y = 188
        const val OPAQUE = 0xFF000000.toInt()
        const val SUCO_HEIGHT = 50
        // Original atlas: stand, two walking poses, press, sit, two dance poses, hop.
        val FRAME_SLOTS = intArrayOf(0, 1, 2, 4, 5, 6, 7)
        val TURNING_POSES = setOf(SucoPose.WALK_1, SucoPose.WALK_2, SucoPose.STAND)
        val PANES = listOf(
            Rect(117, 3, 144, 46), Rect(148, 3, 175, 46),
            Rect(117, 50, 144, 125), Rect(148, 50, 175, 125),
            Rect(117, 129, 144, 160), Rect(148, 129, 175, 160)
        )
    }
}
