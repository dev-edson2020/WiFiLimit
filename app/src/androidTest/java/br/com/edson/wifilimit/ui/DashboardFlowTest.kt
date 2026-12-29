package br.com.edson.wifilimit.ui

import androidx.compose.ui.test.*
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

        click("Limites")
        changeLimit("2")
        awaitText("Confirme seu PIN")
        replaceField("PIN de 6 números", "492816")
        click("Confirmar")
        awaitText("PIN incorreto.", substring = true)
        click("Cancelar")
        awaitText("00:01:00 por dia")

        changeLimit("2")
        awaitText("Confirme seu PIN")
        replaceField("PIN de 6 números", "492815")
        click("Confirmar")
        awaitText("00:02:00 por dia")

        click("Ajustes")
        click("Remover PIN", scroll = true)
        awaitText("Confirme seu PIN")
        replaceField("PIN de 6 números", "492815")
        click("Confirmar")
        awaitText("Configurar PIN")
        click("Início")
        compose.onNodeWithText("Meu tempo de Wi-Fi").assertIsDisplayed()
    }
}
