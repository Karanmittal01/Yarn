package app.yarn.data.repo

import app.yarn.intelligence.Category

/**
 * Which tab each received message belongs to: its kind decides (Personal, OTP, Money, Offers), so, All
 * and Home aside, no message shows in two tabs. Conditions are SQL on a received message `m` in chat `k`.
 */
object TabRules {
    /** Messages in [categories]; a chat the user moved to a category counts there as a whole. */
    fun inCategories(categories: Set<Category>): String {
        val names = sqlList(categories)
        return "((k.categoryLocked = 0 AND m.category IN ($names)) OR (k.categoryLocked = 1 AND k.category IN ($names)))"
    }

    /** SQL giving each tab's [app.yarn.data.db.TabCount], by key; null for no tabs. */
    fun countsQuery(tabs: Map<String, Set<Category>>): String? {
        if (tabs.isEmpty()) return null
        return tabs.entries.joinToString(" UNION ALL ") { (key, categories) ->
            "SELECT '${key.replace("'", "''")}' AS tab, COUNT(DISTINCT m.conversationId) AS chats, " +
                "COUNT(DISTINCT CASE WHEN m.read = 0 THEN m.conversationId END) AS unread " +
                "FROM messages m JOIN conversations k ON k.id = m.conversationId " +
                "WHERE m.outgoing = 0 AND k.archived = 0 AND k.spam = 0 AND k.blocked = 0 AND ${inCategories(categories)}"
        }
    }
}
