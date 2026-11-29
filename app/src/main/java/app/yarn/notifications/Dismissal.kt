package app.yarn.notifications

import app.yarn.data.db.MessageEntity

/**
 * Where the user swiped a chat's notification away: the newest message it showed ([upToId]) and when
 * ([at]). What they swiped away stays away; the chat's next notification shows only what came after,
 * as other messaging apps do, so swiping a bank alert and getting another doesn't bring the first back.
 */
internal data class Dismissal(val upToId: Long, val at: Long) {
    /**
     * The [unread] messages that arrived after the swipe. Ids only grow, so a later id is a later
     * message; the time also counts in case ids started again (a restore), since an arriving message
     * is stamped with the time it came in.
     */
    fun newer(unread: List<MessageEntity>): List<MessageEntity> = unread.filter { it.id > upToId || it.date > at }

    fun encode(): String = "$upToId:$at"

    companion object {
        fun decode(value: String?): Dismissal? {
            val (id, at) = value?.split(':')?.takeIf { it.size == 2 } ?: return null
            return Dismissal(id.toLongOrNull() ?: return null, at.toLongOrNull() ?: return null)
        }
    }
}
