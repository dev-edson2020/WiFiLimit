package br.com.edson.wifilimit.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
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
        click("Alterar limite", scroll = true)
        replaceField("Minutos por dia", value)
        click("Salvar")
    }

    @Test fun nativeNavigationDailyLimitAndPinAuthorization() {
        compose.onNodeWithText("Meu tempo de Wi-Fi").assertIsDisplayed()
        compose.onNodeWithContentDescription("Ativar tema claro").performClick()
        compose.onNodeWithContentDescription("Ativar tema escuro").assertIsDisplayed()
        compose.onNodeWithContentDescription("Ativar tema escuro").performClick()

        click("Rede")
        compose.onNodeWithText("Informações da rede").assertIsDisplayed()
        compose.onNodeWithText("IP local:", substring = true).assertExists()
        click("Limites")
        compose.onNodeWithText("Limites e horários").assertIsDisplayed()
        compose.onNodeWithText("Histórico de Wi-Fi").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("Sem registro").assertCountEquals(6)
        compose.onNodeWithText("Limpar dias anteriores").performScrollTo().assertIsNotEnabled()

        // Schedule is a real persisted local setting, not a simulated screen.
        click("Configurar horários", scroll = true)
        val scheduleSwitch = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        scheduleSwitch.assertIsOff().performClick()
        click("Salvar")
        awaitText("22:00 às 07:00", substring = true)
        click("Configurar horários", scroll = true)
        scheduleSwitch.assertIsOn()
        replaceField("Início (HH:mm)", "12:00")
        replaceField("Fim (HH:mm)", "12:00")
        compose.onNodeWithText("Salvar").assertIsNotEnabled()
        click("Cancelar")

        // Basic one-minute configuration remains valid, no VPN started.
        changeLimit("1")
        awaitText("00:01:00 por dia")

        click("Ajustes")
        compose.onNodeWithText("PIN do responsável").assertIsDisplayed()
        click("Configurar PIN", scroll = true)
        replaceField("PIN de 6 números", "492815")
        replaceField("Confirme o PIN", "492815")
        click("Salvar PIN")
        awaitText("Alterar PIN")

        // The session created by setting a PIN permits multiple changes without repeated authentication.
        click("Limites")
        changeLimit("2")
        awaitText("00:02:00 por dia")
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
        click("Configurar horários", scroll = true)
        replaceField("Fim (HH:mm)", "06:00")
        click("Salvar")
        awaitText("22:00 às 06:00", substring = true)
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()

        compose.onNodeWithContentDescription("Bloquear área do responsável").performClick()
        awaitText("Área do responsável")
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
        compose.onNodeWithText("Limites").assertDoesNotExist()
        compose.onNodeWithText("Parar controle").assertDoesNotExist()
        compose.onNodeWithText("Iniciar controle").assertDoesNotExist()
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
        click("Limites")
        changeLimit("3")
        awaitText("00:03:00 por dia")
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
        changeLimit("4")
        awaitText("00:04:00 por dia")
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()

        click("Tempo extra", scroll = true)
        replaceField("Minutos extras", "20")
        click("Adicionar")
        awaitText("Tempo extra: 20 minutos.", substring = true)
        click("Tempo extra", scroll = true)
        click("Retirar tempo extra de hoje")
        awaitText("Tempo extra: 0 minutos.", substring = true)
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()

        // Leaving the app for 30 s invalidates the session.
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        Thread.sleep(31_000)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        awaitText("Área do responsável")
        click("Área do responsável", scroll = true)
        replaceField("PIN de 6 números", "492815")
        click("Entrar")
        awaitText("Ajustes")
        click("Ajustes")
        click("Remover PIN", scroll = true)
        awaitText("Configurar PIN")
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
        click("Início")
        compose.onNodeWithText("Meu tempo de Wi-Fi").assertIsDisplayed()
    }
}
