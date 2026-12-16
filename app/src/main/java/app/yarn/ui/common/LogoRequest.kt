package app.yarn.ui.common

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import app.yarn.BuildConfig
import app.yarn.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Asking for a missing logo in one tap. The request goes to Yarn's developer over the internet, as an
 * answer to a Google Form whose answers land in a sheet the developer reads; with no internet, it goes
 * as a text from the phone's own SIM instead. It carries the sender's ID, the name Yarn shows for it,
 * Yarn's version and, unless the user leaves it out, the sender's latest message with every digit and
 * link path hidden ([excerpt]). The user sees the exact text first. Each sender is asked for once.
 */
object LogoRequests {
    enum class Outcome { SENT, ALREADY, LIMIT, FAILED }

    /** A day's requests at most, so a slip of the finger never sends a pile of texts. */
    private const val DAILY_LIMIT = 10
    private const val DAY_MS = 86_400_000L

    private fun prefs(context: Context) = context.getSharedPreferences("logo_requests", Context.MODE_PRIVATE)

    /** "CP-APLPHR-S" and "APLPHR" are the same sender: the six letters in the middle. */
    fun key(address: String): String {
        val parts = address.trim().uppercase().split('-').filter { it.isNotBlank() }
        return (if (parts.size >= 2) parts[1] else parts.firstOrNull()).orEmpty()
    }

    fun wasRequested(context: Context, address: String): Boolean =
        key(address) in prefs(context).getStringSet(K_SENT, emptySet()).orEmpty()

    /**
     * The text that is sent: the sender's ID and the name Yarn shows for it, Yarn's version, and the
     * message [sample] when given (already passed through [excerpt]).
     */
    fun text(name: String, address: String, sample: String? = null, version: Int = BuildConfig.VERSION_CODE): String {
        val id = address.trim().uppercase()
        val plainId = name.isBlank() || name.equals(id, ignoreCase = true) || name.equals(key(address), ignoreCase = true)
        val who = if (plainId) id else "$id, shown as \"$name\""
        val head = "Yarn logo request: $who. Yarn $version"
        return if (sample.isNullOrBlank()) head else "$head\nMessage: \"$sample\""
    }

    private val URL = Regex("(?i)\\b(?:https?://)?((?:[a-z0-9-]+\\.)+[a-z]{2,})(/\\S*)?")
    private val EMAIL = Regex("(?i)[\\w.+-]+@((?:[\\w-]+\\.)+[a-z]{2,})")
    /** An @ handle with no website after it: an ABHA address ("asha12@abdm") or a UPI ID ("asha@okhdfc"). */
    private val HANDLE = Regex("(?i)(?<![\\w.])[\\w.+-]+@([a-z][\\w-]*)(?![\\w.-]*\\.[a-z])")
    /** A password, user ID or application number, and the value after it ("Password is: Abc@12"). */
    private val SECRET = Regex(
        "(?i)\\b(passwords?|passwd|pwd|pin|user ?id|username|login ?id|log-?in id|registration (?:no|number)|reg\\.? ?no|" +
            "roll (?:no|number)|appl(?:n|ication)?\\.? ?(?:no|number)|app\\. ?no|snap id|file (?:no|number)|pnr)\\.?" +
            "(?:\\s*(?:is|:|-|=|#)\\s*)*\\s*\\S+",
    )
    /** The name a message greets: "Dear Asha Rao," or "Hi RAHUL!", but not "Dear Customer,". */
    private val GREETING = Regex(
        "(?i)\\b(dear|hi|hello|hey)\\s+(?!(?:customer|candidate|applicant|user|sir|madam|member|parent|player|client|all|team|friend|valued)\\b)" +
            "[a-z][a-z.']*(?:\\s+[a-z][a-z.']*){0,3}(?=\\s*[,!:])",
    )

