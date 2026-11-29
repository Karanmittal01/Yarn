package app.yarn.ui.inbox

import app.yarn.ui.settings.SettingsPage
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SettingsSearchTest {
    private val privacy = InboxDestination.Setting(SettingsPage.PRIVACY)
    private val look = InboxDestination.Setting(SettingsPage.APPEARANCE)
    private val all = listOf(
        SettingHit("Privacy & security", "Settings", "security private", privacy),
        SettingHit("Appearance", "Settings", "look display", look),
        SettingHit("Theme", "Appearance", "dark mode light night black", look),
        SettingHit("Block screenshots", "Privacy & security", "screenshot screen recording secure", privacy),
        SettingHit("App lock", "Privacy & security", "fingerprint password pin biometric face lock", privacy),
        SettingHit("Lock after", "Privacy & security", "timeout", privacy),
        SettingHit("बैकअप और रीस्टोर", "सेटिंग", "backup google drive cloud", InboxDestination.Setting(SettingsPage.BACKUP)),
    )
    private fun titles(q: String) = SettingsSearch.find(q, all).map { it.title }

    @Test fun titlesStartingWithTheQueryComeFirst() {
        assertThat(titles("lock")).containsExactly("Lock after", "App lock").inOrder()
    }

    @Test fun otherWordsForASettingFindIt() {
        assertThat(titles("dark mode")).containsExactly("Theme")
        assertThat(titles("Fingerprint")).containsExactly("App lock")
    }

    @Test fun everyWordTypedMustMatch() {
        assertThat(titles("dark fingerprint")).isEmpty()
    }

    @Test fun thePageNameFindsWhatsOnIt() {
        // "privacy" is in the title of the page, then the name of the page its settings are on.
        assertThat(titles("privacy").first()).isEqualTo("Privacy & security")
        assertThat(titles("privacy")).containsAtLeast("Block screenshots", "App lock", "Lock after")
    }

    @Test fun hindiTitlesMatchHindiQueries() {
        assertThat(titles("बैकअप")).containsExactly("बैकअप और रीस्टोर")
        assertThat(titles("रीस्टोर")).containsExactly("बैकअप और रीस्टोर")
    }

    @Test fun blankOrPunctuationFindsNothing() {
        assertThat(titles("  ")).isEmpty()
        assertThat(titles("&")).isEmpty()
        assertThat(titles("zzz")).isEmpty()
    }
}
