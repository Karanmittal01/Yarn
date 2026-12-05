package app.yarn.intelligence

import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test

/** Senders a prefix matched to the wrong business: the brand pack's fixes, and what the user hid. */
class SenderCorrectionsTest {
    @After fun clear() {
        SenderNames.setFixes(emptyMap())
        SenderNames.setHidden(emptySet())
        SenderNames.setDownloaded(emptyList())
    }

    @Test fun aFixRenamesAWronglyMatchedSenderAndTakesAwayItsTrust() {
        // HDFC's prefix catches any ID starting "HDFC"; say HDFCXY were someone else.
        assertThat(SenderNames.pretty("VM-HDFCXY-S")).isEqualTo("HDFC Bank")
        SenderNames.setFixes(mapOf("HDFCXY" to "Hdfc Xy Stores"))
        assertThat(SenderNames.pretty("VM-HDFCXY-S")).isEqualTo("Hdfc Xy Stores")
        assertThat(SenderNames.logoKey("VM-HDFCXY-S")).isEqualTo("hdfcxystores")
        assertThat(SenderNames.brandKey("VM-HDFCXY-S")).isNull()
        assertThat(SenderNames.brandCategory("VM-HDFCXY-S")).isNull()
        // Only that exact ID: the bank itself is untouched.
        assertThat(SenderNames.pretty("VM-HDFCBK-S")).isEqualTo("HDFC Bank")
        assertThat(SenderNames.brandKey("AD-HDFCBK-T")).isEqualTo("hdfcbank")
    }

    @Test fun anEmptyFixMeansNoKnownBusiness() {
        SenderNames.setFixes(mapOf("HDFCXY" to ""))
        assertThat(SenderNames.pretty("VM-HDFCXY-S")).isEqualTo("HDFCXY")
        assertThat(SenderNames.logoKey("VM-HDFCXY-S")).isNull()
        assertThat(SenderNames.brandKey("VM-HDFCXY-S")).isNull()
    }

    @Test fun aFixAlsoBeatsADownloadedPrefix() {
        SenderNames.setDownloaded(listOf("ZQXW" to "Zq Brand"))
        SenderNames.setFixes(mapOf("ZQXWVU" to "Other Brand"))
        assertThat(SenderNames.pretty("VM-ZQXWVU-S")).isEqualTo("Other Brand")
        assertThat(SenderNames.pretty("VM-ZQXWAB-S")).isEqualTo("Zq Brand")
    }

    @Test fun hidingShowsThePlainIdButKeepsTrustAndSorting() {
        SenderNames.setHidden(setOf("HDFCBK"))
        assertThat(SenderNames.isHidden("AD-HDFCBK-S")).isTrue()
        assertThat(SenderNames.pretty("AD-HDFCBK-S")).isEqualTo("HDFCBK")
        assertThat(SenderNames.logoKey("AD-HDFCBK-S")).isNull()
        // Still the bank as far as spam protection and tabs go.
        assertThat(SenderNames.brandKey("AD-HDFCBK-S")).isEqualTo("hdfcbank")
        assertThat(SenderNames.brandCategory("AD-HDFCBK-S")).isNotNull()
    }

    @Test fun correctionsOnlyApplyToLetterSenderIds() {
        assertThat(SenderNames.correctionId("CP-APLPHR-S")).isEqualTo("APLPHR")
        assertThat(SenderNames.correctionId("APLPHR")).isEqualTo("APLPHR")
        assertThat(SenderNames.correctionId("+919812345678")).isNull()
        assertThat(SenderNames.correctionId("9812345678")).isNull()
        // Short codes go by their digits.
        assertThat(SenderNames.correctionId("620021")).isEqualTo("620021")
        assertThat(SenderNames.correctionId("JK-620021-P")).isEqualTo("620021")
        assertThat(SenderNames.correctionId("someone@example.com")).isNull()
        SenderNames.setFixes(mapOf("ab" to "Too short", "ZQ-XWV" to "Dash"))
        SenderNames.setHidden(setOf("x"))
        assertThat(SenderNames.pretty("VM-HDFCBK-S")).isEqualTo("HDFC Bank")
    }

    @Test fun theMostSpecificPrefixWins() {
        // Sister companies with their own sender IDs never show the parent's name and logo.
        val expected = mapOf(
            "HDFCLI" to "HDFC Life", "HDFCER" to "HDFC ERGO", "HDFCBK" to "HDFC Bank",
            "SBICRD" to "SBI Card", "SBILIF" to "SBI Life", "SBIINB" to "SBI",
            "JIOMRT" to "JioMart", "JIOCIN" to "JioCinema", "JIOINF" to "Jio",
            "TATA1M" to "Tata 1mg", "TATAAI" to "Tata AIA", "BOBCRD" to "Bob Card", "BOBTXN" to "Bank of Baroda",
            "OLAELE" to "Ola Electric", "OLACAB" to "Ola", "PNBHFL" to "PNB Housing", "PNBSMS" to "PNB",
            "ICICIL" to "ICICI Lombard", "ICICIB" to "ICICI Bank", "KOTAKL" to "Kotak Life", "BSESYM" to "BSES",
        )
        expected.forEach { (id, name) -> assertThat(SenderNames.pretty("VM-$id-S")).isEqualTo(name) }
    }

    @Test fun aShortCodeCanBeFixedOrHiddenToo() {
        SenderNames.setHidden(setOf("620021"))
        assertThat(SenderNames.pretty("620021")).isNull()
        assertThat(SenderNames.logoKey("JK-620021-P")).isNull()
        assertThat(SenderNames.brandKey("620021")).isEqualTo("jio")
        SenderNames.setHidden(emptySet())
        SenderNames.setFixes(mapOf("620021" to ""))
        assertThat(SenderNames.pretty("620021")).isNull()
        assertThat(SenderNames.brandKey("JK-620021-P")).isNull()
    }
}
