package app.yarn.ui.inbox

import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Storefront
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.yarn.R
import app.yarn.ui.settings.SettingsPage

/**
 * One thing settings search can find, in the words the app shows: its [title], where it lives ([place]:
 * the page it's on, or null for a page of its own), other words people may type for it ([also]), and
 * where a tap goes ([target]; null opens Help and feedback).
 */
internal data class SettingHit(val title: String, val place: String?, val also: String, val target: InboxDestination?)

internal object SettingsSearch {
    /**
     * The settings matching [query], best first: titles that start with it, then titles with a word
     * starting with each word typed, then other words for them and the page's name. Every word typed has
     * to start a word somewhere ("lock" finds App lock, not Block screenshots).
     */
    fun find(query: String, all: List<SettingHit>, limit: Int = 12): List<SettingHit> {
        val q = norm(query)
        if (q.isEmpty()) return emptyList()
        val typed = q.split(' ')
        return all.mapIndexedNotNull { i, h ->
            val title = norm(h.title)
            val titleWords = title.split(' ')
            val words = titleWords + norm(h.also).split(' ') + norm(h.place.orEmpty()).split(' ')
            if (!typed.all { t -> words.any { it.startsWith(t) } }) return@mapIndexedNotNull null
            val score = when {
                title.startsWith(q) -> 0
                typed.all { t -> titleWords.any { it.startsWith(t) } } -> 1
                else -> 2
            }
            Triple(score, i, h)
        }.sortedWith(compareBy({ it.first }, { it.second })).map { it.third }.distinctBy { it.title to it.place }.take(limit)
    }

    /** Lower case, words only (letters, digits and Hindi's vowel signs), single spaces. */
    fun norm(s: String): String = s.lowercase(java.util.Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}\\p{M}]+"), " ").trim()
}

/** A row of the index: a setting's title, where a tap goes, and English words people may search for it by. */
private class Entry(@StringRes val title: Int, val target: InboxDestination?, val also: String = "", val page: Boolean = false)

private fun at(page: SettingsPage) = InboxDestination.Setting(page)

