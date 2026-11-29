package app.yarn.notifications

import app.yarn.data.db.MessageEntity
import app.yarn.data.db.MessageStatus
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DismissalTest {
    private fun msg(id: Long, at: Long) =
        MessageEntity(id = id, conversationId = 7, address = "VM-BOBTXN-S", body = "Rs.$id debited", date = at, outgoing = false, status = MessageStatus.RECEIVED, read = false)

    @Test fun swipedMessagesStayAwayAndOnlyNewOnesShow() {
        // Two debits came in; the user swiped their notification away at 12:30; a third debit arrives.
        val swiped = Dismissal(upToId = 21, at = 1_230L)
        val unread = listOf(msg(20, 842L), msg(21, 1_217L), msg(22, 2_042L))
        assertThat(swiped.newer(unread).map { it.id }).containsExactly(22L)
    }

    @Test fun aMessageThatArrivedWhileTheNotificationWasBeingSwipedStillShows() {
        // Stored before the swipe (earlier time) but after what the notification showed (higher id).
        val swiped = Dismissal(upToId = 21, at = 1_230L)
        assertThat(swiped.newer(listOf(msg(22, 1_229L))).map { it.id }).containsExactly(22L)
    }

    @Test fun aMessageAfterARestoreStillShowsThoughIdsStartedAgain() {
        val swiped = Dismissal(upToId = 5_000, at = 1_230L)
        assertThat(swiped.newer(listOf(msg(3, 9_000L))).map { it.id }).containsExactly(3L)
    }

    @Test fun encodesAndDecodes() {
        assertThat(Dismissal.decode(Dismissal(21, 1_230L).encode())).isEqualTo(Dismissal(21, 1_230L))
        assertThat(Dismissal.decode(null)).isNull()
        assertThat(Dismissal.decode("garbage")).isNull()
        assertThat(Dismissal.decode("1:x")).isNull()
    }
}
