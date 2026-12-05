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

    @Test fun passwordsIdsAndNamesNeverLeave() {
        val e = LogoRequests.excerpt("Account created successfully for XAT 2027. Your registered email address is asha.rao@gmail.com and the password is y\$bKi#tv{-( . Click npfs.in/x to access your profile. - XLRI")
        assertThat(e).doesNotContain("bKi")
        assertThat(e).contains("password ...")
        assertThat(LogoRequests.excerpt("Dear Candidate, Your new Password is: Mittal@24 Kindly do not share")).doesNotContain("Mittal")
        assertThat(LogoRequests.excerpt("Congratulations! User ID: 1234567890 & Password: 778899 Login at npfs.in/a")).isEqualTo("Congratulations! User ID ... & Password ... Login at npfs.in/...")
        assertThat(LogoRequests.excerpt("Dear Garvit Mittal, Thank you for showing interest")).isEqualTo("Dear ..., Thank you for showing interest")
        assertThat(LogoRequests.excerpt("Hi RAHUL KUMAR! Your order is out")).doesNotContain("RAHUL")
        assertThat(LogoRequests.excerpt("Dear Customer, your bill is ready")).isEqualTo("Dear Customer, your bill is ready")
        assertThat(LogoRequests.excerpt("linked to ABHA address garvitmittal24@abdm")).doesNotContain("garvit")
    }

    @Test fun onlyBusinessLetterIdsCanBeReportedAsSpam() {
        assertThat(LogoRequests.isBusinessId("JX-PRDFGG-P")).isTrue()
        assertThat(LogoRequests.isBusinessId("PRDFGG")).isTrue()
        assertThat(LogoRequests.isBusinessId("+919812345678")).isFalse()
        assertThat(LogoRequests.isBusinessId("9812345678")).isFalse()
        assertThat(LogoRequests.isBusinessId("57575711")).isFalse()
        assertThat(LogoRequests.isBusinessId("someone@example.com")).isFalse()
    }
}
