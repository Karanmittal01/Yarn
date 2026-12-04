package app.yarn.data.brandpack

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric for org.json.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class BrandPackFormatTest {
    private val a = "a".repeat(64)
    private val b = "b".repeat(64)

    @Test fun readsAPack() {
        val pack = BrandPackFormat.parse("""{"format":1,"version":20261204,"brands":[["BBLITZ","Blitz"],["PLPRKS","Pine Labs"]],"logos":{"blitz":"$a"}}""")!!
        assertThat(pack.version).isEqualTo(20261204)
        assertThat(pack.brands).containsExactly("BBLITZ" to "Blitz", "PLPRKS" to "Pine Labs").inOrder()
        assertThat(pack.logos).containsExactly("blitz", a)
    }

    @Test fun keepsOnlyWellFormedEntries() {
        val pack = BrandPackFormat.parse(
            """{"format":1,"version":1,"brands":[["bblitz","lower"],["AB","short"],["BBLITZ",""],["OKAYID","Okay"],"junk"],""" +
                """"logos":{"Blitz":"$a","okay":"nothex","../evil":"$a","fine":"$b"}}""",
        )!!
        assertThat(pack.brands).containsExactly("OKAYID" to "Okay")
        assertThat(pack.logos).containsExactly("fine", b)
    }

    @Test fun refusesWhatIsntAPack() {
        assertThat(BrandPackFormat.parse("not json")).isNull()
        assertThat(BrandPackFormat.parse("""{"format":2,"version":1,"brands":[],"logos":{}}""")).isNull()
        assertThat(BrandPackFormat.parse("""{"format":1,"brands":[],"logos":{}}""")).isNull()
    }

    @Test fun fetchesOnlyLogosThePhoneLacksOrHasDifferently() {
        val pack = BrandPackFormat.Pack(1, emptyList(), mapOf("hdfcbank" to a, "digiyatra" to b, "blitz" to a, "cracku" to b))
        val builtIn = mapOf("hdfcbank" to a, "digiyatra" to a)
        val saved = mapOf("cracku" to b)
        // hdfcbank: built in as listed. digiyatra: built in, but corrected. blitz: new. cracku: already saved.
        assertThat(BrandPackFormat.toFetch(pack, builtIn::get, saved::get)).containsExactly("blitz", "digiyatra").inOrder()
    }
}
