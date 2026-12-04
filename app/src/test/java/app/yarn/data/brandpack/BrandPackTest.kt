package app.yarn.data.brandpack

import androidx.test.core.app.ApplicationProvider
import app.yarn.intelligence.SenderNames
import app.yarn.ui.common.BrandLogos
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.ServerSocket
import kotlin.concurrent.thread

/** The brand pack end to end, against a small local web server standing in for Yarn's website. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class BrandPackTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var server: ServerSocket
    private val files = HashMap<String, ByteArray>()
    private var packRequests = 0
    // A real logo, so it decodes as an image.
    private val logo = File("src/main/assets/logos/blitz.webp").readBytes()
    private val logo2 = File("src/main/assets/logos/cracku.webp").readBytes()

    /** A tiny web server: GET with ETag and If-None-Match, one request per connection. */
    @Before fun start() {
        server = ServerSocket(0, 16, java.net.InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                s.use { sock ->
                    val input = sock.getInputStream().bufferedReader()
                    val request = input.readLine() ?: return@use
                    val headers = generateSequence { input.readLine()?.takeIf { it.isNotEmpty() } }.toList()
                    val path = request.split(" ")[1].removePrefix("/")
                    val body = files[path]
                    if (path == "pack.json") packRequests++
                    val etag = body?.let { "\"" + BrandPack.sha256(it).take(12) + "\"" }
                    val sent = headers.firstOrNull { it.startsWith("If-None-Match:", true) }?.substringAfter(':')?.trim()
                    val out = sock.getOutputStream()
                    when {
                        body == null -> out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                        sent == etag -> out.write("HTTP/1.1 304 Not Modified\r\nETag: $etag\r\nConnection: close\r\n\r\n".toByteArray())
                        else -> {
                            out.write("HTTP/1.1 200 OK\r\nETag: $etag\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            out.write(body)
                        }
                    }
                    out.flush()
                }
            }
        }
    }

    @After fun stop() {
        server.close()
        SenderNames.setDownloaded(emptyList())
        File(context.filesDir, "brandpack").deleteRecursively()
    }

    private fun publish(version: Long, logoBytes: ByteArray) {
        files["pack.json"] = """{"format":1,"version":$version,"brands":[["ZQXWVU","Zq Brand"]],"logos":{"zqbrand":"${BrandPack.sha256(logoBytes)}"}}""".toByteArray()
        files["logos/zqbrand.webp"] = logoBytes
    }

    private fun pack(changed: () -> Unit = {}) = BrandPack(context, "http://127.0.0.1:${server.localPort}/") { changed() }

    @Test fun aNewBrandAndItsLogoArriveWhenYarnIsOpened() = runTest {
        publish(1, logo)
        var changes = 0
        val p = pack { changes++ }
        p.refreshIfDue(now = 1_000_000)
        assertThat(SenderNames.pretty("VM-ZQXWVU-S")).isEqualTo("Zq Brand")
        assertThat(BrandLogos.find(context, "VM-ZQXWVU-S")).startsWith("logo:zqbrand#")
        assertThat(BrandLogos.bitmap(context, BrandLogos.find(context, "VM-ZQXWVU-S")!!)).isNotNull()
        assertThat(changes).isEqualTo(1)

        // Opened again within 10 minutes: no request at all.
        p.refreshIfDue(now = 1_000_000 + 60_000)
        assertThat(packRequests).isEqualTo(1)
        // Later, nothing changed on the site: "not modified", nothing downloaded or redone.
        p.refreshIfDue(now = 1_000_000 + BrandPack.CHECK_EVERY_MS)
        assertThat(packRequests).isEqualTo(2)
        assertThat(changes).isEqualTo(1)
    }

    @Test fun aCorrectedLogoReplacesTheOldOne() = runTest {
        publish(1, logo)
        val p = pack()
        p.refreshIfDue(now = 1_000_000)
        val first = BrandLogos.find(context, "VM-ZQXWVU-S")
        publish(2, logo2)
        p.refreshIfDue(now = 1_000_000 + BrandPack.CHECK_EVERY_MS)
        val second = BrandLogos.find(context, "VM-ZQXWVU-S")
        // A new address, so the picture on screen is drawn again.
        assertThat(second).isNotEqualTo(first)
        assertThat(File(context.filesDir, "brandpack/logos/zqbrand.webp").readBytes()).isEqualTo(logo2)
    }

    @Test fun aLogoThatDoesntMatchThePackIsNotKept() = runTest {
        publish(1, logo)
        files["logos/zqbrand.webp"] = logo2 // not what pack.json lists
        pack().refreshIfDue(now = 1_000_000)
        assertThat(SenderNames.pretty("VM-ZQXWVU-S")).isEqualTo("Zq Brand")
        assertThat(BrandLogos.find(context, "VM-ZQXWVU-S")).isNull()
        assertThat(File(context.filesDir, "brandpack/logos/zqbrand.webp").exists()).isFalse()
    }

    @Test fun theSavedPackIsUsedAtStartWithoutTheNetwork() = runTest {
        publish(1, logo)
        pack().refreshIfDue(now = 1_000_000)
        SenderNames.setDownloaded(emptyList())
        server.close()
        pack().loadSaved()
        assertThat(SenderNames.pretty("VM-ZQXWVU-S")).isEqualTo("Zq Brand")
    }
}
