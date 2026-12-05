package app.yarn.ui.settings

import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.Category
import app.yarn.data.prefs.sortingOn
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import app.yarn.data.prefs.AppSettings
import app.yarn.data.prefs.NotifyMode
import app.yarn.data.prefs.notifyFor
import app.yarn.data.repo.InboxGroup
import app.yarn.ui.common.CategoryUi
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.TextFields
import app.yarn.ui.inbox.InboxViewModel.Companion.SPAM_TAB
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yarn.BuildConfig
import app.yarn.data.prefs.SwipeAction
import app.yarn.data.prefs.ThemeMode
import app.yarn.telephony.DefaultSmsApp
import app.yarn.ui.common.YarnLogo
import app.yarn.ui.common.container
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import app.yarn.R

/** Settings pages, named for what people look for (the names in code are older than the titles). */
enum class SettingsPage(@androidx.annotation.StringRes val title: Int) {
    APPEARANCE(R.string.look_feel),
    NOTIFICATIONS(R.string.notifications),
    MESSAGING(R.string.chats_sims),
    AI(R.string.tabs_sorting),
    PRIVACY(R.string.privacy_security),
    CLEANUP(R.string.clean_up),
    BLOCKED(R.string.spam_blocking),
    BACKUP(R.string.backup_restore),
    LOGOS(R.string.business_logos),
    ABOUT(R.string.about_yarn),
}

/** Collapsing large-title scaffold shared by every settings page. */
@Composable
fun SettingsScaffold(title: String, onBack: () -> Unit, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = settingsPageColor(),
        // The page colour isn't a theme colour, so say which text colour goes on it.
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            LargeTopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                scrollBehavior = scroll,
                colors = TopAppBarDefaults.largeTopAppBarColors(containerColor = settingsPageColor(), scrolledContainerColor = settingsPageColor()),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp), content = content)
    }
}

@Composable
fun SettingsScreen(vm: SettingsViewModel, onBack: () -> Unit, onOpen: (SettingsPage) -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val isDefault by vm.c.isDefaultSmsApp.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val setDefault = app.yarn.ui.common.rememberSetDefaultApp(context) { context.container.refreshPlatformState() }

    SettingsScaffold(stringResource(R.string.settings), onBack) {
        settingsHubItems(s, isDefault, onSetDefault = setDefault, onOpen = onOpen)
    }
}

/** The settings hub rows, split out so they can be rendered in previews and screenshot tests. */
internal fun androidx.compose.foundation.lazy.LazyListScope.settingsHubItems(
    s: app.yarn.data.prefs.AppSettings,
    isDefault: Boolean,
    onSetDefault: () -> Unit,
    onOpen: (SettingsPage) -> Unit,
) {
    item {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(settingsCardColor())
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            YarnLogo(size = 52.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.brand_name), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (isDefault) stringResource(R.string.hub_default) else stringResource(R.string.hub_not_default),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!isDefault) FilledTonalButton(onClick = onSetDefault) { Text(stringResource(R.string.set_short)) }
        }
    }
    item { Spacer(Modifier.height(10.dp)) }
    item {
        SettingsGroup {
            NavRow(Icons.Outlined.Category, stringResource(SettingsPage.AI.title), stringResource(if (s.sortingOn) R.string.on else R.string.off), Color(0xFF1466F0)) { onOpen(SettingsPage.AI) }
            NavRow(Icons.Outlined.Notifications, stringResource(SettingsPage.NOTIFICATIONS.title), null, Color(0xFFFF9500)) { onOpen(SettingsPage.NOTIFICATIONS) }
            NavRow(Icons.Outlined.GppGood, stringResource(SettingsPage.BLOCKED.title), null, Color(0xFFF2453D)) { onOpen(SettingsPage.BLOCKED) }
            NavRow(Icons.Outlined.Sms, stringResource(SettingsPage.MESSAGING.title), null, Color(0xFF34C759)) { onOpen(SettingsPage.MESSAGING) }
            NavRow(Icons.Outlined.Palette, stringResource(SettingsPage.APPEARANCE.title), themeLabel(s.theme), Color(0xFF7C5CFF)) { onOpen(SettingsPage.APPEARANCE) }
            NavRow(Icons.Outlined.Lock, stringResource(SettingsPage.PRIVACY.title), null, Color(0xFF0FA3B1)) { onOpen(SettingsPage.PRIVACY) }
            NavRow(Icons.Outlined.Backup, stringResource(SettingsPage.BACKUP.title), null, Color(0xFFFF9500)) { onOpen(SettingsPage.BACKUP) }
            NavRow(Icons.Outlined.CleaningServices, stringResource(SettingsPage.CLEANUP.title), if (app.yarn.data.repo.Cleaner.isAutoCleanOn(s) && rememberPro()) stringResource(R.string.auto) else null, Color(0xFF00A86B)) { onOpen(SettingsPage.CLEANUP) }
            NavRow(Icons.Outlined.Storefront, stringResource(SettingsPage.LOGOS.title), null, Color(0xFFE8457C)) { onOpen(SettingsPage.LOGOS) }
        }
    }
    item { Spacer(Modifier.height(10.dp)) }
    item {
        SettingsGroup {
            NavRow(Icons.Outlined.Info, stringResource(R.string.about), BuildConfig.VERSION_NAME, Color(0xFF636366)) { onOpen(SettingsPage.ABOUT) }
        }
    }
}

