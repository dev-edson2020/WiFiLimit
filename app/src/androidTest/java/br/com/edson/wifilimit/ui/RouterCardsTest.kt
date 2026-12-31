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
import java.io.File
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
            .put("estado",if(i==4) "ligado" else "desligado").put("ref","fixture-$i").put("periodo","integral"))
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val launcher = requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))
        for (dark in listOf(true, false)) ActivityScenario.launch<Activity>(launcher).use { scenario ->
            lateinit var cards: View
            scenario.onActivity { activity ->
                cards = ctor.newInstance(activity,dark) as View
                val margin = (16 * activity.resources.displayMetrics.density).toInt()
                val container = ScrollView(activity).apply { setPadding(margin,margin,margin,margin); addView(cards) }
                activity.setContentView(container)
                setRows.invoke(cards,rows)
                interactivity.invoke(cards,true,null,false)
            }
            compose.waitUntil(15_000) {
                runCatching { compose.onAllNodesWithText("Desbloqueado").fetchSemanticsNodes().size == 3 }
                    .getOrDefault(false)
            }
            compose.onAllNodesWithText("Desbloqueado").assertCountEquals(3)
            compose.onNodeWithText("Bloqueado").assertIsDisplayed()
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
            assertEquals(if (dark) 0xff1a2e3d.toInt() else 0xffdceaf8.toInt(), iconColor(0))
            compose.onNodeWithTag("router_wifi_glyph_0",useUnmergedTree=true).assertExists()
            compose.onNodeWithTag("router_wifi_glyph_locked_3",useUnmergedTree=true).assertExists()
            assertEquals(if (dark) 0xff431e29.toInt() else 0xffffe5e8.toInt(), iconColor(3))
            compose.onNodeWithContentDescription("Wi-Fi bloqueado, cadeado fechado",useUnmergedTree=true)
                .assertIsDisplayed()
            val lockedGlyph = compose.onNodeWithTag("router_wifi_glyph_locked_3",useUnmergedTree=true)
            val lockedImage = lockedGlyph.captureToImage().asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888,false)
            val expectedRed = if (dark) 0xffff737d.toInt() else 0xffb42332.toInt()
            val pixels = IntArray(lockedImage.width * lockedImage.height)
            lockedImage.getPixels(pixels,0,lockedImage.width,0,0,lockedImage.width,lockedImage.height)
            assertTrue("Cadeado confirmado deve ter vermelho visível", pixels.count { it == expectedRed } > pixels.size/10)
            val lockedBounds = lockedGlyph.getUnclippedBoundsInRoot()
            assertTrue(lockedBounds.right.value - lockedBounds.left.value >= 35f)
            scenario.onActivity {
                val scheduled = JSONArray(rows.toString())
                scheduled.getJSONObject(3).put("periodo","agendado")
                setRows.invoke(cards,scheduled)
            }
            compose.onNodeWithText("Agendado").assertIsDisplayed()
            compose.onNodeWithText("Bloqueado").assertDoesNotExist()
            val neutralBackground = if (dark) 0xff253244.toInt() else 0xffe3eaf3.toInt()
            assertEquals(neutralBackground, iconColor(3))
            compose.onNodeWithTag("router_wifi_glyph_locked_3",useUnmergedTree=true).assertDoesNotExist()
            compose.onNodeWithTag("router_wifi_glyph_3",useUnmergedTree=true).assertExists()
            scenario.onActivity {
                val uncertain = JSONArray(rows.toString())
                uncertain.getJSONObject(3).put("periodo","incerto")
                setRows.invoke(cards,uncertain)
            }
            compose.onNodeWithText("Bloqueado").assertIsDisplayed()
            compose.onNodeWithText("Bloqueio ativado").assertDoesNotExist()
            assertEquals(if (dark) 0xff431e29.toInt() else 0xffffe5e8.toInt(), iconColor(3))
            compose.onNodeWithTag("router_wifi_glyph_locked_3",useUnmergedTree=true).assertExists()
            compose.onNodeWithContentDescription("Bloqueio ativado, horário não confirmado, cadeado fechado",useUnmergedTree=true).assertIsDisplayed()
            compose.onNodeWithText("Bloqueio ligado; horário não confirmado pelo roteador.").assertDoesNotExist()
            compose.onNodeWithText("Aparelho 4").performClick()
            compose.onNodeWithText("Bloqueio ligado; horário não confirmado pelo roteador.").assertIsDisplayed()
            androidx.test.uiautomator.UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
            compose.waitForIdle()
            scenario.onActivity {
                setRows.invoke(cards,rows)
                interactivity.invoke(cards,true,"fixture-1",true)
            }
            compose.onNodeWithText("Confirmando alteração…").assertIsDisplayed()
            assertEquals(neutralBackground, iconColor(0))
            compose.onNodeWithTag("router_wifi_glyph_locked_0",useUnmergedTree=true).assertDoesNotExist()
            toggle(1).assertIsOn().assertIsNotEnabled()
            toggle(4).assertIsNotEnabled()
            scenario.onActivity { interactivity.invoke(cards,true,null,false) }
            toggle(1).assertIsOff().assertIsEnabled()
            scenario.onActivity { interactivity.invoke(cards,false,null,false) }
            compose.onAllNodesWithText("Último estado consultado").assertCountEquals(4)
            assertEquals(neutralBackground, iconColor(0))
            assertEquals(neutralBackground, iconColor(3))
            compose.onNodeWithTag("router_wifi_glyph_locked_3",useUnmergedTree=true).assertDoesNotExist()
            toggle(1).assertIsNotEnabled()

            // Reproduce the approved fixture using real native Compose rendering.
            scenario.onActivity {
                val preview = JSONArray()
                listOf(Triple("Celular Lara", "desligado", "integral"),
                    Triple("Celular Lucas", "ligado", "integral"),
                    Triple("Notebook", "ligado", "agendado")).forEachIndexed { i, (name, state, period) ->
                    preview.put(JSONObject().put("nome",name).put("tipo","internet")
                        .put("estado",state).put("ref","preview-$i").put("periodo",period))
                }
                setRows.invoke(cards,preview)
                interactivity.invoke(cards,true,null,false)
                type.getMethod("setScanListener", Runnable::class.java).invoke(cards,Runnable {})
                val creatorType = Class.forName("br.com.edson.wifilimit.router.RouterCardsView\$OnCreate")
                val creator = java.lang.reflect.Proxy.newProxyInstance(
                    creatorType.classLoader,arrayOf(creatorType)
                ) { _, method, _ ->
                    if (method.name == "request") error("A captura não deve criar regras no roteador")
                    null
                }
                type.getMethod("setCreateListener",creatorType).invoke(cards,creator)
                val clients = JSONArray()
                listOf("Celular Lara","Celular Lucas","Notebook","Aparelho").forEachIndexed { i, name ->
                    clients.put(JSONObject().put("nome",name).put("rede","Wi-Fi")
                        .put("ip","192.0.2."+(10+i)).put("regra",if (i == 3) -1 else i)
                        .put("pick",if (i == 3) "preview-opaque-pick" else ""))
                }
                type.getMethod("setClients",JSONArray::class.java).invoke(cards,clients)
            }
            compose.onNodeWithText("Celular Lara").assertIsDisplayed()
            compose.onNodeWithText("Celular Lucas").assertIsDisplayed()
            compose.onNodeWithText("Notebook").assertIsDisplayed()
            compose.onNodeWithText("Desbloqueado").assertIsDisplayed()
            compose.onNodeWithText("Bloqueado").assertIsDisplayed()
            compose.onNodeWithText("Agendado").assertIsDisplayed()
            compose.onNodeWithText("Bloqueio ativado").assertDoesNotExist()
            compose.onNodeWithText("Desconhecido").assertIsDisplayed()
            compose.onNodeWithText("Wi-Fi · 192.0.2.13").assertIsDisplayed()
            compose.onNodeWithText("Sem regra").assertIsDisplayed()
            compose.onNodeWithText("Adicionar").assertIsDisplayed().assertIsEnabled()
            val bitmap = compose.onNodeWithTag("router_cards_list",useUnmergedTree=true)
                .captureToImage().asAndroidBitmap()
            val file = File(target.filesDir, "router-icons-${if (dark) "dark" else "light"}.png")
            file.outputStream().use { assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100,it)) }
        }
    }
}
