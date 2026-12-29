package br.com.edson.wifilimit.ui

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.graphics.asAndroidBitmap
import java.io.File
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.edson.wifilimit.MainActivity
import br.com.edson.wifilimit.security.ParentPinStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fresh Activity/ViewModel instances with persisted PIN and mode on a disposable emulator. */
@RunWith(AndroidJUnit4::class)
class EntryStartupTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun awaitText(text: String) = compose.waitUntil(15_000) {
        runCatching { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)
    }
    private fun unlock() {
        awaitText("Entre com seu PIN")
        compose.onNode(hasText("PIN de 6 números") and hasSetTextAction()).performTextInput("492815")
        compose.onNodeWithText("Entrar").performClick()
        awaitText("Controle da internet")
        compose.onNodeWithTag("tab_home").assertIsSelected()
        compose.onNodeWithText("RESTANTE HOJE").assertDoesNotExist()
    }
    @Test fun coldParentLaunchAndDeliberateChildLaunchAreDistinct() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val pins = ParentPinStore(target)
        val display = target.getSharedPreferences("display", Context.MODE_PRIVATE)
        assertFalse("Clean test fixture required; never replace an existing PIN", pins.configured())
        assertTrue(display.edit().remove("supervision_enabled_v2").commit())
        val record = requireNotNull(pins.save("492815"))
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                awaitText("Entre com seu PIN")
                compose.onNodeWithTag("tab_limits").assertDoesNotExist()
                unlock()
                compose.onNodeWithTag("tab_limits").performClick()
                compose.onNodeWithText("RESTANTE HOJE").assertIsDisplayed()
            }
            // A new Activity must not restore Limites, nor show the child's timer.
            ActivityScenario.launch(MainActivity::class.java).use {
                awaitText("Entre com seu PIN")
                compose.onNodeWithText("RESTANTE HOJE").assertDoesNotExist()
                unlock()
                compose.onNodeWithTag("tab_settings").performClick()
                compose.onNodeWithTag("supervision_toggle").assertIsOff().performScrollTo().performClick()
                awaitText("Modo supervisionado")
                compose.onNodeWithText("RESTANTE HOJE").assertIsDisplayed()
                compose.onNodeWithTag("control_toggle").assertDoesNotExist()
            }
            // Explicit child mode persists across new Activity instances.
            ActivityScenario.launch(MainActivity::class.java).use {
                awaitText("Modo supervisionado")
                compose.onNodeWithText("RESTANTE HOJE").assertIsDisplayed()
                val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
                File(target.cacheDir, "pure-supervised.png").outputStream().use {
                    assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
                }
                compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
                compose.onNodeWithTag("tab_limits").assertDoesNotExist()
                compose.onNodeWithText("Área do responsável").performScrollTo().performClick()
                unlock()
                compose.onNodeWithTag("tab_settings").performClick()
                compose.onNodeWithTag("supervision_toggle").assertIsOn().performScrollTo().performClick()
                compose.onNodeWithTag("supervision_toggle").assertIsOff()
            }
        } finally {
            assertTrue(pins.remove(record))
            display.edit().remove("supervision_enabled_v2").commit()
        }
    }
}
