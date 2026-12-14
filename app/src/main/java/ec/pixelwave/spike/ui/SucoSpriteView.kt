package ec.pixelwave.spike.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import kotlin.math.min

/** Eight transparent drawings, anchored by the feet and scaled without distorting aspect. */
class SucoSpriteView(
    context: Context,
    private val atlas: Bitmap,
    private val baseX: Float,
    private val baseY: Float,
    private val spriteSize: Float,
    private val stageCoordinates: Boolean,
    private val connecting: Boolean = false,
    private val onPressChanged: ((Float?) -> Unit)? = null
) : View(context) {
    private val bounds = Array(8) { slot -> frameBounds(slot) }
    private val referenceHeight = bounds[0].height().coerceAtLeast(1).toFloat()
    private val destination = RectF()
    private val shadow = RectF()
    private val paint = Paint().apply { isFilterBitmap = false; isDither = false; isAntiAlias = false }
    private val shadowPaint = Paint().apply { color = 0x54271926 }
    private var reducedMotion = false
    private var durationScale = 1f
    private var animationActive = true
    private var observedPlaying = false
    private var commandStartedAt = NO_COMMAND
    private var commandStartX = baseX
    private var commandTargetX = baseX
    private var commandFacing = 1f
    private var commandButtonX = baseX
    private var highlightedButton: Float? = null
    private var screenStartedAt = SystemClock.uptimeMillis()
    private val ticker = object : Runnable {
        override fun run() {
            updatePressFeedback()
            invalidate()
            scheduleNextFrame()
        }
    }

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    private fun frameBounds(slot: Int): Rect {
        val x0 = (slot % 4) * atlas.width / 4
        val x1 = (slot % 4 + 1) * atlas.width / 4
        val y0 = (slot / 4) * atlas.height / 2
        val y1 = (slot / 4 + 1) * atlas.height / 2
        val w = x1 - x0
        val h = y1 - y0
        val pixels = IntArray(w * h)
        atlas.getPixels(pixels, 0, w, x0, y0, w, h)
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
        if (right <= left || bottom <= top) return Rect(x0, y0, x1, y1)
        return Rect(x0 + left, y0 + top, x0 + right, y0 + bottom)
    }

    fun setMotionPreferences(reduce: Boolean, systemDurationScale: Float) {
        reducedMotion = reduce
        durationScale = systemDurationScale.coerceAtLeast(0f)
        if (reduce || durationScale == 0f) {
            commandStartedAt = NO_COMMAND
            updatePressFeedback()
            removeCallbacks(ticker)
        } else scheduleNextFrame()
        invalidate()
    }

    fun setAnimationActive(active: Boolean) {
        if (animationActive == active) {
            if (active) scheduleNextFrame()
            return
        }
        animationActive = active
        if (!active) {
            commandStartedAt = NO_COMMAND
            updatePressFeedback()
            removeCallbacks(ticker)
        } else {
            screenStartedAt = SystemClock.uptimeMillis()
            scheduleNextFrame()
        }
        invalidate()
    }

    fun setObservedPlayback(playing: Boolean) {
        if (observedPlaying == playing) return
        observedPlaying = playing
        invalidate()
        scheduleNextFrame()
    }

    private fun commandElapsed(now: Long): Float =
        if (commandStartedAt == NO_COMMAND || durationScale <= 0f) -1f
        else (now - commandStartedAt) / durationScale

    private fun commandPosition(elapsed: Float): Float {
        val walk = MascotAnimationTimeline.WALK_DURATION_MS.toFloat()
        val pressEnd = walk + MascotAnimationTimeline.PRESS_DURATION_MS
        val end = pressEnd + MascotAnimationTimeline.RETURN_DURATION_MS
        return when {
            elapsed < 0f || elapsed >= end -> baseX
            elapsed < walk -> commandStartX + (commandTargetX - commandStartX) * (elapsed / walk)
            elapsed < pressEnd -> commandTargetX
            else -> commandTargetX + (baseX - commandTargetX) * ((elapsed - pressEnd) / (end - pressEnd))
        }
    }

    fun commandAccepted(targetX: Float) {
        if (!stageCoordinates || !animationActive || reducedMotion || durationScale == 0f) return
        val now = SystemClock.uptimeMillis()
        commandStartX = commandPosition(commandElapsed(now))
        commandFacing = if (targetX < commandStartX - 3f) -1f else 1f
        // Anchor the pressing sprite by the actual paw tip (94.5% across its alpha bounds).
        commandButtonX = targetX
        val pressWidth = bounds[MascotPose.PRESS.ordinal].width() * spriteSize / referenceHeight
        commandTargetX = targetX - commandFacing * pressWidth * 0.445f
        commandStartedAt = now
        updatePressFeedback()
        invalidate()
        scheduleNextFrame()
    }

    private fun updatePressFeedback() {
        val elapsed = commandElapsed(SystemClock.uptimeMillis())
        val walk = MascotAnimationTimeline.WALK_DURATION_MS
        val active = !reducedMotion && animationActive && elapsed >= walk &&
            elapsed < walk + MascotAnimationTimeline.PRESS_DURATION_MS
        val next = if (active) commandButtonX else null
        if (highlightedButton != next) {
            highlightedButton = next
            onPressChanged?.invoke(next)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animationActive = true
        screenStartedAt = SystemClock.uptimeMillis()
        scheduleNextFrame()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(ticker)
        commandStartedAt = NO_COMMAND
        animationActive = false
        updatePressFeedback()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        val elapsed = ((now - screenStartedAt).coerceAtLeast(0L) / durationScale.coerceAtLeast(0.01f)).toLong()
        val ce = commandElapsed(now)
        val walk = MascotAnimationTimeline.WALK_DURATION_MS
        val pressEnd = walk + MascotAnimationTimeline.PRESS_DURATION_MS
        val end = pressEnd + MascotAnimationTimeline.RETURN_DURATION_MS
        val activeCommand = ce >= 0f && ce < end
        val frozen = reducedMotion || durationScale == 0f || !animationActive
        val pose = when {
            frozen -> if (stageCoordinates && observedPlaying) MascotPose.DANCE_1
                else MascotPose.SIT
            activeCommand -> MascotAnimationTimeline.commandPose(ce.toLong(), observedPlaying)
            stageCoordinates -> MascotAnimationTimeline.restingPose(elapsed, observedPlaying)
            else -> MascotAnimationTimeline.waitingPose(elapsed, connecting)
        }
        val geometry = StageGeometry(width.toFloat(), height.toFloat())
        val scale = if (stageCoordinates) geometry.scale else min(width / 320f, height / 216f)
        val frame = bounds[pose.ordinal]
        val spriteScale = spriteSize * scale / referenceHeight
        val w = frame.width() * spriteScale
        val breathing = if (pose == MascotPose.SIT && !frozen)
            MascotAnimationTimeline.seatedBreathingScale(elapsed) else 1f
        val h = frame.height() * spriteScale * breathing
        val walking = pose == MascotPose.WALK_1 || pose == MascotPose.WALK_2
        val x = if (stageCoordinates) geometry.x(if (activeCommand && !frozen) commandPosition(ce) else baseX)
            else width / 2f
        val ground = if (stageCoordinates) geometry.y(baseY) else height * 0.91f
        val bottom = if (frozen) ground else when (pose) {
            MascotPose.PRESS -> geometry.y(StageGeometry.PRESS_Y) + h * 0.04f
            MascotPose.HOP -> ground - 8f * scale
            MascotPose.WALK_2 -> ground - 2f * scale
            else -> ground
        }
        if (stageCoordinates) {
            shadow.set(x - w * 0.30f, ground - 2f * scale, x + w * 0.30f, ground + 4f * scale)
            canvas.drawOval(shadow, shadowPaint)
        }
        val facing = when {
            !activeCommand -> 1f
            ce < walk -> if (commandTargetX < commandStartX) -1f else 1f
            ce < pressEnd -> commandFacing
            else -> if (baseX < commandTargetX) -1f else 1f
        }
        destination.set(x - w / 2f, bottom - h, x + w / 2f, bottom)
        canvas.save()
        if (facing < 0f && (walking || pose == MascotPose.PRESS)) canvas.scale(-1f, 1f, x, bottom)
        canvas.drawBitmap(atlas, frame, destination, paint)
        canvas.restore()
    }

    private fun scheduleNextFrame() {
        removeCallbacks(ticker)
        if (!isAttachedToWindow || !animationActive || reducedMotion || durationScale == 0f) return
        val total = MascotAnimationTimeline.WALK_DURATION_MS + MascotAnimationTimeline.PRESS_DURATION_MS +
            MascotAnimationTimeline.RETURN_DURATION_MS
        val inCommand = commandStartedAt != NO_COMMAND && commandElapsed(SystemClock.uptimeMillis()) < total
        if (!inCommand && commandStartedAt != NO_COMMAND) {
            commandStartedAt = NO_COMMAND
            updatePressFeedback()
        }
        postDelayed(ticker, if (inCommand) 24L else if (observedPlaying) 90L else 48L)
    }

    companion object { private const val NO_COMMAND = -1L }
}
