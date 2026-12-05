package app.yarn.ui

import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yarn.ui.inbox.ProfileScreen
import app.yarn.data.repo.InboxFilter
import app.yarn.data.repo.InboxGroup
import app.yarn.data.repo.InboxView
import app.yarn.ui.cleaner.CleanerScreen
import app.yarn.ui.cleaner.CleanerViewModel
import app.yarn.ui.common.container
import app.yarn.ui.common.yarnViewModel
import app.yarn.ui.conversation.ConversationScreen
import app.yarn.ui.conversation.ConversationViewModel
import app.yarn.ui.inbox.InboxDestination
import app.yarn.ui.inbox.InboxScreen
import app.yarn.ui.inbox.InboxViewModel
import app.yarn.ui.newchat.NewConversationScreen
import app.yarn.ui.newchat.NewConversationViewModel
import app.yarn.ui.search.SearchScreen
import app.yarn.ui.search.SearchViewModel
import app.yarn.ui.settings.AboutScreen
import app.yarn.ui.settings.AiSettingsScreen
import app.yarn.ui.settings.AppearanceScreen
import app.yarn.ui.settings.MessagingScreen
import app.yarn.ui.settings.NotificationsScreen
import app.yarn.ui.settings.PrivacyScreen
import app.yarn.ui.settings.BackupScreen
import app.yarn.ui.settings.BlockedScreen
import app.yarn.ui.settings.SettingsPage
import app.yarn.ui.settings.SettingsScreen
import app.yarn.ui.settings.SettingsViewModel
import app.yarn.ui.settings.StarredScreen
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import androidx.compose.ui.res.stringResource
import app.yarn.R

@Serializable object HomeRoute
/** [section] is an [app.yarn.data.repo.InboxGroup] name when the chat was opened from that tab. */
@Serializable data class ChatRoute(val id: Long, val messageId: Long = -1, val section: String = "")
@Serializable data class NewChatRoute(val recipients: String = "")
@Serializable object SearchRoute
@Serializable object SettingsRoute
@Serializable data class SettingsSubRoute(val page: String)
@Serializable data class FolderRoute(val view: String)
@Serializable object StarredRoute
@Serializable object BinRoute
@Serializable object ProfileRoute
@Serializable object PlanRoute

/** Navigation requests coming from outside the UI (notifications, share sheet, other apps). */
sealed interface ExternalNav {
    data class OpenChat(val id: Long, val messageId: Long = -1) : ExternalNav
    data class NewChat(val recipients: List<String> = emptyList()) : ExternalNav
}

