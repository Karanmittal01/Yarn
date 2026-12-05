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

    @Test fun readsFixesForWronglyMatchedSenders() {
        val pack = BrandPackFormat.parse(
            """{"format":1,"version":2,"brands":[],"fixes":{"APLTYR":"Apollo Tyres","SOMEID":"","bad":"x","ZQ-XW":"y","LONGID":"${"x".repeat(61)}"},"logos":{}}""",
        )!!
        assertThat(pack.fixes).containsExactly("APLTYR", "Apollo Tyres", "SOMEID", "")
        // A pack without fixes (every pack before them) still reads.
        assertThat(BrandPackFormat.parse("""{"format":1,"version":1,"brands":[],"logos":{}}""")!!.fixes).isEmpty()
    }

    @Test fun readsTheSpamList() {
        val pack = BrandPackFormat.parse("""{"format":1,"version":3,"brands":[],"spam":["PRDFGG","bad id","ab"],"logos":{}}""")!!
        assertThat(pack.spam).containsExactly("PRDFGG")
    }

    @Test fun readsSpamRules() {
        val pack = BrandPackFormat.parse(
            """{"format":1,"version":4,"brands":[],"logos":{},"rules":[""" +
                """{"id":"admissions","phrases":["admissions? open","apply now"],"weight":0.6,"scam":false,"link":true,"min":2,"reason":"Admission ad"},""" +
                """"junk",{"id":"nophrases","weight":0.5,"reason":"x"}],"rules_off":true}""",
        )!!
        assertThat(pack.rules.map { it.id }).containsExactly("admissions")
        assertThat(pack.rules.single().phrases).containsExactly("admissions? open", "apply now").inOrder()
        assertThat(pack.rules.single().minHits).isEqualTo(2)
        assertThat(pack.rulesOff).isTrue()
        // Packs from before rules read as none, switched on.
        val old = BrandPackFormat.parse("""{"format":1,"version":1,"brands":[],"logos":{}}""")!!
        assertThat(old.rules).isEmpty()
        assertThat(old.rulesOff).isFalse()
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
