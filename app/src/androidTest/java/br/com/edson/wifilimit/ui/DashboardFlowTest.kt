package br.com.edson.wifilimit.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import br.com.edson.wifilimit.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Native navigation and protected controls on a clean Android emulator.
 * Never establishes a VPN: physical network enforcement requires its own test.
 */
@RunWith(AndroidJUnit4::class)
class DashboardFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun awaitText(text: String, substring: Boolean = false) {
        compose.waitUntil(timeoutMillis = 15_000) {
            runCatching { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
                .getOrDefault(false)
        }
    }
    private fun click(text: String, scroll: Boolean = false) {
        val target = compose.onNodeWithText(text)
        if (scroll) target.performScrollTo()
        target.performClick()
    }
    private fun replaceField(label: String, text: String) {
        compose.onNode(hasText(label) and hasSetTextAction())
            .performTextClearance()
        compose.onNode(hasText(label) and hasSetTextAction()).performTextInput(text)
    }
    private fun changeLimit(value: String) {
        compose.onNodeWithContentDescription("Alterar limite").performClick()
        replaceField("Minutos por dia", value)
        click("Salvar")
    }

    private fun tab(name: String) = compose.onNodeWithTag("tab_" + name).performClick()
    private fun screenshot(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        File(target.cacheDir, "pure-" + name + ".png").outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        // AGP may uninstall the app after instrumentation. Export synthetic
        // emulator screenshots while the debug app is still installed.
        val result = androidx.test.uiautomator.UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            .executeShellCommand("run-as ${target.packageName} cat cache/pure-${name}.png > /data/local/tmp/pure-${name}.png")
        check(result.isBlank()) { "Screenshot export failed: " + result }
    }
    private fun switch(tag: String) = compose.onNodeWithTag(tag)

    @Test fun nativeNavigationDailyLimitAndPinAuthorization() {
        compose.onNodeWithText("RESTANTE HOJE").assertIsDisplayed()
        switch("control_toggle").assertIsDisplayed().assertIsOff()
        switch("pause_toggle").assertIsNotEnabled()
        compose.onNodeWithText("Tempo extra").assertIsDisplayed()
        screenshot("dark-home")

        tab("settings")
        switch("theme_toggle").assertIsOn().performClick()
        switch("theme_toggle").assertIsOff()
        tab("home")
        screenshot("light-home")
        tab("settings")
        screenshot("light-settings")
        switch("theme_toggle").performClick()
        screenshot("dark-settings")

        tab("network")
        compose.onNodeWithText("Detalhes da rede").assertIsDisplayed()
        screenshot("dark-network")
        click("Detalhes da rede")
        compose.onNodeWithText("IP local:", substring = true).assertExists()
        click("Fechar")
        tab("limits")
        compose.onNodeWithText("LIMITE DIÁRIO").assertIsDisplayed()
        compose.onNodeWithText("Histórico").assertIsDisplayed()
        screenshot("dark-limits")
        click("Histórico")
        compose.onAllNodesWithText("Sem registro").assertCountEquals(6)
        compose.onNodeWithText("Limpar dias anteriores").performScrollTo().assertIsNotEnabled()
        click("Fechar")

        // Main toggle applies the real local schedule directly.
        switch("schedule_toggle").assertIsOff().performClick()
        switch("schedule_toggle").assertIsOn()
        awaitText("22:00 – 07:00", substring = true)
        compose.onNodeWithContentDescription("Configurar horários").performClick()
        replaceField("Início (HH:mm)", "12:00")
        replaceField("Fim (HH:mm)", "12:00")
        compose.onNodeWithText("Salvar").assertIsNotEnabled()
        click("Cancelar")
        switch("schedule_toggle").assertIsOn().performClick()
        switch("schedule_toggle").assertIsOff()
        switch("schedule_toggle").performClick()

        // Basic one-minute configuration remains valid, no VPN started.
        changeLimit("1")
        awaitText("1 min")

        tab("settings")
        click("Configurar PIN", scroll = true)
        replaceField("PIN de 6 números", "492815")
        replaceField("Confirme o PIN", "492815")
        click("Salvar PIN")
        awaitText("Alterar PIN")

        // The session permits multiple changes without repeated authentication.
        tab("limits")
        changeLimit("2")
        awaitText("2 min")
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
        compose.onNodeWithContentDescription("Configurar horários").performClick()
        replaceField("Fim (HH:mm)", "06:00")
        click("Salvar")
        awaitText("22:00 – 06:00", substring = true)
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
        compose.onNodeWithContentDescription("Bloquear área do responsável").performClick()
        awaitText("Área do responsável")
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
        compose.onNodeWithTag("tab_limits").assertDoesNotExist()
        compose.onNodeWithTag("control_toggle").assertDoesNotExist()
        screenshot("supervised")
        compose.activityRule.scenario.recreate()
        awaitText("Área do responsável")
        click("Área do responsável", scroll = true)
        awaitText("Entre com seu PIN")
        replaceField("PIN de 6 números", "492816")
        click("Entrar")
        awaitText("PIN incorreto.", substring = true)
        click("Cancelar")
        awaitText("Área do responsável")
        click("Área do responsável", scroll = true)
        awaitText("Entre com seu PIN")
        replaceField("PIN de 6 números", "492815")
        click("Entrar")
        awaitText("Ajustes")
        tab("limits")
        changeLimit("3")
        awaitText("3 min")
        changeLimit("4")
        awaitText("4 min")
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
        compose.onNodeWithTag("extra_button").performScrollTo().performClick()
        replaceField("Minutos extras", "20")
        click("Adicionar")
        awaitText("20 min")
        compose.onNodeWithTag("extra_button").performScrollTo().performClick()
        click("Retirar tempo extra de hoje")
        compose.waitUntil(15_000) { br.com.edson.wifilimit.monitor.QuotaRuntime.state.value.quota.extraMinutes == 0 }
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()

        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        Thread.sleep(31_000)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        awaitText("Área do responsável")
        click("Área do responsável", scroll = true)
        replaceField("PIN de 6 números", "492815")
        click("Entrar")
        awaitText("Ajustes")
        tab("settings")
        click("Alterar PIN", scroll = true)
        click("Remover PIN")
        awaitText("Configurar PIN")
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
        click("Ajuda e privacidade", scroll = true)
        compose.onNodeWithText("Como funciona").assertExists()
        click("Fechar")
        tab("home")
        compose.onNodeWithText("RESTANTE HOJE").assertIsDisplayed()
    }
}
