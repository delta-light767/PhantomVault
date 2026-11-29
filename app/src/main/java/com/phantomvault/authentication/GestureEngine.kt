package com.phantomvault.authentication

/**
 * One completed finger gesture. Timing is retained for diagnostics only; classification is based
 * solely on whether the finger travelled far enough to be an intentional drawn line.
 */
data class RawGesture(
    val downTime: Long,
    val upTime: Long,
    val dx: Float,
    val dy: Float,
    val pathLength: Float,
    val turn: Float,
    val maxPointers: Int
)

/**
 * Binary dot/line pattern:
 * - a tap/dot with movement at or below Android's touch slop becomes "0"
 * - any continuous drag beyond touch slop becomes "1", regardless of length or direction
 *
 * Coordinates, direction, distance, duration, screen dimensions and orientation are never stored.
 */
class GestureTokenizer {
    fun process(g: RawGesture, touchSlopPx: Float): List<String> =
        listOf(if (g.pathLength > touchSlopPx) "1" else "0")
}