    /**
     * A message as it may leave the phone in a logo request: every digit becomes "#" (codes, amounts,
     * account and phone numbers), a link keeps only its website ("r35.in/...", the rest can carry personal
     * tokens), an email address only its domain, and it's cut to [max] characters. Plain dots, not "…",
     * so an English message stays in the plain SMS alphabet (160 characters a part, not 70).
     */
    fun excerpt(message: String, max: Int = 280): String {
        // Email addresses first: their first half can look like a website ("care.team@…"). Then handles
        // with no website after the @ (ABHA and UPI addresses), what follows a password or an ID, and the
        // person a message greets ("Dear Asha Rao,").
        val body = EMAIL.replace(message) { "...@" + it.groupValues[1] }
            .let { HANDLE.replace(it) { m -> "...@" + m.groupValues[1] } }
            .let { SECRET.replace(it) { m -> m.groupValues[1] + " ..." } }
            .let { GREETING.replace(it) { m -> m.groupValues[1] + " ..." } }
        val out = StringBuilder()
        var at = 0
        fun plain(s: String) = out.append(s.replace(Regex("\\d"), "#"))
        for (m in URL.findAll(body)) {
            if (m.range.first > 0 && body[m.range.first - 1] == '@') continue // part of an email address
            plain(body.substring(at, m.range.first))
            out.append(m.groupValues[1].lowercase()).append(if (m.groupValues[2].length > 1) "/..." else "")
            at = m.range.last + 1
        }
        plain(body.substring(at))
        val flat = out.toString().replace(Regex("\\s+"), " ").trim()
        return if (flat.length <= max) flat else flat.take(max - 3).trimEnd() + "..."
    }

    /** The Google Form that collects logo requests (its answers go to a sheet Yarn's developer reads). */
    const val FORM_URL = "https://docs.google.com/forms/d/e/1FAIpQLSeq7OmifcbvzY7cV6m4AI8iX3Aztek_FR0zXVRbnoCs9w3P-w/formResponse"
    private const val F_SENDER = "entry.278660007"
    private const val F_NAME = "entry.1822263441"
    private const val F_MESSAGE = "entry.1238436914"
    private const val F_VERSION = "entry.1936892628"

    /** The form answer for a request: the same facts as [text], one per question. */
    fun formBody(name: String, address: String, sample: String?, version: Int = BuildConfig.VERSION_CODE): String =
        listOf(F_SENDER to address.trim().uppercase(), F_NAME to name.trim(), F_MESSAGE to sample.orEmpty(), F_VERSION to version.toString())
            .joinToString("&") { (k, v) -> k + "=" + java.net.URLEncoder.encode(v, "UTF-8") }

