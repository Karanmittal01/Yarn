package app.yarn.ui.inbox

import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.yarn.data.prefs.AppSettings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.yarn.R
import app.yarn.data.contacts.ContactInfo
import app.yarn.telephony.SimInfo
import app.yarn.ui.common.Avatar
import app.yarn.ui.theme.LocalDarkTheme

/** The ring around the profile picture, in Yarn's colours. */
private val ring = Brush.sweepGradient(listOf(Color(0xFF3D7BFF), Color(0xFF8A5CFF), Color(0xFF00B4D8), Color(0xFF3D7BFF)))

/** Your picture in the top-right corner; opens [AccountSheet]. */
@Composable
fun ProfileButton(me: ContactInfo?, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 36.dp) {
    val label = stringResource(R.string.account_and_more)
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size + 6.dp).border(2.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
            MyAvatar(me?.name, me?.photoUri, size)
        }
    }
}

/** Your picture, or your initial, or a plain person outline before you've added a name. */
/** The little Yarn Pro mark on your picture. */
@Composable
private fun ProBadgeDot(modifier: Modifier = Modifier) {
    val desc = stringResource(R.string.pro_row_title)
    Box(
        modifier.offset(x = 3.dp, y = 3.dp).size(18.dp).clip(CircleShape)
            .background(app.yarn.ui.settings.settingsPageColor())
            .padding(2.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.WorkspacePremium, null, Modifier.size(10.dp), tint = MaterialTheme.colorScheme.onPrimary)
    }
}

@Composable
internal fun MyAvatar(name: String?, photo: String?, size: androidx.compose.ui.unit.Dp) {
    val n = name?.takeIf { it.isNotBlank() }
    Avatar(n ?: "Me", photo, size = size, icon = if (n == null) Icons.Outlined.Person else null)
}

/**
 * Your profile and everything else, as one screen: you, Yarn Pro, settings search, your folders, quick
 * switches, then every settings page. Every option opens on top of it, so Back always comes back here.
 */
@Composable
fun ProfileScreen(
    me: ContactInfo?,
    sims: List<SimInfo>,
    hasUnread: Boolean,
    settings: AppSettings,
    onMarkAllRead: () -> Unit,
    onNavigate: (InboxDestination) -> Unit,
    onFeedback: () -> Unit,
    onSaveProfile: (name: String, photo: android.graphics.Bitmap?, removePhoto: Boolean) -> Unit,
    onClose: () -> Unit,
    plan: app.yarn.billing.Access? = null,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit = {},
) {
    var editing by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = editing) { editing = false }
    androidx.compose.material3.Surface(color = app.yarn.ui.settings.settingsPageColor(), contentColor = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxSize()) {
        androidx.compose.animation.AnimatedContent(
            editing,
            // Editing slides in like any other page of this menu.
            transitionSpec = {
                if (targetState) app.yarn.ui.theme.Motion.pushEnter togetherWith app.yarn.ui.theme.Motion.pushExit
                else app.yarn.ui.theme.Motion.popEnter togetherWith app.yarn.ui.theme.Motion.popExit
            },
            label = "profilePage",
        ) { edit ->
            if (edit) {
                ProfileEditor(
                    name = me?.name.orEmpty(), photo = me?.photoUri,
                    onSave = { name, photo, remove -> onSaveProfile(name, photo, remove); editing = false },
                    onBack = { editing = false },
                )
            } else {
                AccountSheetContent(
                    me, sims, hasUnread, settings,
                    onMarkAllRead = onMarkAllRead,
                    onNavigate = onNavigate,
                    onFeedback = onFeedback,
                    onEditProfile = { editing = true },
                    onDismiss = onClose,
                    plan = plan,
                    onUpdate = onUpdate,
                )
            }
        }
    }
}

