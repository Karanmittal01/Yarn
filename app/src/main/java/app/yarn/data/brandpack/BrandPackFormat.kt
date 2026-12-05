package app.yarn.data.brandpack

import app.yarn.intelligence.RemoteRules
import org.json.JSONObject

/**
 * The brand pack's file (pack.json), read and checked. It lists sender-ID prefixes with the brand they
 * belong to, corrections for sender IDs a prefix matched wrongly ("fixes": the right brand, or "" for
 * none), and each logo's SHA-256, so a logo file is only kept if it is exactly the one listed:
 *
 *     {"format": 1, "version": 20261204120000, "brands": [["BBLITZ", "Blitz"], …],
 *      "fixes": {"APLTYR": "Apollo Tyres", "SOMEID": ""}, "spam": ["PRDFGG", …], "logos": {"blitz": "<sha256>", …},
 *      "rules": [{"id": "admissions", "phrases": ["admissions? open", …], "weight": 0.6, "scam": false,
 *                 "link": true, "min": 2, "reason": "…"}, …], "rules_off": false}
 *
 * "rules" are spam rules ([RemoteRules]); "rules_off" turns them all off at once. Versions of Yarn from
 * before a key existed skip it, so the same file serves every version.
 * Nothing here touches the network or the disk.
 */
object BrandPackFormat {
    data class Pack(val version: Long, val brands: List<Pair<String, String>>, val logos: Map<String, String>, val fixes: Map<String, String> = emptyMap(), val spam: Set<String> = emptySet(),
        val rules: List<RemoteRules.Def> = emptyList(), val rulesOff: Boolean = false)

    const val FORMAT = 1
    private const val MAX_BRANDS = 20_000
    private const val MAX_LOGOS = 10_000
    private val PREFIX = Regex("[A-Z0-9]{3,8}")
    private val KEY = Regex("[a-z0-9]{1,64}")
    private val HASH = Regex("[0-9a-f]{64}")

    /** The pack in [text], keeping only well-formed entries; null for anything that isn't a pack Yarn reads. */
    fun parse(text: String): Pack? = runCatching {
        val o = JSONObject(text)
        if (o.optInt("format") != FORMAT) return null
        val list = o.getJSONArray("brands")
        if (list.length() > MAX_BRANDS) return null
        val brands = (0 until list.length()).mapNotNull { i ->
            val e = list.optJSONArray(i) ?: return@mapNotNull null
            val prefix = e.optString(0)
            val name = e.optString(1).trim()
            if (PREFIX.matches(prefix) && name.length in 1..60 && name.none { it.isISOControl() }) prefix to name else null
        }
        val logos = o.getJSONObject("logos")
        if (logos.length() > MAX_LOGOS) return null
        val hashes = HashMap<String, String>()
        logos.keys().forEach { k -> logos.optString(k).takeIf { KEY.matches(k) && HASH.matches(it) }?.let { hashes[k] = it } }
        val fixes = HashMap<String, String>()
        o.optJSONObject("fixes")?.let { f ->
            if (f.length() > MAX_BRANDS) return null
            f.keys().forEach { id ->
                val name = f.optString(id).trim()
                if (PREFIX.matches(id) && name.length <= 60 && name.none { it.isISOControl() }) fixes[id] = name
            }
        }
        // Sender IDs reported as spam.
        val spam = o.optJSONArray("spam")?.let { a -> (0 until minOf(a.length(), MAX_BRANDS)).map { a.optString(it) }.filter { PREFIX.matches(it) }.toSet() }.orEmpty()
        val rules = o.optJSONArray("rules")?.let { a ->
            (0 until minOf(a.length(), 200)).mapNotNull { i ->
                val r = a.optJSONObject(i) ?: return@mapNotNull null
                val phrases = r.optJSONArray("phrases") ?: return@mapNotNull null
                RemoteRules.Def(
                    id = r.optString("id"),
                    phrases = (0 until minOf(phrases.length(), 80)).map { phrases.optString(it) },
                    weight = r.optDouble("weight", 0.0),
                    scam = r.optBoolean("scam"),
                    needsLink = r.optBoolean("link", true),
                    minHits = r.optInt("min", 1),
                    reason = r.optString("reason"),
                )
            }
        }.orEmpty()
        Pack(o.getLong("version"), brands, hashes, fixes, spam, rules, o.optBoolean("rules_off"))
    }.getOrNull()

    /**
     * The logos to download: those the phone has neither built in nor already saved exactly as the pack
     * lists them. A built-in logo the pack lists differently (a corrected logo) is downloaded too.
     */
    fun toFetch(pack: Pack, builtIn: (String) -> String?, saved: (String) -> String?): List<String> =
        pack.logos.filter { (key, hash) -> builtIn(key) != hash && saved(key) != hash }.keys.sorted()
}