    /** Posts the answer; true when the form took it. */
    private fun postForm(url: String, body: String): Boolean = runCatching {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            // A redirect means a sign-in page, not a saved answer.
            c.instanceFollowRedirects = false
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            c.outputStream.use { it.write(body.toByteArray()) }
            c.responseCode in 200..299
        } finally {
            c.disconnect()
        }
    }.getOrDefault(false)

    suspend fun send(context: Context, name: String, address: String, sample: String? = null, formUrl: String = FORM_URL): Outcome = withContext(Dispatchers.IO) {
        val prefs = prefs(context)
        val sent = prefs.getStringSet(K_SENT, emptySet()).orEmpty()
        val key = key(address)
        if (key in sent) return@withContext Outcome.ALREADY
        val now = System.currentTimeMillis()
        val today = prefs.getStringSet(K_TIMES, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.filter { now - it < DAY_MS }
        if (today.size >= DAILY_LIMIT) return@withContext Outcome.LIMIT
        // Over the internet first: free, and no phone number goes with it. A text only when that fails.
        val ok = postForm(formUrl, formBody(name, address, sample)) || sendAsText(context, name, address, sample)
        if (!ok) return@withContext Outcome.FAILED
        prefs.edit {
            putStringSet(K_SENT, sent + key)
            putStringSet(K_TIMES, (today + now).map { it.toString() }.toSet())
        }
        Outcome.SENT
    }

    /**
     * The request as a text from the phone's SIM to Yarn's developer. Counted as sent only once the phone
     * confirms it went out (no signal, no SIM or no balance all fail here), so it can be tried again.
     */
    private suspend fun sendAsText(context: Context, name: String, address: String, sample: String?): Boolean {
        val number = Feedback.whatsAppNumber(context) ?: return false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return false
        return withTimeoutOrNull(SENT_TIMEOUT_MS) { sendAndConfirm(context, "+$number", text(name, address, sample)) } ?: false
    }

    /** Sends one text and waits for the radio's answer for every part: true when all went out. */
    private suspend fun sendAndConfirm(context: Context, to: String, text: String): Boolean = suspendCancellableCoroutine { cont ->
        val app = context.applicationContext
        val action = "${app.packageName}.LOGO_REQUEST_SENT.${System.nanoTime()}"
        var remaining = 0
        var failed = false
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (resultCode != Activity.RESULT_OK) failed = true
                if (--remaining <= 0) {
                    runCatching { app.unregisterReceiver(this) }
                    if (cont.isActive) cont.resume(!failed)
                }
            }
        }
        ContextCompat.registerReceiver(app, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        cont.invokeOnCancellation { runCatching { app.unregisterReceiver(receiver) } }
        try {
            val sims = app.container.sims
            val sms = sims.smsManager(sims.resolveSubId(-1))
            val parts = sms.divideMessage(text)
            remaining = parts.size
            val sent = ArrayList(parts.indices.map { i ->
                PendingIntent.getBroadcast(
                    app, i, Intent(action).setPackage(app.packageName),
                    PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_MUTABLE,
                )
            })
            if (parts.size == 1) sms.sendTextMessage(to, null, parts[0], sent[0], null)
            else sms.sendMultipartTextMessage(to, null, parts, sent, null)
        } catch (e: Exception) {
            runCatching { app.unregisterReceiver(receiver) }
            if (cont.isActive) cont.resume(false)
        }
    }

    /** The latest message a sender sent in chat [conversationId], as it may leave the phone ([excerpt]). */
    suspend fun latestSample(context: Context, conversationId: Long): String? = withContext(Dispatchers.IO) {
        context.applicationContext.container.db.messages().recent(conversationId, 20)
            .firstOrNull { !it.outgoing && it.body.isNotBlank() }?.body?.let { excerpt(it) }
    }

    /** A business in the user's chats with no logo in Yarn yet. */
    data class Missing(val address: String, val name: String, val conversationId: Long)

    /**
     * Every business in the user's chats that has no logo and hasn't been asked for, one per sender,
     * latest first. Spam, blocked and group chats are left out.
     */
    suspend fun missing(context: Context): List<Missing> = withContext(Dispatchers.IO) {
        val sent = prefs(context).getStringSet(K_SENT, emptySet()).orEmpty()
        context.applicationContext.container.db.conversations().all()
            .filter { !it.spam && !it.blocked && !it.isGroup && it.messageCount > 0 }
            .sortedByDescending { it.lastMessageAt }
            .mapNotNull { c -> c.addresses.singleOrNull()?.takeIf { BrandLogos.isMissing(context, it) }?.let { Missing(it, c.title, c.id) } }
            .filter { key(it.address) !in sent }
            .distinctBy { key(it.address) }
    }

    /**
     * Asks for all of [items] at once, over the internet only: never as texts, as there may be dozens.
     * Each one is remembered as it goes, so a dropped connection keeps what was sent. Gives up after a
     * few failures in a row (no internet) and returns how many were sent.
     */
    suspend fun sendAll(
        context: Context,
        items: List<Missing>,
        withMessages: Boolean,
        formUrl: String = FORM_URL,
        onProgress: (Int) -> Unit = {},
    ): Int = withContext(Dispatchers.IO) {
        val prefs = prefs(context)
        var sent = 0
        var failedInARow = 0
        for (item in items.take(MAX_AT_ONCE)) {
            val key = key(item.address)
            if (key in prefs.getStringSet(K_SENT, emptySet()).orEmpty()) continue
            val sample = if (withMessages) latestSample(context, item.conversationId) else null
            if (postForm(formUrl, formBody(item.name, item.address, sample))) {
                prefs.edit { putStringSet(K_SENT, prefs.getStringSet(K_SENT, emptySet()).orEmpty() + key) }
                sent++
                failedInARow = 0
                onProgress(sent)
            } else if (++failedInARow >= 3) {
                break
            }
        }
        sent
    }

    /**
     * When the user agreed to share missing logos ([app.yarn.data.prefs.AppSettings.shareLogos]): asks for
     * every business without a logo, by sender ID and the name Yarn shows, never a message. Each is sent
     * once. Runs after the user agrees and with Yarn's twice-daily housekeeping.
     */
    suspend fun shareMissing(context: Context, withSamples: Boolean = false): Int =
        runCatching { sendAll(context, missing(context), withMessages = withSamples) }.getOrDefault(0)

    /** The "Help Yarn grow" notice's current version: 2 says a masked message sample goes with each ID. */
    const val SHARE_NOTICE = 2

    // ---- Wrong name or logo ---------------------------------------------------------------------

    /**
     * The form's Name answer for a wrong name or logo: marked so the developer's sheet tells it apart
     * from a request, with what Yarn shows and, if the user said, who the sender really is.
     */
    fun correctionName(shownAs: String, actually: String?): String {
        val right = actually?.filterNot { it.isISOControl() }?.trim()?.take(60)?.takeIf { it.isNotEmpty() }
        return "WRONG: shown as \"${shownAs.trim()}\"" + (right?.let { "; it's \"$it\"" } ?: "")
    }

    fun wasReported(context: Context, address: String): Boolean =
        key(address) in prefs(context).getStringSet(K_REPORTED, emptySet()).orEmpty()

    /**
     * Tells Yarn's developer a sender shows the wrong name or logo, over the internet only. Once per
     * sender, and counted in the day's limit with logo requests.
     */
    suspend fun report(context: Context, shownAs: String, address: String, actually: String?, sample: String?, formUrl: String = FORM_URL): Outcome = withContext(Dispatchers.IO) {
        val prefs = prefs(context)
        val reported = prefs.getStringSet(K_REPORTED, emptySet()).orEmpty()
        val key = key(address)
        if (key in reported) return@withContext Outcome.ALREADY
        val now = System.currentTimeMillis()
        val today = prefs.getStringSet(K_TIMES, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.filter { now - it < DAY_MS }
        if (today.size >= DAILY_LIMIT) return@withContext Outcome.LIMIT
        if (!postForm(formUrl, formBody(correctionName(shownAs, actually), address, sample))) return@withContext Outcome.FAILED
        prefs.edit {
            putStringSet(K_REPORTED, reported + key)
            putStringSet(K_TIMES, (today + now).map { it.toString() }.toSet())
        }
        Outcome.SENT
    }

    private const val K_REPORTED = "reported"

    /** The form's Name answer for a spam report, so the developer's sheet tells it apart. */
    const val SPAM_MARK = "SPAM"
    private const val SPAM_DAILY_LIMIT = 30
    private const val K_SPAMMED = "spammed"
    private const val K_SPAM_TIMES = "spam_times"

    /** A business's letter sender ID ("JX-PRDFGG-P"): never a person's number or a numeric short code. */
    fun isBusinessId(address: String): Boolean {
        val a = address.trim()
        if (a.startsWith("+") || a.contains('@')) return false
        val k = key(a)
        return k.length in 3..9 && k.all { it in 'A'..'Z' || it in '0'..'9' } && k.any { it in 'A'..'Z' }
    }

    /**
     * When the user reports a business as spam: its sender ID, and nothing else (no message text, no
     * phone number), goes to Yarn's developer over the internet, so it can be blocked on every phone
     * through the website's spam list. Once per sender, quietly; a failure is simply dropped.
     */
    suspend fun reportSpam(context: Context, address: String, formUrl: String = FORM_URL): Outcome = withContext(Dispatchers.IO) {
        if (!isBusinessId(address)) return@withContext Outcome.FAILED
        val prefs = prefs(context)
        val done = prefs.getStringSet(K_SPAMMED, emptySet()).orEmpty()
        val key = key(address)
        if (key in done) return@withContext Outcome.ALREADY
        val now = System.currentTimeMillis()
        val today = prefs.getStringSet(K_SPAM_TIMES, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.filter { now - it < DAY_MS }
        if (today.size >= SPAM_DAILY_LIMIT) return@withContext Outcome.LIMIT
        if (!postForm(formUrl, formBody(SPAM_MARK, address, null))) return@withContext Outcome.FAILED
        prefs.edit {
            putStringSet(K_SPAMMED, done + key)
            putStringSet(K_SPAM_TIMES, (today + now).map { it.toString() }.toSet())
        }
        Outcome.SENT
    }

    /** At most this many in one go, so one tap stays a reasonable number of form answers. */
    const val MAX_AT_ONCE = 200

    private const val SENT_TIMEOUT_MS = 60_000L
    private const val K_SENT = "sent"
    private const val K_TIMES = "times"
}

/**
 * The settings row that asks for every missing logo in one go: how many businesses in the user's
 * chats have none, and a tap to see exactly what is sent and send it.
 */
@Composable
fun MissingLogosRow() {
    val context = LocalContext.current
    var round by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val missing by androidx.compose.runtime.produceState<List<LogoRequests.Missing>?>(null, round) {
        value = LogoRequests.missing(context)
    }
    var asking by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    // While sending: how many have gone, of how many.
    var progress by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Pair<Int, Int>?>(null) }
    val list = missing
    app.yarn.ui.settings.ClickRow(
        stringResource(R.string.logos_request_all),
        summary = when {
            progress != null -> progress!!.let { (done, total) -> stringResource(R.string.logos_requesting, done, total) }
            list == null -> null
            list.isEmpty() -> stringResource(R.string.logos_none_missing)
            else -> androidx.compose.ui.res.pluralStringResource(R.plurals.logos_missing_count, list.size, list.size)
        },
        icon = androidx.compose.material.icons.Icons.Outlined.Storefront,
    ) {
        when {
            progress != null || list == null -> Unit
            list.isEmpty() -> Toast.makeText(context, R.string.logos_none_missing, Toast.LENGTH_SHORT).show()
            else -> asking = true
        }
    }
    if (asking && list != null) {
        var include by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(androidx.compose.ui.res.pluralStringResource(R.plurals.logos_request_all_title, list.size, list.size)) },
            text = { MissingLogosPreview(list, include) { include = it } },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    val total = list.size.coerceAtMost(LogoRequests.MAX_AT_ONCE)
                    progress = 0 to total
                    val app = context.applicationContext
                    // Yarn's own scope, so leaving the page doesn't stop it.
                    app.container.scope.launch(Dispatchers.Main) {
                        val sent = LogoRequests.sendAll(app, list, include) { done -> progress = done to total }
                        val note = when {
                            sent == 0 -> app.getString(R.string.logos_request_offline)
                            sent < total -> app.getString(R.string.logos_requested_some, sent, total)
                            else -> app.resources.getQuantityString(R.plurals.logos_requested_all, sent, sent)
                        }
                        Toast.makeText(app, note, Toast.LENGTH_LONG).show()
                        progress = null
                        round++
                    }
                }) { Text(stringResource(R.string.logo_request_send)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** What the one-tap request sends: what happens, the businesses it names, and the switch for their messages. */
@Composable
internal fun MissingLogosPreview(items: List<LogoRequests.Missing>, include: Boolean, onInclude: (Boolean) -> Unit) {
    val m = androidx.compose.material3.MaterialTheme
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
        Text(stringResource(R.string.logos_request_all_body))
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.padding(top = 12.dp).fillMaxWidth()
                .background(m.colorScheme.surfaceVariant, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .padding(12.dp),
        ) {
            items.take(LogoRequests.MAX_AT_ONCE).forEach { item ->
                val id = item.address.trim().uppercase()
                val plain = item.name.isBlank() || item.name.equals(id, ignoreCase = true) || item.name.equals(LogoRequests.key(id), ignoreCase = true)
                Text(if (plain) id else "${item.name} · $id", style = m.typography.bodySmall, modifier = androidx.compose.ui.Modifier.padding(vertical = 2.dp))
            }
        }
        androidx.compose.foundation.layout.Row(
            androidx.compose.ui.Modifier.fillMaxWidth().padding(top = 8.dp)
                .toggleable(include, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onInclude),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.logos_include_messages), androidx.compose.ui.Modifier.weight(1f), style = m.typography.bodyMedium)
            androidx.compose.material3.Switch(checked = include, onCheckedChange = null)
        }
    }
}