@Composable
fun AccountSheetContent(
    me: ContactInfo?,
    sims: List<SimInfo>,
    hasUnread: Boolean,
    settings: AppSettings,
    onMarkAllRead: () -> Unit,
    onNavigate: (InboxDestination) -> Unit,
    onFeedback: () -> Unit,
    onEditProfile: () -> Unit,
    onDismiss: () -> Unit,
    plan: app.yarn.billing.Access? = null,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit = {},
) {
    val card = app.yarn.ui.settings.settingsCardColor()
    val name = me?.name?.takeIf { it.isNotBlank() }
    // Searching settings: the search box takes the top row and its results replace the menu. Kept across
    // a visit to a result's page, so Back returns to the same results.
    var searching by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    androidx.activity.compose.BackHandler(enabled = searching) { searching = false; query = "" }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        if (searching) {
            SettingsSearchField(query, { query = it }, onClose = { searching = false; query = "" }, color = card)
            SettingsSearchResults(query, card) { target -> if (target != null) onNavigate(target) else onFeedback() }
            return@Column
        }
        val style = app.yarn.ui.settings.LocalHomeStyle.current
        // Who you are, in one slim line: a tap changes your name or picture. Yarn Pro sits beside it. It sits
        // where the inbox's search bar does (14dp under the status bar, 56dp tall), so opening this page doesn't jump.
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                    .clickable(onClickLabel = stringResource(R.string.edit_profile), onClick = onEditProfile)
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    Box(Modifier.size(42.dp).border(2.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
                        MyAvatar(name, me?.photoUri, 36.dp)
                    }
                    // With Yarn Pro, a small badge on the picture.
                    if (plan?.isPro ?: app.yarn.ui.settings.rememberPro()) ProBadgeDot(Modifier.align(Alignment.BottomEnd))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            name ?: stringResource(R.string.add_your_name),
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp), fontWeight = FontWeight.SemiBold,
                            color = if (name != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                        )
                        if (style.pro == app.yarn.ui.settings.ProPlace.NAME) {
                            Spacer(Modifier.width(8.dp))
                            app.yarn.ui.settings.ProNameTag(plan) { onNavigate(InboxDestination.Plan) }
                        }
                    }
                    val numbers = sims.mapNotNull { sim -> sim.number?.takeIf { it.isNotBlank() } ?: sim.carrier?.takeIf { it.isNotBlank() } }
                    if (numbers.isNotEmpty()) Text(
                        numbers.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (style.pro == app.yarn.ui.settings.ProPlace.BUTTON) {
                Spacer(Modifier.width(8.dp))
                app.yarn.ui.settings.ProButton(plan) { onNavigate(InboxDestination.Plan) }
            }
            // Searching settings starts from a small button here, not a whole bar.
            if (style.searchIcon) IconButton(onClick = { searching = true }) {
                Icon(Icons.Outlined.Search, stringResource(R.string.search_settings), Modifier.size(24.dp))
            }
            IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, stringResource(R.string.close), Modifier.size(24.dp)) }
        }
        val gap = if (style.dense) 7.dp else 8.dp
        Spacer(Modifier.height(4.dp))
        if (style.pro == app.yarn.ui.settings.ProPlace.CARD) {
            app.yarn.ui.settings.ProBanner(plan) { onNavigate(InboxDestination.Plan) }
            Spacer(Modifier.height(gap))
        }
        if (!style.searchIcon) {
            app.yarn.ui.settings.SearchSettingsBox { searching = true }
            Spacer(Modifier.height(gap))
        }
        app.yarn.ui.settings.FolderButtons(hasUnread) { folder ->
            when (folder) {
                app.yarn.ui.settings.Folder.STARRED -> onNavigate(InboxDestination.Starred)
                app.yarn.ui.settings.Folder.ARCHIVED -> onNavigate(InboxDestination.Archived)
                app.yarn.ui.settings.Folder.SPAM -> onNavigate(InboxDestination.Spam)
                app.yarn.ui.settings.Folder.BIN -> onNavigate(InboxDestination.Bin)
                app.yarn.ui.settings.Folder.READ_ALL -> onMarkAllRead()
            }
        }
        val pro = plan?.isPro ?: app.yarn.ui.settings.rememberPro()
        app.yarn.ui.settings.HomeHeader(stringResource(R.string.quick_switches))
        app.yarn.ui.settings.QuickSwitches(settings, LocalDarkTheme.current, pro, onUpdate) { onNavigate(InboxDestination.Plan) }
        app.yarn.ui.settings.HomeHeader(stringResource(R.string.settings))
        app.yarn.ui.settings.SettingsList(settings, pro, onOpen = { onNavigate(InboxDestination.Setting(it)) }, onHelp = onFeedback)
        Text(
            stringResource(R.string.private_on_phone),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}
