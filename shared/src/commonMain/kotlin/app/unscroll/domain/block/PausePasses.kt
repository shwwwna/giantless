package app.unscroll.domain.block

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Remembers which apps were let through the pause screen, so using an app isn't interrupted and a quick
 * trip to another app doesn't trigger a second pause. Kept in memory only: losing it costs one extra pause.
 *
 * All times are from the same steady clock (not wall time, which the user can change).
 */
class PausePasses(private val returnWindowMs: Long = RETURN_WINDOW_MS) {
    /** Package to when it was last left, or null while it's in front. */
    private val passes = MutableStateFlow<Map<String, Long?>>(emptyMap())

    /** The user chose to open [pkg]. Counts as just left until the app comes to the front. */
    fun grant(pkg: String, now: Long) = passes.update { it + (pkg to now) }

    /** [pkg] came to the front: its pass goes back in use, or ends if it was away too long. */
    fun entered(pkg: String, now: Long) = passes.update {
        val leftAt = it[pkg]
        when {
            pkg !in it -> it
            leftAt != null && now - leftAt >= returnWindowMs -> it - pkg
            else -> it + (pkg to null)
        }
    }

    /** [pkg] is no longer in front, or the screen went off while it was. */
    fun left(pkg: String, now: Long) = passes.update { if (pkg in it && it[pkg] == null) it + (pkg to now) else it }

    fun has(pkg: String): Boolean = pkg in passes.value

    /** True if [pkg] has a pass but was last seen leaving. */
    fun isAway(pkg: String): Boolean = passes.value[pkg] != null

    companion object {
        const val RETURN_WINDOW_MS = 5 * 60_000L
    }
}
