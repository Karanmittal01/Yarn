package app.yarn.data.prefs

import app.yarn.intelligence.Category
import app.yarn.intelligence.CategoryGroup
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric for org.json, which saves the tabs.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class NotifyByTabTest {
    private val bank = CustomTab("t1", "Bank", kind = CategoryGroup.TRANSACTIONS)
    private val family = CustomTab("t2", "Family", chats = listOf(7L), notify = NotifyMode.OFF)
    private val food = CustomTab("t3", "Food", words = listOf(" Zomato ", ""))
    private val tabs = listOf(bank, family, food)

    @Test fun aMessageSitsInTheFirstOfTheUsersTabsThatWantsIt() {
        // A bank debit in the Family chat: Bank comes first in the row, so it takes it (as the inbox does).
        assertThat(tabs.holding(7, Category.BANKING, "Rs.500 debited")).isEqualTo(bank)
        assertThat(tabs.holding(7, Category.PERSONAL, "Dinner at 8?")).isEqualTo(family)
        assertThat(tabs.holding(3, Category.SHOPPING, "Your ZOMATO order is on its way")).isEqualTo(food)
        assertThat(tabs.holding(3, Category.SHOPPING, "Your Myntra order is on its way")).isNull()
    }

    @Test fun itNotifiesAsThatTabDoes() {
        val s = AppSettings(notifyTabs = DEFAULT_NOTIFY + (CategoryGroup.TRANSACTIONS to NotifyMode.SILENT), customTabs = tabs)
        // A tab of one kind shares the kind's setting.
        assertThat(s.notifyFor(bank, CategoryGroup.TRANSACTIONS)).isEqualTo(NotifyMode.SILENT)
        // A tab of chats has its own.
        assertThat(s.notifyFor(family, CategoryGroup.PERSONAL)).isEqualTo(NotifyMode.OFF)
        // Until one is chosen, its messages notify as in their built-in tab.
        assertThat(s.notifyFor(food, CategoryGroup.SHOPPING)).isEqualTo(NotifyMode.SILENT)
        assertThat(s.notifyFor(food, CategoryGroup.PERSONAL)).isEqualTo(NotifyMode.SOUND)
        // No tab of the user's: the kind decides.
        assertThat(s.notifyFor(null, CategoryGroup.OFFERS)).isEqualTo(NotifyMode.OFF)
    }

    @Test fun aTabsOwnSettingIsSaved() {
        val back = CustomTab.fromJson(CustomTab.toJson(tabs))
        assertThat(back).isEqualTo(tabs)
        // Saved before tabs had a setting of their own.
        assertThat(CustomTab.fromJson("""[{"id":"x","name":"Old","kind":"","chats":[4],"words":[]}]""").single().notify).isNull()
    }
}
