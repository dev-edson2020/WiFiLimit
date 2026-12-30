package br.com.edson.wifilimit.ui

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.edson.wifilimit.BuildConfig
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppearanceTest {
    @get:Rule val compose = createEmptyComposeRule()

    // CI invokes this through the launcher in three separate processes.
    @Test fun restoreAppearance() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        val phase = InstrumentationRegistry.getArguments().getString("appearance", "roundtrip")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
        ActivityScenario.launch<Activity>(intent).use { scenario ->
            fun back() = scenario.onActivity { (it as ComponentActivity).onBackPressedDispatcher.onBackPressed() }
            fun checkTheme(dark: Boolean) {
                val label = if (dark) "Ativar tema claro" else "Ativar tema escuro"
                compose.onNodeWithContentDescription(label).assertIsDisplayed()
                compose.onNodeWithText("Meu Wi-Fi").performClick()
                compose.onNodeWithTag("router_entry_card").assertIsDisplayed()
                compose.onNodeWithContentDescription(label).assertIsDisplayed()
                back()
                compose.onNodeWithText("Ajustes").performScrollTo().performClick()
                val toggle = compose.onNodeWithContentDescription("Tema escuro")
                if (dark) toggle.assertIsOn() else toggle.assertIsOff()
                compose.onNodeWithTag("mirror_test_toggle").performScrollTo().assertIsOff()
                back()
            }
            checkTheme(phase != "light")
            if (phase == "choose" || phase == "roundtrip") {
                compose.onNodeWithText("Ajustes").performScrollTo().performClick()
                compose.onNodeWithContentDescription("Tema escuro").assertIsOn().performClick().assertIsOff()
                back()
                compose.waitForIdle()
                scenario.recreate()
                checkTheme(false)
            }
            if (phase == "light" || phase == "roundtrip") {
                compose.onNodeWithContentDescription("Ativar tema escuro").performClick()
                compose.waitForIdle()
                scenario.recreate()
                checkTheme(true)
            }
        }
    }
}
