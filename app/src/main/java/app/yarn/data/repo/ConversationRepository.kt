package app.yarn.data.repo

import android.content.Context
import android.net.Uri
import androidx.sqlite.db.SimpleSQLiteQuery
import app.yarn.ai.IntelligenceEngine
import app.yarn.data.contacts.ContactsRepository
import app.yarn.data.db.BlockRuleEntity
import app.yarn.data.db.ConversationEntity
import app.yarn.data.db.MessageEntity
import app.yarn.data.db.MessageKind
import app.yarn.data.db.MessageSearchResult
import app.yarn.data.db.MessageStatus
import app.yarn.data.db.YarnDatabase
import app.yarn.intelligence.Category
import app.yarn.intelligence.group
import app.yarn.intelligence.CategoryGroup
import app.yarn.intelligence.PriorityContext
import app.yarn.messaging.MessageSender
import app.yarn.notifications.Notifier
import app.yarn.telephony.PhoneNumbers
import app.yarn.telephony.SystemBlockList
import app.yarn.telephony.TelephonyStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.text.DateFormat
import java.util.Date
import app.yarn.R

enum class InboxView { ALL, HOME, IMPORTANT, UNREAD, CATEGORY, ARCHIVED, SPAM, BLOCKED, STARRED }

/** A list in the inbox. [InboxView.HOME] lists the sections the user picked ([homeCategories]). */
data class InboxFilter(
    val view: InboxView = InboxView.ALL,
    val categories: Set<Category> = emptySet(),
)

/**
 * The inbox tabs people see (with Home, All and Spam): few, so a message has one obvious home. Orders,
 * deliveries, trips and service notices have no tab of their own; they're in All, and on Home if the user
 * picks "Everything else" ([HOME_OTHER]). The analyser still tells every kind apart ([CategoryGroup]) for
 * notifications.
 */
enum class InboxGroup(@androidx.annotation.StringRes val label: Int, val kinds: Set<CategoryGroup>, val representative: Category) {
    PERSONAL(R.string.group_personal, setOf(CategoryGroup.PERSONAL), Category.PERSONAL),
    OTP(R.string.group_otp, setOf(CategoryGroup.OTP), Category.OTP),
    MONEY(R.string.group_money, setOf(CategoryGroup.TRANSACTIONS), Category.BANKING),
    OFFERS(R.string.group_offers, setOf(CategoryGroup.OFFERS), Category.PROMOTIONS);

    val categories: Set<Category> get() = Category.entries.filter { it.group in kinds }.toSet()
    val filter: InboxFilter get() = InboxFilter(InboxView.CATEGORY, categories)

    companion object {
        fun of(category: Category?): InboxGroup? = category?.group?.let { k -> entries.firstOrNull { k in it.kinds } }
    }
}

/** Home's choice for the kinds with no tab: orders, deliveries, travel and service notices. */
const val HOME_OTHER = "OTHER"

/** The kinds of message with no tab of their own. */
val OTHER_KINDS: Set<CategoryGroup> = setOf(CategoryGroup.SHOPPING, CategoryGroup.TRAVEL, CategoryGroup.UPDATES)

/** What Home shows out of the box. */
val DEFAULT_HOME: Set<String> = setOf(InboxGroup.PERSONAL.name, InboxGroup.OTP.name, InboxGroup.MONEY.name)

/** Everything Home can show, in the order the picker lists it. */
val HOME_CHOICES: List<String> = InboxGroup.entries.map { it.name } + HOME_OTHER

/** The categories Home lists for [sections]; null when that's everything, so Home is the same as All. */
fun homeCategories(sections: Set<String>): Set<Category>? {
    val picked = sections.filter { it in HOME_CHOICES }.toSet().ifEmpty { DEFAULT_HOME }
    if (picked.containsAll(HOME_CHOICES)) return null
    val kinds = InboxGroup.entries.filter { it.name in picked }.flatMap { it.kinds } + (if (HOME_OTHER in picked) OTHER_KINDS else emptySet())
    return Category.entries.filter { it.group in kinds }.toSet()
}

/**
 * Conversation-level reads and bulk actions. Every action that changes OS-visible state
 * (read flags, deletions, blocks) is mirrored into the system provider when we are allowed to.
 */
