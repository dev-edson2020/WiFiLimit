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
import br.com.edson.wifilimit.family.FamilyClient
import br.com.edson.wifilimit.family.FamilyResponse
import br.com.edson.wifilimit.family.FamilyRole
import br.com.edson.wifilimit.family.FamilyTransport
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real family entry UI; only fictitious input and never submits the login. */
@RunWith(AndroidJUnit4::class)
class FamilyAccessTest {
    @get:Rule val compose=createEmptyComposeRule()

    @org.junit.After fun restoreDefaultAppearance() {
        InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("staging_appearance", android.content.Context.MODE_PRIVATE)
            .edit().remove("dark").commit()
    }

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
            compose.onNode(hasText("Ajustes") and hasClickAction()).performScrollTo().performClick()
            compose.onNodeWithText("Compra indisponível").assertIsNotEnabled()
            compose.onNodeWithTag("mirror_test_toggle").performScrollTo().assertIsOff().performClick().assertIsOn()
            scenario.onActivity { (it as androidx.activity.ComponentActivity).onBackPressedDispatcher.onBackPressed() }

            compose.waitForIdle()
            protected(false)
            fun modeButtons(dark: Boolean) {
                val first=compose.onNode(hasText("Meu Wi-Fi") and hasClickAction())
                val second=compose.onNode(hasText("Família") and hasClickAction())
                first.performScrollTo().assertIsEnabled().assertIsDisplayed()
                second.performScrollTo().assertIsEnabled().assertIsDisplayed()
                compose.onNodeWithText("Velocidade").assertIsNotEnabled()
                val a=first.getUnclippedBoundsInRoot()
                val b=second.getUnclippedBoundsInRoot()
                assertTrue(a.right.value-a.left.value > b.right.value-b.left.value)
                assertTrue(a.bottom.value-a.top.value>=48f && b.bottom.value-b.top.value>=48f)
                compose.onNode(hasText("Ajustes") and hasClickAction()).performScrollTo().performClick()
                val theme = compose.onNodeWithContentDescription("Tema escuro").performScrollTo()
                theme.assertIsEnabled().assert(SemanticsMatcher.expectValue(
                    androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Switch))
                val bounds = theme.getUnclippedBoundsInRoot()
                assertTrue(bounds.bottom.value - bounds.top.value >= 48f)
                if (dark) theme.assertIsOn() else theme.assertIsOff()
                theme.performClick()
                if (dark) theme.assertIsOff() else theme.assertIsOn()
                theme.performClick()
                if (dark) theme.assertIsOn() else theme.assertIsOff()
                compose.onNodeWithText("Compra indisponível").assertIsNotEnabled()
                scenario.onActivity { (it as androidx.activity.ComponentActivity).onBackPressedDispatcher.onBackPressed() }
            }
            fun openAccess() {
                compose.onNode(hasText("Família") and hasClickAction()).performScrollTo().performClick()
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
                compose.onNodeWithText("WiFi Limit").performScrollTo().assertIsDisplayed()
                compose.waitForIdle()
                protected(false)
            }
            modeButtons(true)
            openAccess()
            verify()
            compose.onNodeWithContentDescription("Ativar tema claro").performScrollTo().performClick()
            modeButtons(false)
            openAccess()
            verify()
            // Re-entry after leaving must require both credential and consent again.
            openAccess()
            button().assertIsNotEnabled()
            consent().performScrollTo().performClick()
            button().assertIsNotEnabled()
        }
    }
    /** Deterministic in-process fake transport; no real identity, request to the
     * network, or data from the user's family. The real staging screen renders
     * the fixture exactly as it would a server response. */
    @Test fun compactFamilyRowsAndPendingPauseInBothThemes() {
        assumeTrue(BuildConfig.FAMILY_STAGING && BuildConfig.FAMILY_COMMERCIAL_ORIGIN.isBlank())
        val identity = Class.forName("br.com.edson.wifilimit.staging.LabIdentity")
        val instance = identity.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
        val setClient = identity.getDeclaredMethod("setClient", FamilyClient::class.java).apply { isAccessible = true }
        val setRole = identity.getDeclaredMethod("setRole", FamilyRole::class.java).apply { isAccessible = true }
        val clear = identity.getDeclaredMethod("clear").apply { isAccessible = true }
        val names = listOf("Ana", "Lucas", "Beatriz", "Pedro")
        val childIds = names.map { UUID.nameUUIDFromBytes("fixture-child-$it".toByteArray()) }
        val deviceIds = names.map { UUID.nameUUIDFromBytes("fixture-device-$it".toByteArray()) }
        val policyRequest = AtomicReference<JSONObject?>(null)
        val transport = FamilyTransport { path, _, body ->
            val result = when (path) {
                "/v1/children" -> JSONObject().put("children", JSONArray().apply {
                    names.forEachIndexed { i, name ->
                        put(JSONObject().put("child_id", childIds[i].toString()).put("display_name", name))
                    }
                })
                "/v1/links" -> JSONObject().put("links", JSONArray().apply {
                    names.indices.forEach { i ->
                        val waiting = i == 0 && policyRequest.get() != null
                        put(JSONObject()
                            .put("link_id", deviceIds[i].toString()).put("child_id", childIds[i].toString())
                            .put("role", "parent").put("revision", if (waiting) "2" else "1")
                            .put("limit_minutes", 120).put("schedule_enabled", false).put("day_mask", 127)
                            .put("start_minute", 1320).put("end_minute", 420).put("manual_pause", waiting || i == 1)
                            .put("applied_revision", "1").put("used_seconds", listOf(0, 85 * 60, 20 * 60, 50 * 60)[i])
                            .put("status", if (i == 1) "blocked" else "counting")
                            .put("reported_at", Instant.now().minusSeconds(if (i == 2) 300 else 1).toString()))
                    }
                })
                "/v1/policy" -> {
                    policyRequest.set(JSONObject(requireNotNull(body)))
                    JSONObject().put("status", "pending_device_confirmation").put("revision", "2")
                }
                else -> error("Unexpected fixture request")
            }
            FamilyResponse(200, result.toString())
        }
        clear.invoke(instance)
        try {
            setClient.invoke(instance, FamilyClient(transport) { "fixture-only" })
            setRole.invoke(instance, FamilyRole.PARENT)
            val target = InstrumentationRegistry.getInstrumentation().targetContext
            val launcher = requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))
            ActivityScenario.launch<Activity>(launcher).use { scenario ->
                compose.onNodeWithText("Meu Wi-Fi").assertIsDisplayed()
                compose.onNodeWithText("Família").performScrollTo().performClick()
                compose.onNodeWithText("Família").assertIsDisplayed()
                scenario.onActivity { (it as androidx.activity.ComponentActivity).onBackPressedDispatcher.onBackPressed() }
                compose.onNodeWithText("Limite diário").performScrollTo().performClick()
                compose.onNodeWithText("Controles rápidos").performScrollTo().performClick()
                compose.waitUntil(10_000) {
                    runCatching { compose.onAllNodesWithText("4 aparelhos vinculados").fetchSemanticsNodes().size == 1 }
                        .getOrDefault(false)
                }
                fun toggle(name: String) = compose.onNodeWithContentDescription("Pausar Wi-Fi de $name")
                fun verify() {
                    compose.onNodeWithText("Pausa").performScrollTo().assertIsDisplayed()
                    compose.onAllNodesWithText("Pausa").assertCountEquals(1)
                    compose.onNodeWithText("100%", useUnmergedTree = true).assertExists()
                    compose.onNodeWithText("29%", useUnmergedTree = true).assertExists()
                    compose.onNodeWithText("Tempo indisponível", useUnmergedTree = true).assertExists()
                    compose.onNodeWithText("Wi-Fi bloqueado", useUnmergedTree = true).assertDoesNotExist()
                    val bounds = names.map { name ->
                        toggle(name).performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
                    }
                    bounds.forEach {
                        assertEquals(bounds.first().left.value, it.left.value, 1f)
                        assertEquals(bounds.first().right.value - bounds.first().left.value,
                            it.right.value - it.left.value, 1f)
                        assertTrue(it.bottom.value - it.top.value >= 48f)
                    }
                    toggle("Ana").performScrollTo().assertIsOff()
                    toggle("Lucas").performScrollTo().assertIsOn()
                    compose.onNodeWithTag("family_manage").performScrollTo().performClick()
                    compose.onNodeWithTag("family_create_profile").assertIsEnabled()
                    compose.onNodeWithTag("family_link_device").assertIsEnabled()
                }
                verify()
                compose.onNodeWithText("Ativar tema claro").performClick()
                verify()
                compose.onNodeWithText("Fechar").performClick()
                toggle("Ana").performScrollTo().performClick()
                compose.waitUntil(10_000) {
                    policyRequest.get() != null && runCatching {
                        compose.onAllNodesWithText("Aguardando confirmação", useUnmergedTree = true)
                            .fetchSemanticsNodes().isNotEmpty()
                    }.getOrDefault(false)
                }
                val request = requireNotNull(policyRequest.get())
                assertEquals(deviceIds[0].toString(), request.getString("linkId"))
                assertTrue(request.getBoolean("manualPause"))
                assertEquals("1", request.getString("expectedRevision"))
                compose.onNodeWithText("100%", useUnmergedTree = true).assertDoesNotExist()
                compose.onNodeWithText("Aguardando confirmação", useUnmergedTree = true).assertExists()
            }
        } finally {
            clear.invoke(instance)
        }
    }

}
