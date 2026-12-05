package app.yarn.ui.settings

import app.yarn.data.prefs.AppSettings
import app.yarn.data.prefs.sortingOn
import app.yarn.data.repo.Cleaner
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** The quick switches change the same settings their pages do. */
class QuickSwitchesTest {
    @Test fun autoCleanUpOnClearsCodesAfterADayAndOffersAfterAMonth() {
        val on = withAutoClean(AppSettings(), true)
        assertThat(on.otpAutoDeleteMinutes).isEqualTo(1440)
        assertThat(on.promoAutoDeleteDays).isEqualTo(30)
        assertThat(Cleaner.isAutoCleanOn(on)).isTrue()
        // Choices already made on the Clean-up page are kept.
        val chosen = withAutoClean(AppSettings(otpAutoDeleteMinutes = 60, promoAutoDeleteDays = 0), true)
        assertThat(chosen.otpAutoDeleteMinutes).isEqualTo(60)
        assertThat(chosen.promoAutoDeleteDays).isEqualTo(30)
    }

    @Test fun autoCleanUpOffKeepsEverything() {
        val off = withAutoClean(AppSettings(otpAutoDeleteMinutes = 240, promoAutoDeleteDays = 7, spamAutoDeleteDays = 30), false)
        assertThat(Cleaner.isAutoCleanOn(off)).isFalse()
        assertThat(off.spamAutoDeleteDays).isEqualTo(0)
    }

    @Test fun smartSortingOnAlsoTurnsOnWhatItNeeds() {
        val on = withSorting(AppSettings(aiEnabled = false, autoCategorize = false), true)
        assertThat(on.sortingOn).isTrue()
        val off = withSorting(AppSettings(), false)
        assertThat(off.sortingOn).isFalse()
        // Turning sorting off leaves smart replies and translation alone.
        assertThat(off.aiEnabled).isTrue()
    }
}