class ConversationRepository(
    private val context: Context,
    private val db: YarnDatabase,
    private val store: TelephonyStore,
    private val contacts: ContactsRepository,
    private val engine: IntelligenceEngine,
    private val notifier: Notifier,
    private val providerLock: Mutex,
    scope: CoroutineScope,
    private val bin: RecycleBin,
) : MessageSender.ConversationWriter {

    @Volatile private var blockRules: List<BlockRuleEntity> = emptyList()

    init {
        scope.launch { db.blocks().observe().collect { blockRules = it } }
    }

    /** The chats in a list. Home must be resolved to its categories first ([homeCategories]). */
    fun observe(filter: InboxFilter): Flow<List<ConversationEntity>> {
        val base = "blocked = 0 AND (messageCount > 0 OR (draft IS NOT NULL AND draft != ''))"
        val live = "$base AND archived = 0 AND spam = 0"
        if (filter.view == InboxView.CATEGORY) return observeTab(filter)
        val where = when (filter.view) {
            InboxView.ALL, InboxView.HOME, InboxView.CATEGORY -> live
            InboxView.IMPORTANT -> "$live AND ((unreadCount > 0 AND importance >= 65) OR starred = 1)"
            InboxView.UNREAD -> "$live AND unreadCount > 0"
            InboxView.ARCHIVED -> "$base AND archived = 1 AND spam = 0"
            InboxView.SPAM -> "$base AND spam = 1"
            InboxView.BLOCKED -> "blocked = 1"
            InboxView.STARRED -> "$base AND starred = 1"
        }
        val order = if (filter.view == InboxView.ALL || filter.view == InboxView.HOME) "pinned DESC, pinnedAt DESC, lastMessageAt DESC" else "lastMessageAt DESC"
        return db.conversations().observe(SimpleSQLiteQuery("SELECT * FROM conversations WHERE $where ORDER BY $order"))
    }

    /**
     * A tab (or Home) lists every chat with a received message of its kinds ([TabRules]), so a bank chat
     * can be in OTP and Money at once. Each row shows that tab's newest message and unread count. With
     * Personal among the kinds, chats show whole and chats with nothing received yet are kept.
     */
    private fun observeTab(filter: InboxFilter): Flow<List<ConversationEntity>> {
        val keep = if (Category.PERSONAL in filter.categories) "c.category IN (${sqlList(filter.categories)})" else null
        val whole = keep != null
        return db.conversations().observeSections(SimpleSQLiteQuery(sectionQuery(TabRules.inCategories(filter.categories), keep))).map { rows ->
            rows.map { r ->
                val c = r.conversation
                val inTab = r.sectionDate > 0
                // A whole chat shows as it is, unless its newest message belongs to another tab.
                if (whole && (!inTab || c.snippetFromMe || r.sectionDate >= c.lastMessageAt)) {
                    if (inTab) c.copy(unreadCount = r.sectionUnread) else c
                } else {
                    c.copy(
                        snippet = r.sectionSnippet.take(200).ifBlank { if (r.sectionAttachments) "Attachment" else "" },
                        snippetFromMe = false,
                        snippetStatus = app.yarn.data.db.MessageStatus.RECEIVED,
                        lastMessageAt = r.sectionDate,
                        unreadCount = r.sectionUnread,
                        draft = null,
                        hasFailed = false,
                    )
                }
            }
                // In the order the rows show their times (a chat may show an older message of this tab's kind).
                .sortedWith(compareByDescending<ConversationEntity> { it.pinned }.thenByDescending { it.pinnedAt }.thenByDescending { it.lastMessageAt })
        }
    }

    /** For each tab, by key: how many chats it lists, and how many have unread messages there. */
    fun observeTabCounts(tabs: Map<String, Set<Category>>): Flow<Map<String, app.yarn.data.db.TabCount>> {
        val sql = TabRules.countsQuery(tabs) ?: return kotlinx.coroutines.flow.flowOf(emptyMap())
        return db.conversations().observeTabCounts(SimpleSQLiteQuery(sql)).map { rows -> rows.associateBy { it.tab } }
    }

    override suspend fun ensure(threadId: Long, addresses: List<String>) {
        val existing = db.conversations().get(threadId)
        val iso = PhoneNumbers.countryIso(context)
        if (existing == null) {
            val first = addresses.firstOrNull().orEmpty()
            db.conversations().insertIgnore(
                ConversationEntity(
                    id = threadId, addresses = addresses, displayName = contacts.displayName(addresses, iso),
                    hasBusinessSender = addresses.size == 1 && (first.any { it.isLetter() } || first.filter { it.isDigit() }.length in 3..8),
                ),
            )
        } else if (existing.addresses.isEmpty() && addresses.isNotEmpty()) {
            db.conversations().update(existing.copy(addresses = addresses, displayName = contacts.displayName(addresses, iso)))
        }
    }

    suspend fun titleFor(id: Long): String = db.conversations().get(id)?.title ?: context.getString(R.string.unknown)

    /** Re-resolves contact names after the address book changes. */
    suspend fun refreshDisplayNames() {
        val iso = PhoneNumbers.countryIso(context)
        var unread = 0
        for (c in db.conversations().all()) {
            // One odd address mustn't leave every chat after it with its old name.
            val name = runCatching { contacts.displayName(c.addresses, iso) }.getOrElse { app.yarn.CrashLog.record(it, fatal = false); continue }
            if (name != c.displayName) db.conversations().setDisplayName(c.id, name)
            // A business chat whose address Yarn couldn't read goes into the feedback report (a few per
            // launch), so its exact shape can be supported. It's a business's address, nothing personal.
            val a = c.addresses.singleOrNull().orEmpty()
            if (name == a && '@' in a && a.substringBefore('@').count { it.isLetter() } >= 12 && unread++ < 3) {
                app.yarn.CrashLog.record(IllegalStateException("Unreadable business chat address: $a"), fatal = false)
            }
        }
    }

    suspend fun priorityContext(conversationId: Long): PriorityContext {
        val c = db.conversations().get(conversationId) ?: return PriorityContext()
        val incoming = db.messages().incomingCount(conversationId)
        val outgoing = db.messages().outgoingCount(conversationId)
        val rate = if (incoming >= 3) (outgoing.toFloat() / incoming).coerceIn(0f, 1f) else null
        return PriorityContext(replyRate = rate, pinned = c.pinned || c.starred, muted = c.muted)
    }

    // ---- blocking -----------------------------------------------------------------------------

    enum class Block { NONE, FILTER, DROP }

    fun blockDecision(address: String, text: String): Block {
        val key = PhoneNumbers.matchKey(address)
        if (blockRules.any { it.type == BlockRuleEntity.NUMBER && it.value == key }) return Block.DROP
        if (PhoneNumbers.isDialable(address) && SystemBlockList.isBlocked(context, address)) return Block.DROP
        val lower = text.lowercase()
        if (lower.isNotEmpty() && blockRules.any { it.type == BlockRuleEntity.KEYWORD && lower.contains(it.value) }) return Block.FILTER
        return Block.NONE
    }

    suspend fun blockNumbers(addresses: Collection<String>) {
        val now = System.currentTimeMillis()
        for (a in addresses) {
            db.blocks().insert(BlockRuleEntity(type = BlockRuleEntity.NUMBER, value = PhoneNumbers.matchKey(a), createdAt = now))
            if (PhoneNumbers.isDialable(a)) SystemBlockList.block(context, a)
        }
    }

    suspend fun unblockNumber(address: String) {
        db.blocks().delete(BlockRuleEntity.NUMBER, PhoneNumbers.matchKey(address))
        if (PhoneNumbers.isDialable(address)) SystemBlockList.unblock(context, address)
        val key = PhoneNumbers.matchKey(address)
        val affected = db.conversations().all().filter { c -> c.blocked && c.addresses.any { PhoneNumbers.matchKey(it) == key } }
        db.conversations().setBlocked(affected.map { it.id }, false)
    }

    suspend fun addKeywordFilter(keyword: String) {
        val k = keyword.trim().lowercase()
        if (k.length < 2) return
        db.blocks().insert(BlockRuleEntity(type = BlockRuleEntity.KEYWORD, value = k, createdAt = System.currentTimeMillis()))
    }

    suspend fun removeRule(id: Long) = db.blocks().delete(id)

    suspend fun block(conversationIds: Collection<Long>) {
        val convs = db.conversations().getAll(conversationIds)
        blockNumbers(convs.flatMap { it.addresses })
        db.conversations().setBlocked(conversationIds, true)
        conversationIds.forEach { notifier.cancel(it) }
        markRead(conversationIds)
    }

    suspend fun unblock(conversationIds: Collection<Long>) {
        val convs = db.conversations().getAll(conversationIds)
        convs.flatMap { it.addresses }.forEach { unblockNumber(it) }
        db.conversations().setBlocked(conversationIds, false)
    }

    // ---- bulk conversation actions ----------------------------------------------------------

    /**
     * Reads one section of these chats ([categories]), leaving their other messages unread. Chats the
     * user moved to a category are one section, so they're read whole.
     */
    suspend fun markRead(conversationIds: Collection<Long>, categories: Set<Category>) {
        if (categories.isEmpty()) return markRead(conversationIds)
        val (locked, open) = db.conversations().getAll(conversationIds).partition { it.categoryLocked }
        markRead(locked.map { it.id })
        val ids = open.map { it.id }
        if (ids.isEmpty()) return
        val names = categories.map { it.name }
        val sms = db.messages().unreadProviderIdsIn(ids, names, MessageKind.SMS)
        val mms = db.messages().unreadProviderIdsIn(ids, names, MessageKind.MMS)
        db.messages().markReadIn(ids, names)
        providerLock.withLock { store.markRead(sms, mms) }
        ids.forEach { db.conversations().refresh(it); if (db.conversations().get(it)?.unreadCount == 0) notifier.cancel(it) }
    }

    suspend fun markUnread(conversationIds: Collection<Long>, categories: Set<Category>) {
        if (categories.isEmpty()) return markUnread(conversationIds)
        for (c in db.conversations().getAll(conversationIds)) {
            if (c.categoryLocked) { markUnread(listOf(c.id)); continue }
            val latest = db.messages().latestIncomingIn(c.id, categories.map { it.name }) ?: continue
            db.messages().markUnread(latest.id)
            latest.providerId?.let { pid -> providerLock.withLock { store.markUnread(latest.kind, pid) } }
            db.conversations().refresh(c.id)
        }
    }

    /**
     * Deletes one section of these chats; the rest of each chat stays where it belongs. Returns how
     * many messages went, and their bin ids for undo.
     */
    suspend fun deleteSection(conversationIds: Collection<Long>, categories: Set<Category>): Pair<Int, List<Long>> {
        val (locked, open) = db.conversations().getAll(conversationIds).partition { it.categoryLocked }
        val kept = if (locked.isNotEmpty()) delete(locked.map { it.id }) else emptyList()
        val ids = if (open.isEmpty()) emptyList() else db.messages().idsIn(open.map { it.id }, categories.map { it.name })
        return (ids.size + locked.sumOf { it.messageCount }) to (kept + deleteMessages(ids))
    }

    suspend fun markRead(conversationIds: Collection<Long>) {
        if (conversationIds.isEmpty()) return
        val sms = db.messages().unreadProviderIds(conversationIds, MessageKind.SMS)
        val mms = db.messages().unreadProviderIds(conversationIds, MessageKind.MMS)
        db.messages().markRead(conversationIds)
        providerLock.withLock { store.markRead(sms, mms) }
        conversationIds.forEach { db.conversations().refresh(it); notifier.cancel(it); notifier.clearDismissal(it) }
    }

    suspend fun markUnread(conversationIds: Collection<Long>) {
        for (id in conversationIds) {
            db.messages().markLatestUnread(id)
            val latest = db.messages().recent(id, 20).firstOrNull { !it.outgoing }
            latest?.providerId?.let { pid -> providerLock.withLock { store.markUnread(latest.kind, pid) } }
            db.conversations().refresh(id)
        }
    }

    suspend fun setPinned(ids: Collection<Long>, pinned: Boolean) = db.conversations().setPinned(ids, pinned, System.currentTimeMillis())
    suspend fun setArchived(ids: Collection<Long>, archived: Boolean) {
        db.conversations().setArchived(ids, archived)
        if (archived) ids.forEach { notifier.cancel(it) }
    }
    suspend fun setMuted(ids: Collection<Long>, muted: Boolean) {
        db.conversations().setMuted(ids, muted)
        if (muted) ids.forEach { notifier.cancel(it) }
    }
    suspend fun setStarred(ids: Collection<Long>, starred: Boolean) = db.conversations().setStarred(ids, starred)

    /** Deletes whole chats; their messages go to the bin first. Returns the bin ids, for undo. */
    suspend fun delete(conversationIds: Collection<Long>): List<Long> {
        val messages = db.messages().inConversations(conversationIds)
        val kept = bin.keep(messages)
        deleteLocalFiles(messages.map { it.id })
        providerLock.withLock { conversationIds.filter { it > 0 }.forEach { store.deleteThread(it) } }
        db.conversations().delete(conversationIds)
        notifier.forget(conversationIds)
        return kept
    }

    /** Marks conversations as spam / not spam, teaches the model, and remembers the sender. */
    suspend fun setSpam(conversationIds: Collection<Long>, spam: Boolean) {
        val messages = db.messages().inConversations(conversationIds).filter { !it.outgoing }.sortedByDescending { it.date }.take(20)
        engine.learnSpam(messages, spam)
        for (id in conversationIds) {
            if (spam) {
                db.conversations().setCategory(listOf(id), Category.SPAM.name, locked = true)
            } else {
                val latest = db.messages().recent(id, 20).firstOrNull { !it.outgoing }
                db.conversations().setCategory(listOf(id), latest?.category?.takeIf { it != Category.SPAM.name } ?: Category.PERSONAL.name, locked = false)
            }
            reanalyze(id)
            if (spam) notifier.cancel(id)
        }
    }

    /** User moved conversations to a category. Optionally always apply to these senders. */
    suspend fun setCategory(conversationIds: Collection<Long>, category: Category, alwaysForSender: Boolean) {
        val latestIncoming = conversationIds.mapNotNull { id -> db.messages().recent(id, 10).firstOrNull { !it.outgoing } }
        engine.learnCategory(latestIncoming, category, alwaysForSender)
        db.conversations().setCategory(conversationIds, category.name, locked = true)
        conversationIds.forEach { db.conversations().refresh(it) }
    }

    /** Re-runs analysis on recent messages of a conversation (after learning changed). */
    suspend fun reanalyze(conversationId: Long) {
        val ctx = priorityContext(conversationId)
        db.messages().recent(conversationId, 50).forEach { engine.analyzeAndStore(it.id, ctx) }
        db.conversations().refresh(conversationId)
    }

    suspend fun setPreferredSim(conversationId: Long, subId: Int) = db.conversations().setPreferredSub(conversationId, subId)
    suspend fun rename(conversationId: Long, title: String?) = db.conversations().setCustomTitle(conversationId, title?.takeIf { it.isNotBlank() })
    suspend fun saveDraft(conversationId: Long, text: String) {
        val current = db.conversations().get(conversationId)?.draft.orEmpty()
        if (current == text.ifBlank { "" }) return // unchanged: don't bump the conversation to the top
        db.conversations().setDraft(conversationId, text.ifBlank { null }, System.currentTimeMillis())
        db.conversations().refresh(conversationId)
    }

    // ---- messages ---------------------------------------------------------------------------

    /**
     * Deletes messages here and in the system store, in batches so thousands go quickly. Every
     * delete goes to the bin first (unless the user turned the bin off); returns the bin ids, for undo.
     */
    suspend fun deleteMessages(ids: Collection<Long>, onProgress: (Int) -> Unit = {}): List<Long> {
        val touched = HashSet<Long>()
        val kept = ArrayList<Long>()
        // One time for the whole delete, so the bin knows what went together (a message and its reactions).
        val now = System.currentTimeMillis()
        // Reactions go with the message they're on: left behind, "Laughed at “hello”" would show as a
        // text of its own once "hello" is gone. They go last, without counting towards progress.
        val reactions = app.yarn.messaging.Reactions.on(db.messages(), ids) - ids.toSet()
        var done = 0
        suspend fun deleteChunk(chunk: List<Long>) {
            val messages = db.messages().getAll(chunk)
            kept += bin.keep(messages, now)
            deleteLocalFiles(chunk)
            providerLock.withLock {
                val sms = ArrayList<Long>()
                messages.forEach { m ->
                    m.providerId?.let { if (m.kind == MessageKind.SMS) sms += it else store.deleteMms(it) }
                    m.extraProviderIds?.split(',')?.mapNotNull { it.toLongOrNull() }?.let(sms::addAll)
                }
                store.deleteSms(sms)
            }
            db.messages().delete(chunk)
            messages.mapTo(touched) { it.conversationId }
        }
        for (chunk in ids.chunked(DELETE_BATCH)) {
            deleteChunk(chunk)
            done += chunk.size
            onProgress(done)
        }
        reactions.chunked(DELETE_BATCH).forEach { deleteChunk(it) }
        touched.forEach { db.conversations().refresh(it) }
        return kept
    }

    /**
     * Puts binned messages back. Texts go back into the system message store too (when Yarn may
     * write to it), so every SMS app sees them again; multimedia messages come back in Yarn only.
     * Returns how many came back.
     */
    suspend fun restoreFromBin(binIds: Collection<Long>): Int {
        // A message's reactions come back with it.
        val items = bin.withReactions(db.bin().getAll(binIds)).sortedBy { it.date }
        val touched = HashSet<Long>()
        var restored = 0
        for (b in items) {
            val single = b.address.split(',').size == 1
            val written = providerLock.withLock {
                val row = when {
                    b.kind != MessageKind.SMS || !single -> null
                    b.outgoing -> store.insertSentSms(b.address, b.body, b.date, b.dateSent, b.subId)
                    else -> store.insertIncomingSms(b.address, b.body, b.date, b.dateSent, b.subId, read = true)
                }
                val threadId = row?.second ?: runCatching { store.threadIdFor(b.addresses.toSet()) }.getOrNull() ?: b.conversationId
                ensure(threadId, b.addresses)
                val sent = b.status == MessageStatus.SENT || b.status == MessageStatus.DELIVERED
                val id = db.messages().insert(
                    MessageEntity(
                        conversationId = threadId, kind = b.kind, providerId = row?.first, address = b.address, body = b.body, subject = b.subject,
                        date = b.date, dateSent = b.dateSent, outgoing = b.outgoing,
                        // Something that never went out comes back as failed, so it can be resent by hand.
                        status = if (!b.outgoing) MessageStatus.RECEIVED else if (sent) b.status else MessageStatus.FAILED,
                        subId = b.subId, read = true, seen = true, starred = b.starred,
                        hasAttachments = b.attachments.isNotEmpty(), category = b.category,
                    ),
                )
                if (id > 0 && b.attachments.isNotEmpty()) db.messages().insertAttachments(bin.attachmentsFor(b, id))
                id.takeIf { it > 0 }?.let { it to threadId }
            } ?: continue
            engine.analyzeAndStore(written.first)
            touched += written.second
            restored++
        }
        // The files now belong to the restored messages, so only the bin rows go.
        db.bin().delete(items.map { it.id })
        touched.forEach { db.conversations().refresh(it) }
        return restored
    }

    suspend fun setMessagesStarred(ids: Collection<Long>, starred: Boolean) = db.messages().setStarred(ids, starred)

    /** Correct the category of individual messages (from the conversation screen). */
    suspend fun recategorizeMessages(ids: Collection<Long>, category: Category, alwaysForSender: Boolean) {
        val messages = db.messages().getAll(ids)
        engine.learnCategory(messages, category, alwaysForSender)
        messages.forEach { db.messages().update(it.copy(category = category.name, categorySource = "USER", categoryReasons = "You chose this category")) }
        messages.map { it.conversationId }.distinct().forEach { db.conversations().refresh(it) }
    }

    private suspend fun deleteLocalFiles(messageIds: Collection<Long>) {
        db.messages().attachmentsFor(messageIds).forEach { a ->
            val uri = Uri.parse(a.uri)
            if (uri.scheme == "file") uri.path?.let { File(it).delete() }
        }
    }

    /** Plain-text transcript for sharing or exporting a conversation. */
    suspend fun transcript(conversationId: Long): String {
        val c = db.conversations().get(conversationId) ?: return ""
        val fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        val msgs = db.messages().recent(conversationId, 5000).sortedBy { it.date }
        return buildString {
            appendLine(context.getString(R.string.transcript_header, c.title))
            appendLine()
            msgs.forEach { m -> appendLine("[${fmt.format(Date(m.date))}] ${if (m.outgoing) context.getString(R.string.me) else senderName(m)}: ${m.body}${if (m.hasAttachments) context.getString(R.string.attachment_tag) else ""}") }
        }
    }

    fun senderName(m: MessageEntity): String {
        if (m.outgoing) return context.getString(R.string.you)
        return contacts.lookup(m.address)?.name ?: PhoneNumbers.format(m.address, PhoneNumbers.countryIso(context))
    }

    // ---- search -------------------------------------------------------------------------------

    data class SearchResults(val conversations: List<ConversationEntity>, val messages: List<MessageSearchResult>)

    suspend fun search(query: String, categories: Set<Category> = emptySet(), starredOnly: Boolean = false): SearchResults {
        val q = query.trim()
        if (q.isEmpty()) return SearchResults(emptyList(), emptyList())
        val like = "%" + q.replace("%", "").replace("_", "") + "%"
        val digits = q.filter { it.isDigit() }
        val convs = (db.conversations().searchByName(like) + if (digits.length >= 3) db.conversations().searchByName("%$digits%") else emptyList())
            .distinctBy { it.id }.filter { !it.blocked }
        val match = ftsQuery(q)
        val messages = if (match.isEmpty()) emptyList() else runCatching { db.messages().search(match, 300) }.getOrDefault(emptyList())
            .filter { r -> (categories.isEmpty() || Category.fromName(r.message.category) in categories) && (!starredOnly || r.message.starred) }
        return SearchResults(if (categories.isEmpty() && !starredOnly) convs else emptyList(), messages)
    }

    /** Turns free text into a safe FTS4 prefix query: every word must match (AND). */
    private fun ftsQuery(q: String): String =
        q.split(Regex("\\s+")).map { it.replace(Regex("[^\\p{L}\\p{N}]"), "") }.filter { it.isNotEmpty() }
            .joinToString(" ") { "$it*" }
}

