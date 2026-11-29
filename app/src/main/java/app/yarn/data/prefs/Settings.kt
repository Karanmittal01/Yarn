package app.yarn.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.yarn.intelligence.Category
import app.yarn.intelligence.CategoryGroup
import app.yarn.intelligence.SpamSensitivity
import app.yarn.intelligence.group
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Locale

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class SwipeAction { NONE, ARCHIVE, DELETE, READ, PIN }

/** How a tab's new messages notify: pop up with sound, sit quietly in the shade, or not at all. */
enum class NotifyMode { SOUND, SILENT, OFF }

/** Out of the box, people, codes, money and trips ring; shopping and updates are quiet; offers stay off. */
val DEFAULT_NOTIFY: Map<CategoryGroup, NotifyMode> = mapOf(
    CategoryGroup.PERSONAL to NotifyMode.SOUND,
    CategoryGroup.OTP to NotifyMode.SOUND,
    CategoryGroup.TRANSACTIONS to NotifyMode.SOUND,
    CategoryGroup.SHOPPING to NotifyMode.SILENT,
    CategoryGroup.TRAVEL to NotifyMode.SOUND,
    CategoryGroup.UPDATES to NotifyMode.SILENT,
    CategoryGroup.OFFERS to NotifyMode.OFF,
)

/** [AppSettings.binDays]: never empty the bin automatically. */
const val BIN_NEVER_EMPTY = -1
/** [AppSettings.binDays]: don't use the bin; deleting is immediate and final. */
const val BIN_OFF = 0

/** How long the bin keeps messages: Yarn Free keeps them up to 7 days; Pro, 30 days or forever. */
fun binDaysFor(binDays: Int, pro: Boolean): Int = when {
    pro || binDays == BIN_OFF -> binDays
    binDays in 1..FREE_BIN_DAYS -> binDays
    else -> FREE_BIN_DAYS
}

const val FREE_BIN_DAYS = 7

/** How a message from tab [group] should notify. */
fun AppSettings.notifyFor(group: CategoryGroup): NotifyMode = notifyTabs[group] ?: DEFAULT_NOTIFY.getValue(group)

/**
 * How a message notifies, by the tab it sits in: [tab] is the user's own tab holding it (see [holding]),
 * null for its built-in tab, where [group] (its kind) decides. A tab of one kind shares that kind's
 * setting; a tab of chats or words has its own, and until one is chosen its messages notify as they
 * did before the tab was made.
 */
fun AppSettings.notifyFor(tab: CustomTab?, group: CategoryGroup): NotifyMode = when {
    tab?.kind != null -> notifyFor(tab.kind)
    tab != null -> tab.notify ?: notifyFor(group)
    else -> notifyFor(group)
}

/**
 * The user's own tab a received message sits in: the first, in row order, that wants it, as the inbox
 * reads it ([app.yarn.data.repo.TabRules]); null when none does and it stays in its built-in tab.
 * [category] is the chat's own when the user moved the chat as a whole.
 */
fun List<CustomTab>.holding(conversationId: Long, category: Category, body: String): CustomTab? = firstOrNull { t ->
    when {
        t.kind != null -> category.group == t.kind
        t.chats.isNotEmpty() -> conversationId in t.chats
        else -> t.words.map { it.trim() }.any { it.isNotEmpty() && body.contains(it, ignoreCase = true) }
    }
}

/** Messages are filed into tabs only while both Smart features and Smart sorting are on. */
val AppSettings.sortingOn: Boolean get() = aiEnabled && autoCategorize

/**
 * A tab the user made (Yarn Pro): one kind of message ([kind]: bank & payments, orders, travel),
 * the chats they picked ([chats], conversation ids), or messages containing any of [words].
 */
