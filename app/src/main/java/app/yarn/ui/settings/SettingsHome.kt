package app.yarn.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Storefront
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.yarn.BuildConfig
import app.yarn.R
import app.yarn.billing.Access
import app.yarn.data.prefs.AppSettings
import app.yarn.data.prefs.ThemeMode
import app.yarn.data.prefs.sortingOn
import app.yarn.data.repo.Cleaner

/*
 * The settings home, top to bottom: Yarn Pro, a search box, the folders as round buttons, a few quick
 * switches, then every settings page as one line each. No hint text under the names: the names say
 * what's inside, and search finds the rest.
 */

private val PRO_GRADIENT = Brush.linearGradient(listOf(Color(0xFF1466F0), Color(0xFF7C5CFF)))

/**
 * How the settings home draws its icons and Yarn Pro: [COLOUR] (a coloured tile per line), [PLAIN] (icons in
 * the text colour, as on every settings page), [ACCENT] (icons in the app's accent) or [SOFT] (grey tiles).
 */
enum class HomeLook { COLOUR, PLAIN, ACCENT, SOFT }

/** Where Yarn Pro sits: a card under your name, a button by the close button, or a tag after your name. */
enum class ProPlace { CARD, BUTTON, NAME }

/** The settings home's look, and whether its lines sit a little closer together. Yarn uses one accent, a little closer. */
data class HomeStyle(val look: HomeLook = HomeLook.COLOUR, val dense: Boolean = false, val pro: ProPlace = ProPlace.NAME, val searchIcon: Boolean = true)

val LocalHomeStyle = androidx.compose.runtime.staticCompositionLocalOf { HomeStyle(HomeLook.ACCENT, dense = true) }

/** Yarn Pro on top: the trial's days left, how it was bought, or an invitation on the free plan. */
@Composable
fun ProBanner(plan: Access?, onClick: () -> Unit) {
    plan ?: return
    if (LocalHomeStyle.current.pro != ProPlace.CARD) return
    val (title, sub) = when (plan) {
        is Access.Trial -> stringResource(R.string.pro_row_title) to pluralStringResource(R.plurals.pro_banner_trial, plan.daysLeft, plan.daysLeft)
        is Access.Pro -> stringResource(R.string.pro_row_title) to when {
            plan.lifetime -> stringResource(R.string.pro_banner_lifetime)
            plan.until != null -> stringResource(R.string.pro_banner_until, app.yarn.ui.paywall.proUntil(plan.until))
            else -> stringResource(R.string.pro_banner_active)
        }
        is Access.Free -> if (plan.pending) stringResource(R.string.plan_pending_title) to stringResource(R.string.plan_pending_sub)
            else stringResource(R.string.pro_get) to stringResource(R.string.pro_banner_free)
    }
    val style = LocalHomeStyle.current
    val scheme = MaterialTheme.colorScheme
    // Gradient and white text when colourful; otherwise a quiet card with Pro's badge in the accent.
    val (bg, fg, iconTint) = when (style.look) {
        HomeLook.COLOUR -> Triple(null, Color.White, Color.White)
        HomeLook.ACCENT -> Triple(scheme.primaryContainer, scheme.onPrimaryContainer, scheme.onPrimaryContainer)
        HomeLook.PLAIN, HomeLook.SOFT -> Triple(settingsCardColor(), scheme.onSurface, scheme.primary)
    }
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .then(if (bg == null) Modifier.background(PRO_GRADIENT) else Modifier.background(bg))
            .then(if (style.look == HomeLook.SOFT) Modifier.border(1.dp, scheme.primary.copy(alpha = 0.5f), shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = if (style.dense) 9.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.WorkspacePremium, null, Modifier.size(22.dp), tint = iconTint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = fg)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = fg.copy(alpha = if (bg == null) 1f else 0.6f))
    }
}

/** What the short Yarn Pro button or tag says: Pro, the trial's days, a payment pending, or Get Pro. */
@Composable
private fun proShort(plan: Access): String = when (plan) {
    is Access.Trial -> pluralStringResource(R.plurals.pro_chip_trial, plan.daysLeft, plan.daysLeft)
    is Access.Pro -> stringResource(R.string.pro_chip)
    is Access.Free -> stringResource(if (plan.pending) R.string.pro_chip_pending else R.string.pro_chip_get)
}

/** Yarn Pro as a small button at the top right, by the close button. A tap opens Yarn Pro. */
@Composable
fun ProButton(plan: Access?, onClick: () -> Unit) {
    plan ?: return
    val scheme = MaterialTheme.colorScheme
    // Pro and the trial: quiet. Yarn Free: the accent, as an invitation.
    val (bg, fg) = if (plan is Access.Free && !plan.pending) scheme.primary to scheme.onPrimary else scheme.primaryContainer to scheme.onPrimaryContainer
    Row(
        Modifier.height(32.dp).clip(CircleShape).background(bg)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.pro_row_title), onClick = onClick)
            .padding(start = 10.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.WorkspacePremium, null, Modifier.size(16.dp), tint = fg)
        Spacer(Modifier.width(5.dp))
        Text(proShort(plan), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
    }
}

