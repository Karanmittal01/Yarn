package app.yarn.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import app.yarn.intelligence.SenderNames

/**
 * Logos of well-known Indian businesses, shipped inside the app (assets/logos) so nothing is looked up
 * online and no one learns who messages you. A sender gets a logo only when its registered SMS sender ID
 * matches a known brand, so a look-alike number never borrows a bank's logo.
 */
object BrandLogos {
    /** Marks a "photo" that is a bundled logo rather than a contact picture. */
    const val SCHEME = "logo:"
    private const val DIR = "logos"

    @Volatile private var available: Set<String>? = null
    private val cache = LruCache<String, Bitmap>(48)

    // Logos that arrived after Yarn was built (data/brandpack/BrandPack): they win over a built-in one.
    @Volatile private var downloadedDir: java.io.File? = null
    @Volatile private var downloaded: Set<String> = emptySet()
    private val _revision = kotlinx.coroutines.flow.MutableStateFlow(0)
    /** Goes up whenever downloaded logos change, so lists showing logos draw them again. */
    val revision: kotlinx.coroutines.flow.StateFlow<Int> = _revision

    /**
     * Logos saved in [dir] (as "<key>.webp") for [keys], from the brand pack. Always draws logos again: a
     * corrected logo keeps its key, so an unchanged set of keys doesn't mean unchanged pictures.
     */
    fun useDownloaded(dir: java.io.File, keys: Set<String>) {
        downloadedDir = dir
        downloaded = keys
        cache.evictAll()
        _revision.value++
    }

    /** Draws every logo again, e.g. after a sender's logo was hidden or shown again. */
    fun redraw() {
        _revision.value++
    }

    private fun names(context: Context): Set<String> = (available ?: synchronized(this) {
        available ?: runCatching { context.assets.list(DIR)?.map { it.substringBeforeLast('.') }?.toSet() }
            .getOrNull().orEmpty().also { available = it }
    }) + downloaded

    /** Logos are part of Yarn Pro; without it, businesses show their initial like anyone else. */
    @Volatile var enabled: Boolean = true

    /** "logo:hdfcbank" for a business sender with a logo, else null. */
    fun uri(context: Context, address: String?): String? = if (enabled) find(context, address) else null

    /** The logo for [address], whether or not logos are shown. */
    fun find(context: Context, address: String?): String? {
        if (address.isNullOrBlank()) return null
        val key = SenderNames.logoKey(address) ?: return null
        // A downloaded logo carries the revision, so a corrected one replaces the old picture on screen.
        return when (key) {
            in downloaded -> "$SCHEME$key#${_revision.value}"
            in names(context) -> SCHEME + key
            else -> null
        }
    }

    /**
     * A business sender ID (letters, like "CP-APLPHR-S") with no logo in Yarn yet: one its user can
     * ask for. Number-only senders are skipped, since many brands share them.
     */
    fun isMissing(context: Context, address: String?): Boolean =
        !address.isNullOrBlank() && '@' !in address && address.any { it.isLetter() } && address.none { it == ' ' } &&
            SenderNames.isBusiness(address) && !SenderNames.isHidden(address) && find(context, address) == null

    /**
     * A business sender showing a brand's name or logo that may be wrong: one its user can report, or
     * hide on this phone. Also true once hidden, so it can be shown again.
     */
    fun canCorrect(context: Context, address: String?): Boolean {
        if (address.isNullOrBlank() || SenderNames.correctionId(address) == null) return false
        return SenderNames.isHidden(address) || find(context, address) != null
    }

    fun isLogo(uri: String?): Boolean = uri?.startsWith(SCHEME) == true

    /** The logo as a square bitmap (decoded once, then cached), or null if [uri] isn't a logo. */
    fun bitmap(context: Context, uri: String): Bitmap? {
        if (!isLogo(uri)) return null
        val key = uri.removePrefix(SCHEME).substringBefore('#')
        cache.get(key)?.let { return it }
        val file = downloadedDir?.takeIf { key in downloaded }?.let { java.io.File(it, "$key.webp") }
        val bmp = (file?.let { f -> runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull() }
            ?: runCatching { context.assets.open("$DIR/$key.webp").use { BitmapFactory.decodeStream(it) } }.getOrNull()) ?: return null
        cache.put(key, bmp)
        return bmp
    }
}
