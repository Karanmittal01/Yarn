package app.yarn.ui.common

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.ServerSocket
import java.net.URLDecoder
import kotlin.concurrent.thread

/** A logo request goes to the form over the internet; only a saved answer counts as sent. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class LogoRequestSendTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var server: ServerSocket
    private var status = 200
    private val bodies = mutableListOf<Map<String, String>>()

    /** A stand-in for Google Forms: reads one POST, answers [status]. */
    @Before fun start() {
        server = ServerSocket(0, 16, java.net.InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                s.use { sock ->
                    val input = sock.getInputStream()
                    val head = StringBuilder()
                    while (!head.endsWith("\r\n\r\n")) head.append(input.read().toChar())
                    val length = Regex("(?i)content-length: *(\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
                    val body = String(input.readNBytes(length))
                    bodies += body.split('&').associate { p -> p.substringBefore('=') to URLDecoder.decode(p.substringAfter('='), "UTF-8") }
                    val reply = if (status == 200) "HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok"
                    else "HTTP/1.1 302 Found\r\nLocation: https://accounts.google.com/ServiceLogin\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    sock.getOutputStream().apply { write(reply.toByteArray()); flush() }
                }
            }
        }
    }

    @After fun stop() {
        server.close()
        context.getSharedPreferences("logo_requests", android.content.Context.MODE_PRIVATE).edit().clear().commit()
    }

    private val url get() = "http://127.0.0.1:${server.localPort}/formResponse"

    @Test fun theFormGetsEachFactInItsOwnAnswer() = runTest {
        val outcome = LogoRequests.send(context, "Blitz", "vm-bblitz-s", "Your order has arrived via Blitz. Code ######", url)
        assertThat(outcome).isEqualTo(LogoRequests.Outcome.SENT)
        val got = bodies.single()
        assertThat(got["entry.278660007"]).isEqualTo("VM-BBLITZ-S")
        assertThat(got["entry.1822263441"]).isEqualTo("Blitz")
        assertThat(got["entry.1238436914"]).isEqualTo("Your order has arrived via Blitz. Code ######")
        assertThat(got["entry.1936892628"]).isEqualTo(app.yarn.BuildConfig.VERSION_CODE.toString())
        // Asked once: the same sender again is "already requested", with nothing sent.
        assertThat(LogoRequests.send(context, "Blitz", "JD-BBLITZ-S", null, url)).isEqualTo(LogoRequests.Outcome.ALREADY)
        assertThat(bodies).hasSize(1)
    }

    @Test fun oneTapAsksForEveryMissingLogoOnce() = runTest {
        LogoRequests.send(context, "Blitz", "VM-BBLITZ-S", null, url)
        bodies.clear()
        val items = listOf(
            LogoRequests.Missing("JD-BBLITZ-S", "Blitz", 1), // already asked for: skipped
            LogoRequests.Missing("AX-NEWONE-S", "New One", 2),
            LogoRequests.Missing("VM-OTHERB-T", "OTHERB", 3),
        )
        val progress = mutableListOf<Int>()
        assertThat(LogoRequests.sendAll(context, items, withMessages = false, formUrl = url) { progress += it }).isEqualTo(2)
        assertThat(bodies.map { it["entry.278660007"] }).containsExactly("AX-NEWONE-S", "VM-OTHERB-T").inOrder()
        assertThat(bodies.map { it["entry.1238436914"] }).containsExactly("", "")
        assertThat(progress).containsExactly(1, 2).inOrder()
        assertThat(LogoRequests.wasRequested(context, "NEWONE")).isTrue()
        // A second tap sends nothing new.
        assertThat(LogoRequests.sendAll(context, items, withMessages = false, formUrl = url)).isEqualTo(0)
        assertThat(bodies).hasSize(2)
    }

    @Test fun oneTapGivesUpWithoutInternetAndNeverTexts() = runTest {
        status = 302
        val items = (1..6).map { LogoRequests.Missing("AX-BRAND$it-S", "Brand $it", it.toLong()) }
        assertThat(LogoRequests.sendAll(context, items, withMessages = false, formUrl = url)).isEqualTo(0)
        // Three failures in a row and it stops; none counts as asked for.
        assertThat(bodies).hasSize(3)
        assertThat(items.none { LogoRequests.wasRequested(context, it.address) }).isTrue()
    }

    @Test fun aWrongLogoIsReportedOnceAndMarkedInTheNameAnswer() = runTest {
        val outcome = LogoRequests.report(context, "Apollo Pharmacy", "ax-apltyr-s", " Apollo Tyres ", "Your tyre service is due on ##/##", url)
        assertThat(outcome).isEqualTo(LogoRequests.Outcome.SENT)
        val got = bodies.single()
        assertThat(got["entry.278660007"]).isEqualTo("AX-APLTYR-S")
        assertThat(got["entry.1822263441"]).isEqualTo("WRONG: shown as \"Apollo Pharmacy\"; it's \"Apollo Tyres\"")
        assertThat(got["entry.1238436914"]).isEqualTo("Your tyre service is due on ##/##")
        assertThat(LogoRequests.wasReported(context, "JD-APLTYR-T")).isTrue()
        assertThat(LogoRequests.report(context, "Apollo Pharmacy", "AX-APLTYR-S", null, null, url)).isEqualTo(LogoRequests.Outcome.ALREADY)
        assertThat(bodies).hasSize(1)
        // Reporting a wrong logo is separate from asking for a missing one.
        assertThat(LogoRequests.wasRequested(context, "AX-APLTYR-S")).isFalse()
    }

    @Test fun aWrongLogoReportNeedsTheInternet() = runTest {
        status = 302
        assertThat(LogoRequests.report(context, "Apollo Pharmacy", "AX-APLTYR-S", null, null, url)).isEqualTo(LogoRequests.Outcome.FAILED)
        assertThat(LogoRequests.wasReported(context, "AX-APLTYR-S")).isFalse()
    }

    @Test fun aSpamReportCarriesOnlyTheSenderId() = runTest {
        assertThat(LogoRequests.reportSpam(context, "jx-prdfgg-p", url)).isEqualTo(LogoRequests.Outcome.SENT)
        val got = bodies.single()
        assertThat(got["entry.278660007"]).isEqualTo("JX-PRDFGG-P")
        assertThat(got["entry.1822263441"]).isEqualTo("SPAM")
        assertThat(got["entry.1238436914"]).isEmpty()
        // Once per sender, whatever its prefix or suffix; and never a person's number or a short code.
        assertThat(LogoRequests.reportSpam(context, "AD-PRDFGG-S", url)).isEqualTo(LogoRequests.Outcome.ALREADY)
        assertThat(LogoRequests.reportSpam(context, "+919812345678", url)).isEqualTo(LogoRequests.Outcome.FAILED)
        assertThat(LogoRequests.reportSpam(context, "57575711", url)).isEqualTo(LogoRequests.Outcome.FAILED)
        assertThat(bodies).hasSize(1)
        // A spam report is not a logo request.
        assertThat(LogoRequests.wasRequested(context, "JX-PRDFGG-P")).isFalse()
    }

    @Test fun aSignInPageIsNotASavedAnswer() = runTest {
        status = 302
        // No SIM in the test either, so it fails and can be tried again.
        assertThat(LogoRequests.send(context, "Blitz", "VM-BBLITZ-S", null, url)).isEqualTo(LogoRequests.Outcome.FAILED)
        assertThat(LogoRequests.wasRequested(context, "VM-BBLITZ-S")).isFalse()
    }
}