/** Yarn Pro as a small tag right after your name. A tap opens Yarn Pro. */
@Composable
fun ProNameTag(plan: Access?, onClick: () -> Unit) {
    plan ?: return
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.clip(RoundedCornerShape(6.dp)).background(scheme.primary)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.pro_row_title), onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.WorkspacePremium, null, Modifier.size(12.dp), tint = scheme.onPrimary)
        Spacer(Modifier.width(3.dp))
        Text(proShort(plan).uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = scheme.onPrimary, maxLines = 1)
    }
}

/** A search box that isn't one yet: a tap turns the page into settings search. */
@Composable
fun SearchSettingsBox(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(if (LocalHomeStyle.current.dense) 42.dp else 44.dp).clip(CircleShape).background(settingsCardColor())
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.search_settings), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Where the folders and "read all" go, as the profile page opens them. */
enum class Folder { STARRED, ARCHIVED, SPAM, BIN, READ_ALL }

/** The folders as a row of round buttons. */
@Composable
fun FolderButtons(hasUnread: Boolean, onOpen: (Folder) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(settingsCardColor()).padding(vertical = if (LocalHomeStyle.current.dense) 14.dp else 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        FolderButton(Icons.Outlined.StarOutline, stringResource(R.string.starred), Color(0xFFFF9500)) { onOpen(Folder.STARRED) }
        FolderButton(Icons.Outlined.Archive, stringResource(R.string.archived), Color(0xFF0FA3B1)) { onOpen(Folder.ARCHIVED) }
        FolderButton(Icons.Outlined.GppMaybe, stringResource(R.string.verdict_spam), Color(0xFFF2453D)) { onOpen(Folder.SPAM) }
        FolderButton(Icons.Outlined.DeleteOutline, stringResource(R.string.folder_bin), Color(0xFF8E8E93)) { onOpen(Folder.BIN) }
        FolderButton(Icons.Outlined.DoneAll, stringResource(R.string.read_all), Color(0xFF1466F0), enabled = hasUnread) { onOpen(Folder.READ_ALL) }
    }
}

@Composable
private fun FolderButton(icon: ImageVector, label: String, color: Color, enabled: Boolean = true, onClick: () -> Unit) {
    val alpha = if (enabled) 1f else 0.38f
    val style = LocalHomeStyle.current
    val (circle, tint) = when (style.look) {
        HomeLook.COLOUR -> color.copy(alpha = 0.16f * alpha) to color.copy(alpha = alpha)
        HomeLook.ACCENT -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f * alpha) to MaterialTheme.colorScheme.primary.copy(alpha = alpha)
        HomeLook.PLAIN, HomeLook.SOFT -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f * alpha) to MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f * alpha)
    }
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(if (style.dense) 40.dp else 38.dp).clip(CircleShape).background(circle), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = tint)
        }
        Text(
            label, style = MaterialTheme.typography.labelMedium, maxLines = 1,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha), modifier = Modifier.padding(top = if (style.dense) 6.dp else 4.dp),
        )
    }
}

/** A section's name above its card. */
@Composable
fun HomeHeader(text: String) {
    val style = LocalHomeStyle.current
    val quiet = style.look == HomeLook.PLAIN || style.look == HomeLook.SOFT
    Text(
        text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
        color = if (quiet) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, top = if (style.dense) 18.dp else 12.dp, bottom = if (style.dense) 8.dp else 6.dp).semantics { heading() },
    )
}

@Composable
fun HomeCard(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(settingsCardColor()).padding(vertical = 2.dp), content = content)

@Composable
private fun ColourTile(icon: ImageVector, color: Color) {
    val style = LocalHomeStyle.current
    val size = if (style.dense) 27.dp else 28.dp
    when (style.look) {
        HomeLook.COLOUR -> Box(Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(color), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(17.dp), tint = Color.White)
        }
        HomeLook.SOFT -> Box(Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f))
        }
        HomeLook.PLAIN, HomeLook.ACCENT -> Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            val tint = if (style.look == HomeLook.ACCENT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
            Icon(icon, null, Modifier.size(22.dp), tint = tint)
        }
    }
}

@Composable
private fun HomeDivider() = HorizontalDivider(Modifier.padding(start = 54.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

@Composable
private fun lineHeight() = if (LocalHomeStyle.current.dense) 44.dp else 46.dp

/** One line per page: a coloured tile, the name, what it's set to, a chevron. */
@Composable
fun HomeLine(icon: ImageVector, color: Color, title: String, value: String? = null, divider: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = lineHeight()).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ColourTile(icon, color)
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        value?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
        Icon(Icons.Outlined.ChevronRight, null, Modifier.padding(start = 4.dp).size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
    }
    if (divider) HomeDivider()
}

/** A quick switch; with [locked], a PRO tag instead and a tap opens Yarn Pro. */
@Composable
private fun QuickSwitch(icon: ImageVector, color: Color, title: String, checked: Boolean, locked: Boolean = false, divider: Boolean = true, onLocked: () -> Unit = {}, onChange: (Boolean) -> Unit) {
    val row = if (locked) Modifier.clickable(role = Role.Button, onClick = onLocked)
    else Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange)
    Row(Modifier.fillMaxWidth().heightIn(min = lineHeight()).then(row).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        ColourTile(icon, color)
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (locked) app.yarn.ui.paywall.ProBadge() else Switch(checked = checked, onCheckedChange = null, modifier = Modifier.scale(0.8f))
    }
    if (divider) HomeDivider()
}

