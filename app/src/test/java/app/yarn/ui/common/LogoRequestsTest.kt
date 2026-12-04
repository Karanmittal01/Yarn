package app.yarn.ui.common

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** What a logo request may carry out of the phone. */
class LogoRequestsTest {
    @Test fun digitsAndLinkPathsAreHidden() {
        val apollo = "Dear Customer,\nWhenever you need us, we're just a tap away. We've credited Rs.100 to your Apollo 24|7 wallet. " +
            "Use it to get an instant discount on your order: https://r35.in/APLHLT/ERgERvF1 *TCA"
        assertThat(LogoRequests.excerpt(apollo)).isEqualTo(
            "Dear Customer, Whenever you need us, we're just a tap away. We've credited Rs.### to your Apollo ##|# wallet. " +
                "Use it to get an instant discount on your order: r35.in/... *TCA",
        )
        assertThat(LogoRequests.excerpt("Your OTP for Digi Yatra App is 799583. Thanks, Digi Yatra Foundation"))
            .isEqualTo("Your OTP for Digi Yatra App is ######. Thanks, Digi Yatra Foundation")
        assertThat(LogoRequests.excerpt("visit bit.ly/2qBK0vp to report through Airtel App. Call 1909"))
            .isEqualTo("visit bit.ly/... to report through Airtel App. Call ####")
    }

    @Test fun emailAddressesKeepOnlyTheirDomain() {
        assertThat(LogoRequests.excerpt("Write to care.team@hdfcbank.com or visit www.hdfcbank.com"))
            .isEqualTo("Write to ...@hdfcbank.com or visit www.hdfcbank.com")
    }

    @Test fun longMessagesAreCut() {
        val e = LogoRequests.excerpt("word ".repeat(200), max = 50)
        assertThat(e.length).isAtMost(50)
        assertThat(e).endsWith("...")
    }

    @Test fun theRequestNamesTheSenderAndCarriesTheMessage() {
        assertThat(LogoRequests.text("AIRDOT", "AD-AIRDOT-S", "Alert: report spam to ####", version = 6000))
            .isEqualTo("Yarn logo request: AD-AIRDOT-S. Yarn 6000\nMessage: \"Alert: report spam to ####\"")
        assertThat(LogoRequests.text("Blitz", "VM-BBLITZ-S", version = 6000))
            .isEqualTo("Yarn logo request: VM-BBLITZ-S, shown as \"Blitz\". Yarn 6000")
    }
}
