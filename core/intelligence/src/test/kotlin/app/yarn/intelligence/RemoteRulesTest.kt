package app.yarn.intelligence

import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test

/** Spam rules from the website: they judge only senders Yarn doesn't know, and a bad rule is skipped. */
class RemoteRulesTest {
    private val analyzer = MessageAnalyzer()
    private fun spam(address: String, text: String, contact: Boolean = false) =
        analyzer.analyze(MessageInput(text, SenderInfo(address, isContact = contact), 1_790_000_000_000L, true, false), PriorityContext()).spam
    private val junk = listOf(SpamVerdict.SPAM, SpamVerdict.SCAM)

    private fun def(vararg phrases: String, weight: Double = 0.75, min: Int = 1, link: Boolean = true, scam: Boolean = false) =
        RemoteRules.Def("t", phrases.toList(), weight, scam, link, min, "Test rule")

    private val ad = "Yoga mats sale! Zorbly cushions free with every order. Shop: https://zrb.example.in/s"

    @After fun clear() = RemoteRules.set(emptyList())

    @Test fun aRuleFiltersAnUnknownSender() {
        assertThat(spam("JX-ZORBLY-P", ad).verdict).isNotIn(junk)
        RemoteRules.set(listOf(def("zorbly", weight = 0.75)))
        assertThat(spam("JX-ZORBLY-P", ad).verdict).isIn(junk)
        assertThat(spam("JX-ZORBLY-P", ad).reasons).contains("Test rule")
    }

    @Test fun neverAContactABrandOrANotice() {
        RemoteRules.set(listOf(def("zorbly", "sale")))
        assertThat(spam("+919812345678", ad, contact = true).verdict).isNotIn(junk)
        assertThat(spam("VM-HDFCBK-P", ad).verdict).isNotIn(junk)
        assertThat(spam("JX-ZORBLY-T", ad).verdict).isNotIn(junk)
        assertThat(spam("JX-ZORBLY-G", ad).verdict).isNotIn(junk)
    }

    @Test fun minHitsCountsDifferentPhrases() {
        RemoteRules.set(listOf(def("zorbly", "cushions", "mattress", min = 3)))
        assertThat(spam("JX-ZORBLY-P", ad).reasons).doesNotContain("Test rule")
        RemoteRules.set(listOf(def("zorbly", "cushions", "mattress", min = 2)))
        assertThat(spam("JX-ZORBLY-P", ad).reasons).contains("Test rule")
        // The same phrase twice is still one.
        assertThat(spam("JX-ZORBLY-P", "Zorbly zorbly ZORBLY https://zrb.example.in").reasons).doesNotContain("Test rule")
    }

    @Test fun aLinkRuleNeedsALink() {
        RemoteRules.set(listOf(def("zorbly")))
        assertThat(spam("JX-ZORBLY-P", "Zorbly cushions are back in stock.").reasons).doesNotContain("Test rule")
        RemoteRules.set(listOf(def("zorbly", link = false)))
        assertThat(spam("JX-ZORBLY-P", "Zorbly cushions are back in stock.").reasons).contains("Test rule")
    }

    @Test fun badRulesAreSkipped() {
        RemoteRules.set(
            listOf(
                def("(unclosed"), def(".*"), def(""), def("a?"), def("(a+)+b"), def("(x)\\1"),
                def("zorbly", weight = Double.NaN), def("zorbly", weight = -1.0),
                RemoteRules.Def("", listOf("zorbly"), 0.5, false, true, 1, "No id"),
                RemoteRules.Def("t", listOf("zorbly"), 0.5, false, true, 1, " "),
                def("zorbly", weight = 5.0),
            ),
        )
        assertThat(RemoteRules.rules).hasSize(1)
        assertThat(RemoteRules.rules.single().weight).isEqualTo(RemoteRules.MAX_WEIGHT)
    }

    @Test fun theSwitchTurnsThemAllOff() {
        RemoteRules.set(listOf(def("zorbly")), off = true)
        assertThat(RemoteRules.rules).isEmpty()
        assertThat(spam("JX-ZORBLY-P", ad).verdict).isNotIn(junk)
    }
}