@Composable
fun YarnNavHost(external: StateFlow<ExternalNav?>, consume: () -> Unit) {
    val nav = rememberNavController()
    val pending by external.collectAsState()
    LaunchedEffect(pending) {
        when (val p = pending) {
            is ExternalNav.OpenChat -> nav.navigate(ChatRoute(p.id, p.messageId)) { launchSingleTop = true }
            is ExternalNav.NewChat -> nav.navigate(NewChatRoute(p.recipients.joinToString(","))) { launchSingleTop = true }
            null -> return@LaunchedEffect
        }
        consume()
    }

    // Every screen moves the same way: an iOS-style push and pop (see Motion).
    // The profile page rises over the inbox like a sheet, which stays put underneath.
    NavHost(
        nav, startDestination = HomeRoute,
        enterTransition = { app.yarn.ui.theme.Motion.pushEnter },
        exitTransition = {
            if (targetState.destination.hasRoute<ProfileRoute>()) androidx.compose.animation.ExitTransition.KeepUntilTransitionsFinished
            else app.yarn.ui.theme.Motion.pushExit
        },
        popEnterTransition = {
            if (initialState.destination.hasRoute<ProfileRoute>()) androidx.compose.animation.EnterTransition.None
            else app.yarn.ui.theme.Motion.popEnter
        },
        popExitTransition = { app.yarn.ui.theme.Motion.popExit },
    ) {
        composable<HomeRoute> { HomePane(nav) }
        composable<ProfileRoute>(
            enterTransition = { app.yarn.ui.theme.Motion.rise },
            popExitTransition = { app.yarn.ui.theme.Motion.sink },
        ) { entry ->
            // The inbox's own ViewModel, so the profile shows the same you, SIMs and unread state.
            val home = androidx.compose.runtime.remember(entry) { nav.getBackStackEntry<HomeRoute>() }
            val inboxVm = yarnViewModel(key = "inbox", owner = home) { InboxViewModel(it, InboxViewModel.HOME) }
            val me by inboxVm.me.collectAsStateWithLifecycle()
            val sims by inboxVm.sims.collectAsStateWithLifecycle()
            val settings by inboxVm.settings.collectAsStateWithLifecycle()
            val items by inboxVm.items.collectAsStateWithLifecycle()
            val context = androidx.compose.ui.platform.LocalContext.current
            val plan by androidx.compose.runtime.remember { context.container.licence.access }.collectAsStateWithLifecycle()
            var feedback by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<app.yarn.ui.common.Feedback.Note?>(null) }
            feedback?.let { note -> app.yarn.ui.common.FeedbackChooser(note) { feedback = null } }
            ProfileScreen(
                me = me, sims = sims,
                hasUnread = items.orEmpty().any { it.conversation.unreadCount > 0 },
                settings = settings,
                // Back to the inbox, where "Undo" shows.
                onMarkAllRead = { inboxVm.markAllRead(); nav.popBackStack() },
                onNavigate = { d -> navigateTo(nav, d) },
                onFeedback = { feedback = app.yarn.ui.common.Feedback.feedback(context, app.yarn.CrashLog.all()) },
                onSaveProfile = inboxVm::saveProfile,
                onClose = { nav.popBackStack() },
                plan = plan,
                onUpdate = { t -> context.container.scope.launch(app.yarn.CrashLog.handler) { context.container.settings.update(t) } },
            )
        }
        composable<PlanRoute> { app.yarn.ui.paywall.PaywallScreen(onBack = { nav.popBackStack() }) }
        composable<ChatRoute> { entry ->
            val r = entry.toRoute<ChatRoute>()
            val section = app.yarn.data.repo.InboxGroup.entries.firstOrNull { it.name == r.section }
            val vm = yarnViewModel(key = "chat-${r.id}-${r.section}") { ConversationViewModel(it, r.id, section) }
            ConversationScreen(
                vm = vm,
                highlightMessageId = r.messageId.takeIf { it > 0 },
                onBack = { nav.popBackStack() },
                onForward = { nav.navigate(NewChatRoute()) },
                // Only while this chat is on top: closing twice must not leave the inbox too.
                onClosed = { if (nav.currentBackStackEntry?.id == entry.id) nav.popBackStack() },
            )
        }
        composable<NewChatRoute> { entry ->
            val r = entry.toRoute<NewChatRoute>()
            val vm = yarnViewModel(key = "new-${r.recipients}") { NewConversationViewModel(it, r.recipients.split(',').filter { s -> s.isNotBlank() }) }
            NewConversationScreen(vm, onBack = { nav.popBackStack() }) { id ->
                nav.navigate(ChatRoute(id)) { popUpTo<NewChatRoute> { inclusive = true } }
            }
        }
        composable<SearchRoute> {
            val vm = yarnViewModel { SearchViewModel(it) }
            SearchScreen(vm, onBack = { nav.popBackStack() }) { id, msg -> nav.navigate(ChatRoute(id, msg ?: -1)) }
        }
        composable<SettingsRoute> {
            val vm = yarnViewModel { SettingsViewModel(it) }
            SettingsScreen(vm, onBack = { nav.popBackStack() }) { page -> nav.navigate(SettingsSubRoute(page.name)) }
        }
        composable<SettingsSubRoute> { entry ->
            val vm = yarnViewModel { SettingsViewModel(it) }
            val back = { nav.popBackStack(); Unit }
            when (SettingsPage.valueOf(entry.toRoute<SettingsSubRoute>().page)) {
                SettingsPage.APPEARANCE -> AppearanceScreen(vm, back)
                SettingsPage.NOTIFICATIONS -> NotificationsScreen(vm, back)
                SettingsPage.MESSAGING -> MessagingScreen(vm, back)
                SettingsPage.AI -> AiSettingsScreen(vm, back)
                SettingsPage.PRIVACY -> PrivacyScreen(vm, back)
                SettingsPage.CLEANUP -> CleanerScreen(yarnViewModel { CleanerViewModel(it) }, back, onOpenBin = { nav.navigate(BinRoute) })
                SettingsPage.BLOCKED -> BlockedScreen(vm, back, onSpam = { nav.navigate(FolderRoute(InboxView.SPAM.name)) }) { nav.navigate(FolderRoute(InboxView.BLOCKED.name)) }
                SettingsPage.BACKUP -> BackupScreen(vm, back)
                SettingsPage.LOGOS -> app.yarn.ui.settings.LogosScreen(back)
                SettingsPage.ABOUT -> AboutScreen(back)
            }
        }
        composable<FolderRoute> { entry ->
            val view = InboxView.valueOf(entry.toRoute<FolderRoute>().view)
            val vm = yarnViewModel(key = "folder-$view") { InboxViewModel(it, InboxFilter(view)) }
            InboxScreen(
                vm = vm,
                title = when (view) {
                    InboxView.ARCHIVED -> stringResource(R.string.archived)
                    InboxView.SPAM -> stringResource(R.string.verdict_spam)
                    InboxView.BLOCKED -> stringResource(R.string.blocked)
                    InboxView.STARRED -> stringResource(R.string.starred_conversations)
                    else -> stringResource(R.string.messages)
                },
                selectedConversation = null,
                onOpen = { id, _ -> nav.navigate(ChatRoute(id)) },
                onNewMessage = null,
                onSearch = null,
                onNavigate = {},
                onBack = { nav.popBackStack() },
                showChips = false,
            )
        }
        composable<BinRoute> {
            app.yarn.ui.bin.BinScreen(yarnViewModel { app.yarn.ui.bin.BinViewModel(it) }, onBack = { nav.popBackStack() })
        }
        composable<StarredRoute> {
            val vm = yarnViewModel { SettingsViewModel(it) }
            StarredScreen(vm, onBack = { nav.popBackStack() }) { id, msg -> nav.navigate(ChatRoute(id, msg)) }
        }
    }
}

