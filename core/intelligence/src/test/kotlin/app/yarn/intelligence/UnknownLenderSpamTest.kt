package app.yarn.intelligence

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Loan, job and betting lures from senders Yarn doesn't know reached a tester's inbox as offers, from
 * registered (-P/-S) headers. A brand's own offers, and transactional loan notices, must stay as they were.
 */
class UnknownLenderSpamTest {
    private val analyzer = MessageAnalyzer()
    private fun verdict(address: String, text: String) =
        analyzer.analyze(MessageInput(text, SenderInfo(address), 1_790_000_000_000L, true, false), PriorityContext()).spam.verdict
    private val junk = listOf(SpamVerdict.SPAM, SpamVerdict.SCAM)

    @Test fun preApprovedLoansFromUnknownLendersAreSpam() {
        // The tester's messages, with their own numbers and links.
        assertThat(verdict("JX-DGDHAN-P", "Your INR 2,50,000 pre-Approved Loan is Ready. Offer Valid till 30 NOv 2026 . Complete Your Application- s.sp1.io/aB3dE .DGDHAN"))
            .isIn(junk)
        assertThat(verdict("CP-DHANDT-P", "Get your pre-Approved Loan of Rs.50,000* today! Same-day processing | Same-day Credit. Confirm now: s.sp1.io/xYz12 .DHANDT"))
            .isIn(junk)
        assertThat(verdict("VM-QKLOAN-S", "Instant personal loan upto Rs 5 lakh in 10 minutes. No documents. Apply: https://qkln.in/a"))
            .isIn(junk)
    }

    @Test fun workFromHomeSalaryLuresAreScams() {
        assertThat(verdict("AX-MSBPLJ-S", "Dear Client Working at home with Your Net Position Cash Salary Rs45000, Details api.whatsapp.com/send?phone=919812345678 Maverick"))
            .isEqualTo(SpamVerdict.SCAM)
        assertThat(verdict("VK-JOBHUB-P", "Part time job from home, earn Rs 3000 daily. Contact on WhatsApp wa.me/919812345678"))
            .isEqualTo(SpamVerdict.SCAM)
    }

    @Test fun bettingCreditsFromUnknownSendersAreSpam() {
        assertThat(verdict("AX-INFOTR-S", "VehicleNooverspeed Register and claim your 1,500 Credits now to play ? BETNIXO !! bit.ly/3xYzAb onINFOTRACK"))
            .isIn(junk)
        assertThat(verdict("JD-PLAYWN-P", "Get 500 bonus chips to play Teen Patti! Win real cash daily. Download: https://tp.example.in/d"))
            .isIn(junk)
    }

    @Test fun aBanksOwnLoanOffersAreStillOffers() {
        assertThat(verdict("VM-HDFCBK-P", "Your pre-approved Personal Loan of Rs 5,00,000 is ready. Get it in 10 seconds on NetBanking: https://hdfcbk.io/PL"))
            .isEqualTo(SpamVerdict.PROMOTIONAL)
        assertThat(verdict("JD-BAJAJF-P", "Pre-approved loan of Rs 2 lakh on your Bajaj Finserv account. Apply now: https://bjfnsv.in/pl"))
            .isEqualTo(SpamVerdict.PROMOTIONAL)
    }

    @Test fun loanNoticesAndPlainOffersAreUntouched() {
        // Transactional: what a lender must tell you about your own loan.
        assertThat(verdict("JM-LNDCRT-T", "Loan of Rs 25,000 credited to your account XX1234. First EMI of Rs 2,350 due on 05-Jan-27. Details: https://lndcrt.in/s"))
            .isNotIn(junk)
        // A shop's sale, with no loan, job or betting in it.
        assertThat(verdict("VM-SHOPXY-P", "Flat 40% off on winter wear this weekend only. Shop now: https://shopxy.in/sale"))
            .isNotIn(junk)
        // Without a link or number to act on, wording alone stays an offer.
        assertThat(verdict("VM-FINXYZ-P", "Pre-approved loan offers are now available for our customers. Visit any branch to know more."))
            .isNotIn(junk)
    }
}
