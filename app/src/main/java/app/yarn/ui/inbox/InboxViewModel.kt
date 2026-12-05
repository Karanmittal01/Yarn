package app.yarn.ui.inbox

import app.yarn.intelligence.group
import app.yarn.data.repo.filter
import kotlinx.coroutines.withContext
import app.yarn.data.prefs.sortingOn
import androidx.lifecycle.ViewModel
import app.yarn.safeScope
import androidx.lifecycle.viewModelScope
import app.yarn.AppContainer
import app.yarn.data.db.ConversationEntity
import app.yarn.data.prefs.AppSettings
import app.yarn.data.repo.Cleaner
import app.yarn.data.repo.InboxFilter
import app.yarn.data.repo.JunkKind
import app.yarn.data.repo.InboxGroup
import app.yarn.data.repo.InboxView
import app.yarn.data.repo.SyncProgress
import app.yarn.intelligence.Category
import app.yarn.intelligence.EntityType
import app.yarn.intelligence.SenderNames
import app.yarn.telephony.SimInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import app.yarn.R

data class InboxItem(
    val conversation: ConversationEntity,
    val photoUri: String?,
    /** Business sender (bank, shop, service) rather than a person. */
    val isBusiness: Boolean,
    val group: InboxGroup?,
    /** A fresh one-time code from the latest message, offered as a one-tap copy on the row. */
    val otpCode: String?,
    /** SIM of the latest message, set only on phones with more than one active SIM. */
    val sim: SimInfo? = null,
    /** When [otpCode] arrived; older codes are shown quieter since they have probably expired. */
    val codeAt: Long = 0,
    /** A business with no logo in Yarn yet; with Pro, a long press on its picture asks for one. */
    val logoMissing: Boolean = false,
    /** A business whose name or logo may be wrong: long-pressing its picture reports it. */
    val logoFixable: Boolean = false,
)

/** A tab above the inbox. [pro] marks the one that offers Pro's other tabs to Yarn Free. */
data class InboxChip(
    @androidx.annotation.StringRes val label: Int,
    val filter: InboxFilter,
    val group: InboxGroup? = null,
    val unread: Int = 0,
    val pro: Boolean = false,
    /** A tab the user made: shown by its own name, removed with a long press. */
    val custom: app.yarn.data.prefs.CustomTab? = null,
    /** The "+" chip, which opens the tab editor instead of a list. */
    val add: Boolean = false,
    /** A built-in tab that a long press can hide ("PERSONAL", "SPAM"…); null for All and Unread. */
    val hideKey: String? = null,
) {
    val key: String get() = custom?.id ?: if (add) "add" else label.toString()
}

/** One built-in tab in the tab editor: its key, name and whether it's shown. */
data class BuiltInTab(val key: String, @androidx.annotation.StringRes val label: Int, val shown: Boolean)

data class InboxStatus(
    val isDefault: Boolean = true,
    val airplaneMode: Boolean = false,
    val waiting: Int = 0,
    val failed: Int = 0,
    val sync: SyncProgress = SyncProgress(),
)

data class UndoEvent(val message: String, val undo: (suspend () -> Unit)?)

@OptIn(ExperimentalCoroutinesApi::class)
class InboxViewModel(private val c: AppContainer, private val initial: InboxFilter) : ViewModel() {
    private val _filter = MutableStateFlow(initial)
    val filter: StateFlow<InboxFilter> = _filter

    /** The newest code per chat from the last few hours, so it can be copied straight from the list. */
    private val freshCodes = app.yarn.data.repo.freshCodeCutoff()
        .flatMapLatest { c.db.conversations().freshCodes(it) }
        .map { list ->
            list.mapNotNull { f -> codeIn(f.body, f.date)?.let { f.conversationId to (it to f.date) } }.toMap()
        }

