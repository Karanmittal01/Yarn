package app.yarn.ui

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.yarn.data.prefs.ThemeMode
import app.yarn.ui.settings.HomeLook
import app.yarn.ui.settings.HomeStyle
import app.yarn.ui.settings.LocalHomeStyle
import app.yarn.ui.theme.YarnTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The settings home in each look, for choosing one: today's, and three calmer, more compact ones. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h1150dp-xxhdpi")
class SettingsLookMockupsTest {
    private val LocalHomeStyleDefault = HomeStyle(HomeLook.ACCENT, dense = true)

    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val me = app.yarn.data.contacts.ContactInfo("Karan Mittal", null, null, false)
    private val airtel = app.yarn.telephony.SimInfo(1, 0, "Airtel", "Airtel", null, 0)
    private val jio = app.yarn.telephony.SimInfo(2, 1, "Jio", "Jio", null, 0)

    private fun shot(dark: Boolean, name: String, style: HomeStyle, plan: app.yarn.billing.Access = app.yarn.billing.Access.Pro(lifetime = true)) {
        compose.setContent {
            YarnTheme(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalHomeStyle provides style) { Page(plan) }
            }
        }
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        // Where a typical phone's first screen ends (891dp tall), to judge how much fits.
        val density = compose.activity.resources.displayMetrics.density
        val y = 891 * density
        val canvas = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint().apply {
            color = android.graphics.Color.rgb(255, 64, 129); strokeWidth = 2.5f * density
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(10 * density, 6 * density), 0f)
        }
        canvas.drawLine(0f, y, bmp.width.toFloat(), y, paint)
        val label = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(255, 64, 129); textSize = 12 * density; isFakeBoldText = true
        }
        canvas.drawText("first screen ends here", bmp.width - label.measureText("first screen ends here") - 8 * density, y - 6 * density, label)
        val out = File("build/ui-snapshots/settings-look").apply { mkdirs() }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable
    private fun Page(plan: app.yarn.billing.Access) {
        Surface(color = app.yarn.ui.settings.settingsPageColor(), contentColor = MaterialTheme.colorScheme.onSurface) {
            app.yarn.ui.inbox.AccountSheetContent(
                me, listOf(airtel, jio), true, app.yarn.data.prefs.AppSettings(otpAutoDeleteMinutes = 1440, promoAutoDeleteDays = 30),
                {}, {}, {}, {}, {}, plan = plan,
            )
        }
    }

    @Test fun now() = shot(true, "0_before_dark", HomeStyle(HomeLook.COLOUR, dense = false, pro = app.yarn.ui.settings.ProPlace.CARD, searchIcon = false))
    @Test fun plainDark() = shot(true, "A_plain_dark", HomeStyle(HomeLook.PLAIN, dense = true, pro = app.yarn.ui.settings.ProPlace.CARD, searchIcon = false))
    @Test fun plainLight() = shot(false, "A_plain_light", HomeStyle(HomeLook.PLAIN, dense = true, pro = app.yarn.ui.settings.ProPlace.CARD, searchIcon = false))
    @Test fun accentDark() = shot(true, "B_accent_dark", HomeStyle(HomeLook.ACCENT, dense = true, pro = app.yarn.ui.settings.ProPlace.CARD, searchIcon = false))
    @Test fun accentLight() = shot(false, "B_accent_light", HomeStyle(HomeLook.ACCENT, dense = true, pro = app.yarn.ui.settings.ProPlace.CARD, searchIcon = false))
    // What Yarn uses: one accent, Pro as a tag after the name, search as a button at the top.
    @Test fun chosenDark() = shot(true, "chosen_dark", LocalHomeStyleDefault)
    @Test fun chosenLight() = shot(false, "chosen_light", LocalHomeStyleDefault)
    @Test fun chosenTrial() = shot(true, "chosen_trial_dark", LocalHomeStyleDefault, app.yarn.billing.Access.Trial(12))
    @Test fun chosenFree() = shot(true, "chosen_free_dark", LocalHomeStyleDefault, app.yarn.billing.Access.Free())
    // The other place for Pro: a button by the search and close buttons.
    @Test fun proButton() = shot(true, "alt_pro_button_dark", LocalHomeStyleDefault.copy(pro = app.yarn.ui.settings.ProPlace.BUTTON))
}
