package app.unscroll.android

import android.content.Context
import android.content.Intent
import app.unscroll.domain.block.BlockDecision
import app.unscroll.domain.block.BlockReason

/** What the block screen should show, passed from the accessibility service in intent extras. */
data class BlockRequest(
    val packageName: String,
    val intention: Boolean,
    val reason: BlockReason?,
    val until: Long?,
    val strict: Boolean,
    val breakAllowed: Boolean,
    val scheduleName: String?,
    val opensLeft: Int?,
    val opensPerDay: Int?,
    val minutesPerOpen: Int,
    /** Seconds to wait before the app can be opened. On its own (no [intention], no [reason]) this is the pause screen. */
    val pauseSeconds: Int? = null,
    val opensToday: Int = 0,
) {
    fun toIntent(context: Context): Intent = Intent(context, BlockActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra(K_PKG, packageName)
        .putExtra(K_INTENTION, intention)
        .putExtra(K_REASON, reason?.name)
        .putExtra(K_UNTIL, until ?: -1L)
        .putExtra(K_STRICT, strict)
        .putExtra(K_BREAK, breakAllowed)
        .putExtra(K_SCHEDULE, scheduleName)
        .putExtra(K_OPENS_LEFT, opensLeft ?: -1)
        .putExtra(K_OPENS_PER_DAY, opensPerDay ?: -1)
        .putExtra(K_MINUTES, minutesPerOpen)
        .putExtra(K_PAUSE, pauseSeconds ?: -1)
        .putExtra(K_OPENS_TODAY, opensToday)

    companion object {
        private const val K_PKG = "pkg"
        private const val K_INTENTION = "intention"
        private const val K_REASON = "reason"
        private const val K_UNTIL = "until"
        private const val K_STRICT = "strict"
        private const val K_BREAK = "break"
        private const val K_SCHEDULE = "schedule"
        private const val K_OPENS_LEFT = "opensLeft"
        private const val K_OPENS_PER_DAY = "opensPerDay"
        private const val K_MINUTES = "minutes"
        private const val K_PAUSE = "pause"
        private const val K_OPENS_TODAY = "opensToday"

        fun from(intent: Intent?): BlockRequest? {
            intent ?: return null
            val pkg = intent.getStringExtra(K_PKG) ?: return null
            return BlockRequest(
                packageName = pkg,
                intention = intent.getBooleanExtra(K_INTENTION, false),
                reason = intent.getStringExtra(K_REASON)?.let { runCatching { BlockReason.valueOf(it) }.getOrNull() },
                until = intent.getLongExtra(K_UNTIL, -1L).takeIf { it > 0 },
                strict = intent.getBooleanExtra(K_STRICT, false),
                breakAllowed = intent.getBooleanExtra(K_BREAK, false),
                scheduleName = intent.getStringExtra(K_SCHEDULE),
                opensLeft = intent.getIntExtra(K_OPENS_LEFT, -1).takeIf { it >= 0 },
                opensPerDay = intent.getIntExtra(K_OPENS_PER_DAY, -1).takeIf { it >= 0 },
                minutesPerOpen = intent.getIntExtra(K_MINUTES, 0),
                pauseSeconds = intent.getIntExtra(K_PAUSE, -1).takeIf { it > 0 },
                opensToday = intent.getIntExtra(K_OPENS_TODAY, 0),
            )
        }

        fun of(pkg: String, d: BlockDecision.Block) =
            BlockRequest(pkg, false, d.reason, d.until, d.strict, d.breakAllowed, d.scheduleName, null, null, 0)

        fun of(pkg: String, d: BlockDecision.AskIntention) =
            BlockRequest(pkg, true, null, null, false, false, null, d.opensLeft, d.opensPerDay, d.minutesPerOpen, d.pauseSeconds)

        fun of(pkg: String, d: BlockDecision.Pause) =
            BlockRequest(pkg, false, null, null, false, false, null, null, null, 0, d.seconds, d.opensToday)

        fun guard(pkg: String, until: Long?) =
            BlockRequest(pkg, false, BlockReason.STRICT_GUARD, until, strict = true, breakAllowed = false, scheduleName = null, opensLeft = null, opensPerDay = null, minutesPerOpen = 0)
    }
}