/** Single pane on phones; list + conversation side by side on tablets, foldables and landscape. */
@Composable
private fun HomePane(nav: NavHostController) {
    val inboxVm = yarnViewModel(key = "inbox") { InboxViewModel(it, InboxViewModel.HOME) }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedSection by rememberSaveable { mutableStateOf("") }
    val onNavigate: (InboxDestination) -> Unit = { d -> navigateTo(nav, d) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val twoPane = width >= 720.dp
        if (!twoPane) {
            InboxScreen(
                vm = inboxVm, title = stringResource(R.string.app_name), selectedConversation = null,
                onOpen = { id, section -> nav.navigate(ChatRoute(id, section = section?.name.orEmpty())) }, onNewMessage = { nav.navigate(NewChatRoute()) },
                onSearch = { nav.navigate(SearchRoute) }, onNavigate = onNavigate,
            )
        } else {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width((width * 0.38f).coerceIn(320.dp, 440.dp)).fillMaxHeight()) {
                    InboxScreen(
                        vm = inboxVm, title = stringResource(R.string.app_name), selectedConversation = selected,
                        onOpen = { id, section -> selected = id; selectedSection = section?.name.orEmpty() }, onNewMessage = { nav.navigate(NewChatRoute()) },
                        onSearch = { nav.navigate(SearchRoute) }, onNavigate = onNavigate,
                    )
                }
                VerticalDivider()
                androidx.compose.animation.AnimatedContent(
                    targetState = selected to selectedSection,
                    transitionSpec = app.yarn.ui.theme.Motion.crossfade(),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    label = "detailPane",
                ) { (id, openedSection) ->
                    if (id == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.AutoMirrored.Outlined.Chat, null, tint = MaterialTheme.colorScheme.outline)
                                Text(stringResource(R.string.select_conversation), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        val section = app.yarn.data.repo.InboxGroup.entries.firstOrNull { it.name == openedSection }
                        val vm = yarnViewModel(key = "chat-$id-$openedSection") { ConversationViewModel(it, id, section) }
                        ConversationScreen(
                            vm = vm, highlightMessageId = null, onBack = null,
                            onForward = { nav.navigate(NewChatRoute()) }, onClosed = { selected = null },
                        )
                    }
                }
            }
        }
    }
}

private fun navigateTo(nav: NavHostController, d: InboxDestination) {
    when (d) {
        InboxDestination.Profile -> nav.navigate(ProfileRoute) { launchSingleTop = true }
        InboxDestination.Plan -> nav.navigate(PlanRoute) { launchSingleTop = true }
        InboxDestination.Starred -> nav.navigate(StarredRoute)
        InboxDestination.Archived -> nav.navigate(FolderRoute(InboxView.ARCHIVED.name))
        InboxDestination.Blocked -> nav.navigate(FolderRoute(InboxView.BLOCKED.name))
        InboxDestination.Settings -> nav.navigate(SettingsRoute)
        is InboxDestination.Setting -> nav.navigate(SettingsSubRoute(d.page.name))
        InboxDestination.Cleanup -> nav.navigate(SettingsSubRoute(SettingsPage.CLEANUP.name))
        InboxDestination.Bin -> nav.navigate(BinRoute)
        InboxDestination.Spam -> nav.navigate(FolderRoute(InboxView.SPAM.name))
    }
}

