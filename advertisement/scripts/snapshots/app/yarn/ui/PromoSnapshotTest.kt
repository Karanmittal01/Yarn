package app.yarn.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import app.yarn.data.prefs.ThemeMode
import app.yarn.ui.theme.YarnTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Promo-only renders of real Yarn components (kept outside the repo). Made-up messages and codes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class PromoSnapshotTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val now = System.currentTimeMillis()

    private fun shot(dark: Boolean, name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { YarnTheme(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) { content() } }
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        val out = File("build/ui-snapshots").apply { mkdirs() }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val extractor = app.yarn.intelligence.EntityExtractor()
    private fun analysed(id: Long, body: String, minutesAgo: Long, verdict: String = "CLEAN", risky: String = "") =
        app.yarn.data.db.MessageWithAttachments(
            app.yarn.data.db.MessageEntity(id = id, conversationId = 1, address = "AX-PROMOS-S", body = body, date = now - minutesAgo * 60_000,
                outgoing = false, status = app.yarn.data.db.MessageStatus.RECEIVED, subId = 1, spamVerdict = verdict, riskyUrls = risky),
            emptyList(), emptyList(),
        ).let { w -> w.copy(entities = with(app.yarn.ai.IntelligenceEngine) { extractor.extract(body, w.message.date).map { it.toRow(id, "rules") } }) }

    private val noop = app.yarn.ui.conversation.BubbleCallbacks({}, {}, {}, {}, {}, { _, _ -> })

    @Test fun promoOtpChat() = shot(false, "promo_otp_chat") {
        Column(Modifier.fillMaxSize().background(app.yarn.ui.theme.chatBackdrop()).padding(top = 32.dp)) {
            app.yarn.ui.conversation.MessageBubble(analysed(1, "731942 is your login code. It expires in 10 minutes. Do not share it with anyone.", 2), null, false, false, null, true, noop)
        }
    }
    @Test fun promoTrackChat() = shot(false, "promo_track_chat") {
        Column(Modifier.fillMaxSize().background(app.yarn.ui.theme.chatBackdrop()).padding(top = 32.dp)) {
            app.yarn.ui.conversation.MessageBubble(analysed(1, "Your shipment AWB 70412358861 is out for delivery today. Delivery window 2 PM to 6 PM.", 15), null, false, false, null, true, noop)
        }
    }
    @Test fun promoScamChat() = shot(false, "promo_scam_chat") {
        Column(Modifier.fillMaxSize().background(app.yarn.ui.theme.chatBackdrop()).padding(top = 32.dp)) {
            app.yarn.ui.conversation.MessageBubble(analysed(1, "Your parcel is on hold due to an incomplete address. Pay Rs 25 within 12 hours at http://bit.ly/pkg-hold-77", 30, "SCAM", "http://bit.ly/pkg-hold-77"), null, false, false, null, true, noop)
        }
    }

    private fun conv(id: Long, title: String, snippet: String, cat: String, unread: Int, addr: String) =
        app.yarn.data.db.ConversationEntity(id = id, addresses = listOf(addr), displayName = title, snippet = snippet, category = cat, unreadCount = unread, lastMessageAt = now - id * 600_000, messageCount = 3)
    private fun item(id: Long, title: String, snippet: String, unread: Int, addr: String, business: Boolean) =
        app.yarn.ui.inbox.InboxItem(conv(id, title, snippet, "SPAM", unread, addr), null, business, null, null)

    @Test fun promoSpamTab() = shot(false, "promo_spam_tab") {
        val me = app.yarn.data.contacts.ContactInfo("Asha Verma", null, null, false)
        val chips = listOf(app.yarn.ui.inbox.InboxChip(app.yarn.R.string.tab_home, app.yarn.ui.inbox.InboxViewModel.HOME, unread = 4, home = true)) +
            listOf(app.yarn.data.repo.InboxGroup.PERSONAL to 2, app.yarn.data.repo.InboxGroup.OTP to 1, app.yarn.data.repo.InboxGroup.MONEY to 1, app.yarn.data.repo.InboxGroup.OFFERS to 0).map { (g, n) -> app.yarn.ui.inbox.InboxChip(g.label, g.filter, g, n) } +
            app.yarn.ui.inbox.InboxChip(app.yarn.R.string.verdict_spam, app.yarn.data.repo.InboxFilter(app.yarn.data.repo.InboxView.SPAM), unread = 3) +
            app.yarn.ui.inbox.InboxChip(app.yarn.R.string.chip_all, app.yarn.data.repo.InboxFilter(), unread = 4)
        val rows = listOf(
            item(1, "AX-RMGAME", "Congratulations! You won Rs 25,000 cash prize. Claim now at bit.ly/claim-win before it expires", 1, "AX-RMGAME-P", true),
            item(3, "+91 70123 45678", "Your electricity will be disconnected tonight at 9:30 pm. Call officer 7012345678 immediately", 1, "+917012345678", false),
            item(6, "VK-LOANPR", "Pre-approved loan of Rs 5 lakh in 5 minutes! No documents. Apply: loanfast.in", 1, "VK-LOANPR-P", true),
            item(9, "+91 81234 56789", "Your parcel is on hold due to an incomplete address. Pay Rs 25 within 12 hours at parcel-redeliver.in", 0, "+918123456789", false),
            item(12, "VM-KYCUPD", "Dear customer, your bank account KYC expires today and the account will be blocked. Update now: kyc-verify.in", 0, "VM-KYCUPD-S", true),
        )
        val header = app.yarn.ui.inbox.inboxHeaderColor()
        Column(Modifier.fillMaxSize().background(header)) {
            app.yarn.ui.inbox.InboxHeader(androidx.compose.ui.res.stringResource(app.yarn.R.string.app_name), {}, me = me, onProfile = {})
            androidx.compose.foundation.lazy.LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 14.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = 3),
            ) { items(chips.size) { i -> app.yarn.ui.inbox.GroupChip(chips[i], onMenu = if (chips[i].home) ({}) else null, selected = i == chips.size - 2) {} } }
            Column(
                Modifier.fillMaxSize().clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(androidx.compose.material3.MaterialTheme.colorScheme.surface).padding(top = 10.dp),
            ) { rows.forEach { app.yarn.ui.inbox.ConversationRow(it, false, false, {}, {}) } }
        }
    }
}
