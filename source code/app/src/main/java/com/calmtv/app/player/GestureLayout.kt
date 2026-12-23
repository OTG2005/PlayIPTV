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
 * brightness, on the right half volume, and left/right seeks. Taps still reach the
 * player (to show the controls), because a drag is only taken over once it moves
 * past the touch slop. The seek bar asks its parents not to intercept, so scrubbing
 * it is never mistaken for a gesture.
 */
class GestureLayout(context: Context) : FrameLayout(context) {

    interface Listener {
        /** Return false to ignore this gesture (for example seeking a live channel). */
        fun onGestureStart(gesture: Gesture): Boolean
        /** [dx] and [dy] are the distance moved since the finger went down, in pixels. */
        fun onGestureMove(gesture: Gesture, dx: Float, dy: Float, width: Int, height: Int)
        fun onGestureEnd(gesture: Gesture, cancelled: Boolean)
    }

    var listener: Listener? = null
    var gesturesEnabled = true
    /** Height of the area at the bottom that belongs to the controls (seek bar, buttons). */
    var bottomExclusionPx = 0

    private val slop = ViewConfiguration.get(context).scaledTouchSlop * 1.5f
    private val edgePx = 24 * resources.displayMetrics.density
    private var downX = 0f
    private var downY = 0f
    private var tracking = false
    private var active: Gesture? = null

    private fun canStart(ev: MotionEvent): Boolean =
        gesturesEnabled && listener != null &&
            ev.y > height * 0.08f && ev.y < height - bottomExclusionPx &&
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

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x; downY = ev.y; active = null
                tracking = canStart(ev)
            }
            MotionEvent.ACTION_MOVE -> if (tracking && active == null && tryStart(ev)) return true
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> tracking = false
        }
        return active != null
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            // Only reached when no child wanted the touch.
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x; downY = ev.y; active = null
                tracking = canStart(ev)
                return tracking
            }
            MotionEvent.ACTION_MOVE -> {
                if (active == null && tracking) tryStart(ev)
                active?.let { listener?.onGestureMove(it, ev.x - downX, ev.y - downY, width, height) }
            }
            MotionEvent.ACTION_UP -> finish(false)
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