data class CustomTab(
    val id: String,
    val name: String,
    val kind: CategoryGroup? = null,
    val chats: List<Long> = emptyList(),
    val words: List<String> = emptyList(),
    /** How a tab of chats or words notifies; null: each message as in its built-in tab. A tab of one kind uses that kind's setting. */
    val notify: NotifyMode? = null,
) {
    companion object {
        /** At most this many, so the tab row stays easy to scan. */
        const val MAX = 5

        fun toJson(tabs: List<CustomTab>): String = org.json.JSONArray(tabs.map { t ->
            org.json.JSONObject()
                .put("id", t.id).put("name", t.name)
                .put("kind", t.kind?.name ?: "")
                .put("chats", org.json.JSONArray(t.chats))
                .put("words", org.json.JSONArray(t.words))
                .put("notify", t.notify?.name ?: "")
        }).toString()

        fun fromJson(json: String?): List<CustomTab> = runCatching {
            val a = org.json.JSONArray(json ?: return emptyList())
            (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i)
                val chats = o.optJSONArray("chats")?.let { c -> (0 until c.length()).map { c.getLong(it) } }.orEmpty()
                val words = o.optJSONArray("words")?.let { w -> (0 until w.length()).map { w.getString(it) } }.orEmpty()
                val kind = o.optString("kind").takeIf { it.isNotEmpty() }?.let { k -> runCatching { CategoryGroup.valueOf(k) }.getOrNull() }
                val notify = o.optString("notify").takeIf { it.isNotEmpty() }?.let { n -> runCatching { NotifyMode.valueOf(n) }.getOrNull() }
                CustomTab(o.getString("id"), o.getString("name"), kind, chats, words, notify)
                    .takeIf { it.kind != null || it.chats.isNotEmpty() || it.words.isNotEmpty() }
            }
        }.getOrDefault(emptyList())
    }
}