/** Everything settings search knows, in the order it lists ties: pages first, then what's on them. */
private val INDEX = listOf(
    Entry(R.string.pro_row_title, InboxDestination.Plan, "pro subscription premium upgrade plan lifetime trial buy", page = true),
    Entry(R.string.look_feel, at(SettingsPage.APPEARANCE), "appearance look display theme", page = true),
    Entry(R.string.notifications, at(SettingsPage.NOTIFICATIONS), "alerts", page = true),
    Entry(R.string.chats_sims, at(SettingsPage.MESSAGING), "messaging sms texts sending sim mms", page = true),
    Entry(R.string.tabs_sorting, at(SettingsPage.AI), "tabs sorting categories sort smart features ai intelligence", page = true),
    Entry(R.string.smart_features, at(SettingsPage.AI), "ai intelligence on device off"),
    Entry(R.string.privacy_security, at(SettingsPage.PRIVACY), "security private", page = true),
    Entry(R.string.clean_up, at(SettingsPage.CLEANUP), "junk storage space delete old", page = true),
    Entry(R.string.spam_blocking, at(SettingsPage.BLOCKED), "spam block blocked filters scam fraud", page = true),
    Entry(R.string.backup_restore, at(SettingsPage.BACKUP), "backup google drive cloud", page = true),
    Entry(R.string.business_logos, at(SettingsPage.LOGOS), "logo logos icons business brand pictures", page = true),
    Entry(R.string.help_feedback, null, "help bug problem report contact support whatsapp email idea suggest", page = true),
    Entry(R.string.about_yarn, at(SettingsPage.ABOUT), "version licences licenses privacy policy", page = true),
    Entry(R.string.starred, InboxDestination.Starred, "saved important favourite favorite star", page = true),
    Entry(R.string.archived, InboxDestination.Archived, "archive hidden", page = true),
    Entry(R.string.recycle_bin, InboxDestination.Bin, "deleted trash bin restore undelete", page = true),
    Entry(R.string.verdict_spam, InboxDestination.Spam, "junk fraud scam", page = true),
    // Appearance
    Entry(R.string.app_language, at(SettingsPage.APPEARANCE), "language hindi english"),
    Entry(R.string.theme, at(SettingsPage.APPEARANCE), "dark mode light night black"),
    Entry(R.string.dark_theme, at(SettingsPage.APPEARANCE), "dark mode night black theme"),
    Entry(R.string.wallpaper_colours, at(SettingsPage.APPEARANCE), "material you dynamic colours colors"),
    Entry(R.string.accent_colour, at(SettingsPage.APPEARANCE), "colour color"),
    Entry(R.string.chat_wallpaper, at(SettingsPage.APPEARANCE), "background"),
        Entry(R.string.text_size, at(SettingsPage.APPEARANCE), "font bigger smaller large small"),
    Entry(R.string.swipe_right, at(SettingsPage.APPEARANCE), "gesture swipe archive"),
    Entry(R.string.swipe_left, at(SettingsPage.APPEARANCE), "gesture swipe delete"),
    // Notifications
    Entry(R.string.show_previews, at(SettingsPage.NOTIFICATIONS), "lock screen hide content private"),
    Entry(R.string.which_notify, at(SettingsPage.NOTIFICATIONS), "sound silent tabs ring mute alerts"),
    Entry(R.string.suspected_spam, at(SettingsPage.NOTIFICATIONS), "spam alerts"),
    Entry(R.string.sounds_vibration, at(SettingsPage.NOTIFICATIONS), "ringtone tone vibrate"),
    // Chats, SIMs & MMS
    Entry(R.string.undo_send, at(SettingsPage.MESSAGING), "cancel unsend"),
    Entry(R.string.delivery_reports, at(SettingsPage.MESSAGING), "delivered receipts ticks"),
    Entry(R.string.group_messaging, at(SettingsPage.MESSAGING), "mms group chat"),
    Entry(R.string.exact_alarms, at(SettingsPage.MESSAGING), "schedule later timer"),
    Entry(R.string.auto_download, at(SettingsPage.MESSAGING), "mms pictures photos media"),
    Entry(R.string.auto_download_roaming, at(SettingsPage.MESSAGING), "roaming data mms"),
    Entry(R.string.sim_cards, at(SettingsPage.MESSAGING), "dual sim default"),
    Entry(R.string.smart_replies, at(SettingsPage.MESSAGING), "suggestions quick reply"),
    Entry(R.string.translate_into, at(SettingsPage.MESSAGING), "translation language"),
    Entry(R.string.online_translation, at(SettingsPage.MESSAGING), "translate internet"),
    // Tabs & sorting
    Entry(R.string.smart_sorting, at(SettingsPage.AI), "tabs categories sort"),
    Entry(R.string.resort_all, at(SettingsPage.AI), "sort again"),
    Entry(R.string.forget_learned, at(SettingsPage.AI), "reset learning"),
    // Privacy & security
    Entry(R.string.app_lock, at(SettingsPage.PRIVACY), "fingerprint password pin biometric face lock"),
    Entry(R.string.lock_after, at(SettingsPage.PRIVACY), "timeout"),
    Entry(R.string.block_screenshots, at(SettingsPage.PRIVACY), "screenshot screen recording secure"),
    // Clean up
    Entry(R.string.verification_codes, at(SettingsPage.CLEANUP), "otp codes old delete"),
    Entry(R.string.offers_promotions, at(SettingsPage.CLEANUP), "promotions ads delete"),
    Entry(R.string.clean_automatically, at(SettingsPage.CLEANUP), "auto clean automatic delete"),
    // Spam & blocking
    Entry(R.string.spam_folder, InboxDestination.Spam, "spam junk scam"),
    Entry(R.string.block_number, at(SettingsPage.BLOCKED), "block number"),
    Entry(R.string.filter_word, at(SettingsPage.BLOCKED), "keyword words filter"),
    Entry(R.string.blocked_conversations, at(SettingsPage.BLOCKED), "blocked chats"),
    // Backup & restore
    Entry(R.string.backup_to_drive, at(SettingsPage.BACKUP), "google drive cloud"),
    Entry(R.string.back_up_daily, at(SettingsPage.BACKUP), "automatic daily backup"),
    Entry(R.string.include_media, at(SettingsPage.BACKUP), "photos videos mms"),
    Entry(R.string.restore_from_drive, at(SettingsPage.BACKUP), "restore new phone"),
    // Business logos
    Entry(R.string.logos_request_all, at(SettingsPage.LOGOS), "logo logos icons business brand pictures missing request"),
)

