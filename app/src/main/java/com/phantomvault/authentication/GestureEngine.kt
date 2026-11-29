package com.phantomvault.authentication

/**
 * Raw touch event for one complete press. Coordinates are accepted from the UI only so the
 * capture layer can measure the event; the binary tokenizer deliberately ignores position,
 * direction, path, screen dimensions, and orientation.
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
 * Position-independent binary pattern:
 * - a press shorter than LONG_PRESS_MS becomes "0"
 * - a press at least LONG_PRESS_MS becomes "1"
 *
 * Each completed press adds exactly one bit. No coordinates, direction, drawing layer,
 * distance, movement, or inter-press timing are part of the saved sequence.
 */
class GestureTokenizer {
    companion object {
        const val LONG_PRESS_MS = 550L
    }

    fun process(g: RawGesture): List<String> {
        val duration = (g.upTime - g.downTime).coerceAtLeast(0L)
        return listOf(if (duration >= LONG_PRESS_MS) "1" else "0")
    }
}
