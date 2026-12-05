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
        assertThat(SenderNames.correctionId("59039149")).isNull()
        assertThat(SenderNames.correctionId("someone@example.com")).isNull()
        SenderNames.setFixes(mapOf("ab" to "Too short", "ZQ-XWV" to "Dash"))
        SenderNames.setHidden(setOf("x"))
        assertThat(SenderNames.pretty("VM-HDFCBK-S")).isEqualTo("HDFC Bank")
    }
}