/** Auto clean-up as one switch: on clears codes after a day and offers after 30 days; off keeps everything. */
fun withAutoClean(s: AppSettings, on: Boolean): AppSettings =
    if (on) s.copy(otpAutoDeleteMinutes = s.otpAutoDeleteMinutes.takeIf { it > 0 } ?: 1440, promoAutoDeleteDays = s.promoAutoDeleteDays.takeIf { it > 0 } ?: 30)
    else s.copy(otpAutoDeleteMinutes = 0, promoAutoDeleteDays = 0, spamAutoDeleteDays = 0)

/** Smart sorting as one switch; turning it on also turns on the smart features it needs. */
fun withSorting(s: AppSettings, on: Boolean): AppSettings = if (on) s.copy(autoCategorize = true, aiEnabled = true) else s.copy(autoCategorize = false)

/**
 * The switches people reach for most: dark theme and app lock, and Pro's smart sorting and auto
 * clean-up. [dark] is what the screen shows now, so "follow the phone" counts as whichever it is.
 */
@Composable
fun QuickSwitches(s: AppSettings, dark: Boolean, pro: Boolean, onUpdate: ((AppSettings) -> AppSettings) -> Unit, onPro: () -> Unit) {
    HomeCard {
        QuickSwitch(Icons.Outlined.DarkMode, Color(0xFF4F5BD5), stringResource(R.string.dark_theme), dark) { v ->
            onUpdate { it.copy(theme = if (v) ThemeMode.DARK else ThemeMode.LIGHT) }
        }
        QuickSwitch(Icons.Outlined.Lock, Color(0xFF7C5CFF), stringResource(R.string.app_lock), s.appLock) { v -> onUpdate { it.copy(appLock = v) } }
        QuickSwitch(Icons.Outlined.Category, Color(0xFF1466F0), stringResource(R.string.smart_sorting), s.sortingOn) { v -> onUpdate { withSorting(it, v) } }
        QuickSwitch(
            Icons.Outlined.AutoDelete, Color(0xFF00A86B), stringResource(R.string.auto_clean), pro && Cleaner.isAutoCleanOn(s),
            locked = !pro, divider = false, onLocked = onPro,
        ) { v -> onUpdate { withAutoClean(it, v) } }
    }
}

/** Every settings page, one line each, then help and about. */
@Composable
fun SettingsList(s: AppSettings, pro: Boolean, onOpen: (SettingsPage) -> Unit, onHelp: () -> Unit) {
    @Composable fun line(page: SettingsPage, icon: ImageVector, color: Color, value: String? = null, divider: Boolean = true) =
        HomeLine(icon, color, stringResource(page.title), value, divider) { onOpen(page) }
    HomeCard {
        line(SettingsPage.AI, Icons.Outlined.Category, Color(0xFF1466F0), stringResource(if (s.sortingOn) R.string.on else R.string.off))
        line(SettingsPage.NOTIFICATIONS, Icons.Outlined.Notifications, Color(0xFFFF9500))
        line(SettingsPage.BLOCKED, Icons.Outlined.GppGood, Color(0xFFF2453D))
        line(SettingsPage.MESSAGING, Icons.AutoMirrored.Outlined.Send, Color(0xFF34C759))
        line(SettingsPage.APPEARANCE, Icons.Outlined.Palette, Color(0xFF7C5CFF), themeLabel(s.theme))
        line(SettingsPage.PRIVACY, Icons.Outlined.Lock, Color(0xFF0FA3B1))
        line(SettingsPage.BACKUP, Icons.Outlined.Backup, Color(0xFFFF9500))
        line(SettingsPage.CLEANUP, Icons.Outlined.CleaningServices, Color(0xFF00A86B), if (pro && Cleaner.isAutoCleanOn(s)) stringResource(R.string.auto) else null)
        line(SettingsPage.LOGOS, Icons.Outlined.Storefront, Color(0xFFE8457C), divider = false)
    }
    Spacer(Modifier.height(if (LocalHomeStyle.current.dense) 7.dp else 8.dp))
    HomeCard {
        HomeLine(Icons.AutoMirrored.Outlined.HelpOutline, Color(0xFF0FA3B1), stringResource(R.string.help_feedback), onClick = onHelp)
        HomeLine(Icons.Outlined.Info, Color(0xFF8E8E93), stringResource(R.string.about_yarn), BuildConfig.VERSION_NAME, divider = false) { onOpen(SettingsPage.ABOUT) }
    }
}
