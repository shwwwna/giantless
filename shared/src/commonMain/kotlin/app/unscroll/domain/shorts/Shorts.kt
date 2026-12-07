package app.unscroll.domain.shorts

enum class ShortsTarget(val title: String, val packageName: String, val subtitle: String) {
    YOUTUBE_SHORTS("YouTube Shorts", "com.google.android.youtube", "The rest of YouTube keeps working"),
    INSTAGRAM_REELS("Instagram Reels", "com.instagram.android", "Feed, stories and messages keep working"),
    FACEBOOK_REELS("Facebook Reels", "com.facebook.katana", "Detected from on-screen labels; English UI works best"),
    SNAPCHAT_SPOTLIGHT("Snapchat Spotlight", "com.snapchat.android", "Chats, stories and the camera keep working"),
    CUSTOM("Custom rules", "", "Rules you added with the capture tool"),
}

enum class ShortsMatchKind(val title: String) {
    VIEW_ID("View ID"),
    DESC_CONTAINS("Description contains"),
    DESC_PREFIX("Description starts with"),
    TEXT_CONTAINS("Text contains"),
}

data class ShortsRuleSpec(
    val id: Long,
    val target: ShortsTarget,
    val packageName: String,
    val kind: ShortsMatchKind,
    val pattern: String,
    val selectedOnly: Boolean = false,
)

/** Platform-neutral snapshot of one accessibility node. */
data class NodeInfo(
    val viewId: String?,
    val desc: String?,
    val text: String?,
    val visible: Boolean = true,
    val selected: Boolean = false,
)

object ShortsMatcher {
    /** "reel_recycler" -> "com.google.android.youtube:id/reel_recycler". */
    fun fullViewId(packageName: String, pattern: String): String =
        if (':' in pattern) pattern.trim() else "$packageName:id/${pattern.trim()}"

    fun matches(rule: ShortsRuleSpec, node: NodeInfo): Boolean {
        if (!node.visible) return false
        if (rule.selectedOnly && !node.selected) return false
        val p = rule.pattern
        if (p.isBlank()) return false
        return when (rule.kind) {
            ShortsMatchKind.VIEW_ID -> node.viewId != null && node.viewId == fullViewId(rule.packageName, p)
            ShortsMatchKind.DESC_CONTAINS -> node.desc?.contains(p, ignoreCase = true) == true
            ShortsMatchKind.DESC_PREFIX -> node.desc?.startsWith(p, ignoreCase = true) == true
            ShortsMatchKind.TEXT_CONTAINS -> node.text?.contains(p, ignoreCase = true) == true
        }
    }

    fun firstMatch(rules: List<ShortsRuleSpec>, nodes: Sequence<NodeInfo>): ShortsRuleSpec? {
        if (rules.isEmpty()) return null
        for (n in nodes) {
            for (r in rules) if (matches(r, n)) return r
        }
        return null
    }

    /** View IDs from a capture that look like short-video containers, best guesses first. */
    fun suggestViewIds(viewIds: Collection<String>): List<String> {
        val hints = listOf("reel", "short", "clips", "spotlight", "video_pager", "player")
        return viewIds.distinct().sortedWith(
            compareBy<String> { id -> hints.indexOfFirst { id.substringAfter(":id/").contains(it, ignoreCase = true) }.let { if (it < 0) Int.MAX_VALUE else it } }
                .thenBy { it },
        )
    }
}

/** Built-in rules, verified against open-source blockers maintained in late 2026. Editable in the app. */
object DefaultShortsRules {
    data class Seed(val target: ShortsTarget, val kind: ShortsMatchKind, val pattern: String, val selectedOnly: Boolean = false, val note: String)

    val seeds = listOf(
        Seed(ShortsTarget.YOUTUBE_SHORTS, ShortsMatchKind.VIEW_ID, "reel_player_page_container", note = "Shorts player"),
        Seed(ShortsTarget.YOUTUBE_SHORTS, ShortsMatchKind.VIEW_ID, "reel_recycler", note = "Shorts vertical pager"),
        Seed(ShortsTarget.INSTAGRAM_REELS, ShortsMatchKind.VIEW_ID, "clips_viewer_view_pager", note = "Full-screen Reels viewer"),
        Seed(ShortsTarget.SNAPCHAT_SPOTLIGHT, ShortsMatchKind.VIEW_ID, "spotlight_container", note = "Spotlight feed"),
        Seed(ShortsTarget.FACEBOOK_REELS, ShortsMatchKind.DESC_CONTAINS, "FbShortsComposerAttachmentComponentSpec", note = "Reels viewer internals"),
        Seed(ShortsTarget.FACEBOOK_REELS, ShortsMatchKind.DESC_PREFIX, "Reels,", selectedOnly = true, note = "Reels tab selected"),
    )
}
