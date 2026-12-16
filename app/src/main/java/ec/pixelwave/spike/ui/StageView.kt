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
    private val suco = loadArt(R.drawable.suco_strip)
    private val cellWidth = suco.width / SucoPose.entries.size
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
        if (moving && isShown) postInvalidateDelayed(FRAME_MS)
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
        val cell = pose.ordinal * cellWidth
        source.set(cell, 0, cell + cellWidth, suco.height)
        target.set(x - cellWidth / 2, floor - hop - suco.height, x + cellWidth / 2, floor - hop)
        canvas.save()
        if (facingLeft && pose in TURNING_POSES) canvas.scale(-1f, 1f, x.toFloat(), 0f)
        canvas.drawBitmap(suco, source, target, paint)
        drawHeadphones(canvas, pose, target.left, target.top)
        canvas.restore()
    }

    /** Pixel-native neck-worn headphones, anchored to each existing animation cell. */
    private fun drawHeadphones(canvas: Canvas, pose: SucoPose, ox: Int, oy: Int) {
        val anchor = HEADPHONE_ANCHORS[pose.ordinal]
        val left = ox + anchor[0]
        val right = ox + anchor[1]
        val top = oy + anchor[2]
        fun rect(x: Int, y: Int, w: Int, h: Int, color: Int) {
            paint.color = color
            canvas.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), paint)
        }
        // Distinct U-shaped headband, with a dark inner edge and a copper lip.
        val innerLeft = left + 6
        val innerRight = right + 1
        rect(innerLeft, top + 3, 3, 4, HEADPHONE_OUTLINE)
        rect(innerLeft + 2, top + 6, (innerRight - innerLeft - 2).coerceAtLeast(1), 3, HEADPHONE_OUTLINE)
        rect(innerRight - 2, top + 3, 3, 4, HEADPHONE_OUTLINE)
        rect(innerLeft + 1, top + 4, 2, 3, HEADPHONE_COPPER)
        rect(innerLeft + 3, top + 7, (innerRight - innerLeft - 4).coerceAtLeast(1), 1, HEADPHONE_HIGHLIGHT)
        rect(innerRight - 2, top + 4, 2, 3, HEADPHONE_COPPER)
        fun cup(x: Int, near: Boolean) {
            val width = if (near) 8 else 7
            // Two stepped corners (not a square buckle) and a padded oval centre.
            rect(x + 2, top, width - 4, 8, HEADPHONE_OUTLINE)
            rect(x + 1, top + 1, width - 2, 6, HEADPHONE_OUTLINE)
            rect(x, top + 2, width, 4, HEADPHONE_OUTLINE)
            rect(x + 2, top + 1, width - 4, 6, HEADPHONE_COPPER)
            rect(x + 1, top + 2, width - 2, 4, HEADPHONE_COPPER)
            rect(x + 3, top + 2, width - 5, 4, HEADPHONE_PAD)
            rect(x + 2, top + 3, width - 3, 2, HEADPHONE_PAD)
            rect(x + 2, top + 2, 1, 2, HEADPHONE_HIGHLIGHT)
            rect(x + 2, top + 6, width - 4, 1, HEADPHONE_SHADOW)
        }
        cup(right, false)
        cup(left, true)
        paint.color = OPAQUE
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
        // Left cup, right cup and top in each 44 x 52 sprite cell. Mirrors with Suco.
        val HEADPHONE_ANCHORS = arrayOf(
            intArrayOf(17, 30, 31), // stand
            intArrayOf(18, 30, 31), // walk 1
            intArrayOf(18, 30, 31), // walk 2
            intArrayOf(13, 28, 35), // sit
            intArrayOf(18, 29, 30), // dance 1
            intArrayOf(17, 28, 31), // dance 2
            intArrayOf(20, 31, 32)  // hop
        )
        const val HEADPHONE_OUTLINE = 0xFF2C182C.toInt()
        const val HEADPHONE_COPPER = 0xFFCE8250.toInt()
        const val HEADPHONE_SHADOW = 0xFF8C483B.toInt()
        const val HEADPHONE_PAD = 0xFF493348.toInt()
        const val HEADPHONE_HIGHLIGHT = 0xFFFFD39A.toInt()
        val TURNING_POSES = setOf(SucoPose.WALK_1, SucoPose.WALK_2, SucoPose.STAND)
        val PANES = listOf(
            Rect(117, 3, 144, 46), Rect(148, 3, 175, 46),
            Rect(117, 50, 144, 125), Rect(148, 50, 175, 125),
            Rect(117, 129, 144, 160), Rect(148, 129, 175, 160)
        )
    }
}
