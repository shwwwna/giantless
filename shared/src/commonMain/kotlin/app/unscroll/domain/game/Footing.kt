package app.unscroll.domain.game

/**
 * Where you stand against today's goal. The apps are the giants: far off while you're ahead, close when the goal is near,
 * towering once you're over. Every screen and the widget draw the same day, so this is the only place that decides it.
 */
enum class Footing {
    AHEAD, CLOSE, OVER;

    companion object {
        /** From this share of the goal on, it's close. */
        const val CLOSE_AT_PERCENT = 80

        fun of(usedMs: Long, goalMs: Long): Footing = when {
            usedMs > goalMs -> OVER
            usedMs * 100 >= goalMs * CLOSE_AT_PERCENT -> CLOSE
            else -> AHEAD
        }
    }
}

/** The stones stacked beside you: one for a streak, and one more at each milestone. */
object Cairn {
    const val MAX_STONES = 8

    private val stoneDays: List<Int> = listOf(1) + GameRules.STREAK_MILESTONES.keys.sorted()

    fun stones(streak: Int): Int = stoneDays.count { streak >= it }.coerceAtMost(MAX_STONES)

    /** Days until the next stone, or null when the stack is complete. */
    fun daysToNextStone(streak: Int): Int? = stoneDays.take(MAX_STONES).firstOrNull { it > streak }?.minus(streak)
}
