package app.unscroll.android

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import app.unscroll.core.today
import app.unscroll.data.AppRuleEntity
import app.unscroll.data.ProfileEntity
import app.unscroll.domain.block.BlockReason
import app.unscroll.domain.block.PauseVerses
import app.unscroll.domain.game.GameRules
import app.unscroll.domain.game.Giant
import app.unscroll.ui.block.BlockActions
import app.unscroll.ui.block.BlockScreen
import app.unscroll.ui.block.BlockUi
import app.unscroll.ui.components.LocalIs24h
import app.unscroll.ui.components.LocalPlatform
import app.unscroll.ui.components.launch
import app.unscroll.ui.theme.UnscrollTheme
import kotlinx.coroutines.launch

/** Full-screen block, pause or "why are you opening this?" screen, shown by [GuardService]. */
class BlockActivity : ComponentActivity() {
    private val app get() = UnscrollApplication.from(this)
    private var request by mutableStateOf<BlockRequest?>(null)

    /** Set once a button has been answered, so a double tap doesn't pay twice for a break or count twice. */
    private var answered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // The bottom of these screens is the giant, which is dark in light mode too.
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        request = BlockRequest.from(intent) ?: run {
            finish()
            return
        }
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = close()
            },
        )
        setContent { Content() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        BlockRequest.from(intent)?.let {
            request = it
            answered = false
        }
    }

    @Composable
    private fun Content() {
        val req = request ?: return
        val graph = app.graph
        val profile: ProfileEntity? by graph.repo.profile.collectAsState(initial = null)
        val rules: List<AppRuleEntity> by graph.repo.appRules.collectAsState(initial = emptyList())
        UnscrollTheme {
            CompositionLocalProvider(LocalPlatform provides app.bridge, LocalIs24h provides app.bridge.is24Hour) {
                val p = profile
                if (p != null) {
                    val label = app.bridge.appLabel(req.packageName)
                    val today = graph.clock.today().toString()
                    val resistUsed = if (p.resistDate == today) p.resistCoins else 0
                    val resistCoins = if (req.reason != BlockReason.STRICT_GUARD && resistUsed + GameRules.RESIST_COINS <= GameRules.MAX_RESIST_COINS_PER_DAY) GameRules.RESIST_COINS else 0
                    val rule = rules.firstOrNull { it.packageName == req.packageName }
                    val ui = if (req.intention) {
                        BlockUi.Intention(req.packageName, label, req.opensLeft, req.opensPerDay, req.minutesPerOpen, resistCoins, req.pauseSeconds)
                    } else if (req.pauseSeconds != null) {
                        val verse = if (graph.blocker.snapshot.value.settings.pauseVerses) {
                            PauseVerses.at(graph.clock.today().dayOfYear + req.opensToday)
                        } else {
                            null
                        }
                        BlockUi.Pause(req.packageName, label, req.pauseSeconds, req.opensToday, resistCoins, verse)
                    } else {
                        BlockUi.Blocked(
                            packageName = req.packageName,
                            appLabel = label,
                            reason = req.reason ?: BlockReason.FOCUS_SESSION,
                            until = req.until,
                            strict = req.strict,
                            scheduleName = req.scheduleName,
                            breakOptions = if (req.breakAllowed && !req.strict) GameRules.BREAK_OPTIONS else emptyList(),
                            coins = p.coins,
                            resistCoins = resistCoins,
                            dailyLimitMinutes = rule?.dailyLimitMinutes,
                            opensPerDay = rule?.opensPerDay,
                        )
                    }
                    BlockScreen(
                        ui = ui,
                        zone = graph.clock.zone(),
                        clockNow = graph.clock::nowMillis,
                        actions = BlockActions(
                            close = ::close,
                            takeBreak = { option ->
                                once {
                                    if (graph.repo.buyBreak(req.packageName, label, option.minutes, option.cost)) {
                                        reopen(req.packageName)
                                    } else {
                                        answered = false
                                        Toast.makeText(this@BlockActivity, "Not enough coins", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            open = { intention ->
                                once {
                                    graph.repo.recordOpen(req.packageName, req.minutesPerOpen, intention)
                                    reopen(req.packageName)
                                }
                            },
                            openAfterPause = { openAfterPause(req.packageName) },
                            openApp = { reopen(req.packageName) },
                        ),
                        trees = Giant.trees(p.streak),
                    )
                }
            }
        }
    }

    private fun once(action: suspend () -> Unit) {
        if (answered) return
        answered = true
        lifecycleScope.launch { action() }
    }

    /** Leaves the blocked app: counts as resisting it, then goes to the home screen. */
    private fun close() {
        if (answered) return
        answered = true
        val req = request
        val graph = app.graph
        if (req != null && req.reason != BlockReason.STRICT_GUARD) {
            graph.launch { graph.repo.rewardResist(GameRules.RESIST_COINS, GameRules.MAX_RESIST_COINS_PER_DAY) }
        }
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    /**
     * Closes this screen instead of launching the app again: the app is still underneath, on the exact message or
     * post the user tapped. If it isn't, opening it again within the return window skips the pause.
     */
    private fun openAfterPause(packageName: String) {
        if (answered) return
        answered = true
        val graph = app.graph
        graph.blocker.pauses.grant(packageName, SystemClock.elapsedRealtime())
        graph.launch { graph.repo.recordPausedOpen(packageName) }
        finish()
    }

    private fun reopen(packageName: String) {
        app.bridge.launchApp(packageName)
        finish()
    }
}