@Composable
internal fun themeLabel(t: ThemeMode) = stringResource(
    when (t) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    },
)

@Composable
private fun swipeOptions() = listOf(
    SwipeAction.NONE to stringResource(R.string.swipe_nothing), SwipeAction.ARCHIVE to stringResource(R.string.archive),
    SwipeAction.DELETE to stringResource(R.string.delete), SwipeAction.READ to stringResource(R.string.swipe_read_unread),
    SwipeAction.PIN to stringResource(R.string.pin),
)

@Composable
fun AppearanceScreen(vm: SettingsViewModel, onBack: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SettingsScaffold(stringResource(R.string.look_feel), onBack) {
        item { SectionHeader(stringResource(R.string.language)) }
        item {
            SettingsGroup {
                val options = listOf("" to stringResource(R.string.phone_language)) + app.yarn.i18n.AppLanguage.supported.map { it to app.yarn.i18n.AppLanguage.nativeName(it) }
                ChoiceRow(stringResource(R.string.app_language), options, app.yarn.i18n.AppLanguage.selected(context), icon = Icons.Outlined.Language, tint = Color(0xFF1A73E8)) { tag ->
                    (context as? android.app.Activity)?.let { app.yarn.i18n.AppLanguage.select(it, tag) }
                }
            }
        }
        item { SectionHeader(stringResource(R.string.theme)) }
        item {
            SettingsGroup {
                ChoiceRow(stringResource(R.string.theme), listOf(ThemeMode.SYSTEM to stringResource(R.string.system_default), ThemeMode.LIGHT to stringResource(R.string.theme_light), ThemeMode.DARK to stringResource(R.string.theme_dark)), s.theme) { v -> vm.update { it.copy(theme = v) } }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    // The phone's colours replace a chosen accent, and choosing an accent turns them off.
                    SwitchRow(stringResource(R.string.wallpaper_colours), stringResource(R.string.wallpaper_colours_sub), s.dynamicColor) { v ->
                        vm.update { it.copy(dynamicColor = v, accent = if (v) "" else it.accent) }
                    }
                }
            }
        }
        // Yarn Pro: accent colours and chat wallpapers. Yarn Free sees them, and a tap opens Pro.
        item {
            val pro = rememberPro()
            val accent = if (pro && !s.dynamicColor) app.yarn.ui.theme.Accent.of(s.accent) else app.yarn.ui.theme.Accent.YARN
            AccentPicker(accent, pro) { a ->
                if (!pro) vm.c.licence.requestPro()
                else vm.update { it.copy(accent = if (a == app.yarn.ui.theme.Accent.YARN) "" else a.name, dynamicColor = false) }
            }
        }
        item {
            val pro = rememberPro()
            val wallpaper = if (pro) app.yarn.ui.theme.Wallpaper.of(s.chatWallpaper) else app.yarn.ui.theme.Wallpaper.DEFAULT
            WallpaperPicker(wallpaper, pro) { w ->
                if (!pro && w != app.yarn.ui.theme.Wallpaper.DEFAULT) vm.c.licence.requestPro()
                else if (pro) vm.update { it.copy(chatWallpaper = if (w == app.yarn.ui.theme.Wallpaper.DEFAULT) "" else w.name) }
            }
        }
        item { SectionHeader(stringResource(R.string.text_size)) }
        item { TextSizeCard(s.textScale) { v -> vm.update { it.copy(textScale = v) } } }
        item { SectionHeader(stringResource(R.string.inbox_gestures)) }
        item {
            SettingsGroup {
                ChoiceRow(stringResource(R.string.swipe_right), swipeOptions(), s.swipeStart) { v -> vm.update { it.copy(swipeStart = v) } }
                ChoiceRow(stringResource(R.string.swipe_left), swipeOptions(), s.swipeEnd) { v -> vm.update { it.copy(swipeEnd = v) } }
            }
        }
    }
}

