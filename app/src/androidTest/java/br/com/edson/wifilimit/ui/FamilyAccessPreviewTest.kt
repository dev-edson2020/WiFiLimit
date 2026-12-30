package br.com.edson.wifilimit.ui

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.edson.wifilimit.BuildConfig
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Captures the launcher, settings and empty family access screen; never enters a real or fictitious token. */
@RunWith(AndroidJUnit4::class)
class FamilyAccessPreviewTest {
    @get:Rule val compose=createEmptyComposeRule()

    @org.junit.After fun restoreDefaultAppearance() {
        InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("staging_appearance", android.content.Context.MODE_PRIVATE)
            .edit().remove("dark").commit()
    }

    @Test fun captureEmptyFamilyAccessInBothThemes() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        val instrument=InstrumentationRegistry.getInstrumentation()
        val target=instrument.targetContext
        val launcher=requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))
        ActivityScenario.launch<Activity>(launcher).use { scenario ->
            compose.onNode(hasText("Ajustes") and hasClickAction()).performScrollTo().performClick()
            compose.onNodeWithText("Compra indisponível").assertIsNotEnabled()
            compose.onNodeWithTag("mirror_test_toggle").performScrollTo().assertIsOff().performClick().assertIsOn()
            scenario.onActivity { (it as androidx.activity.ComponentActivity).onBackPressedDispatcher.onBackPressed() }

            var homePixels = emptyList<Int>()
            fun save(name: String) {
                compose.waitForIdle()
                compose.waitUntil(timeoutMillis=5_000) {
                    var secure=true
                    scenario.onActivity { secure=(it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)!=0 }
                    !secure
                }
                // Compose may be idle before SurfaceFlinger presents the new window.
                // Wait for a stable frame, including the end of the touch ripple.
                instrument.uiAutomation.waitForIdle(500,3000)
                android.os.SystemClock.sleep(700)
                compose.waitForIdle()
                val bmp=requireNotNull(instrument.uiAutomation.takeScreenshot())
                assertTrue(bmp.width>0 && bmp.height>0)
                val frame = bmp.copy(Bitmap.Config.ARGB_8888, false)
                val samples = (10..85 step 2).flatMap { y ->
                    (5..95 step 2).map { x -> android.graphics.Color.green(
                        frame.getPixel(frame.width * x / 100, frame.height * y / 100)) }
                }
                frame.recycle()
                if (name.startsWith("home-")) homePixels = samples
                else assertTrue("Stale home frame for $name", homePixels.zip(samples)
                    .count { (a,b) -> kotlin.math.abs(a-b) > 12 } > samples.size / 20)
                val output=File(target.filesDir,name)
                output.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it)) }
                bmp.recycle()
                assertTrue(output.length()>1000)
            }
            fun capture(theme: String) {
                compose.onNodeWithText("Meu Wi-Fi").assertIsDisplayed()
                save("home-$theme.png")
                compose.onNodeWithText("Meu Wi-Fi").performClick()
                compose.onNodeWithTag("router_entry_card").assertIsDisplayed()
                compose.onNodeWithText("Roteador da sua rede").assertIsDisplayed()
                compose.onNodeWithText("Velocidade").assertDoesNotExist()
                save("wifi-$theme.png")
                scenario.onActivity { (it as ComponentActivity).onBackPressedDispatcher.onBackPressed() }
                compose.onNode(hasText("Ajustes") and hasClickAction()).performScrollTo().performClick()
                compose.onNodeWithText("Tema escuro").assertIsDisplayed()
                save("settings-$theme.png")
                scenario.onActivity { (it as ComponentActivity).onBackPressedDispatcher.onBackPressed() }
                compose.onNode(hasText("Família") and hasClickAction()).performScrollTo().performClick()
                compose.onNodeWithText("Acesso de teste").assertIsDisplayed()
                compose.onNodeWithTag("family_login_card").assertIsDisplayed()
                compose.onNodeWithTag("family_login_primary").assertIsNotEnabled()
                save("family-access-$theme.png")
                scenario.onActivity { (it as ComponentActivity).onBackPressedDispatcher.onBackPressed() }
                compose.onNodeWithText("WiFi Limit").performScrollTo().assertIsDisplayed()
            }
            capture("dark")
            compose.onNodeWithContentDescription("Ativar tema claro").performScrollTo().performClick()
            capture("light")
        }
    }
}
