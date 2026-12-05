package app.yarn.data.brandpack

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Log
import androidx.core.content.edit
import app.yarn.BuildConfig
import app.yarn.intelligence.SenderNames
import app.yarn.ui.common.BrandLogos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Logos and business names that reach Yarn without an app update: a "brand pack" on Yarn's website
 * (pack.json and the logo images), checked each time Yarn is opened, at most every [CHECK_EVERY_MS].
 *
 * Every phone downloads the same whole pack, so the website never learns who messages anyone; nothing
 * about the user's messages is sent. Downloaded brands only name and show a logo for sender IDs Yarn
 * doesn't already know (see [SenderNames.setDownloaded]). The pack's spam list and spam rules only ever
 * judge senders Yarn doesn't know (see [app.yarn.intelligence.RemoteRules]); when they change, the last 30
 * days are quietly rechecked. A logo is only kept if its SHA-256 is the one the pack lists.
 */
class BrandPack(
    private val context: Context,
    private val baseUrl: String = BASE_URL,
    /** Runs after a new pack is in use, to refresh names shown in the inbox. */
    private val onChanged: suspend () -> Unit = {},
) {
    private val dir = File(context.filesDir, "brandpack")
    private val logoDir = File(dir, "logos")
    private val packFile = File(dir, "pack.json")
    private val prefs = context.getSharedPreferences("brandpack", Context.MODE_PRIVATE)
    private val busy = Mutex()

    /** Puts the pack saved on this phone (if any) to use; no network. */
    suspend fun loadSaved() = withContext(Dispatchers.IO) {
        val pack = runCatching { packFile.takeIf { it.exists() }?.readText()?.let(BrandPackFormat::parse) }.getOrNull() ?: return@withContext
        use(pack)
    }

    /** Checks the website for a changed pack, unless it was checked in the last [CHECK_EVERY_MS]. */
    suspend fun refreshIfDue(now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        if (now - prefs.getLong(K_CHECKED, 0) < CHECK_EVERY_MS) return@withContext
        if (!busy.tryLock()) return@withContext
        try {
            prefs.edit { putLong(K_CHECKED, now) }
            refresh()
        } catch (e: Exception) {
            Log.w(TAG, "Brand pack check failed", e)
        } finally {
            busy.unlock()
        }
    }

    private suspend fun refresh() {
        val response = get(baseUrl + "pack.json", MAX_PACK_BYTES, prefs.getString(K_ETAG, null)) ?: return
        if (response.notModified) return
        val pack = BrandPackFormat.parse(response.body.decodeToString()) ?: return
        val builtIn = builtInHashes()
        logoDir.mkdirs()
        var complete = true
        for (key in BrandPackFormat.toFetch(pack, builtIn::get, ::savedHash)) {
            val bytes = get(baseUrl + "logos/$key.webp", MAX_LOGO_BYTES)?.body
            if (bytes == null || sha256(bytes) != pack.logos[key] || !isImage(bytes)) {
                complete = false
                continue
            }
            val tmp = File(logoDir, "$key.webp.tmp")
            tmp.writeBytes(bytes)
            tmp.renameTo(File(logoDir, "$key.webp"))
        }
        // Logos the pack no longer lists go.
        logoDir.listFiles()?.forEach { f -> if (f.name.removeSuffix(".webp") !in pack.logos) f.delete() }
        val tmp = File(dir, "pack.json.tmp")
        tmp.writeText(response.body.decodeToString())
        tmp.renameTo(packFile)
        // Only remember the version once every logo arrived, so a missed one is fetched next time.
        prefs.edit { putString(K_ETAG, if (complete) response.etag else null) }
        use(pack)
        onChanged()
    }

    private fun use(pack: BrandPackFormat.Pack) {
        SenderNames.setDownloaded(pack.brands)
        SenderNames.setFixes(pack.fixes)
        app.yarn.intelligence.KnownSpam.set(pack.spam)
        app.yarn.intelligence.RemoteRules.set(pack.rules, pack.rulesOff)
        // A changed spam list or rule set quietly rechecks the last 30 days, not every message.
        val spamRules = spamSignature(pack)
        if (prefs.getString(K_SPAM_RULES, null) != spamRules) {
            prefs.edit { putString(K_SPAM_RULES, spamRules) }
            runCatching { app.yarn.work.ReanalyzeWorker.enqueueRecheck(context) }
        }
        val saved = logoDir.listFiles()?.filter { it.name.endsWith(".webp") }?.map { it.name.removeSuffix(".webp") }?.toSet().orEmpty()
        BrandLogos.useDownloaded(logoDir, saved.filter { savedHash(it) == pack.logos[it] }.toSet())
    }

    private fun spamSignature(pack: BrandPackFormat.Pack): String =
        sha256((pack.spam.sorted().joinToString(",") + "|" + pack.rulesOff + "|" + pack.rules.joinToString("\n")).toByteArray())

    private fun savedHash(key: String): String? = File(logoDir, "$key.webp").takeIf { it.exists() }?.let { runCatching { sha256(it.readBytes()) }.getOrNull() }

    /** SHA-256 of each logo built into this version of Yarn, worked out once per version. */
    private fun builtInHashes(): Map<String, String> {
        val cache = File(dir, "builtin-${BuildConfig.VERSION_CODE}.json")
        runCatching { if (cache.exists()) return JSONObject(cache.readText()).let { o -> o.keys().asSequence().associateWith { o.getString(it) } } }
        val out = HashMap<String, String>()
        context.assets.list("logos")?.forEach { f ->
            if (f.endsWith(".webp")) runCatching { context.assets.open("logos/$f").use { out[f.removeSuffix(".webp")] = sha256(it.readBytes()) } }
        }
        dir.mkdirs()
        dir.listFiles()?.filter { it.name.startsWith("builtin-") }?.forEach { it.delete() }
        runCatching { cache.writeText(JSONObject(out as Map<*, *>).toString()) }
        return out
    }

    private class Response(val body: ByteArray, val etag: String?, val notModified: Boolean)

    private fun get(url: String, maxBytes: Int, etag: String? = null): Response? {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("Accept", "application/json, image/webp")
            etag?.let { c.setRequestProperty("If-None-Match", it) }
            when (c.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> Response(ByteArray(0), etag, true)
                HttpURLConnection.HTTP_OK -> {
                    val out = ByteArrayOutputStream()
                    c.inputStream.use { input ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            if (out.size() > maxBytes) return null
                        }
                    }
                    Response(out.toByteArray(), c.getHeaderField("ETag"), false)
                }
                else -> null
            }
        } finally {
            c.disconnect()
        }
    }

    private fun isImage(bytes: ByteArray): Boolean {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        return o.outWidth in 16..1024 && o.outHeight in 16..1024
    }

    companion object {
        private const val TAG = "BrandPack"
        /** Yarn's website (GitHub Pages); the pack lives in docs/brandpack in the repository. */
        const val BASE_URL = "https://karanmittal01.github.io/Yarn/brandpack/"
        /** The website lets phones reuse a file for 10 minutes, so checking more often finds nothing new. */
        const val CHECK_EVERY_MS = 10 * 60 * 1000L
        private const val MAX_PACK_BYTES = 2 * 1024 * 1024
        private const val MAX_LOGO_BYTES = 256 * 1024
        private const val K_CHECKED = "checked_at"
        private const val K_ETAG = "etag"
        private const val K_SPAM_RULES = "spam_rules"

        fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