@Composable
fun NotificationsScreen(vm: SettingsViewModel, onBack: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SettingsScaffold(stringResource(R.string.notifications), onBack) {
        notificationItems(s, { vm.update(it) }) {
            runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
        }
    }
}

/** For a row whose kinds don't agree, which of them ring (or, if none do, which are silent); null while they agree. */
@Composable
private fun mixedSummary(s: AppSettings, kinds: Collection<app.yarn.intelligence.CategoryGroup>): String? {
    val modes = kinds.associateWith { s.notifyFor(it) }
    if (modes.values.distinct().size < 2) return null
    val ringing = kinds.filter { modes[it] == NotifyMode.SOUND }
    val (text, which) = if (ringing.isNotEmpty()) R.string.notify_sound_for to ringing else R.string.notify_silent_for to kinds.filter { modes[it] == NotifyMode.SILENT }
    return stringResource(text, which.map { stringResource(CategoryUi.kindLabel(it)) }.joinToString(", "))
}

internal fun androidx.compose.foundation.lazy.LazyListScope.notificationItems(
    s: AppSettings,
    update: ((AppSettings) -> AppSettings) -> Unit,
    onSystemSettings: () -> Unit,
) {
    item { SectionHeader(stringResource(R.string.content)) }
    item {
        SettingsGroup {
            SwitchRow(stringResource(R.string.show_previews), stringResource(R.string.show_previews_sub), s.showNotificationPreviews) { v -> update { it.copy(showNotificationPreviews = v) } }
        }
    }
    item { SectionHeader(stringResource(R.string.which_notify)) }
    item {
        val pro = rememberPro()
        SettingsGroup {
            val modes = listOf(
                NotifyMode.SOUND to stringResource(R.string.notify_mode_sound),
                NotifyMode.SILENT to stringResource(R.string.notify_mode_silent),
                NotifyMode.OFF to stringResource(R.string.notify_mode_off),
            )
            // Tabs exist only while sorting is on; without them every message notifies the normal way.
            // Choosing per tab is part of Yarn Pro.
            if (s.sortingOn && !pro) {
                ProLockedRow(stringResource(R.string.notify_each_tab), stringResource(R.string.pro_f_notify), Icons.Outlined.Notifications)
            } else if (s.sortingOn) {
                // One row per tab, as the inbox's tab row has them: the built-in tabs left on, then the user's
                // own; a tab that's off has no row (it keeps its setting). Settings are kept by kind, so a
                // tab sets the kinds it holds, less any the user's own tabs take; it shows "Mixed" while they
                // differ (out of the box, bank alerts and trips ring while other updates stay quiet).
                val mixed = stringResource(R.string.notify_mixed)
                val kinds = app.yarn.intelligence.CategoryGroup.entries
                val claimed = s.customTabs.mapNotNull { it.kind }.toSet()
                val own = s.customTabs.filter { it.kind == null }
                val all = (kinds.map { s.notifyFor(it) } + own.mapNotNull { it.notify }).distinct().singleOrNull()
                ChoiceRow<NotifyMode?>(stringResource(R.string.notify_all_tabs), modes, all, icon = Icons.Outlined.Notifications, otherwise = mixed, summary = mixedSummary(s, kinds)) { m ->
                    if (m != null) update { it.copy(notifyTabs = kinds.associateWith { m }, customTabs = it.customTabs.map { t -> if (t.kind == null) t.copy(notify = m) else t }) }
                }
                InboxGroup.entries.filter { it.name !in s.hiddenTabs }.forEach { g ->
                    val held = g.kinds - claimed
                    if (held.isEmpty()) return@forEach
                    val value = held.map { s.notifyFor(it) }.distinct().singleOrNull()
                    ChoiceRow<NotifyMode?>(stringResource(g.label), modes, value, icon = CategoryUi.groupIcon(g), otherwise = mixed, summary = mixedSummary(s, held)) { m ->
                        if (m != null) update { it.copy(notifyTabs = it.notifyTabs + held.associateWith { m }) }
                    }
                }
                s.customTabs.forEach { t ->
                    val kind = t.kind
                    val icon = kind?.let(CategoryUi::kindIcon) ?: if (t.chats.isNotEmpty()) Icons.Outlined.Forum else Icons.Outlined.TextFields
                    val value = if (kind != null) s.notifyFor(kind) else t.notify
                    val followsOwn = if (value == null) stringResource(R.string.notify_as_own_tab) else null
                    ChoiceRow<NotifyMode?>(t.name, modes, value, icon = icon, otherwise = mixed, summary = followsOwn) { m ->
                        if (m != null) update {
                            if (kind != null) it.copy(notifyTabs = it.notifyTabs + (kind to m))
                            else it.copy(customTabs = it.customTabs.map { o -> if (o.id == t.id) o.copy(notify = m) else o })
                        }
                    }
                }
            }
            // Spam is only filtered with Pro, so there's nothing to choose here on Yarn Free. With its tab
            // off there's no row, like the other tabs.
            if (pro && SPAM_TAB !in s.hiddenTabs) SwitchRow(stringResource(R.string.suspected_spam), null, s.notifySpam) { v -> update { it.copy(notifySpam = v) } }
            else if (!pro) ProLockedRow(stringResource(R.string.suspected_spam), stringResource(R.string.pro_f_spam))
        }
    }
    item {
        val someOff = s.sortingOn && s.hiddenTabs.isNotEmpty() && rememberPro()
        Text(
            stringResource(if (s.sortingOn) R.string.notify_tabs_hint else R.string.notify_needs_sorting) +
                (if (someOff) " " + stringResource(R.string.notify_tabs_off_hint) else ""),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
        )
    }
    item { Spacer(Modifier.height(8.dp)) }
    item {
        SettingsGroup {
            ClickRow(stringResource(R.string.sounds_vibration), stringResource(R.string.open_android_notif), onClick = onSystemSettings)
        }
    }
}