/** The index in the app's language. */
@Composable
private fun settingHits(): List<SettingHit> {
    val settingsWord = stringResource(R.string.settings)
    val folder = stringResource(R.string.search_folder)
    return INDEX.map { e ->
        val t = e.target
        val place = when {
            t is InboxDestination.Setting && !e.page -> stringResource(t.page.title)
            t is InboxDestination.Setting || t == null -> settingsWord
            t == InboxDestination.Plan -> null
            else -> folder
        }
        SettingHit(stringResource(e.title), place, e.also, t)
    }
}

internal fun iconFor(target: InboxDestination?): ImageVector = when (target) {
    null -> Icons.AutoMirrored.Outlined.HelpOutline
    InboxDestination.Plan -> Icons.Outlined.WorkspacePremium
    InboxDestination.Starred -> Icons.Outlined.StarOutline
    InboxDestination.Archived -> Icons.Outlined.Archive
    InboxDestination.Bin -> Icons.Outlined.DeleteOutline
    InboxDestination.Spam -> Icons.Outlined.GppMaybe
    is InboxDestination.Setting -> when (target.page) {
        SettingsPage.APPEARANCE -> Icons.Outlined.Palette
        SettingsPage.NOTIFICATIONS -> Icons.Outlined.Notifications
        SettingsPage.MESSAGING -> Icons.Outlined.Sms
        SettingsPage.AI -> Icons.Outlined.Category
        SettingsPage.PRIVACY -> Icons.Outlined.Lock
        SettingsPage.CLEANUP -> Icons.Outlined.CleaningServices
        SettingsPage.BLOCKED -> Icons.Outlined.GppGood
        SettingsPage.BACKUP -> Icons.Outlined.Backup
        SettingsPage.LOGOS -> Icons.Outlined.Storefront
        SettingsPage.ABOUT -> Icons.Outlined.Info
    }
    else -> Icons.Outlined.Settings
}

/** The search box at the top of the profile screen while searching settings. */
@Composable
internal fun SettingsSearchField(query: String, onQuery: (String) -> Unit, onClose: () -> Unit, color: Color) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp).height(52.dp).clip(RoundedCornerShape(26.dp)).background(color).padding(start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), Modifier.size(22.dp)) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(stringResource(R.string.search_settings), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            BasicTextField(
                query, onQuery, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, color = ink),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, stringResource(R.string.clear), Modifier.size(20.dp)) }
    }
}

/** What matches [query], as tappable rows; a hint before anything's typed, and a line when nothing matches. */
@Composable
internal fun SettingsSearchResults(query: String, card: Color, onOpen: (InboxDestination?) -> Unit) {
    val hits = settingHits()
    val found = remember(query, hits) { SettingsSearch.find(query, hits) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when {
        query.isBlank() -> Text(
            stringResource(R.string.settings_search_try), style = MaterialTheme.typography.bodyMedium, color = muted,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )
        found.isEmpty() -> Text(
            stringResource(R.string.settings_no_match, query.trim()), style = MaterialTheme.typography.bodyMedium, color = muted,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )
        else -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(card).padding(vertical = 4.dp)) {
            found.forEach { hit -> ResultRow(hit, query) { onOpen(hit.target) } }
        }
    }
}

@Composable
private fun ResultRow(hit: SettingHit, query: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(iconFor(hit.target), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                highlighted(hit.title, query, MaterialTheme.colorScheme.primary),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 20.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            hit.place?.let {
                Text(it, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** [title] with the start of each word that a word of [query] matches in the accent colour. */
private fun highlighted(title: String, query: String, accent: Color): AnnotatedString {
    val typed = SettingsSearch.norm(query).split(' ').filter { it.isNotEmpty() }
    return buildAnnotatedString {
        append(title)
        Regex("[\\p{L}\\p{N}\\p{M}]+").findAll(title).forEach { w ->
            val t = typed.filter { w.value.startsWith(it, ignoreCase = true) }.maxByOrNull { it.length } ?: return@forEach
            addStyle(SpanStyle(color = accent, fontWeight = FontWeight.Medium), w.range.first, w.range.first + t.length)
        }
    }
}
