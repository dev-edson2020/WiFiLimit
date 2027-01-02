package br.com.edson.wifilimit.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.widget.ScrollView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import br.com.edson.wifilimit.R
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

    @Test fun unsupportedRouterNative() {
        for (dark in listOf(true,false)) {
            ActivityScenario.launch<Activity>(launcher).use { scenario ->
                var opened = false
                lateinit var view:br.com.edson.wifilimit.router.RouterUnavailableView
                scenario.onActivity { a ->
                    view=br.com.edson.wifilimit.router.RouterUnavailableView(a,dark,Runnable { opened=true })
                    a.setContentView(view)
                }
                val device=androidx.test.uiautomator.UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
                val by=androidx.test.uiautomator.By.text("Abrir Família")
                val button=device.wait(androidx.test.uiautomator.Until.findObject(by),10_000)
                assertNotNull("Native fallback is visible",button)
                assertFalse(device.hasObject(androidx.test.uiautomator.By.text("Painel original")))
                scenario.onActivity {
                    assertTrue(view.width>0 && view.height>0)
                    val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
                    view.draw(android.graphics.Canvas(bitmap))
                    val name=if(dark) "router-unavailable-dark" else "router-unavailable-light"
                    File(target.filesDir,"$name.png").outputStream().use { out -> assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out)) }
                }
                button.click()
                device.waitForIdle()
                assertTrue(opened)
            }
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
                    ui.onNodeWithText("Medição indisponível nesta versão.").assertExists()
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
                            "pro" -> {
                                ui.onNodeWithText("Comprar PRO · Indisponível").assertIsNotEnabled()
                                ui.onNodeWithText("Preço proposto · Compra única").assertExists()
                                ui.onNodeWithText("R$ 19,90").assertExists()
                                ui.onNodeWithText("Teste de 7 dias,", substring = true).assertExists()
                                ui.onNodeWithText("PRO ativo").assertDoesNotExist()
                            }
                            "help" -> ui.onNodeWithText("Como vincular um aparelho?").assertHasClickAction()
                        }
                        save("$name-$theme")
                        if (name == "help") {
                            tap("Como vincular um aparelho?")
                            ui.onNodeWithText("Em Família, escolha o perfil", substring = true).assertIsDisplayed()
                            save("help-pair-$theme")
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
                ui.onNodeWithText("Salvar bloqueio").assertDoesNotExist()
                ui.onNodeWithText("Por horário").assertDoesNotExist()
                ui.onNodeWithText("Agendamento indisponível neste roteador.").assertIsDisplayed()
                save("schedule-$theme",ui.onNodeWithTag("schedule_page"))
                tap("Voltar")
                ui.onNodeWithText("Notebook").assertExists()
                assertEquals(0,writes)
            }
        }
    }


    @Test fun editDisabledScheduleRequiresReview() {
        ActivityScenario.launch<Activity>(launcher).use { scenario ->
            var edits = 0
            var toggles = 0
            scenario.onActivity { activity ->
                val cards = RouterCardsView(activity, false)
                activity.setContentView(ScrollView(activity).apply { addView(cards) })
                cards.setRows(JSONArray()
                    .put(JSONObject().put("nome","Notebook").put("tipo","internet")
                        .put("estado","desligado").put("periodo","agendado").put("ref","edit-fixture")
                        .put("scheduleEditable",true))
                    .put(JSONObject().put("nome","Celular").put("tipo","internet")
                        .put("estado","ligado").put("periodo","agendado").put("ref","active-fixture")
                        .put("scheduleEditable",false)))
                cards.setEditListener { ref,mask,start,end ->
                    assertEquals("edit-fixture",ref)
                    assertEquals(1,mask)
                    assertEquals(1080,start)
                    assertEquals(1200,end)
                    edits++
                }
                cards.setToggleListener { _,_ -> toggles++; false }
                cards.setInteractivity(true,null,false)
            }
            tap("Celular")
            ui.onNodeWithText("Revisar horário").assertDoesNotExist()
            tap("Voltar")
            tap("Notebook")
            ui.onNodeWithText("Nome da regra").assertDoesNotExist()
            ui.onNodeWithText("Revisar horário").assertIsNotEnabled()
            tap("Seg")
            ui.onNodeWithText("Revisar horário").performScrollTo().performClick()
            ui.onNodeWithText("Salvar novo horário?").assertIsDisplayed()
            tap("Cancelar")
            assertEquals(0,edits)
            ui.onNodeWithText("Revisar horário").performScrollTo().performClick()
            tap("Salvar horário")
            ui.waitForIdle()
            assertEquals(1,edits)
            assertEquals(0,toggles)
        }
    }

    @Test fun expiredClientDraftRemainsVisibleWithoutWriting() {
        ActivityScenario.launch<Activity>(launcher).use { scenario ->
            var creates = 0
            var scans = 0
            lateinit var cards: RouterCardsView
            scenario.onActivity { activity ->
                cards = RouterCardsView(activity, true)
                activity.setContentView(ScrollView(activity).apply { addView(cards) })
                cards.setRows(JSONArray())
                cards.setClients(JSONArray().put(JSONObject().put("nome","Desconhecido").put("rede","Wi-Fi")
                    .put("ip","192.0.2.20").put("regra",-1).put("pick","fixture-pick")))
                cards.setCreateListener { _,_,_,_,_ -> creates++ }
                cards.setScanListener { scans++ }
                cards.setInteractivity(true, null, false)
            }
            tap("Adicionar")
            tap("Seg")
            ui.onNodeWithTag("rule_name").performTextReplacement("TesteQA")
            ui.onNodeWithTag("rule_name").performImeAction()
            ui.onNodeWithText("Revisar regra").assertIsEnabled()
            scenario.onActivity { cards.expireClientSnapshot() }
            ui.waitForIdle()
            ui.onNodeWithTag("rule_name").assertTextContains("TesteQA")
            ui.onNodeWithText("Consulta expirada. Nenhuma regra foi criada.").assertExists()
            ui.onNodeWithText("Revisar regra").assertIsNotEnabled()
            assertEquals(0, creates)
            ui.onNodeWithText("Voltar e atualizar").performScrollTo().performClick()
            ui.waitForIdle()
            assertEquals(1, scans)
            assertEquals(0, creates)
        }
    }

    @Test fun tplinkReview() {
        ActivityScenario.launch<Activity>(launcher).use { scenario ->
            tap("Meu Wi-Fi")
            ui.onNodeWithTag("router_entry_card").assertExists()
            var reads = 0
            var family = 0
            scenario.onActivity { activity ->
                val cards = RouterCardsView(activity,true)
                activity.setContentView(ScrollView(activity).apply { addView(cards) })
                cards.configureReadOnlyRouter(true)
                cards.setRows(JSONArray())
                cards.setScanListener {}
                cards.setFamilyFallback { family++ }
                cards.setClients(JSONArray().put(JSONObject().put("nome","Teste").put("rede","DHCP")),true)
                cards.setAclListener {
                    reads++
                    cards.setAclReport("off",0)
                    cards.setTpSetup("pagination",2,0,true,true)
                }
                cards.setInteractivity(true,null,false)
            }
            tap("Verificar controle de acesso")
            tap("Cancelar")
            assertEquals(0,reads)
            tap("Verificar controle de acesso")
            tap("Consultar")
            ui.onNodeWithText("Controle global desativado.", substring=true).assertExists()
            ui.onNodeWithText("Filtro Wi-Fi desativado.",substring=true).assertExists()
            ui.onNodeWithText("Configurar bloqueio").assertDoesNotExist()
            tap("Ver detalhes")
            ui.onNodeWithText("Não foi possível confirmar todas as páginas.", substring=true).assertExists()
            tap("Fechar")
            ui.onNodeWithText("Adicionar").assertDoesNotExist()
            tap("Abrir Família")
            ui.waitForIdle()
            assertEquals(1,family)
            assertEquals(1,reads)
        }
    }

    @Test fun navigationProposal() {
        val prefs = target.getSharedPreferences("staging_appearance", Context.MODE_PRIVATE)
        try {
            for (dark in listOf(true,false)) {
                prefs.edit().putBoolean("dark",dark).commit()
                ActivityScenario.launch<Activity>(launcher).use { scenario ->
                    fun back() = scenario.onActivity { (it as ComponentActivity).onBackPressedDispatcher.onBackPressed() }
                    ui.onNodeWithTag("owner_tabs").assertDoesNotExist()
                    ui.onNodeWithText("Velocidade").assertIsDisplayed()
                    save(if(dark) "nav-preview-dark" else "nav-preview-light")
                    tap("Ajustes")
                    ui.onNodeWithText("Tema escuro").assertExists()
                    ui.onNodeWithTag("owner_tabs").assertDoesNotExist()
                    back()
                    tap("Meu Wi-Fi")
                    ui.onNodeWithText("Roteador da sua rede").assertExists()
                    ui.onNodeWithText("Painel original").assertDoesNotExist()
                    ui.onNodeWithText("Controle familiar").assertExists()
                    ui.onNodeWithTag("owner_tabs").assertDoesNotExist()
                    save(if(dark) "router-entry-dark" else "router-entry-light")
                    back()
                    tap("Velocidade")
                    ui.onNodeWithTag("owner_tabs").assertDoesNotExist()
                    back()
                    ui.onNodeWithText("Meu Wi-Fi").assertIsDisplayed()
                }
            }
        } finally { prefs.edit().remove("dark").commit() }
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
                show("Velocidade") {
                    SpeedSession("Dados móveis", false, { throw AssertionError() }, "https://example.invalid")
                }
                ui.onNodeWithText("Iniciar teste").assertIsNotEnabled()
                ui.onNodeWithText("286,4").assertDoesNotExist()
                show("Velocidade") {
                    SpeedSession("Wi-Fi", true, { throw java.io.IOException() }, "https://example.invalid")
                }
                tap("Iniciar teste")
                ui.waitUntil(5000) {
                    ui.onAllNodesWithText("Teste incompleto.", substring = true).fetchSemanticsNodes().isNotEmpty()
                }
                ui.onNodeWithText("Iniciar teste").assertIsEnabled()
                ui.onNodeWithText("286,4").assertDoesNotExist()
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
                var creations = 0
                lateinit var cards: RouterCardsView
                scenario.onActivity { activity ->
                    cards = RouterCardsView(activity, dark)
                    activity.setContentView(ScrollView(activity).apply { addView(cards) })
                    val rules = JSONArray()
                    listOf("Sala","Quarto","Estudo","Visitas").forEachIndexed { i,name ->
                        rules.put(JSONObject().put("nome",name).put("tipo","internet")
                            .put("estado",if (i==0) "desligado" else "ligado")
                            .put("periodo",if(i==2) "agendado" else "integral").put("ref","fixture-$i"))
                    }
                    cards.setRows(rules)
                    cards.setToggleListener { item, desired ->
                        assertEquals("fixture-0",item.getString("ref"))
                        assertTrue(desired)
                        writes++
                        false
                    }
                    cards.setCreateListener { ref, name, mask, start, end ->
                        assertEquals("pick-3",ref)
                        assertEquals("WFLAB1230",name)
                        assertEquals(9,mask)
                        assertEquals(1080,start)
                        assertEquals(1200,end)
                        creations++
                    }
                    cards.setScanListener {
                        val sample = JSONArray()
                        listOf("TV","Tablet","Notebook","Console","Impressora").forEachIndexed { i, name ->
                            sample.put(JSONObject().put("nome",name).put("rede",if(i==3) "LAN" else "Wi-Fi")
                                .put("ip",if(i==3) "" else "192.0.2." + (10+i))
                                .put("regra",listOf(0,1,2,-1,-2)[i]).put("pick","pick-$i"))
                        }
                        cards.setClients(sample)
                    }
                    cards.setInteractivity(true, null, false)
                }
                tap("Consultar aparelhos")
                ui.onNodeWithText("Sala").assertDoesNotExist()
                ui.onNodeWithText("Visitas").assertExists()
                ui.onNodeWithText("Regras sem aparelho conectado").assertExists()
                ui.onNodeWithText("Identificação ambígua").assertExists()
                ui.onNodeWithText("LAN").assertExists()
                ui.onNodeWithText("Sem regra configurada").assertExists()
                ui.onNodeWithText("Agendado").assertExists()
                ui.onNodeWithTag("router_wifi_glyph_locked_2",useUnmergedTree=true).assertDoesNotExist()
                ui.onNodeWithContentDescription("Regra de bloqueio de TV").assertIsOff().assertIsEnabled().performClick()
                ui.waitForIdle()
                assertEquals(1,writes)
                save("clients-$theme")
                scenario.onActivity {
                    cards.setClients(JSONArray().apply {
                        for (n in 1..2) put(JSONObject().put("nome","Duplicado $n").put("rede","Wi-Fi").put("regra",0))
                    })
                }
                ui.onAllNodesWithText("Identificação ambígua").assertCountEquals(2)
                ui.onNodeWithText("Sala").assertExists()
                ui.onNodeWithText("Adicionar").assertDoesNotExist()
                save("clients-duplicate-$theme")
                scenario.onActivity {
                    cards.setClients(JSONArray().put(JSONObject().put("nome","TV").put("rede","LAN")
                        .put("ip","192.0.2.14").put("regra",-1).put("pick","stale")), partial = true)
                }
                ui.onNodeWithText("LAN · 192.0.2.14").assertExists()
                ui.onNodeWithText("Adicionar").assertDoesNotExist()
                ui.onNodeWithText("Regras cadastradas").assertExists()
                save("partial-lan-$theme")
                scenario.onActivity { cards.setClients(null) }
                ui.onNodeWithText("Regras cadastradas").assertExists()
                ui.onNodeWithText("Regras sem aparelho conectado").assertDoesNotExist()
                ui.onNodeWithText("Sala").assertExists()
                save("clients-partial-$theme")
                tap("Consultar aparelhos")
                tap("Adicionar")
                val field = ui.onNodeWithTag("rule_name")
                fun review() = ui.onNodeWithText("Revisar regra")
                ui.onNodeWithText("Sempre").assertDoesNotExist()
                tap("Seg")
                tap("Qui")
                for (invalid in listOf("01234567890","sala"," Regra")) {
                    field.performTextReplacement(invalid)
                    review().assertIsNotEnabled()
                }
                field.performTextReplacement("WFLAB1230")
                field.performImeAction()
                ui.waitForIdle()
                android.os.SystemClock.sleep(450)
                review().assertIsEnabled().assertIsDisplayed()
                save("client-draft-$theme",ui.onNodeWithTag("schedule_page"))
                review().performScrollTo().performClick()
                save("client-review-$theme",ui.onNodeWithTag("rule_review",useUnmergedTree=true))
                tap("Cancelar")
                assertEquals(0,creations)
                review().performScrollTo().performClick()
                tap("Criar desativada")
                ui.waitForIdle()
                assertEquals(1,creations)
                assertEquals(1,writes)
            }
        }
    }

    /** Render the actual synthetic Compose component. Log only the fixture
     * PNG bytes in bounded chunks; no app account, device or credential data.
     * This survives Gradle uninstalling the instrumentation target. */
    private fun exportPrivacyPreview(name:String,node:SemanticsNodeInteraction=ui.onRoot()){
        require(name.matches(Regex("privacy-(delete|confirm)-(dark|light)")))
        ui.waitForIdle()
        val bitmap=node.captureToImage().asAndroidBitmap()
        assertTrue(bitmap.width>=200&&bitmap.height>=100)
        val colors=mutableSetOf<Int>()
        for(y in 0 until bitmap.height step 11)for(x in 0 until bitmap.width step 11)colors+=bitmap.getPixel(x,y)
        assertTrue("Preview must contain actual rendered content",colors.size>=4)
        val png=java.io.ByteArrayOutputStream().use{out->
            assertTrue("PNG encoding failed",bitmap.compress(Bitmap.CompressFormat.PNG,100,out))
            out.toByteArray()
        }
        assertTrue(png.size in 1000..2_000_000)
        val digest=java.security.MessageDigest.getInstance("SHA-256").digest(png)
            .joinToString(""){"%02x".format(it.toInt() and 255)}
        val parts=android.util.Base64.encodeToString(png,android.util.Base64.NO_WRAP).chunked(2800)
        parts.forEachIndexed{index,part->
            android.util.Log.i("WFLPreview","WFLPNG $name $index ${parts.size} $digest $part")
        }
    }
    @Test fun privacyDeletionConfirmationBothThemes(){
        for(dark in listOf(true,false)){
            val theme=if(dark)"dark" else "light"
            ActivityScenario.launch<Activity>(launcher).use{scenario->
                var called=0
                scenario.onActivity{
                    (it as ComponentActivity).setContent{
                        WiFiLimitTheme(dark){
                            Surface(Modifier.fillMaxSize()){
                                Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
                                    verticalArrangement=Arrangement.spacedBy(12.dp)){
                                    V1Header("Privacidade",dark)
                                    PrivacyPage(canDelete=true,deleteAccount={called++})
                                }
                            }
                        }
                    }
                    // Only the synthetic component preview in this test.
                    it.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                }
                ui.onNodeWithText("Excluir conta").assertHasClickAction()
                exportPrivacyPreview("privacy-delete-$theme")
                tap("Excluir conta")
                ui.onNodeWithText("Excluir sua conta?").assertIsDisplayed()
                exportPrivacyPreview("privacy-confirm-$theme",ui.onNodeWithTag("privacy_delete_confirm"))
                tap("Cancelar");assertEquals(0,called)
                ui.onNodeWithText("Excluir sua conta?").assertDoesNotExist()
                tap("Excluir conta");tap("Confirmar com Google")
                assertEquals(1,called)
            }
        }
    }
}