@Composable
fun MessagingScreen(vm: SettingsViewModel, onBack: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val sims = vm.c.sims.current()
    SettingsScaffold(stringResource(R.string.chats_sims), onBack) {
        item { SectionHeader(stringResource(R.string.sending)) }
        item {
            SettingsGroup {
                ChoiceRow(stringResource(R.string.undo_send), listOf(0 to stringResource(R.string.off), 3 to pluralStringResource(R.plurals.n_seconds, 3, 3), 5 to pluralStringResource(R.plurals.n_seconds, 5, 5), 10 to pluralStringResource(R.plurals.n_seconds, 10, 10)), s.sendDelaySeconds) { v -> vm.update { it.copy(sendDelaySeconds = v) } }
                SwitchRow(stringResource(R.string.delivery_reports), stringResource(R.string.delivery_reports_sub), s.deliveryReports) { v -> vm.update { it.copy(deliveryReports = v) } }
                SwitchRow(stringResource(R.string.group_messaging), stringResource(R.string.group_messaging_sub), s.groupMms) { v -> vm.update { it.copy(groupMms = v) } }
                ClickRow(stringResource(R.string.exact_alarms), stringResource(R.string.exact_alarms_sub)) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) }
                    }
                }
            }
        }
        item { SectionHeader(stringResource(R.string.mms_section)) }
        item {
            SettingsGroup {
                SwitchRow(stringResource(R.string.auto_download), stringResource(R.string.auto_download_sub), s.autoDownloadMms) { v -> vm.update { it.copy(autoDownloadMms = v) } }
                SwitchRow(stringResource(R.string.auto_download_roaming), stringResource(R.string.may_cost_extra), s.autoDownloadMmsRoaming, enabled = s.autoDownloadMms) { v -> vm.update { it.copy(autoDownloadMmsRoaming = v) } }
            }
        }
        if (sims.isNotEmpty()) {
            item { SectionHeader(stringResource(R.string.sim_cards)) }
            item {
                SettingsGroup {
                    val defaultSub = vm.c.sims.defaultSmsSubId()
                    sims.forEach { sim ->
                        SettingsRow(
                            app.yarn.ui.common.simLabel(sim),
                            summary = listOfNotNull(sim.number, if (sim.subId == defaultSub && sims.size > 1) stringResource(R.string.default_for_texts) else null)
                                .joinToString(" · ").ifEmpty { null },
                            leading = { app.yarn.ui.common.SimBadge(sim, height = 24.dp) },
                        )
                    }
                }
            }
        }
        // Smart replies and translation work inside chats, so they live here.
        assistItems(s) { t -> vm.update(t) }
    }
}