    /** The section (tab) being shown, if it lists only part of each chat. Personal shows chats whole. */
    val section: StateFlow<InboxGroup?> = _filter.map { sectionOf(it) }
        .stateIn(safeScope, SharingStarted.Eagerly, sectionOf(initial))

    /** The user's own tabs while they have Pro (without it they're hidden, so they take nothing from the others). */
    private val ownTabs = combine(c.settings.settings.map { it.customTabs }, c.licence.access.map { it.isPro }) { tabs, pro -> if (pro) tabs else emptyList() }
        .distinctUntilChanged()

    val items: StateFlow<List<InboxItem>?> = combine(_filter, ownTabs) { f, tabs -> f to tabs }
        .flatMapLatest { (f, tabs) -> c.conversations.observe(f, tabs).map { sectionOf(f) to it } }
        .combine(c.contacts.version) { list, _ -> list }
        // Logos that arrived from Yarn's website show at once.
        .combine(app.yarn.ui.common.BrandLogos.revision) { list, _ -> list }
        .combine(freshCodes) { list, codes -> list to codes }
        .combine(c.sims.sims) { (pair, codes), sims -> Triple(pair, codes, sims) }
        // Logos come and go with Pro.
        .combine(c.licence.access.map { it.isPro }.distinctUntilChanged()) { (pair, codes, sims), pro ->
            val (section, list) = pair
            list.map { toItem(it, sims, section, codes[it.id], pro) }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(safeScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun codeIn(body: String, date: Long): String? =
        c.engine.extract(body, date).firstOrNull { it.type == EntityType.OTP }?.value

    private fun toItem(c0: ConversationEntity, sims: List<SimInfo>, section: InboxGroup?, fresh: Pair<String, Long>?, pro: Boolean): InboxItem {
        val address = c0.addresses.firstOrNull().orEmpty()
        val category = Category.fromName(c0.category)
        val business = !c0.isGroup && SenderNames.isBusiness(address)
        val code = when (section) {
            // The OTP tab's rows are codes; each shows its code for a few hours (greyed after half an hour).
            InboxGroup.OTP -> if (System.currentTimeMillis() - c0.lastMessageAt < app.yarn.data.repo.FRESH_CODE_MS) {
                codeIn(c0.snippet, c0.lastMessageAt)?.let { it to c0.lastMessageAt }
            } else null
            // Other sections show only their own kind of message.
            null -> fresh ?: if (category == Category.OTP && !c0.snippetFromMe &&
                System.currentTimeMillis() - c0.lastMessageAt < app.yarn.data.repo.FRESH_CODE_MS
            ) codeIn(c0.snippet, c0.lastMessageAt)?.let { it to c0.lastMessageAt } else null
            else -> null
        }
        return InboxItem(
            conversation = c0,
            photoUri = when {
                c0.isGroup -> null
                business -> app.yarn.ui.common.BrandLogos.uri(c.app, address)
                else -> c.contacts.lookup(address)?.photoUri
            },
            isBusiness = business,
            group = section ?: InboxGroup.of(category),
            otpCode = code?.first,
            sim = if (sims.size > 1) sims.firstOrNull { it.subId == c0.lastSubId } else null,
            codeAt = code?.second ?: 0,
            logoMissing = pro && business && app.yarn.ui.common.BrandLogos.isMissing(c.app, address),
            logoFixable = !c0.isGroup && business && app.yarn.ui.common.BrandLogos.canCorrect(c.app, address),
        )
    }

    /** Only groups that actually contain messages are offered as filters. */
    private val spamTab = combine(c.db.conversations().spamCount(), c.db.conversations().unreadSpam()) { total, unread -> total to unread }

    /** Whether tabs are on (sorting) and which ones: Yarn Free has All and OTP; Pro has them all. */
    private data class TabSetup(val sorting: Boolean, val pro: Boolean, val custom: List<app.yarn.data.prefs.CustomTab>, val hidden: Set<String>)

    private val tabs = combine(
        c.settings.settings.map { Triple(it.sortingOn, it.customTabs, it.hiddenTabs) }, c.licence.access.map { it.isPro },
    ) { (sorting, custom, hidden), pro -> TabSetup(sorting, pro, custom, hidden) }.distinctUntilChanged()

    /** Every built-in tab, shown or not, for the tab editor. */
    val builtInTabs: StateFlow<List<BuiltInTab>> = c.settings.settings.map { s ->
        InboxGroup.entries.map { BuiltInTab(it.name, it.label, it.name !in s.hiddenTabs) } + BuiltInTab(SPAM_TAB, R.string.verdict_spam, SPAM_TAB !in s.hiddenTabs)
    }.stateIn(safeScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val customTabs: StateFlow<List<app.yarn.data.prefs.CustomTab>> = c.settings.settings.map { it.customTabs }
        .stateIn(safeScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val chips: StateFlow<List<InboxChip>> = combine(
        c.db.conversations().totalsByCategory(), ownTabs.flatMapLatest { c.conversations.observeTabCounts(InboxGroup.entries, it) }, spamTab, _filter, tabs,
    ) { totals, counts, spam, current, (sorting, pro, custom, hidden) ->
        val unreadAll = totals.sumOf { it.unread }
        // A chat counts once per tab it has messages in, and as unread there only if that part is unread.
        buildList {
            add(InboxChip(R.string.chip_all, InboxFilter()))
            if (!pro) {
                // Yarn Free: All and OTP, and a way to Pro's other tabs.
                if (sorting) {
                    add(InboxChip(InboxGroup.OTP.label, InboxGroup.OTP.filter, InboxGroup.OTP, counts[InboxGroup.OTP.name]?.unread ?: 0))
                    add(InboxChip(R.string.chip_pro_tabs, InboxFilter(), pro = true))
                }
                return@buildList
            }
            if (unreadAll > 0 || current.view == InboxView.UNREAD) add(InboxChip(R.string.filter_unread, InboxFilter(InboxView.UNREAD), unread = unreadAll))
            // With sorting off there are no tabs: one list, plus Unread and Spam.
            if (sorting) InboxGroup.entries.filter { it.name !in hidden }.forEach { g ->
                val n = counts[g.name]
                if ((n?.chats ?: 0) > 0 || g == InboxGroup.PERSONAL || current == g.filter) add(InboxChip(g.label, g.filter, g, n?.unread ?: 0, hideKey = g.name))
            }
            // Tabs the user made, after the built-in ones. One of a kind counts unread like a section.
            if (sorting) custom.forEach { t -> add(InboxChip(0, t.filter, unread = counts[t.id]?.unread ?: 0, custom = t)) }
            // Spam is a tab like the others, last in the row.
            val spamFilter = InboxFilter(InboxView.SPAM)
            if ((spam.first > 0 || current == spamFilter) && SPAM_TAB !in hidden) add(InboxChip(R.string.verdict_spam, spamFilter, unread = spam.second, hideKey = SPAM_TAB))
            // Always last: makes tabs and turns any of them on or off.
            if (sorting) add(InboxChip(R.string.chip_new_tab, InboxFilter(), add = true))
        }
    }.stateIn(safeScope, SharingStarted.WhileSubscribed(5_000), listOf(InboxChip(R.string.chip_all, InboxFilter())))

    /** You, for the profile button: the name and picture set in Yarn, else your "Me" card in Contacts. */
    val me: StateFlow<app.yarn.data.contacts.ContactInfo?> = combine(c.contacts.version, c.settings.settings) { _, s ->
        val card = c.contacts.me()
        val name = s.profileName.ifBlank { card?.name.orEmpty() }
        val photo = s.profilePhoto.ifBlank { card?.photoUri.orEmpty() }
        if (name.isBlank() && photo.isBlank()) null else app.yarn.data.contacts.ContactInfo(name, photo.ifBlank { null }, null, false)
    }
        .flowOn(Dispatchers.IO)
        .stateIn(safeScope, SharingStarted.WhileSubscribed(5_000), null)

    fun saveProfile(name: String, photo: android.graphics.Bitmap?, removePhoto: Boolean) = viewModelScope.launch(Dispatchers.IO + app.yarn.CrashLog.handler) {
        val uri = when {
            photo != null -> app.yarn.ui.inbox.ProfilePhoto.save(c.app, photo)
            removePhoto -> { app.yarn.ui.inbox.ProfilePhoto.clear(c.app); "" }
            else -> null
        }
        c.settings.update { it.copy(profileName = name, profilePhoto = uri ?: it.profilePhoto) }
    }

    val sims: StateFlow<List<SimInfo>> = c.sims.sims

    /** The crash report from last time, until it's shared or dismissed. */
    // Live, because a crash Android noted (native code, out of memory) is read just after launch.
    val crash: StateFlow<String?> = if (initial.view == InboxView.ALL) app.yarn.CrashLog.pendingReport else MutableStateFlow(null)
    fun dismissCrash() { app.yarn.CrashLog.dismiss() }

    /** Sorting / re-sorting progress, and any backup or restore under way. */
    val job = c.progress.job
    val backup = c.backup.state

    val spamUnread = c.db.conversations().unreadSpam().stateIn(safeScope, SharingStarted.WhileSubscribed(5_000), 0)

    val status: StateFlow<InboxStatus> = combine(
        c.isDefaultSmsApp, c.airplaneMode, c.db.messages().waitingForService(), c.db.messages().failedCount(), c.sync.progress,
    ) { def, air, waiting, failed, sync -> InboxStatus(def, air, waiting, failed, sync) }
        .stateIn(safeScope, SharingStarted.WhileSubscribed(5_000), InboxStatus())

    val settings: StateFlow<AppSettings> = c.settings.settings.stateIn(safeScope, SharingStarted.Eagerly, AppSettings())

    /** Old codes and offers that could be cleared; only counted while the inbox would suggest a clean-up. */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    val junk: StateFlow<Int> = c.settings.settings
        .map { s -> initial.view == InboxView.ALL && s.initialImportDone && !Cleaner.isAutoCleanOn(s) && System.currentTimeMillis() - s.cleanHintDismissedAt > CLEAN_HINT_SNOOZE_MS }
        .distinctUntilChanged()
        .flatMapLatest { eligible ->
            if (!eligible) flowOf(0)
            else c.db.conversations().totalsByCategory().debounce(2_000).map {
                val found = c.cleaner.scan()
                (found[JunkKind.CODES]?.size ?: 0) + (found[JunkKind.OFFERS]?.size ?: 0)
            }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(safeScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun dismissCleanHint() = viewModelScope.launch(app.yarn.CrashLog.handler) { c.settings.update { it.copy(cleanHintDismissedAt = System.currentTimeMillis()) } }
    fun dismissCleanReport() = viewModelScope.launch(app.yarn.CrashLog.handler) { c.settings.update { it.copy(autoCleanReport = -1) } }

    private val _selection = MutableStateFlow<Set<Long>>(emptySet())
    val selection: StateFlow<Set<Long>> = _selection

    private val _events = MutableSharedFlow<UndoEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<UndoEvent> = _events

    fun setFilter(f: InboxFilter) { _filter.value = f; clearSelection() }

    /** Adds a tab the user made and opens it. */
    fun addCustomTab(tab: app.yarn.data.prefs.CustomTab) = viewModelScope.launch(app.yarn.CrashLog.handler) {
        c.settings.update { s -> if (s.customTabs.size >= app.yarn.data.prefs.CustomTab.MAX) s else s.copy(customTabs = s.customTabs + tab) }
        setFilter(tab.filter)
    }

    /** Turns a built-in tab on or off; its messages stay in All either way. */
    fun setTabShown(key: String, shown: Boolean) = viewModelScope.launch(app.yarn.CrashLog.handler) {
        c.settings.update { s -> s.copy(hiddenTabs = if (shown) s.hiddenTabs - key else s.hiddenTabs + key) }
        val f = _filter.value
        val showing = if (key == SPAM_TAB) f.view == InboxView.SPAM else InboxGroup.entries.firstOrNull { it.filter == f }?.name == key
        if (!shown && showing) setFilter(InboxFilter())
    }

    fun removeCustomTab(tab: app.yarn.data.prefs.CustomTab) = viewModelScope.launch(app.yarn.CrashLog.handler) {
        c.settings.update { s -> s.copy(customTabs = s.customTabs.filterNot { it.id == tab.id }) }
        if (_filter.value.custom?.id == tab.id) setFilter(InboxFilter())
    }

    /** Recent chats to pick from when making a tab of chosen chats. */
    suspend fun recentChats(): List<ConversationEntity> = withContext(Dispatchers.IO) {
        c.db.conversations().recent(300)
    }

    init {
        // Sorting turned off, or Pro ended, while a tab was open: back to the one list.
        safeScope.launch {
            tabs.collect { (on, pro) ->
                val f = _filter.value
                val tab = f.view == InboxView.CATEGORY
                // Only the main inbox's tabs: the Spam page in the menu stays open on Yarn Free.
                val notFree = initial.view == InboxView.ALL && (f.view == InboxView.UNREAD || f.view == InboxView.SPAM || (tab && f != InboxGroup.OTP.filter))
                if ((!on && tab) || (!pro && notFree)) setFilter(InboxFilter())
            }
        }
    }

    fun toggle(id: Long) {
        _selection.value = _selection.value.let { if (id in it) it - id else it + id }
    }

    fun selectAll() { _selection.value = items.value.orEmpty().map { it.conversation.id }.toSet() }
    fun clearSelection() { _selection.value = emptySet() }

    private fun selected(): Set<Long> = _selection.value.also { clearSelection() }

    private fun act(ids: Set<Long>, block: suspend (Set<Long>) -> Unit) {
        if (ids.isEmpty()) return
        viewModelScope.launch(app.yarn.CrashLog.handler) { block(ids) }
    }

    fun archive(ids: Set<Long> = selected(), archived: Boolean = true) = act(ids) {
        c.conversations.setArchived(it, archived)
        _events.tryEmit(UndoEvent(if (archived) c.app.resources.getQuantityString(R.plurals.n_archived, it.size, it.size) else c.app.resources.getQuantityString(R.plurals.n_moved_inbox, it.size, it.size)) { c.conversations.setArchived(it, !archived) })
    }

    /** In a section, only that section's messages go; the rest of each chat stays in its own tab. */
    fun delete(ids: Set<Long> = selected()) = act(ids) {
        val section = section.value
        // Deleted messages go to the bin, so the snackbar can bring them straight back.
        val res = c.app.resources
        if (section == null) {
            val kept = c.conversations.delete(it)
            _events.tryEmit(
                if (kept.isEmpty()) UndoEvent(res.getQuantityString(R.plurals.n_conversations_deleted, it.size, it.size), null)
                else UndoEvent(res.getQuantityString(R.plurals.chats_to_bin_n, it.size, it.size)) { c.conversations.restoreFromBin(kept) },
            )
        } else {
            val (n, kept) = c.conversations.deleteSection(it, section.categories)
            _events.tryEmit(
                if (kept.isEmpty()) UndoEvent(res.getQuantityString(R.plurals.n_messages_deleted, n, n), null)
                else UndoEvent(res.getQuantityString(R.plurals.moved_to_bin_n, n, n)) { c.conversations.restoreFromBin(kept) },
            )
        }
    }

    fun markRead(ids: Set<Long> = selected()) = act(ids) { c.conversations.markRead(it, section.value?.categories.orEmpty()) }
    fun markUnread(ids: Set<Long> = selected()) = act(ids) { c.conversations.markUnread(it, section.value?.categories.orEmpty()) }

    fun markAllRead() {
        viewModelScope.launch(app.yarn.CrashLog.handler) {
            val ids = c.db.messages().unreadConversationIds()
            if (ids.isEmpty()) {
                _events.tryEmit(UndoEvent(c.app.getString(R.string.all_caught_up_msg), null))
                return@launch
            }
            c.conversations.markRead(ids)
            _events.tryEmit(UndoEvent(c.app.resources.getQuantityString(R.plurals.n_marked_read, ids.size, ids.size)) { c.conversations.markUnread(ids) })
        }
    }

    fun pin(pinned: Boolean, ids: Set<Long> = selected()) = act(ids) { c.conversations.setPinned(it, pinned) }
    fun star(starred: Boolean, ids: Set<Long> = selected()) = act(ids) { c.conversations.setStarred(it, starred) }
    fun mute(muted: Boolean, ids: Set<Long> = selected()) = act(ids) { c.conversations.setMuted(it, muted) }

    fun block(ids: Set<Long> = selected()) = act(ids) {
        c.conversations.block(it)
        _events.tryEmit(UndoEvent(c.app.getString(R.string.blocked_msg)) { c.conversations.unblock(it) })
    }

    fun unblock(ids: Set<Long> = selected()) = act(ids) { c.conversations.unblock(it) }

    fun spam(isSpam: Boolean, ids: Set<Long> = selected()) = act(ids) {
        c.conversations.setSpam(it, isSpam)
        if (isSpam) app.yarn.ui.common.reportSpamSenders(c, it)
        _events.tryEmit(UndoEvent(if (isSpam) c.app.getString(R.string.moved_spam_msg) else c.app.getString(R.string.moved_inbox_msg), null))
    }

    fun setCategory(category: Category, always: Boolean, ids: Set<Long> = selected()) = act(ids) {
        c.conversations.setCategory(it, category, always)
        _events.tryEmit(UndoEvent(c.app.getString(R.string.moved_to_group, c.app.getString(InboxGroup.of(category)?.label ?: R.string.category_generic)), null))
    }

    suspend fun transcript(ids: Set<Long>): String = buildString {
        ids.forEach { append(c.conversations.transcript(it)).append("\n\n") }
    }.trim()

    /** Swipe action: decides read/unread from the *current* row state, never a stale snapshot. */
    fun toggleRead(id: Long) {
        val current = items.value?.firstOrNull { it.conversation.id == id }?.conversation ?: return
        if (current.unreadCount > 0) markRead(setOf(id)) else markUnread(setOf(id))
    }

    fun togglePin(id: Long) {
        val current = items.value?.firstOrNull { it.conversation.id == id }?.conversation ?: return
        pin(!current.pinned, setOf(id))
    }

    fun copyCode(code: String) {
        app.yarn.notifications.NotificationActionReceiver.copySensitive(c.app, code)
        _events.tryEmit(UndoEvent(c.app.getString(R.string.code_copied_n, code), null))
    }

    fun refreshPlatformState() = c.refreshPlatformState()

    fun runUndo(e: UndoEvent) { e.undo?.let { u -> viewModelScope.launch(app.yarn.CrashLog.handler) { u() } } }

    companion object {
        /** The Spam tab's key among the tabs a user can turn off. */
        const val SPAM_TAB = "SPAM"

        fun sectionOf(f: InboxFilter): InboxGroup? =
            if (f.view != InboxView.CATEGORY) null
            else InboxGroup.entries.firstOrNull { it.categories == f.categories && it != InboxGroup.PERSONAL }

        private const val CLEAN_HINT_SNOOZE_MS = 30 * 86_400_000L
    }
}
