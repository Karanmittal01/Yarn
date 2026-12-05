package app.yarn.ui.common

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.yarn.intelligence.SenderNames
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WrongLogoTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @After fun clear() {
        context.getSharedPreferences("logo_hidden", Context.MODE_PRIVATE).edit().clear().commit()
        SenderNames.setHidden(emptySet())
    }

    @Test fun theNameAnswerSaysItsACorrection() {
        assertThat(LogoRequests.correctionName("Apollo Pharmacy", null)).isEqualTo("WRONG: shown as \"Apollo Pharmacy\"")
        assertThat(LogoRequests.correctionName("Apollo Pharmacy", "  ")).isEqualTo("WRONG: shown as \"Apollo Pharmacy\"")
        assertThat(LogoRequests.correctionName("Apollo Pharmacy", "x".repeat(80))).hasLength("WRONG: shown as \"Apollo Pharmacy\"; it's \"\"".length + 60)
    }

    @Test fun onlyBusinessesShowingABrandCanBeCorrected() {
        assertThat(BrandLogos.canCorrect(context, "CP-APLPHR-S")).isTrue()
        assertThat(BrandLogos.canCorrect(context, "VM-ZQXWVU-S")).isFalse()
        assertThat(BrandLogos.canCorrect(context, "+919812345678")).isFalse()
        assertThat(BrandLogos.canCorrect(context, null)).isFalse()
    }

    @Test fun hidingStopsTheLogoAndNameAndCanBeUndone() = runTest {
        HiddenLogos.set(context, "CP-APLPHR-S", true)
        assertThat(SenderNames.isHidden("JD-APLPHR-T")).isTrue()
        assertThat(BrandLogos.find(context, "CP-APLPHR-S")).isNull()
        assertThat(SenderNames.pretty("CP-APLPHR-S")).isEqualTo("APLPHR")
        // Hidden isn't missing: it isn't offered as a logo to ask for, but can be shown again.
        assertThat(BrandLogos.isMissing(context, "CP-APLPHR-S")).isFalse()
        assertThat(BrandLogos.canCorrect(context, "CP-APLPHR-S")).isTrue()
        // Kept across restarts.
        SenderNames.setHidden(emptySet())
        HiddenLogos.load(context)
        assertThat(SenderNames.isHidden("CP-APLPHR-S")).isTrue()
        HiddenLogos.set(context, "CP-APLPHR-S", false)
        assertThat(BrandLogos.find(context, "CP-APLPHR-S")).isEqualTo("logo:apollopharmacy")
    }
}
