package app.yarn.intelligence

import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test

/** Brands downloaded after Yarn was built: names and logos for unknown senders, never trust or sorting. */
class BrandPackNamesTest {
    @After fun clear() = SenderNames.setDownloaded(emptyList())

    @Test fun aDownloadedBrandNamesASenderYarnDidNotKnow() {
        assertThat(SenderNames.pretty("VM-ZQXWVU-S")).isEqualTo("ZQXWVU")
        SenderNames.setDownloaded(listOf("ZQXWVU" to "Zq Brand"))
        assertThat(SenderNames.pretty("VM-ZQXWVU-S")).isEqualTo("Zq Brand")
        assertThat(SenderNames.logoKey("VM-ZQXWVU-S")).isEqualTo("zqbrand")
    }

    @Test fun itNeverCountsAsATrustedBrandOrHintsACategory() {
        SenderNames.setDownloaded(listOf("ZQXWVU" to "Zq Brand"))
        assertThat(SenderNames.brandKey("VM-ZQXWVU-S")).isNull()
        assertThat(SenderNames.brandCategory("VM-ZQXWVU-S")).isNull()
    }

    @Test fun aBuiltInBrandAlwaysWins() {
        SenderNames.setDownloaded(listOf("HDFCBK" to "Not HDFC", "HDFC" to "Not HDFC either"))
        assertThat(SenderNames.pretty("VM-HDFCBK-S")).isEqualTo("HDFC Bank")
        assertThat(SenderNames.logoKey("VM-HDFCBK-S")).isEqualTo("hdfcbank")
    }

    @Test fun badEntriesAreIgnored() {
        SenderNames.setDownloaded(listOf("ab" to "Too short", "ZQ-XWV" to "Dash", "ZQXWVU" to " ", "ZQXWVT" to "x".repeat(61)))
        assertThat(SenderNames.pretty("VM-ZQXWVU-S")).isEqualTo("ZQXWVU")
        assertThat(SenderNames.pretty("VM-ZQXWVT-S")).isEqualTo("ZQXWVT")
        // Phone numbers and plain numeric senders never take a downloaded name.
        SenderNames.setDownloaded(listOf("ZQXWVU" to "Zq Brand"))
        assertThat(SenderNames.logoKey("+919812345678")).isNull()
    }
}