@Composable
fun PrivacyScreen(vm: SettingsViewModel, onBack: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    SettingsScaffold(stringResource(R.string.privacy_security), onBack) {
        item { SectionHeader(stringResource(R.string.protection)) }
        item {
            SettingsGroup {
                SwitchRow(stringResource(R.string.app_lock), stringResource(R.string.app_lock_sub), s.appLock) { v -> vm.update { it.copy(appLock = v) } }
                if (s.appLock) {
                    ChoiceRow(stringResource(R.string.lock_after), listOf(0 to stringResource(R.string.immediately), 60 to pluralStringResource(R.plurals.n_minutes, 1, 1), 300 to pluralStringResource(R.plurals.n_minutes, 5, 5), 1800 to pluralStringResource(R.plurals.n_minutes, 30, 30)), s.lockTimeoutSeconds) { v -> vm.update { it.copy(lockTimeoutSeconds = v) } }
                }
                SwitchRow(stringResource(R.string.block_screenshots), stringResource(R.string.block_screenshots_sub), s.secureScreen) { v -> vm.update { it.copy(secureScreen = v) } }
            }
        }
        item {
            Text(
                stringResource(R.string.privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp),
            )
        }
    }
}

/** Business logos: asking for every missing one at once (the inbox asks for one at a time). */
@Composable
fun LogosScreen(onBack: () -> Unit) {
    SettingsScaffold(stringResource(R.string.business_logos), onBack) {
        item {
            SettingsGroup {
                // Logos are part of Pro, like asking for one from the inbox.
                if (rememberPro()) app.yarn.ui.common.MissingLogosRow()
                else ProLockedRow(stringResource(R.string.logos_request_all), stringResource(R.string.pro_f_logos), Icons.Outlined.Storefront)
            }
        }
        item {
            Text(
                stringResource(R.string.logos_auto_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    SettingsScaffold(stringResource(R.string.about), onBack) {
        item {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                YarnLogo(size = 72.dp)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.brand_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(stringResource(R.string.version_n, BuildConfig.VERSION_NAME), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            SettingsGroup {
                InfoRow(stringResource(R.string.private_by_design), stringResource(R.string.private_by_design_sub))
                InfoRow(stringResource(R.string.sms_mms), stringResource(R.string.sms_mms_sub))
            }
        }
    }
}

private val TEXT_SIZES = listOf(0.85f to R.string.size_small, 0.92f to R.string.size_compact, 1f to R.string.size_default, 1.1f to R.string.size_large, 1.2f to R.string.size_larger, 1.3f to R.string.size_largest)

/** Slider for Yarn's own text size, with a live preview of an inbox row. */
@Composable
fun TextSizeCard(value: Float, onChange: (Float) -> Unit) {
    val index = TEXT_SIZES.indexOfFirst { kotlin.math.abs(it.first - value) < 0.01f }.takeIf { it >= 0 } ?: 2
    var pos by androidx.compose.runtime.remember(index) { androidx.compose.runtime.mutableFloatStateOf(index.toFloat()) }
    val current = TEXT_SIZES[pos.toInt().coerceIn(0, TEXT_SIZES.lastIndex)]
    val base = androidx.compose.ui.platform.LocalDensity.current
    val sizeName = stringResource(current.second)
    val sizeDesc = stringResource(R.string.text_size_desc, sizeName)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(settingsCardColor())
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        // Preview at the size being chosen (relative to the size already applied).
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density, base.fontScale / value * current.first),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                app.yarn.ui.common.Avatar(stringResource(R.string.preview_name), null, size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.preview_name), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.preview_message), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("A", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.material3.Slider(
                value = pos,
                onValueChange = { pos = it },
                onValueChangeFinished = { onChange(TEXT_SIZES[pos.toInt().coerceIn(0, TEXT_SIZES.lastIndex)].first) },
                valueRange = 0f..TEXT_SIZES.lastIndex.toFloat(),
                steps = TEXT_SIZES.size - 2,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                    .androidxSemantics(sizeDesc),
            )
            Text("A", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            sizeName + if (current.first == 1f) " · " + stringResource(R.string.same_as_phone) else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

private fun Modifier.androidxSemantics(label: String) = this.then(
    androidx.compose.ui.Modifier.semantics { contentDescription = label },
)
