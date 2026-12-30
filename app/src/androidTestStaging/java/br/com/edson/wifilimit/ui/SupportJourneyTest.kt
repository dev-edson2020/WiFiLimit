package br.com.edson.wifilimit.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.widget.ScrollView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.edson.wifilimit.router.RouterCardsView
import br.com.edson.wifilimit.staging.*
import br.com.edson.wifilimit.ui.theme.WiFiLimitTheme
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SupportJourneyTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val target = InstrumentationRegistry.getInstrumentation().targetContext
    private val launcher = requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))

    private fun tap(label: String) = ui.onNodeWithText(label).performClick()
    private fun save(name: String, node: SemanticsNodeInteraction = ui.onRoot()) {
        ui.waitForIdle()
        android.os.SystemClock.sleep(600)
        val image = node.captureToImage().asAndroidBitmap()
        File(target.filesDir, "$name.png").outputStream().use {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun launcherAndSettings() {
        val prefs = target.getSharedPreferences("staging_appearance", Context.MODE_PRIVATE)
        try {
            for (dark in listOf(true, false)) {
                val theme = if (dark) "dark" else "light"
                prefs.edit().putBoolean("dark", dark).commit()
                ActivityScenario.launch<Activity>(launcher).use { scenario ->
                    fun back() = scenario.onActivity { (it as ComponentActivity).onBackPressedDispatcher.onBackPressed() }
                    tap("Velocidade")
                    ui.onNodeWithText("Iniciar teste").assertIsNotEnabled()
                    save("speed-$theme")
                    back()
                    tap("Ajustes")
                    for ((label, name) in listOf("Conta" to "account", "Alterar PIN" to "pin",
                        "Permissões" to "permissions", "Privacidade" to "privacy", "Ajuda" to "help", "PRO" to "pro")) {
                        ui.onNodeWithText(label).performScrollTo().performClick()
                        when (name) {
                            "account" -> ui.onNodeWithText("Acessar Família").assertIsDisplayed()
                            "pin" -> ui.onNodeWithText("Salvar PIN").assertIsNotEnabled()
                            "permissions" -> ui.onNodeWithText("Notificações").assertIsDisplayed()
                            "privacy" -> ui.onNodeWithText("Excluir conta").assertHasNoClickAction()
                            "pro" -> ui.onNodeWithText("Comprar PRO · Indisponível").assertIsNotEnabled()
                            "help" -> ui.onNodeWithText("Como vincular um aparelho?").assertHasClickAction()
                        }
                        save("$name-$theme")
                        if (name == "help") {
                            tap("Como vincular um aparelho?")
                            ui.onNodeWithText("Em Família, abra o perfil", substring = true).assertIsDisplayed()
                        }
                        back()
                        ui.onNodeWithText("Tema escuro").assertExists()
                    }
                }
            }
        } finally {
            prefs.edit().remove("dark").commit()
        }
    }

    @Test fun scheduleDraftNeverSubmits() {
        for (dark in listOf(true,false)) {
            val theme = if (dark) "dark" else "light"
            ActivityScenario.launch<Activity>(launcher).use { scenario ->
                var writes = 0
                scenario.onActivity { activity ->
                    val cards = RouterCardsView(activity, dark)
                    activity.setContentView(ScrollView(activity).apply { addView(cards) })
                    cards.setRows(JSONArray().put(JSONObject().put("nome","Notebook").put("tipo","internet")
                        .put("estado","desligado").put("periodo","integral").put("ref","fixture")))
                    cards.setToggleListener { _, _ -> writes++; false }
                    cards.setInteractivity(true, null, false)
                }
                tap("Notebook")
                ui.onNodeWithText("Salvar bloqueio").assertIsNotEnabled()
                ui.onNodeWithText("Seg").assertDoesNotExist()
                tap("Por horário")
                for (day in listOf("Seg","Ter","Qua","Qui","Sex")) {
                    tap(day)
                    ui.onNodeWithText(day).assertIsSelected()
                }
                ui.onNodeWithText("Termina no dia seguinte.").assertIsDisplayed()
                save("schedule-$theme",ui.onNodeWithTag("schedule_page"))
                tap("Sempre")
                ui.onNodeWithText("Seg").assertDoesNotExist()
                ui.onNodeWithText("Salvar bloqueio").assertIsNotEnabled()
                assertEquals(0,writes)
            }
        }
    }

    @Test fun isolatedStates() {
        for (dark in listOf(true,false)) {
            val theme = if (dark) "dark" else "light"
            ActivityScenario.launch<Activity>(launcher).use { scenario ->
                fun show(title: String, content: @Composable () -> Unit) {
                    scenario.onActivity {
                        (it as ComponentActivity).setContent {
                            WiFiLimitTheme(dark) {
                                Surface(Modifier.fillMaxSize()) {
                                    Column(Modifier.safeDrawingPadding().padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        V1Header(title,dark)
                                        content()
                                    }
                                }
                            }
                        }
                    }
                    ui.onNodeWithText(title).assertIsDisplayed()
                }
                show("Velocidade") { SpeedPage("Wi-Fi · Exemplo", SpeedReading(286.4,98.7,16)) }
                ui.onNodeWithText("286,4").assertIsDisplayed()
                save("speed-result-$theme")
                show("WiFi Limit PRO") { ProPage(active = true) }
                ui.onNodeWithText("PRO ativo").assertIsDisplayed()
                save("pro-active-$theme")
                var chosen = ""
                show("Família") {
                    Spacer(Modifier.height(60.dp))
                    FamilyChoices(true, { chosen = "parent" }, { chosen = "device" })
                }
                save("family-entry-$theme")
                tap("Continuar com Google")
                assertEquals("parent",chosen)
                tap("Vincular este aparelho")
                assertEquals("device",chosen)
            }
        }
    }

    @Test fun clientPreview() {
        for (dark in listOf(true,false)) {
            val theme = if (dark) "dark" else "light"
            ActivityScenario.launch<Activity>(launcher).use { scenario ->
                var writes = 0
                scenario.onActivity { activity ->
                    val cards = RouterCardsView(activity, dark)
                    activity.setContentView(ScrollView(activity).apply { addView(cards) })
                    cards.setRows(JSONArray().put(JSONObject().put("nome","Regra da sala").put("tipo","internet")
                        .put("estado","desligado").put("periodo","integral").put("ref","fixture")))
                    cards.setToggleListener { _, _ -> writes++; false }
                    cards.setScanListener {
                        val sample = JSONArray()
                        listOf("TV","Notebook","Impressora","Console").forEachIndexed { i, name ->
                            sample.put(JSONObject().put("nome",name).put("rede",if(i==3) "LAN" else "Wi-Fi")
                                .put("ip",if(i==3) "" else "192.0.2." + (10+i))
                                .put("regra",listOf(0,-1,-2,-1)[i]))
                        }
                        cards.setClients(sample)
                    }
                    cards.setInteractivity(true, null, false)
                }
                tap("Consultar aparelhos")
                ui.onNodeWithText("Regra · Regra da sala").assertExists()
                ui.onNodeWithText("Identificação ambígua").assertExists()
                ui.onNodeWithText("LAN · IPv4 indisponível").assertExists()
                ui.onAllNodesWithText("Preparar").assertCountEquals(2)
                ui.onNodeWithContentDescription("Regra de bloqueio de Regra da sala").assertIsOff().assertIsEnabled()
                save("clients-$theme")
                ui.onAllNodesWithText("Preparar")[0].performClick()
                tap("Por horário")
                tap("Seg")
                ui.onNodeWithText("Salvar bloqueio").assertIsNotEnabled()
                save("client-draft-$theme",ui.onNodeWithTag("schedule_page"))
                assertEquals(0,writes)
            }
        }
    }
}
