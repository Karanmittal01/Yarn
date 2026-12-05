package app.yarn.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.yarn.data.contacts.ContactInfo
import app.yarn.data.db.ConversationEntity
import app.yarn.data.prefs.CustomTab
import app.yarn.data.prefs.ThemeMode
import app.yarn.data.repo.InboxFilter
import app.yarn.data.repo.InboxGroup
import app.yarn.ui.inbox.ConversationRow
import app.yarn.ui.inbox.GroupChip
import app.yarn.ui.inbox.InboxChip
import app.yarn.ui.inbox.InboxHeader
import app.yarn.ui.inbox.InboxItem
import app.yarn.ui.theme.YarnTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Ways the inbox's opening page and tabs could look, for choosing one (not wired into the app). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class InboxMockupsTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val now = System.currentTimeMillis()
    private val me = ContactInfo("Karan Mittal", null, null, false)

    private fun item(id: Long, title: String, snippet: String, cat: String, unread: Int, addr: String, business: Boolean, group: InboxGroup?, otp: String? = null, pinned: Boolean = false) =
        InboxItem(
            ConversationEntity(id = id, addresses = listOf(addr), displayName = title, snippet = snippet, category = cat, unreadCount = unread, lastMessageAt = now - id * 600_000, messageCount = 3, pinned = pinned),
            null, business, group, otp, codeAt = if (otp != null) now - id * 600_000 else 0,
        )

    private val karan = item(1, "Karan Mittal", "Are we still on for dinner tonight?", "PERSONAL", 2, "+919812345678", false, InboxGroup.PERSONAL, pinned = true)
    private val sbiOtp = item(2, "SBI Card", "423378 is the OTP for Trxn. of INR 375.00 at AMAZON with your SBI Card", "OTP", 1, "AD-SBICRD-T", true, InboxGroup.OTP, "423378")
    private val hdfc = item(3, "HDFC Bank", "Rs.2,500.00 debited from A/c XX1234 to VPA swiggy@icici", "BANKING", 1, "VM-HDFCBK-S", true, InboxGroup.UPDATES)
    private val mom = item(4, "Mom", "Call me when you're free", "PERSONAL", 0, "+919800000002", false, InboxGroup.PERSONAL)
    private val airtel = item(5, "Airtel", "Your Airtel Postpaid bill Rs.799 is due on 15-Dec. Pay via Airtel Thanks.", "BILLS", 0, "VM-AIRTEL-S", true, InboxGroup.UPDATES)
    private val paytm = item(6, "Paytm", "Rs.499 paid to SWIGGY via Paytm UPI. UPI Ref 312345678901.", "BANKING", 0, "JD-PAYTMB-S", true, InboxGroup.UPDATES)
    private val blueDart = item(7, "Blue Dart", "Your Blue Dart Secure Delivery Code is 692079, valid for 30 minutes.", "OTP", 0, "BZ-BLUDRT-S", true, InboxGroup.OTP, "692079")
    private val priya = item(8, "Priya", "Sent the photos from Sunday 📸", "PERSONAL", 0, "+919800000003", false, InboxGroup.PERSONAL)
    private val cdsl = item(9, "CDSL", "Credit in a/c *89040843 through IPO/FPO for 107 shares", "BANKING", 0, "JX-CDSLTX-S", true, InboxGroup.UPDATES)
    private val zepto = item(10, "Zepto", "Your order is about to be delivered. Amount paid Rs 349", "SHOPPING", 0, "JM-ZEPTON-S", true, InboxGroup.UPDATES)
    private val irctc = item(11, "IRCTC", "PNR 4521367890: Train 12951 Coach B2 Berth 34 confirmed.", "TRAVEL", 0, "AD-IRCTCI-S", true, InboxGroup.UPDATES)

    private fun chip(name: String, unread: Int = 0) = InboxChip(0, InboxFilter(), unread = unread, custom = CustomTab(name, name))

    private fun shot(dark: Boolean, name: String, content: @Composable () -> Unit) {
        compose.setContent { YarnTheme(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) { content() } }
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        val out = File("build/ui-snapshots/inbox-mockups").apply { mkdirs() }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable
    private fun Frame(chips: List<InboxChip>, selected: Int, fab: Boolean = true, body: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
        val header = app.yarn.ui.inbox.inboxHeaderColor()
        Scaffold(
            containerColor = header,
            topBar = {
                Column(Modifier.background(header)) {
                    InboxHeader("Yarn", {}, me = me, onProfile = {})
                    LazyRow(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) { items(chips.size) { i -> GroupChip(chips[i], selected = i == selected) {} } }
                }
            },
            floatingActionButton = {
                if (fab) ExtendedFloatingActionButton(
                    onClick = {}, icon = { Icon(Icons.Outlined.Edit, null, Modifier.size(22.dp)) },
                    text = { Text("Start chat", style = MaterialTheme.typography.titleMedium) },
                    containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(20.dp),
                )
            },
        ) { p ->
            Box(
                Modifier.padding(top = p.calculateTopPadding()).fillMaxSize()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(MaterialTheme.colorScheme.surface),
            ) { body() }
        }
    }

    @Composable
    private fun Rows(rows: List<InboxItem>) {
        LazyColumn(contentPadding = PaddingValues(top = 10.dp)) { items(rows.size) { i -> ConversationRow(rows[i], false, false, {}, {}) } }
    }

    // ---- A: "Home" shows the sections you pick; every section still has its own tab -------------

    private val aChips get() = listOf(chip("Home", 4), chip("Personal", 2), chip("OTPs", 1), chip("Banks & payments", 1), chip("Offers"), chip("Spam", 3), chip("All"))

    @Test fun aHome() = shot(true, "A1_home_dark") { Frame(aChips, 0) { Rows(listOf(karan, sbiOtp, hdfc, mom, paytm, blueDart, priya, cdsl)) } }
    @Test fun aHomeLight() = shot(false, "A1_home_light") { Frame(aChips, 0) { Rows(listOf(karan, sbiOtp, hdfc, mom, paytm, blueDart, priya, cdsl)) } }

    @Test fun aPicker() = shot(true, "A2_home_picker_dark") {
        Frame(aChips, 0, fab = false) {
            Rows(listOf(karan, sbiOtp, hdfc, mom, paytm, blueDart))
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            ) {
                Column(Modifier.padding(start = 24.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
                    Box(Modifier.align(Alignment.CenterHorizontally).size(32.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.outline))
                    Spacer(Modifier.height(16.dp))
                    Text("Show on Home", style = MaterialTheme.typography.titleLarge)
                    Text("Long-press Home to change this anytime", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    PickRow(Icons.Outlined.Person, "Personal", "People you know and new numbers", true)
                    PickRow(Icons.Outlined.Password, "OTPs", "Codes, removed after a day", true)
                    PickRow(Icons.Outlined.AccountBalance, "Banks & payments", "Debits, credits, UPI, cards, bills", true)
                    PickRow(Icons.Outlined.LocalOffer, "Offers", "Sales and promotions", false)
                    PickRow(Icons.Outlined.Inventory2, "Everything else", "Orders, deliveries, travel, notices", false)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) { TextButton(onClick = {}) { Text("Done") } }
                }
            }
        }
    }

    @Composable
    private fun PickRow(icon: ImageVector, title: String, sub: String, on: Boolean) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Checkbox(checked = on, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp))
        }
    }

    // ---- B: "Home" is a summary, a few chats per section ------------------------------------------

    @Test fun bSections() = shot(true, "B_sections_dark") {
        Frame(listOf(chip("Home", 4), chip("Personal", 2), chip("OTPs", 1), chip("Banks & payments", 1), chip("Offers"), chip("Spam", 3)), 0) {
            LazyColumn(contentPadding = PaddingValues(top = 6.dp, bottom = 90.dp)) {
                item { Section("Personal", "2 new") }
                item { ConversationRow(karan, false, false, {}, {}) }
                item { ConversationRow(mom, false, false, {}, {}) }
                item { Section("OTPs", "latest code") }
                item { ConversationRow(sbiOtp, false, false, {}, {}) }
                item { Section("Banks & payments", "1 new") }
                item { ConversationRow(hdfc, false, false, {}, {}) }
                item { ConversationRow(paytm, false, false, {}, {}) }
            }
        }
    }

    @Composable
    private fun Section(title: String, note: String) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            Text("  ·  $note", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("See all", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
    }

    // ---- C: no Home; Yarn opens on the tab you choose ----------------------------------------------

    @Test fun cStartTab() = shot(true, "C1_open_on_personal_dark") {
        Frame(listOf(chip("Personal", 2), chip("OTPs", 1), chip("Banks & payments", 1), chip("Offers"), chip("Spam", 3), chip("All")), 0) {
            Rows(listOf(karan, mom, priya))
        }
    }

    @Test fun cSetting() = shot(true, "C2_open_on_setting_dark") {
        Frame(listOf(chip("Personal", 2), chip("OTPs", 1), chip("Banks & payments", 1), chip("Offers"), chip("Spam", 3), chip("All")), 0, fab = false) {
            Rows(listOf(karan, mom, priya))
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
            Surface(
                shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp).fillMaxWidth(),
            ) {
                Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 12.dp)) {
                    Text("When Yarn opens, show", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(10.dp))
                    listOf("Personal" to true, "OTPs" to false, "Banks & payments" to false, "All messages" to false, "The tab I used last" to false).forEach { (t, on) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = on, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(t, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) { TextButton(onClick = {}) { Text("Done") } }
                }
            }
        }
    }

    // ---- What goes where -------------------------------------------------------------------------

    @Test fun banksTab() = shot(true, "D1_banks_tab_dark") {
        Frame(aChips, 3) { Rows(listOf(hdfc, paytm, airtel, cdsl, item(12, "Myntra", "Refund of Rs 1,299 for your return has been initiated to your original payment method.", "BANKING", 0, "AX-MYNTRA-S", true, InboxGroup.UPDATES))) }
    }

    @Test fun allTab() = shot(true, "D2_all_tab_dark") {
        Frame(aChips, 6) { Rows(listOf(karan, sbiOtp, hdfc, mom, airtel, paytm, blueDart, priya, cdsl, zepto, irctc)) }
    }
}
