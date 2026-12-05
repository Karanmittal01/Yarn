package app.yarn.data.repo

import androidx.room.Room
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.test.core.app.ApplicationProvider
import app.yarn.data.db.ConversationEntity
import app.yarn.data.db.MessageEntity
import app.yarn.data.db.MessageStatus
import app.yarn.data.db.YarnDatabase
import app.yarn.intelligence.group
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** All and Home aside, every received message is in at most one tab; orders and notices are only in All (or Home, if picked). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class TabRulesTest {
    private lateinit var db: YarnDatabase

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), YarnDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun tearDown() = db.close()

    private var pid = 1L
    private suspend fun msg(conv: Long, body: String, category: String, date: Long, read: Boolean = true) =
        db.messages().insert(MessageEntity(conversationId = conv, providerId = pid++, address = "a$conv", body = body, date = date, outgoing = false, status = MessageStatus.RECEIVED, category = category, read = read))

    private suspend fun seed() {
        db.conversations().upsert(ConversationEntity(id = 30, addresses = listOf("VM-HDFCBK-S"), displayName = "HDFC Bank", category = "BANKING", messageCount = 4))
        msg(30, "OTP 482913 for your transaction", "OTP", 1_000, read = false)
        msg(30, "Rs.2,500 debited from A/c XX1234", "BANKING", 2_000, read = false)
        msg(30, "Your new debit card has been dispatched", "UPDATES", 3_000)
        msg(30, "Salary of Rs.85,000 credited to A/c XX1234", "BANKING", 4_000)
        db.conversations().upsert(ConversationEntity(id = 31, addresses = listOf("+919800000002"), displayName = "Mom", category = "PERSONAL", messageCount = 2))
        msg(31, "Beta, did your salary come?", "PERSONAL", 5_000)
        msg(31, "Call me when you're free", "PERSONAL", 6_000, read = false)
        db.conversations().upsert(ConversationEntity(id = 32, addresses = listOf("AX-AMAZON-S"), displayName = "Amazon", category = "SHOPPING", messageCount = 1))
        msg(32, "Your order has been shipped", "SHOPPING", 7_000)
        db.conversations().upsert(ConversationEntity(id = 33, addresses = listOf("+919811111111"), displayName = "Rahul", category = "PERSONAL", messageCount = 1))
        msg(33, "Movie tonight?", "PERSONAL", 8_000)
    }

    /** Ids of received messages a tab lists. */
    private fun ids(condition: String): Set<Long> {
        val out = HashSet<Long>()
        db.openHelper.readableDatabase.query("SELECT m.id FROM messages m JOIN conversations k ON k.id = m.conversationId WHERE m.outgoing = 0 AND $condition").use { c ->
            while (c.moveToNext()) out += c.getLong(0)
        }
        return out
    }

    private fun all(): Set<Long> = ids("1")

    private fun rows(filter: InboxFilter, keep: String? = null) =
        db.conversations().observeSections(SimpleSQLiteQuery(sectionQuery(TabRules.inCategories(filter.categories), keep)))

    private val other = app.yarn.intelligence.Category.entries.filter { it.group in OTHER_KINDS }.toSet()

    @Test fun everyMessageIsInOneTabOrEverythingElse() = runTest {
        seed()
        val lists = InboxGroup.entries.map { it.name to ids(TabRules.inCategories(it.categories)) } + (HOME_OTHER to ids(TabRules.inCategories(other)))
        val seen = HashMap<Long, String>()
        for ((tab, set) in lists) for (id in set) {
            assertWithMessage("message $id is in both ${seen[id]} and $tab").that(seen.containsKey(id)).isFalse()
            seen[id] = tab
        }
        assertWithMessage("every message has a place").that(seen.keys).isEqualTo(all())
    }

    @Test fun moneyHasTheBankMessagesAndNoTabHasOrdersOrNotices() = runTest {
        seed()
        assertThat(rows(InboxGroup.MONEY.filter).first().map { it.sectionSnippet }).containsExactly("Salary of Rs.85,000 credited to A/c XX1234")
        assertThat(rows(InboxGroup.OTP.filter).first().map { it.sectionSnippet }).containsExactly("OTP 482913 for your transaction")
        val notices = ids("m.body LIKE 'Your new debit card%' OR m.body LIKE 'Your order%'")
        InboxGroup.entries.forEach { g -> assertThat(ids(TabRules.inCategories(g.categories))).containsNoneIn(notices) }
    }

    @Test fun homeShowsWhatWasPicked() = runTest {
        seed()
        // Out of the box: Personal, OTPs and Money. Amazon's order isn't there; HDFC shows its newest bank message.
        val home = homeCategories(DEFAULT_HOME)!!
        val shown = rows(InboxFilter(InboxView.CATEGORY, home), "c.category IN (${sqlList(home)})").first()
        assertThat(shown.map { it.conversation.id }).containsExactly(30L, 31L, 33L)
        assertThat(shown.single { it.conversation.id == 30L }.sectionSnippet).isEqualTo("Salary of Rs.85,000 credited to A/c XX1234")
        // Adding everything else brings the order and the card notice in.
        val more = homeCategories(DEFAULT_HOME + HOME_OTHER)!!
        assertThat(rows(InboxFilter(InboxView.CATEGORY, more)).first().map { it.conversation.id }).contains(32L)
        // Everything picked is simply All; nothing picked (or nonsense) is the default.
        assertThat(homeCategories(HOME_CHOICES.toSet())).isNull()
        assertThat(homeCategories(emptySet())).isEqualTo(home)
        assertThat(homeCategories(setOf("UPDATES"))).isEqualTo(home)
        assertThat(homeCategories(setOf("OTP"))).isEqualTo(InboxGroup.OTP.categories)
    }

    @Test fun tabCountsFollowTheSameRule() = runTest {
        seed()
        val tabs = InboxGroup.entries.associate { it.name to it.categories } + ("HOME" to homeCategories(DEFAULT_HOME)!!)
        val counts = db.conversations().observeTabCounts(SimpleSQLiteQuery(TabRules.countsQuery(tabs)!!)).first().associateBy { it.tab }
        assertThat(counts.getValue("MONEY").chats).isEqualTo(1)
        assertThat(counts.getValue("MONEY").unread).isEqualTo(1)
        assertThat(counts.getValue("OTP").unread).isEqualTo(1)
        assertThat(counts.getValue("PERSONAL").chats).isEqualTo(2)
        // Home: HDFC and Mom have unread messages there; Amazon isn't on Home.
        assertThat(counts.getValue("HOME").chats).isEqualTo(3)
        assertThat(counts.getValue("HOME").unread).isEqualTo(2)
        assertThat(TabRules.countsQuery(emptyMap())).isNull()
    }
}
