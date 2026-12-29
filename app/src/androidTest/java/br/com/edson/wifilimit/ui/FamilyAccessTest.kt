package br.com.edson.wifilimit.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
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

/** Real family entry UI; only fictitious input and never submits the login. */
@RunWith(AndroidJUnit4::class)
class FamilyAccessTest {
    @get:Rule val compose=createEmptyComposeRule()

    @Test fun consistentPrimaryActionAndConsentInBothThemes() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        val target=InstrumentationRegistry.getInstrumentation().targetContext
        val launcher=requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))
        ActivityScenario.launch<Activity>(launcher).use { scenario ->
            fun protected(expected:Boolean) {
                compose.waitUntil(timeoutMillis=5_000) {
                    var actual=true
                    scenario.onActivity { activity ->
                        actual=(activity.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0
                    }
                    actual==expected
                }
            }
            protected(true)
            compose.onNodeWithTag("mirror_test_toggle").performScrollTo().assertIsOff().performClick().assertIsOn()
            compose.waitForIdle()
            protected(false)
            fun modeButtons() {
                val first=compose.onNode(hasText("Detectar roteador") and hasClickAction())
                val second=compose.onNode(hasText("Controle familiar") and hasClickAction())
                fun uniform(node:SemanticsNodeInteraction) {
                    node.performScrollTo().assertIsEnabled().assertIsDisplayed()
                    val bitmap=node.captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888,false)
                    val x=bitmap.width*12/100
                    val middle=bitmap.getPixel(x,bitmap.height/2)
                    for(y in listOf(bitmap.height/4,bitmap.height*3/4)) {
                        val sample=bitmap.getPixel(x,y)
                        assertTrue("A faixa interna não deve aparecer no gradiente",
                            kotlin.math.abs(Color.red(middle)-Color.red(sample))<=5 &&
                            kotlin.math.abs(Color.green(middle)-Color.green(sample))<=5 &&
                            kotlin.math.abs(Color.blue(middle)-Color.blue(sample))<=5)
                    }
                    bitmap.recycle()
                }
                uniform(first);uniform(second)
                val a=first.getUnclippedBoundsInRoot()
                val b=second.getUnclippedBoundsInRoot()
                assertEquals(a.right.value-a.left.value,b.right.value-b.left.value,1f)
                assertEquals(a.bottom.value-a.top.value,b.bottom.value-b.top.value,1f)
                assertTrue(a.bottom.value-a.top.value>=48f)
            }
            fun openAccess() {
                compose.onNode(hasText("Controle familiar") and hasClickAction()).performScrollTo().performClick()
                compose.onNodeWithText("Acesso de teste").assertIsDisplayed()
                compose.waitForIdle()
                protected(false)
            }
            fun button()=compose.onNodeWithTag("family_login_primary")
            fun token()=compose.onNodeWithTag("family_login_token")
            fun consent()=compose.onNodeWithTag("family_login_consent")
            fun verify() {
                button().assertIsNotEnabled()
                token().performTextInput("fixture-only")
                compose.waitForIdle()
                protected(true)
                button().assertIsNotEnabled()
                consent().performScrollTo().performClick()
                button().performScrollTo().assertIsEnabled().assertIsDisplayed()
                val a=button().getUnclippedBoundsInRoot()
                val b=token().getUnclippedBoundsInRoot()
                assertEquals(a.right.value-a.left.value,b.right.value-b.left.value,1f)
                assertEquals(a.left.value,b.left.value,1f)
                assertTrue(a.bottom.value-a.top.value>=48f)
                val image=requireNotNull(button().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888,false))
                val left=image.getPixel(image.width*15/100,image.height/2)
                val right=image.getPixel(image.width*85/100,image.height/2)
                assertTrue("Primary button must use the approved blue gradient",Color.green(right)>Color.green(left)+5)
                consent().performScrollTo().performClick()
                button().assertIsNotEnabled()
                compose.onNodeWithText("Voltar").assertDoesNotExist()
                scenario.onActivity { (it as androidx.activity.ComponentActivity).onBackPressedDispatcher.onBackPressed() }
                compose.onNodeWithText("Controle seu Wi-Fi").performScrollTo().assertIsDisplayed()
                compose.waitForIdle()
                protected(false)
            }
            modeButtons()
            openAccess()
            verify()
            compose.onNodeWithContentDescription("Ativar tema claro").performScrollTo().performClick()
            modeButtons()
            openAccess()
            verify()
            // Re-entry after leaving must require both credential and consent again.
            openAccess()
            button().assertIsNotEnabled()
            consent().performScrollTo().performClick()
            button().assertIsNotEnabled()
        }
    }
}
