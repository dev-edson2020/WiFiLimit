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
        check(bitmap.width >= 360 && bitmap.height >= 600) { "Unexpected emulator screenshot size" }
    }
    private fun switch(tag: String) = compose.onNodeWithTag(tag)

    /** Check geometry in every state, including switches that cannot be used. */
    private fun assertToggleGeometry(tag: String) {
        val root = compose.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        fun parts(part: String) = compose.onNode(
            hasTestTag("pure_toggle_$part") and hasAnyAncestor(hasTestTag(tag)),
            useUnmergedTree = true,
        ).getUnclippedBoundsInRoot()
        val track = parts("track")
        val thumb = parts("thumb")
        fun eq(expected: Float, actual: Float) = org.junit.Assert.assertEquals(expected, actual, 1f)
        eq(56f, root.right.value - root.left.value)
        eq(48f, root.bottom.value - root.top.value)
        eq(52f, track.right.value - track.left.value)
        eq(30f, track.bottom.value - track.top.value)
        eq(22f, thumb.right.value - thumb.left.value)
        eq(22f, thumb.bottom.value - thumb.top.value)
        eq((track.top.value + track.bottom.value)/2f, (thumb.top.value + thumb.bottom.value)/2f)
    }


    private fun assertAlignedShortcutCards() {
        fun bounds(kind: String, name: String) =
            compose.onNodeWithTag("shortcut_${kind}_$name", useUnmergedTree = true).getUnclippedBoundsInRoot()
        fun checkEqual(label: String, first: Float, second: Float) =
            org.junit.Assert.assertEquals(label, first, second, 1f)
        val limits = bounds("card", "limits")
        val network = bounds("card", "network")
        checkEqual("Equal card widths", limits.right.value - limits.left.value, network.right.value - network.left.value)
        checkEqual("Equal card heights", limits.bottom.value - limits.top.value, network.bottom.value - network.top.value)
        for (kind in listOf("icon", "title", "subtitle")) {
            for (name in listOf("limits", "network")) {
                val card = bounds("card", name)
                val element = bounds(kind, name)
                checkEqual("$kind centered in $name", (card.left.value + card.right.value) / 2f,
                    (element.left.value + element.right.value) / 2f)
            }
            checkEqual("$kind aligned across cards", bounds(kind, "limits").top.value, bounds(kind, "network").top.value)
        }
    }

    @Test fun nativeNavigationDailyLimitAndPinAuthorization() {
        compose.onNodeWithText("Controle da internet").assertIsDisplayed()
        switch("control_toggle").assertIsDisplayed().assertIsOff()
        switch("pause_toggle").assertIsNotEnabled()
        assertToggleGeometry("control_toggle")
        assertToggleGeometry("pause_toggle")
        compose.onNodeWithText("RESTANTE HOJE").assertDoesNotExist()
        assertAlignedShortcutCards()
        screenshot("dark-home")
        tab("limits")
        compose.onNodeWithTag("tab_limits").assertIsSelected()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("tab_limits").assertIsSelected()
        // Actual background/resume is a new entry, unlike in-place recreation.
        compose.onNodeWithContentDescription("Alterar limite").performClick()
        compose.onNodeWithText("Minutos por dia").assertIsDisplayed()
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        compose.onNodeWithTag("tab_home").assertIsSelected()
        compose.onNodeWithText("Minutos por dia").assertDoesNotExist()
        compose.onNodeWithText("Controle da internet").assertIsDisplayed()
        compose.onNodeWithText("RESTANTE HOJE").assertDoesNotExist()
        tab("network")
        compose.onNodeWithTag("tab_network").assertIsSelected()
        compose.onNodeWithText("Detalhes da rede").assertIsDisplayed()
        androidx.test.uiautomator.UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        compose.onNodeWithTag("tab_home").assertIsSelected()

        tab("settings")
        switch("theme_toggle").assertIsOn()
        assertToggleGeometry("theme_toggle")
        assertToggleGeometry("supervision_toggle")
        switch("theme_toggle").performClick()
        switch("theme_toggle").assertIsOff()
        assertToggleGeometry("theme_toggle")
        assertToggleGeometry("supervision_toggle")
        tab("home")
        assertAlignedShortcutCards()
        assertToggleGeometry("control_toggle")
        assertToggleGeometry("pause_toggle")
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
        compose.onNodeWithText("RESTANTE HOJE").assertIsDisplayed()
        compose.onNodeWithText("Histórico").assertIsDisplayed()
        screenshot("dark-limits")
        click("Histórico")
        compose.onAllNodesWithText("Sem registro").assertCountEquals(6)
        compose.onNodeWithText("Limpar dias anteriores").performScrollTo().assertIsNotEnabled()
        click("Fechar")

        // Main toggle applies the real local schedule directly.
        switch("schedule_toggle").assertIsOff()
        assertToggleGeometry("schedule_toggle")
        switch("schedule_toggle").performClick()
        switch("schedule_toggle").assertIsOn()
        assertToggleGeometry("schedule_toggle")
        awaitText("22:00 – 07:00", substring = true)
        compose.onNodeWithContentDescription("Configurar horários").performClick()
        switch("schedule_dialog_toggle").assertIsOn()
        assertToggleGeometry("schedule_dialog_toggle")
        switch("schedule_dialog_toggle").performClick()
        assertToggleGeometry("schedule_dialog_toggle")
        switch("schedule_dialog_toggle").performClick()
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
        compose.onNodeWithContentDescription("Bloquear área do responsável").assertDoesNotExist()
        tab("settings")
        click("Bloquear área do responsável", scroll = true)
        awaitText("Área do responsável")
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
        compose.onNodeWithTag("tab_limits").assertDoesNotExist()
        compose.onNodeWithTag("control_toggle").assertDoesNotExist()
        compose.onNodeWithText("RESTANTE HOJE").assertDoesNotExist()
        screenshot("parent-entry")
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
        awaitText("Controle da internet")
        compose.onNodeWithTag("tab_home").assertIsSelected()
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
        awaitText("Controle da internet")
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
        compose.onNodeWithTag("tab_home").assertIsSelected()
        tab("settings")
        click("Alterar PIN", scroll = true)
        click("Remover PIN")
        awaitText("Configurar PIN")
        compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
        click("Ajuda e privacidade", scroll = true)
        compose.onNodeWithText("Como funciona").assertExists()
        click("Fechar")
        tab("home")
        compose.onNodeWithText("Controle da internet").assertIsDisplayed()
    }
}
