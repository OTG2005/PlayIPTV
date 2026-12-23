package com.calmtv.app.player

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.hypot

enum class Gesture { BRIGHTNESS, VOLUME, SEEK }

/**
 * Wraps the PlayerView and turns drags into gestures: up/down on the left half is
 * brightness, on the right half volume, and left/right seeks. A touch that never moves
 * past the touch slop is a tap, which shows or hides the controls. The controls float
 * above this view and keep their own touches.
 */
class GestureLayout(context: Context) : FrameLayout(context) {

    interface Listener {
        /** Return false to ignore this gesture (for example seeking a live channel). */
        fun onGestureStart(gesture: Gesture): Boolean
        /** [dx] and [dy] are the distance moved since the finger went down, in pixels. */
        fun onGestureMove(gesture: Gesture, dx: Float, dy: Float, width: Int, height: Int)
        fun onGestureEnd(gesture: Gesture, cancelled: Boolean)
        fun onTap()
    }

    var listener: Listener? = null
    var gesturesEnabled = true

    private val slop = ViewConfiguration.get(context).scaledTouchSlop * 1.5f
    private val edgePx = 24 * resources.displayMetrics.density
    private var downX = 0f
    private var downY = 0f
    private var tracking = false
    private var moved = false
    private var active: Gesture? = null

    private fun canStart(ev: MotionEvent): Boolean =
        gesturesEnabled && listener != null &&
            ev.y > height * 0.08f && ev.y < height - edgePx &&
            ev.x > edgePx && ev.x < width - edgePx

    /** Decides which gesture a drag is once it passes the slop. Returns true if one started. */
    private fun tryStart(ev: MotionEvent): Boolean {
        val dx = ev.x - downX
        val dy = ev.y - downY
        if (hypot(dx, dy) < slop) return false
        val g = when {
            abs(dx) > abs(dy) -> Gesture.SEEK
            downX < width / 2f -> Gesture.BRIGHTNESS
            else -> Gesture.VOLUME
        }
        tracking = false
        if (listener?.onGestureStart(g) != true) return false
        active = g
        parent?.requestDisallowInterceptTouchEvent(true)
        return true
    }

    init {
        isClickable = true // lets switch and voice access bring the controls back
        defaultFocusHighlightEnabled = false // no tint over the video
    }

    /** Nothing inside the video view reacts to touch, so every touch is handled here. */
    override fun onInterceptTouchEvent(ev: MotionEvent) = true

    /** Also how accessibility services "tap" the video. */
    override fun performClick(): Boolean {
        super.performClick()
        listener?.onTap()
        return true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            // Every touch is accepted: near the edges it can't become a swipe, but still a tap.
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x; downY = ev.y; active = null
                moved = false
                tracking = canStart(ev)
            }
            MotionEvent.ACTION_MOVE -> {
                if (hypot(ev.x - downX, ev.y - downY) >= slop) moved = true
                if (active == null && tracking) tryStart(ev)
                active?.let { listener?.onGestureMove(it, ev.x - downX, ev.y - downY, width, height) }
            }
            // A second finger (a pinch, a resting thumb) means it isn't a swipe after all.
            MotionEvent.ACTION_POINTER_DOWN -> { moved = true; finish(true) }
            MotionEvent.ACTION_UP -> {
                val tap = active == null && !moved
                finish(false)
                if (tap) performClick()
            }
            MotionEvent.ACTION_CANCEL -> finish(true)
        }
        return true
    }

    private fun finish(cancelled: Boolean) {
        active?.let { listener?.onGestureEnd(it, cancelled) }
        active = null
        tracking = false
    }
}
