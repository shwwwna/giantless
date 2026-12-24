package app.unscroll.domain.block

data class PauseVerse(val reference: String, val text: String)

/** Short verses for the pause screen. King James Version, public domain. */
object PauseVerses {
    val all = listOf(
        PauseVerse("Psalm 16:8", "I have set the LORD always before me: because he is at my right hand, I shall not be moved."),
        PauseVerse("Psalm 46:10", "Be still, and know that I am God: I will be exalted among the heathen, I will be exalted in the earth."),
        PauseVerse("Psalm 62:5", "My soul, wait thou only upon God; for my expectation is from him."),
        PauseVerse("Psalm 90:12", "So teach us to number our days, that we may apply our hearts unto wisdom."),
        PauseVerse("Psalm 118:24", "This is the day which the LORD hath made; we will rejoice and be glad in it."),
        PauseVerse("Psalm 119:37", "Turn away mine eyes from beholding vanity; and quicken thou me in thy way."),
        PauseVerse("Proverbs 4:23", "Keep thy heart with all diligence; for out of it are the issues of life."),
        PauseVerse("Proverbs 4:25", "Let thine eyes look right on, and let thine eyelids look straight before thee."),
        PauseVerse("Isaiah 26:3", "Thou wilt keep him in perfect peace, whose mind is stayed on thee: because he trusteth in thee."),
        PauseVerse("Lamentations 3:25", "The LORD is good unto them that wait for him, to the soul that seeketh him."),
        PauseVerse("Matthew 6:33", "But seek ye first the kingdom of God, and his righteousness; and all these things shall be added unto you."),
        PauseVerse("Matthew 11:28", "Come unto me, all ye that labour and are heavy laden, and I will give you rest."),
        PauseVerse("1 Corinthians 10:31", "Whether therefore ye eat, or drink, or whatsoever ye do, do all to the glory of God."),
        PauseVerse("Ephesians 5:15-16", "See then that ye walk circumspectly, not as fools, but as wise, Redeeming the time, because the days are evil."),
        PauseVerse("Colossians 3:2", "Set your affection on things above, not on things on the earth."),
        PauseVerse("2 Timothy 1:7", "For God hath not given us the spirit of fear; but of power, and of love, and of a sound mind."),
    )

    /** Moves to the next verse as [turn] goes up. */
    fun at(turn: Int): PauseVerse = all[turn.mod(all.size)]
}
