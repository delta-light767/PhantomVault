package com.phantomvault.authentication

import kotlin.math.atan2
import kotlin.math.hypot

/** What the touch surface measured for one complete gesture (first finger down -> all fingers up). */
data class RawGesture(
    val downTime: Long,
    val upTime: Long,
    val dx: Float,
    val dy: Float,
    val pathLength: Float,
    /** Sum of cross products of consecutive segments; > 0 means clockwise on screen. */
    val turn: Float,
    val maxPointers: Int
)

/**
 * Converts raw gestures into a sequence of symbolic tokens, e.g.
 * LINE_E, TAP, FAST_TAP, LINE_N, PAUSE, LINE_SW, LONG, MTAP, MLINE_S, CURVE_CW ...
 * Only this symbolic sequence is ever hashed; coordinates are never stored.
 */
class GestureTokenizer(private val lineMinPx: Float) {
    companion object {
        const val LONG_MS = 550L
        const val FAST_MS = 350L
        const val PAUSE_MS = 1500L
        const val LONG_PAUSE_MS = 3500L
        const val CURVE_RATIO = 1.7f
        private val DIRS = arrayOf("E", "NE", "N", "NW", "W", "SW", "S", "SE")

        fun direction(dx: Float, dy: Float): String {
            var a = Math.toDegrees(atan2((-dy).toDouble(), dx.toDouble()))
            if (a < 0) a += 360.0
            return DIRS[((a + 22.5) / 45.0).toInt() % 8]
        }
    }

    private var lastUp = -1L

    fun process(g: RawGesture): List<String> {
        val out = ArrayList<String>(2)
        val gap = if (lastUp < 0) -1L else g.downTime - lastUp
        val dist = hypot(g.dx, g.dy)
        val prefix = if (g.maxPointers >= 2) "M" else ""
        val isTap: Boolean
        val core: String
        if (dist < lineMinPx) {
            isTap = (g.upTime - g.downTime) < LONG_MS
            core = if (isTap) "TAP" else "LONG"
        } else {
            isTap = false
            core = if (g.pathLength > dist * CURVE_RATIO) {
                if (g.turn > 0) "CURVE_CW" else "CURVE_CCW"
            } else "LINE_" + direction(g.dx, g.dy)
        }
        if (gap >= LONG_PAUSE_MS) out += "LONG_PAUSE" else if (gap >= PAUSE_MS) out += "PAUSE"
        out += if (isTap && gap in 0L until FAST_MS) prefix + "FAST_TAP" else prefix + core
        lastUp = g.upTime
        return out
    }
}
