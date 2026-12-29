package br.com.edson.wifilimit.ui

import android.app.Activity
import android.content.Context
import android.view.View
import android.widget.ScrollView
import androidx.compose.ui.test.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.edson.wifilimit.BuildConfig
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Test the actual Compose bridge using synthetic rules, never a router. */
@RunWith(AndroidJUnit4::class)
class RouterCardsTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun compactAlignedTogglesInBothThemes() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        val type = Class.forName("br.com.edson.wifilimit.router.RouterCardsView")
        val ctor = type.getConstructor(Context::class.java, Boolean::class.javaPrimitiveType)
        val setRows = type.getMethod("setRows", JSONArray::class.java)
        val interactivity = type.getMethod("setInteractivity", Boolean::class.javaPrimitiveType,
            String::class.java, Boolean::class.javaPrimitiveType)
        val rows = JSONArray()
        for (i in 1..4) rows.put(JSONObject().put("nome","Aparelho $i").put("tipo","internet")
            .put("estado",if(i==4) "ligado" else "desligado").put("ref","fixture-$i"))
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val launcher = requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))
        for (dark in listOf(true, false)) ActivityScenario.launch<Activity>(launcher).use { scenario ->
            lateinit var cards: View
            scenario.onActivity { activity ->
                cards = ctor.newInstance(activity,dark) as View
                val container = ScrollView(activity).apply { setPadding(16,16,16,16); addView(cards) }
                activity.setContentView(container)
                setRows.invoke(cards,rows)
                interactivity.invoke(cards,true,null,false)
            }
            compose.waitUntil(15_000) {
                runCatching { compose.onAllNodesWithText("Regra inativa").fetchSemanticsNodes().size == 3 }
                    .getOrDefault(false)
            }
            compose.onAllNodesWithText("Regra inativa").assertCountEquals(3)
            compose.onNodeWithText("Regra ativa").assertIsDisplayed()
            compose.onNodeWithText("Bloqueio").assertDoesNotExist()
            fun toggle(i: Int) = compose.onNodeWithContentDescription("Regra de bloqueio de Aparelho $i")
            val bounds = (1..4).map { toggle(it).assertIsDisplayed().assertIsEnabled().getUnclippedBoundsInRoot() }
            bounds.forEach {
                assertEquals(bounds.first().right.value - bounds.first().left.value, it.right.value - it.left.value, 1f)
                assertEquals(bounds.first().bottom.value - bounds.first().top.value, it.bottom.value - it.top.value, 1f)
                assertEquals(bounds.first().left.value, it.left.value, 1f)
            }
            toggle(1).assertIsOff()
            toggle(4).assertIsOn()
            fun iconColor(i: Int): Int {
                val image = requireNotNull(compose.onNodeWithTag("router_wifi_icon_$i",useUnmergedTree=true)
                    .captureToImage().asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888,false))
                return image.getPixel(4,image.height/2)
            }
            assertEquals(if (dark) 0xff0a2720.toInt() else 0xffdff8e9.toInt(), iconColor(0))
            assertEquals(if (dark) 0xff34141d.toInt() else 0xfffbe6eb.toInt(), iconColor(3))
            scenario.onActivity { interactivity.invoke(cards,true,"fixture-1",true) }
            compose.onNodeWithText("Confirmando alteração…").assertIsDisplayed()
            toggle(1).assertIsOn().assertIsNotEnabled()
            toggle(4).assertIsNotEnabled()
            scenario.onActivity { interactivity.invoke(cards,true,null,false) }
            toggle(1).assertIsOff().assertIsEnabled()
            scenario.onActivity { interactivity.invoke(cards,false,null,false) }
            compose.onAllNodesWithText("Último estado consultado").assertCountEquals(4)
            toggle(1).assertIsNotEnabled()
        }
    }
}