/**
 * Confirms, then sends the request for [address]'s logo, showing the exact text first. The sender's
 * latest message (from chat [conversationId]) goes along, digits and link paths hidden, unless the user
 * switches it off. Shows nothing if it was already asked for, just a note saying so.
 */
@Composable
fun LogoRequestDialog(name: String, address: String, conversationId: Long? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current
    if (LogoRequests.wasRequested(context, address)) {
        androidx.compose.runtime.LaunchedEffect(address) {
            Toast.makeText(context, R.string.logo_already_requested, Toast.LENGTH_SHORT).show()
            onDismiss()
        }
        return
    }
    val shown = name.ifBlank { address }
    val sample by androidx.compose.runtime.produceState<String?>(null, conversationId) {
        value = conversationId?.let { LogoRequests.latestSample(context, it) }
    }
    var include by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(true) }
    val message = sample?.takeIf { include }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.logo_request_title, shown)) },
        text = { LogoRequestPreview(name, address, sample, include) { include = it } },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                // Yarn's own scope: the dialog is already gone when the text goes out.
                val app = context.applicationContext
                Toast.makeText(app, R.string.logo_request_sending, Toast.LENGTH_SHORT).show()
                app.container.scope.launch(Dispatchers.Main) {
                    val note = when (LogoRequests.send(app, name, address, message)) {
                        LogoRequests.Outcome.SENT -> R.string.logo_requested
                        LogoRequests.Outcome.ALREADY -> R.string.logo_already_requested
                        LogoRequests.Outcome.LIMIT -> R.string.logo_request_limit
                        LogoRequests.Outcome.FAILED -> R.string.logo_request_failed
                    }
                    Toast.makeText(app, note, Toast.LENGTH_SHORT).show()
                }
            }) { Text(stringResource(R.string.logo_request_send)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The dialog's body: what happens, the exact text that goes out, and the switch for the message. */
@Composable
internal fun LogoRequestPreview(name: String, address: String, sample: String?, include: Boolean, onInclude: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
        Text(stringResource(R.string.logo_request_body))
        // Exactly what goes out.
        Text(
            LogoRequests.text(name, address, sample?.takeIf { include }),
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            modifier = androidx.compose.ui.Modifier.padding(top = 12.dp).fillMaxWidth()
                .background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .padding(12.dp),
        )
        if (sample != null) {
            androidx.compose.foundation.layout.Row(
                androidx.compose.ui.Modifier.fillMaxWidth().padding(top = 8.dp)
                    .toggleable(include, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onInclude),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.logo_request_include), androidx.compose.ui.Modifier.weight(1f), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                androidx.compose.material3.Switch(checked = include, onCheckedChange = null)
            }
        }
    }
}

/**
 * Sends the sender ID of each one-business conversation in [ids] that the user just reported as spam
 * ([LogoRequests.reportSpam]). Runs on the app's scope, so leaving the screen doesn't cut it short.
 */
fun reportSpamSenders(c: app.yarn.AppContainer, ids: Collection<Long>) {
    c.scope.launch {
        ids.take(LogoRequests.MAX_AT_ONCE).forEach { id ->
            val address = c.db.conversations().get(id)?.addresses?.singleOrNull() ?: return@forEach
            if (LogoRequests.isBusinessId(address)) LogoRequests.reportSpam(c.app, address)
        }
    }
}

/**
 * "Help Yarn grow", shown once: Yarn sends the sender IDs of businesses that have no logo yet, by itself,
 * so their names and logos can be added for everyone, and says exactly what goes and what never does.
 * Sharing starts when the notice is closed, by OK, a tap outside or Back; turning it off is in Settings,
 * Business logos.
 */
@Composable
fun ShareLogosDialog(onOk: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onOk,
        icon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Storefront, null) },
        title = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(app.yarn.R.string.share_logos_title)) },
        text = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(app.yarn.R.string.share_logos_text)) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onOk) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(app.yarn.R.string.ok)) } },
    )
}