private const val DELETE_BATCH = 400

internal fun sqlList(categories: Collection<Category>) = categories.joinToString(",") { "'${it.name}'" }

/** How long a received code stays on its chat's row in the inbox, whatever arrives after it. */
const val FRESH_CODE_MS = 4 * 60 * 60 * 1000L

/** Emits "now minus [FRESH_CODE_MS]", refreshed every few minutes so old codes leave the inbox rows on time. */
fun freshCodeCutoff(): Flow<Long> = kotlinx.coroutines.flow.flow {
    while (true) {
        emit(System.currentTimeMillis() - FRESH_CODE_MS)
        kotlinx.coroutines.delay(10 * 60 * 1000L)
    }
}

/** SQL for one inbox section's rows (see [ConversationRepository.observe]); returns [app.yarn.data.db.SectionRow]s. */
internal fun sectionQuery(categories: Set<Category>): String =
    sectionQuery(TabRules.inCategories(categories), if (Category.PERSONAL in categories) "c.category IN (${sqlList(categories)})" else null)

/**
 * Chats with a received message matching [condition] (on message `m` in chat `k`), each with the newest
 * such message and its unread count. [keep] also lists chats with nothing received yet (only sent
 * messages or a draft) that match it, as Personal does.
 */
internal fun sectionQuery(condition: String, keep: String?): String {
    val section = "SELECT m.conversationId AS cid, m.body AS body, MAX(m.date) AS date, m.hasAttachments AS att, " +
        "SUM(CASE WHEN m.read = 0 THEN 1 ELSE 0 END) AS unread FROM messages m JOIN conversations k ON k.id = m.conversationId " +
        "WHERE m.outgoing = 0 AND $condition GROUP BY m.conversationId"
    val live = "c.blocked = 0 AND c.archived = 0 AND c.spam = 0 AND (c.messageCount > 0 OR (c.draft IS NOT NULL AND c.draft != ''))"
    val columns = "SELECT c.*, COALESCE(s.body, '') AS sectionSnippet, COALESCE(s.date, 0) AS sectionDate, " +
        "COALESCE(s.unread, 0) AS sectionUnread, COALESCE(s.att, 0) AS sectionAttachments FROM conversations c "
    return if (keep != null) {
        val nothingReceived = "NOT EXISTS (SELECT 1 FROM messages x WHERE x.conversationId = c.id AND x.outgoing = 0)"
        columns + "LEFT JOIN ($section) s ON s.cid = c.id WHERE $live AND (s.cid IS NOT NULL OR ($keep AND $nothingReceived)) " +
            "ORDER BY c.pinned DESC, c.pinnedAt DESC, c.lastMessageAt DESC"
    } else {
        columns + "JOIN ($section) s ON s.cid = c.id WHERE $live ORDER BY c.pinned DESC, c.pinnedAt DESC, s.date DESC"
    }
}