data class AppSettings(
    val onboardingDone: Boolean = false,
    /** Tabs the user made, after the built-in ones (Yarn Pro). */
    val customTabs: List<CustomTab> = emptyList(),
    /** Built-in tabs the user turned off ("PERSONAL", "OFFERS", "SPAM"…); their messages stay in All. */
    val hiddenTabs: Set<String> = emptySet(),
    /** Your name and picture as set in Yarn; blank falls back to your "Me" card in Contacts. */
    val profileName: String = "",
    val profilePhoto: String = "",
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    /** Yarn Pro: the accent colour (an [app.yarn.ui.theme.Accent] name); blank is Yarn blue. */
    val accent: String = "",
    /** Yarn Pro: the backdrop behind chats (an [app.yarn.ui.theme.Wallpaper] name); blank is the default wash. */
    val chatWallpaper: String = "",
    /** Ask the network to confirm delivery, so sent messages can show "Delivered". */
    val deliveryReports: Boolean = true,
    val groupMms: Boolean = true,
    val autoDownloadMms: Boolean = true,
    val autoDownloadMmsRoaming: Boolean = false,
    val sendDelaySeconds: Int = 0,
    val showNotificationPreviews: Boolean = true,
    /** Per tab; see [notifyFor]. */
    val notifyTabs: Map<CategoryGroup, NotifyMode> = DEFAULT_NOTIFY,
    val notifySpam: Boolean = false,
    val otpCopyAction: Boolean = true,
    val aiEnabled: Boolean = true,
    val autoCategorize: Boolean = true,
    val spamSensitivity: SpamSensitivity = SpamSensitivity.MEDIUM,
    val smartReplies: Boolean = true,
    val mlEntityExtraction: Boolean = true,
    val learningEnabled: Boolean = true,
    /** Language to translate messages into; "" follows Yarn's own language. */
    val translateTarget: String = "",
    /** Hinglish and languages the phone can't translate go to Google Translate, one message at a time, when tapped. */
    val onlineTranslation: Boolean = true,
    val localLlmPath: String? = null,
    val selfHostedAiEnabled: Boolean = false,
    val selfHostedAiUrl: String = "",
    val selfHostedAiModel: String = "",
    val appLock: Boolean = false,
    val lockTimeoutSeconds: Int = 60,
    val secureScreen: Boolean = false,
    /** Days deleted messages stay in the bin: [BIN_NEVER_EMPTY] keeps them, [BIN_OFF] deletes straight away. */
    val binDays: Int = 7,
    /** Delete one-time codes older than this many minutes (0 = keep). */
    val otpAutoDeleteMinutes: Int = 0,
    val spamAutoDeleteDays: Int = 30,
    /** Delete offers & promotions older than this many days (0 = keep). */
    val promoAutoDeleteDays: Int = 0,
    /** Messages removed by the first automatic clean-up, to tell the user once; -1 = already told. */
    val autoCleanReport: Int = 0,
    /** When the inbox's "clean up" suggestion was last dismissed. */
    val cleanHintDismissedAt: Long = 0,
    val swipeStart: SwipeAction = SwipeAction.ARCHIVE,
    val swipeEnd: SwipeAction = SwipeAction.READ,
    val dayFirstDates: Boolean = Locale.getDefault().country !in setOf("US", "CA", "PH", "BZ", "FM"),
    val initialImportDone: Boolean = false,
    /** Google account used for Drive backups, or null when backup is off. */
    val googleAccount: String? = null,
    val autoBackup: Boolean = true,
    val backupMedia: Boolean = true,
    val lastBackupAt: Long = 0,
    val lastBackupBytes: Long = 0,
    /** Version of the sorting rules the stored categories were computed with. */
    val rulesVersion: Int = 0,
    /** App version (versionCode) every message was last re-sorted with; an update re-sorts once. */
    val sortedForApp: Int = 0,
    /** A re-sort after an update that was interrupted resumes after this message id… */
    val resortCursor: Long = 0,
    /** …if it was for this app version. */
    val resortCursorFor: Int = 0,
    /** Yarn's own text size, applied on top of the phone's font size (1 = same as the phone). */
    val textScale: Float = 1f,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("settings")

class SettingsRepository(private val context: Context) {
    private object K {
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val profileName = stringPreferencesKey("profile_name")
        val profilePhoto = stringPreferencesKey("profile_photo")
        val theme = stringPreferencesKey("theme")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val accent = stringPreferencesKey("accent")
        val chatWallpaper = stringPreferencesKey("chat_wallpaper")
        // A new key: delivery reports used to default to off, and everyone should now get them.
        val deliveryReports = booleanPreferencesKey("delivery_reports_on")
        val groupMms = booleanPreferencesKey("group_mms")
        val autoDownloadMms = booleanPreferencesKey("auto_download_mms")
        val autoDownloadMmsRoaming = booleanPreferencesKey("auto_download_mms_roaming")
        val sendDelay = intPreferencesKey("send_delay")
        val previews = booleanPreferencesKey("notification_previews")
        /** Before per-tab choices: whether offers notified (silently). Read once to carry the choice over. */
        val notifyPromotions = booleanPreferencesKey("notify_promotions")
        val notifyTabs = stringPreferencesKey("notify_tabs")
        val customTabs = stringPreferencesKey("custom_tabs")
        val hiddenTabs = stringPreferencesKey("hidden_tabs")
        val notifySpam = booleanPreferencesKey("notify_spam")
        val otpCopy = booleanPreferencesKey("otp_copy")
        val aiEnabled = booleanPreferencesKey("ai_enabled")
        val autoCategorize = booleanPreferencesKey("auto_categorize")
        val spamSensitivity = stringPreferencesKey("spam_sensitivity")
        val smartReplies = booleanPreferencesKey("smart_replies")
        val mlEntities = booleanPreferencesKey("ml_entities")
        val learning = booleanPreferencesKey("learning")
        val translateTarget = stringPreferencesKey("translate_into")
        val onlineTranslation = booleanPreferencesKey("online_translation")
        val localLlmPath = stringPreferencesKey("local_llm_path")
        val selfHostedEnabled = booleanPreferencesKey("self_hosted_ai")
        val selfHostedUrl = stringPreferencesKey("self_hosted_ai_url")
        val selfHostedModel = stringPreferencesKey("self_hosted_ai_model")
        val appLock = booleanPreferencesKey("app_lock")
        val lockTimeout = intPreferencesKey("lock_timeout")
        val secureScreen = booleanPreferencesKey("secure_screen")
        val otpAutoDelete = intPreferencesKey("otp_auto_delete_hours")
        val otpAutoDeleteMinutes = intPreferencesKey("otp_auto_delete_minutes")
        val binDays = intPreferencesKey("bin_days")
        val spamAutoDelete = intPreferencesKey("spam_auto_delete_days")
        val promoAutoDelete = intPreferencesKey("promo_auto_delete_days")
        val autoCleanReport = intPreferencesKey("auto_clean_report")
        val cleanHintDismissedAt = longPreferencesKey("clean_hint_dismissed_at")
        val swipeStart = stringPreferencesKey("swipe_start")
        val swipeEnd = stringPreferencesKey("swipe_end")
        val dayFirst = booleanPreferencesKey("day_first")
        val importDone = booleanPreferencesKey("initial_import_done")
        val googleAccount = stringPreferencesKey("google_account")
        val autoBackup = booleanPreferencesKey("auto_backup")
        val backupMedia = booleanPreferencesKey("backup_media")
        val lastBackupAt = longPreferencesKey("last_backup_at")
        val lastBackupBytes = longPreferencesKey("last_backup_bytes")
        val rulesVersion = intPreferencesKey("rules_version")
        val sortedForApp = intPreferencesKey("sorted_for_app")
        val resortCursor = longPreferencesKey("resort_cursor")
        val resortCursorFor = intPreferencesKey("resort_cursor_for")
        val textScale = floatPreferencesKey("text_scale")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { readFrom(it, AppSettings()) }

    suspend fun current(): AppSettings = settings.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p ->
            val old = readFrom(p, AppSettings())
            val s = transform(old)
            p[K.onboardingDone] = s.onboardingDone
            p[K.profileName] = s.profileName
            p[K.profilePhoto] = s.profilePhoto
            p[K.theme] = s.theme.name
            p[K.dynamicColor] = s.dynamicColor
            p[K.accent] = s.accent
            p[K.chatWallpaper] = s.chatWallpaper
            p[K.deliveryReports] = s.deliveryReports
            p[K.groupMms] = s.groupMms
            p[K.autoDownloadMms] = s.autoDownloadMms
            p[K.autoDownloadMmsRoaming] = s.autoDownloadMmsRoaming
            p[K.sendDelay] = s.sendDelaySeconds
            p[K.previews] = s.showNotificationPreviews
            p[K.notifyTabs] = s.notifyTabs.entries.joinToString(",") { "${it.key.name}:${it.value.name}" }
            p[K.customTabs] = CustomTab.toJson(s.customTabs)
            p[K.hiddenTabs] = s.hiddenTabs.joinToString(",")
            p[K.notifySpam] = s.notifySpam
            p[K.otpCopy] = s.otpCopyAction
            p[K.aiEnabled] = s.aiEnabled
            p[K.autoCategorize] = s.autoCategorize
            p[K.spamSensitivity] = s.spamSensitivity.name
            p[K.smartReplies] = s.smartReplies
            p[K.mlEntities] = s.mlEntityExtraction
            p[K.learning] = s.learningEnabled
            p[K.translateTarget] = s.translateTarget
            p[K.onlineTranslation] = s.onlineTranslation
            if (s.localLlmPath != null) p[K.localLlmPath] = s.localLlmPath else p.remove(K.localLlmPath)
            p[K.selfHostedEnabled] = s.selfHostedAiEnabled
            p[K.selfHostedUrl] = s.selfHostedAiUrl
            p[K.selfHostedModel] = s.selfHostedAiModel
            p[K.appLock] = s.appLock
            p[K.lockTimeout] = s.lockTimeoutSeconds
            p[K.secureScreen] = s.secureScreen
            p[K.otpAutoDeleteMinutes] = s.otpAutoDeleteMinutes
            p[K.binDays] = s.binDays
            p.remove(K.otpAutoDelete)
            p[K.spamAutoDelete] = s.spamAutoDeleteDays
            p[K.promoAutoDelete] = s.promoAutoDeleteDays
            p[K.autoCleanReport] = s.autoCleanReport
            p[K.cleanHintDismissedAt] = s.cleanHintDismissedAt
            p[K.swipeStart] = s.swipeStart.name
            p[K.swipeEnd] = s.swipeEnd.name
            p[K.dayFirst] = s.dayFirstDates
            p[K.importDone] = s.initialImportDone
            if (s.googleAccount != null) p[K.googleAccount] = s.googleAccount else p.remove(K.googleAccount)
            p[K.autoBackup] = s.autoBackup
            p[K.backupMedia] = s.backupMedia
            p[K.lastBackupAt] = s.lastBackupAt
            p[K.lastBackupBytes] = s.lastBackupBytes
            p[K.rulesVersion] = s.rulesVersion
            p[K.sortedForApp] = s.sortedForApp
            p[K.resortCursor] = s.resortCursor
            p[K.resortCursorFor] = s.resortCursorFor
            p[K.textScale] = s.textScale
        }
    }

    private fun readNotifyTabs(p: Preferences, defaults: Map<CategoryGroup, NotifyMode>): Map<CategoryGroup, NotifyMode> {
        val legacyOffers = p[K.notifyPromotions]?.let { if (it) NotifyMode.SILENT else NotifyMode.OFF }
        val stored = p[K.notifyTabs].orEmpty().split(',').mapNotNull { pair ->
            val (g, m) = pair.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            val group = runCatching { CategoryGroup.valueOf(g) }.getOrNull() ?: return@mapNotNull null
            val mode = runCatching { NotifyMode.valueOf(m) }.getOrNull() ?: return@mapNotNull null
            group to mode
        }.toMap()
        return defaults + (legacyOffers?.let { mapOf(CategoryGroup.OFFERS to it) } ?: emptyMap()) + stored
    }

    private fun readFrom(p: Preferences, d: AppSettings): AppSettings = AppSettings(
        onboardingDone = p[K.onboardingDone] ?: d.onboardingDone,
        customTabs = p[K.customTabs]?.let { CustomTab.fromJson(it) } ?: d.customTabs,
        hiddenTabs = p[K.hiddenTabs]?.split(',')?.filter { it.isNotBlank() }?.toSet() ?: d.hiddenTabs,
        profileName = p[K.profileName] ?: d.profileName,
        profilePhoto = p[K.profilePhoto] ?: d.profilePhoto,
        theme = p[K.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: d.theme,
        dynamicColor = p[K.dynamicColor] ?: d.dynamicColor,
        accent = p[K.accent] ?: d.accent,
        chatWallpaper = p[K.chatWallpaper] ?: d.chatWallpaper,
        deliveryReports = p[K.deliveryReports] ?: d.deliveryReports,
        groupMms = p[K.groupMms] ?: d.groupMms,
        autoDownloadMms = p[K.autoDownloadMms] ?: d.autoDownloadMms,
        autoDownloadMmsRoaming = p[K.autoDownloadMmsRoaming] ?: d.autoDownloadMmsRoaming,
        sendDelaySeconds = p[K.sendDelay] ?: d.sendDelaySeconds,
        showNotificationPreviews = p[K.previews] ?: d.showNotificationPreviews,
        notifyTabs = readNotifyTabs(p, d.notifyTabs),
        notifySpam = p[K.notifySpam] ?: d.notifySpam,
        otpCopyAction = p[K.otpCopy] ?: d.otpCopyAction,
        aiEnabled = p[K.aiEnabled] ?: d.aiEnabled,
        autoCategorize = p[K.autoCategorize] ?: d.autoCategorize,
        spamSensitivity = p[K.spamSensitivity]?.let { runCatching { SpamSensitivity.valueOf(it) }.getOrNull() } ?: d.spamSensitivity,
        smartReplies = p[K.smartReplies] ?: d.smartReplies,
        mlEntityExtraction = p[K.mlEntities] ?: d.mlEntityExtraction,
        learningEnabled = p[K.learning] ?: d.learningEnabled,
        translateTarget = p[K.translateTarget] ?: d.translateTarget,
        onlineTranslation = p[K.onlineTranslation] ?: d.onlineTranslation,
        localLlmPath = p[K.localLlmPath],
        selfHostedAiEnabled = p[K.selfHostedEnabled] ?: d.selfHostedAiEnabled,
        selfHostedAiUrl = p[K.selfHostedUrl] ?: d.selfHostedAiUrl,
        selfHostedAiModel = p[K.selfHostedModel] ?: d.selfHostedAiModel,
        appLock = p[K.appLock] ?: d.appLock,
        lockTimeoutSeconds = p[K.lockTimeout] ?: d.lockTimeoutSeconds,
        secureScreen = p[K.secureScreen] ?: d.secureScreen,
        binDays = p[K.binDays] ?: d.binDays,
        otpAutoDeleteMinutes = p[K.otpAutoDeleteMinutes] ?: p[K.otpAutoDelete]?.let { it * 60 } ?: d.otpAutoDeleteMinutes,
        spamAutoDeleteDays = p[K.spamAutoDelete] ?: d.spamAutoDeleteDays,
        promoAutoDeleteDays = p[K.promoAutoDelete] ?: d.promoAutoDeleteDays,
        autoCleanReport = p[K.autoCleanReport] ?: d.autoCleanReport,
        cleanHintDismissedAt = p[K.cleanHintDismissedAt] ?: d.cleanHintDismissedAt,
        swipeStart = p[K.swipeStart]?.let { runCatching { SwipeAction.valueOf(it) }.getOrNull() } ?: d.swipeStart,
        swipeEnd = p[K.swipeEnd]?.let { runCatching { SwipeAction.valueOf(it) }.getOrNull() } ?: d.swipeEnd,
        dayFirstDates = p[K.dayFirst] ?: d.dayFirstDates,
        initialImportDone = p[K.importDone] ?: d.initialImportDone,
        googleAccount = p[K.googleAccount],
        autoBackup = p[K.autoBackup] ?: d.autoBackup,
        backupMedia = p[K.backupMedia] ?: d.backupMedia,
        lastBackupAt = p[K.lastBackupAt] ?: d.lastBackupAt,
        lastBackupBytes = p[K.lastBackupBytes] ?: d.lastBackupBytes,
        rulesVersion = p[K.rulesVersion] ?: d.rulesVersion,
        sortedForApp = p[K.sortedForApp] ?: d.sortedForApp,
        resortCursor = p[K.resortCursor] ?: d.resortCursor,
        resortCursorFor = p[K.resortCursorFor] ?: d.resortCursorFor,
        textScale = p[K.textScale] ?: d.textScale,
    )
}
