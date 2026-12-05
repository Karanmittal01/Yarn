package app.yarn.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Quickreply
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.yarn.data.prefs.ThemeMode
import app.yarn.ui.settings.settingsCardColor
import app.yarn.ui.settings.settingsPageColor
import app.yarn.ui.theme.YarnTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Three ways the settings page could look, for choosing one (not wired into the app). All three sort
 * settings by what people look for, with one line per row and no hint text under the titles.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h1700dp-xxhdpi")
class SettingsMockupsTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun shot(dark: Boolean, name: String, screenLine: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { YarnTheme(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) { content() } }
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        // Trimmed to the page's content, with a little margin below it.
        val bg = bmp.getPixel(4, bmp.height - 4)
        var bottom = bmp.height - 1
        while (bottom > 0 && (0 until bmp.width step 7).all { bmp.getPixel(it, bottom) == bg }) bottom--
        val trimmed = Bitmap.createBitmap(bmp, 0, 0, bmp.width, minOf(bmp.height, bottom + 60)).copy(Bitmap.Config.ARGB_8888, true)
        if (screenLine) {
            // Where a typical phone's first screen ends (891dp tall), so the length can be judged.
            val density = compose.activity.resources.displayMetrics.density
            val y = 891 * density
            val paint = android.graphics.Paint().apply {
                color = android.graphics.Color.rgb(255, 64, 129); strokeWidth = 2.5f * density
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(10 * density, 6 * density), 0f)
            }
            val canvas = android.graphics.Canvas(trimmed)
            canvas.drawLine(0f, y, trimmed.width.toFloat(), y, paint)
            val label = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(255, 64, 129); textSize = 12 * density; isFakeBoldText = true
            }
            canvas.drawText("first screen ends here", trimmed.width - label.measureText("first screen ends here") - 8 * density, y - 6 * density, label)
        }
        val out = File("build/ui-snapshots/settings-mockups").apply { mkdirs() }
        File(out, "$name.png").outputStream().use { trimmed.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // ---- Shared pieces ------------------------------------------------------------------------

    private val purple = Color(0xFF7C5CFF)
    private val red = Color(0xFFF2453D)
    private val green = Color(0xFF34C759)
    private val blue = Color(0xFF1466F0)
    private val teal = Color(0xFF0FA3B1)
    private val emerald = Color(0xFF00A86B)
    private val orange = Color(0xFFFF9500)
    private val pink = Color(0xFFE8457C)
    private val grey = Color(0xFF8E8E93)
    private val indigo = Color(0xFF4F5BD5)

    @Composable private fun Page(content: @Composable ColumnScope.() -> Unit) {
        androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = settingsPageColor(), contentColor = MaterialTheme.colorScheme.onSurface) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), content = content)
        }
    }

    @Composable private fun TopBar(search: Boolean = true) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 4.dp))
            if (search) Icon(Icons.Outlined.Search, null, Modifier.padding(end = 18.dp).size(24.dp))
            Icon(Icons.Filled.Close, null, Modifier.padding(end = 4.dp).size(24.dp))
        }
    }

    @Composable private fun SearchPill(text: String = "Search settings") {
        Row(
            Modifier.fillMaxWidth().height(50.dp).clip(CircleShape).background(settingsCardColor()).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    @Composable private fun Avatar(size: Int = 52) {
        Box(Modifier.size(size.dp).clip(CircleShape).background(Color(0xFFF49AC1)), contentAlignment = Alignment.Center) {
            Text("K", fontSize = (size * 0.42).sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF5A1E38))
        }
    }

    @Composable private fun Profile() {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(settingsCardColor()).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar()
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Karan Mittal", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("+91 99100 22334 · Airtel", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Outlined.Edit, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    @Composable private fun ProBanner() {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1466F0), Color(0xFF7C5CFF))))
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.WorkspacePremium, null, Modifier.size(26.dp), tint = Color.White)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Yarn Pro", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text("Lifetime · every feature unlocked", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = Color.White)
        }
    }

    @Composable private fun Tile(icon: ImageVector, color: Color, size: Int = 34) {
        Box(Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.3).dp)).background(color), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size((size * 0.58).dp), tint = Color.White)
        }
    }

    @Composable private fun Card(content: @Composable ColumnScope.() -> Unit) =
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(settingsCardColor()).padding(vertical = 4.dp), content = content)

    @Composable private fun Header(text: String) = Text(
        text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp),
    )

    /** One line per setting: a coloured tile, the name, its current value, a chevron. */
    @Composable private fun Line(icon: ImageVector, color: Color, title: String, value: String? = null, divider: Boolean = true) {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Tile(icon, color, 32)
            Spacer(Modifier.width(14.dp))
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp), modifier = Modifier.weight(1f))
            value?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Icon(Icons.Outlined.ChevronRight, null, Modifier.padding(start = 4.dp).size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
        }
        if (divider) HorizontalDivider(Modifier.padding(start = 60.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    }

    @Composable private fun SwitchLine(icon: ImageVector, color: Color, title: String, on: Boolean, divider: Boolean = true) {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Tile(icon, color, 32)
            Spacer(Modifier.width(14.dp))
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp), modifier = Modifier.weight(1f))
            Switch(checked = on, onCheckedChange = null)
        }
        if (divider) HorizontalDivider(Modifier.padding(start = 60.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    }

    /** The folders and quick actions as a row of round buttons, instead of six list rows. */
    @Composable private fun Folders() {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(settingsCardColor()).padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            listOf(
                Triple(Icons.Outlined.StarOutline, "Starred", orange),
                Triple(Icons.Outlined.Archive, "Archived", teal),
                Triple(Icons.Outlined.GppMaybe, "Spam", red),
                Triple(Icons.Outlined.DeleteOutline, "Bin", grey),
                Triple(Icons.Outlined.DoneAll, "Read all", blue),
            ).forEach { (icon, label, color) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Icon(icon, null, Modifier.size(24.dp), tint = color)
                    }
                    Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }

    @Composable private fun Footer() = Text(
        "Your messages stay on this phone", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
    )

    // ---- A: one clean list, grouped by what you're looking for --------------------------------

    @Composable private fun OptionA() = Page {
        TopBar(search = false)
        SearchPill()
        Spacer(Modifier.height(12.dp))
        Profile()
        Spacer(Modifier.height(10.dp))
        ProBanner()
        Spacer(Modifier.height(10.dp))
        Folders()
        Header("Inbox")
        Card {
            Line(Icons.Outlined.Category, blue, "Tabs & sorting", "On")
            Line(Icons.Outlined.GppGood, red, "Spam & blocking")
            Line(Icons.Outlined.Storefront, pink, "Business logos")
            Line(Icons.Outlined.CleaningServices, emerald, "Clean-up", "Auto", divider = false)
        }
        Header("Chats")
        Card {
            Line(Icons.Outlined.Notifications, orange, "Notifications")
            Line(Icons.AutoMirrored.Outlined.Send, green, "Sending & delivery")
            Line(Icons.Outlined.Quickreply, teal, "Smart replies & translation")
            Line(Icons.Outlined.SimCard, indigo, "SIM cards & MMS", divider = false)
        }
        Header("Look & feel")
        Card {
            Line(Icons.Outlined.Palette, purple, "Theme & colours", "System")
            Line(Icons.Outlined.Wallpaper, pink, "Chat wallpaper")
            Line(Icons.Outlined.FormatSize, blue, "Text size", "Default")
            Line(Icons.Outlined.Language, teal, "Language", "English", divider = false)
        }
        Header("Privacy & backup")
        Card {
            Line(Icons.Outlined.Lock, teal, "App lock", "Off")
            Line(Icons.Outlined.Backup, orange, "Backup & restore", "Daily", divider = false)
        }
        Header("Help")
        Card {
            Line(Icons.AutoMirrored.Outlined.HelpOutline, green, "Help & feedback")
            Line(Icons.Outlined.Info, grey, "About Yarn", "0.1.6100", divider = false)
        }
        Footer()
    }

    // ---- B: a grid of big tiles --------------------------------------------------------------

    @Composable private fun GridTile(icon: ImageVector, color: Color, title: String, value: String?, modifier: Modifier) {
        Column(
            modifier.clip(RoundedCornerShape(22.dp)).background(settingsCardColor()).padding(14.dp),
        ) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(24.dp), tint = color)
            }
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(value ?: " ", style = MaterialTheme.typography.bodySmall, color = color, modifier = Modifier.padding(top = 2.dp))
        }
    }

    @Composable private fun OptionB() = Page {
        TopBar()
        Profile()
        Spacer(Modifier.height(10.dp))
        ProBanner()
        Spacer(Modifier.height(10.dp))
        Folders()
        Header("Settings")
        val tiles = listOf(
            listOf(Triple(Icons.Outlined.Category, blue, "Tabs & sorting") to "On", Triple(Icons.Outlined.Notifications, orange, "Notifications") to "Sound on"),
            listOf(Triple(Icons.Outlined.GppGood, red, "Spam & blocking") to "Medium", Triple(Icons.Outlined.Palette, purple, "Look & feel") to "System"),
            listOf(Triple(Icons.AutoMirrored.Outlined.Send, green, "Chats & SIMs") to "2 SIMs", Triple(Icons.Outlined.AutoAwesome, teal, "Smart replies") to "On"),
            listOf(Triple(Icons.Outlined.Lock, indigo, "Privacy & lock") to "Off", Triple(Icons.Outlined.Backup, emerald, "Backup & clean-up") to "Daily"),
        )
        tiles.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (t, value) -> GridTile(t.first, t.second, t.third, value, Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Card {
            Line(Icons.Outlined.Storefront, pink, "Request missing logos")
            Line(Icons.AutoMirrored.Outlined.HelpOutline, green, "Help & feedback")
            Line(Icons.Outlined.Info, grey, "About Yarn", "0.1.6100", divider = false)
        }
        Footer()
    }

    // ---- C: search first, the switches people change most, then everything else ----------------

    @Composable private fun Chip(text: String) {
        Text(
            text, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.clip(CircleShape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }

    @Composable private fun OptionC() = Page {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(40)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Karan Mittal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Yarn Pro · Lifetime", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Icon(Icons.Filled.Close, null, Modifier.size(24.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text("What do you want to change?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
        SearchPill("Try \"dark mode\" or \"OTP\"")
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Ringtone"); Chip("Text size"); Chip("Spam filter")
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Backup"); Chip("Swipe actions"); Chip("SIM")
        }
        Header("Quick switches")
        Card {
            SwitchLine(Icons.Outlined.DarkMode, indigo, "Dark theme", true)
            SwitchLine(Icons.Outlined.Visibility, orange, "Show message in notifications", true)
            SwitchLine(Icons.Outlined.Quickreply, teal, "Smart replies", true)
            SwitchLine(Icons.Outlined.Lock, purple, "App lock", false, divider = false)
        }
        Header("All settings")
        Card {
            Line(Icons.Outlined.Category, blue, "Tabs & sorting")
            Line(Icons.Outlined.Notifications, orange, "Notifications")
            Line(Icons.Outlined.GppGood, red, "Spam & blocking")
            Line(Icons.AutoMirrored.Outlined.Send, green, "Chats, SIMs & MMS")
            Line(Icons.Outlined.Palette, purple, "Look & feel")
            Line(Icons.Outlined.Backup, emerald, "Backup & clean-up")
            Line(Icons.AutoMirrored.Outlined.HelpOutline, teal, "Help & feedback")
            Line(Icons.Outlined.Info, grey, "About Yarn", divider = false)
        }
        Header("Your messages")
        Card {
            Line(Icons.Outlined.StarOutline, orange, "Starred")
            Line(Icons.Outlined.Archive, teal, "Archived")
            Line(Icons.Outlined.GppMaybe, red, "Spam")
            Line(Icons.Outlined.DeleteOutline, grey, "Recycle bin")
            Line(Icons.Outlined.Block, grey, "Blocked", divider = false)
        }
        Footer()
    }

    // ---- Round two: Pro at the top, search, quick switches, about 1.5 screens long --------------

    /** The profile and Yarn Pro as one card, like a membership card. */
    @Composable private fun MemberCard() {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1466F0), Color(0xFF7C5CFF))))
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)).padding(3.dp)) { Avatar(50) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Karan Mittal", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text("+91 99100 22334 · Airtel", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
                }
                Icon(Icons.Outlined.Edit, null, Modifier.size(20.dp), tint = Color.White.copy(alpha = 0.85f))
            }
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.WorkspacePremium, null, Modifier.size(22.dp), tint = Color.White)
                Spacer(Modifier.width(10.dp))
                Text("Yarn Pro", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                Text("  ·  Lifetime", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.ChevronRight, null, tint = Color.White)
            }
        }
    }

    /** A quick switch as a tile, like the phone's own quick settings: filled when on. */
    @Composable private fun QuickTile(icon: ImageVector, title: String, on: Boolean, modifier: Modifier) {
        val c = MaterialTheme.colorScheme
        Column(
            modifier.clip(RoundedCornerShape(20.dp)).background(if (on) c.primaryContainer else settingsCardColor()).padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(if (on) c.primary else c.surfaceVariant), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(20.dp), tint = if (on) c.onPrimary else c.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, color = if (on) c.onPrimaryContainer else c.onSurface)
            Text(if (on) "On" else "Off", style = MaterialTheme.typography.labelMedium, color = if (on) c.onPrimaryContainer.copy(alpha = 0.75f) else c.onSurfaceVariant)
        }
    }

    // D: membership card, search, six quick tiles, folders, then every setting in one card.
    @Composable private fun OptionD() = Page {
        TopBar(search = false)
        MemberCard()
        Spacer(Modifier.height(12.dp))
        SearchPill()
        Header("Quick switches")
        val tiles = listOf(
            listOf(Triple(Icons.Outlined.DarkMode, "Dark theme", true), Triple(Icons.Outlined.Lock, "App lock", false), Triple(Icons.Outlined.Visibility, "Previews", true)),
            listOf(Triple(Icons.Outlined.Quickreply, "Smart replies", true), Triple(Icons.Outlined.DoneAll, "Delivery ticks", true), Triple(Icons.Outlined.AutoDelete, "Clean OTPs", true)),
        )
        tiles.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (icon, title, on) -> QuickTile(icon, title, on, Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Folders()
        Header("All settings")
        Card {
            Line(Icons.Outlined.Category, blue, "Tabs & sorting", "On")
            Line(Icons.Outlined.Notifications, orange, "Notifications")
            Line(Icons.Outlined.GppGood, red, "Spam & blocking")
            Line(Icons.AutoMirrored.Outlined.Send, green, "Chats, SIMs & MMS")
            Line(Icons.Outlined.Palette, purple, "Look & feel", "System")
            Line(Icons.Outlined.Backup, emerald, "Backup & clean-up", "Daily")
            Line(Icons.AutoMirrored.Outlined.HelpOutline, teal, "Help & feedback")
            Line(Icons.Outlined.Info, grey, "About Yarn", "0.1.6100", divider = false)
        }
        Footer()
    }

    /** A setting as a small two-column tile: icon and name on one line. */
    @Composable private fun SmallTile(icon: ImageVector, color: Color, title: String, modifier: Modifier) {
        Row(
            modifier.height(58.dp).clip(RoundedCornerShape(18.dp)).background(settingsCardColor()).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tile(icon, color, 30)
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp), fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }

    // E: Pro banner first, search, four switches, settings as a compact two-column grid.
    @Composable private fun OptionE() = Page {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(38)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Karan Mittal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("+91 99100 22334", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Filled.Close, null, Modifier.size(24.dp))
        }
        Spacer(Modifier.height(6.dp))
        ProBanner()
        Spacer(Modifier.height(12.dp))
        SearchPill()
        Spacer(Modifier.height(12.dp))
        Folders()
        Header("Quick switches")
        Card {
            SwitchLine(Icons.Outlined.DarkMode, indigo, "Dark theme", true)
            SwitchLine(Icons.Outlined.Lock, purple, "App lock", false)
            SwitchLine(Icons.Outlined.Visibility, orange, "Show messages in notifications", true)
            SwitchLine(Icons.Outlined.Quickreply, teal, "Smart replies", true, divider = false)
        }
        Header("Settings")
        val grid = listOf(
            Triple(Icons.Outlined.Category, blue, "Tabs & sorting") to Triple(Icons.Outlined.Notifications, orange, "Notifications"),
            Triple(Icons.Outlined.GppGood, red, "Spam & blocking") to Triple(Icons.AutoMirrored.Outlined.Send, green, "Chats & SIMs"),
            Triple(Icons.Outlined.Palette, purple, "Look & feel") to Triple(Icons.Outlined.Backup, emerald, "Backup"),
            Triple(Icons.Outlined.CleaningServices, emerald, "Clean-up") to Triple(Icons.Outlined.Storefront, pink, "Logos"),
            Triple(Icons.AutoMirrored.Outlined.HelpOutline, teal, "Help") to Triple(Icons.Outlined.Info, grey, "About"),
        )
        grid.forEach { (a, b) ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallTile(a.first, a.second, a.third, Modifier.weight(1f))
                SmallTile(b.first, b.second, b.third, Modifier.weight(1f))
            }
        }
        Footer()
    }

    // F: each section opens with its most-used switch, then the rest of it one tap away.
    @Composable private fun OptionF() = Page {
        TopBar(search = false)
        MemberCard()
        Spacer(Modifier.height(12.dp))
        SearchPill()
        Spacer(Modifier.height(12.dp))
        Folders()
        Header("Look & feel")
        Card {
            SwitchLine(Icons.Outlined.DarkMode, indigo, "Dark theme", true)
            Line(Icons.Outlined.Palette, purple, "Colours, wallpaper & text size", divider = false)
        }
        Header("Notifications")
        Card {
            SwitchLine(Icons.Outlined.Visibility, orange, "Show messages in notifications", true)
            Line(Icons.Outlined.Notifications, orange, "Sounds & alerts for each tab", divider = false)
        }
        Header("Inbox & chats")
        Card {
            SwitchLine(Icons.Outlined.Quickreply, teal, "Smart replies", true)
            Line(Icons.Outlined.Category, blue, "Tabs & sorting", "On")
            Line(Icons.Outlined.GppGood, red, "Spam & blocking")
            Line(Icons.AutoMirrored.Outlined.Send, green, "Sending, SIMs & MMS", divider = false)
        }
        Header("Privacy & backup")
        Card {
            SwitchLine(Icons.Outlined.Lock, purple, "App lock", false)
            Line(Icons.Outlined.Backup, emerald, "Backup & clean-up", "Daily", divider = false)
        }
        Spacer(Modifier.height(12.dp))
        Card {
            Line(Icons.AutoMirrored.Outlined.HelpOutline, teal, "Help & feedback")
            Line(Icons.Outlined.Info, grey, "About Yarn", "0.1.6100", divider = false)
        }
        Footer()
    }

    // G: E with its settings as a list instead of a grid.
    @Composable private fun OptionG() = Page {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(38)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Karan Mittal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("+91 99100 22334", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Filled.Close, null, Modifier.size(24.dp))
        }
        Spacer(Modifier.height(6.dp))
        ProBanner()
        Spacer(Modifier.height(12.dp))
        SearchPill()
        Spacer(Modifier.height(12.dp))
        Folders()
        Header("Quick switches")
        Card {
            SwitchLine(Icons.Outlined.DarkMode, indigo, "Dark theme", true)
            SwitchLine(Icons.Outlined.Lock, purple, "App lock", false)
            SwitchLine(Icons.Outlined.Visibility, orange, "Show messages in notifications", true)
            SwitchLine(Icons.Outlined.Quickreply, teal, "Smart replies", true, divider = false)
        }
        Header("Settings")
        Card {
            Line(Icons.Outlined.Category, blue, "Tabs & sorting", "On")
            Line(Icons.Outlined.Notifications, orange, "Notifications")
            Line(Icons.Outlined.GppGood, red, "Spam & blocking")
            Line(Icons.AutoMirrored.Outlined.Send, green, "Chats, SIMs & MMS")
            Line(Icons.Outlined.Palette, purple, "Look & feel", "System")
            Line(Icons.Outlined.Backup, emerald, "Backup & clean-up", "Daily")
            Line(Icons.Outlined.Storefront, pink, "Business logos", divider = false)
        }
        Spacer(Modifier.height(12.dp))
        Card {
            Line(Icons.AutoMirrored.Outlined.HelpOutline, teal, "Help & feedback")
            Line(Icons.Outlined.Info, grey, "About Yarn", "0.1.6100", divider = false)
        }
        Footer()
    }

    @Test fun optionG() = shot(true, "G_switches_list_dark", screenLine = true) { OptionG() }
    @Test fun optionGLight() = shot(false, "G_switches_list_light", screenLine = true) { OptionG() }
    @Test fun optionD() = shot(true, "D_card_tiles_dark", screenLine = true) { OptionD() }
    @Test fun optionDLight() = shot(false, "D_card_tiles_light", screenLine = true) { OptionD() }
    @Test fun optionE() = shot(true, "E_switches_grid_dark", screenLine = true) { OptionE() }
    @Test fun optionF() = shot(true, "F_sections_dark", screenLine = true) { OptionF() }

    @Test fun optionA() = shot(true, "A_list_dark") { OptionA() }
    @Test fun optionALight() = shot(false, "A_list_light") { OptionA() }
    @Test fun optionB() = shot(true, "B_tiles_dark") { OptionB() }
    @Test fun optionC() = shot(true, "C_search_first_dark") { OptionC() }
}
