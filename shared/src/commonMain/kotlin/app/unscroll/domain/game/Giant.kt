package app.unscroll.domain.game

/**
 * The giant is today's screen time: it sleeps while you're under your goal, stirs when you get close and wakes when you
 * go over. Every screen, the app icon and the widget draw the same one, so this is the only place that decides its mood.
 */
enum class GiantMood { ASLEEP, STIRRING, AWAKE }

object Giant {
    /** From this share of the goal on, the giant stirs. */
    const val STIRS_AT_PERCENT = 80
    const val MAX_TREES = 8

    /** One tree for a streak, and one more at each milestone. */
    private val treeDays: List<Int> = listOf(1) + GameRules.STREAK_MILESTONES.keys.sorted()

    fun mood(usedMs: Long, goalMs: Long): GiantMood = when {
        usedMs > goalMs -> GiantMood.AWAKE
        usedMs * 100 >= goalMs * STIRS_AT_PERCENT -> GiantMood.STIRRING
        else -> GiantMood.ASLEEP
    }

    /** Trees that have grown on the giant after [streak] days of sleep. */
    fun trees(streak: Int): Int = treeDays.count { streak >= it }.coerceAtMost(MAX_TREES)

    /** Days until the next tree, or null when there's no room for more. */
    fun daysToNextTree(streak: Int): Int? = treeDays.take(MAX_TREES).firstOrNull { it > streak }?.minus(streak)
}
