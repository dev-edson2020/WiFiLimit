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

/** Captures only the empty family access screen; never enters a real or fictitious token. */
@RunWith(AndroidJUnit4::class)
class FamilyAccessPreviewTest {
    @get:Rule val compose=createEmptyComposeRule()

    @Test fun captureEmptyFamilyAccessInBothThemes() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        val instrument=InstrumentationRegistry.getInstrumentation()
        val target=instrument.targetContext
        val launcher=requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))
        ActivityScenario.launch<Activity>(launcher).use { scenario ->
            compose.onNodeWithTag("mirror_test_toggle").performScrollTo().assertIsOff().performClick().assertIsOn()
            fun capture(name:String) {
                compose.onNode(hasText("Controle familiar") and hasClickAction()).performScrollTo().performClick()
                compose.onNodeWithText("Acesso de teste").assertIsDisplayed()
                compose.onNodeWithTag("family_login_card").assertIsDisplayed()
                compose.onNodeWithTag("family_login_primary").assertIsNotEnabled()
                compose.waitForIdle()
                compose.waitUntil(timeoutMillis=5_000) {
                    var secure=true
                    scenario.onActivity { secure=(it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)!=0 }
                    !secure
                }
                instrument.uiAutomation.waitForIdle(500,3000)
                val bmp=requireNotNull(instrument.uiAutomation.takeScreenshot())
                assertTrue(bmp.width>0 && bmp.height>0)
                val output=File(target.filesDir,name)
                output.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it)) }
                bmp.recycle()
                assertTrue(output.length()>1000)
                scenario.onActivity { (it as ComponentActivity).onBackPressedDispatcher.onBackPressed() }
                compose.onNodeWithText("Controle seu Wi-Fi").performScrollTo().assertIsDisplayed()
            }
            capture("family-access-dark.png")
            compose.onNodeWithContentDescription("Ativar tema claro").performScrollTo().performClick()
            capture("family-access-light.png")
        }
    }
}
