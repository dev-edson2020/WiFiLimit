package br.com.edson.wifilimit.ui

import android.Manifest
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Process
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import br.com.edson.wifilimit.MainActivity
import br.com.edson.wifilimit.domain.Connection
import br.com.edson.wifilimit.monitor.NetworkReader
import br.com.edson.wifilimit.monitor.QuotaRuntime
import br.com.edson.wifilimit.monitor.WifiUsageService
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Exclusive to a disposable emulator, with a host loopback HTTP fixture. */
@RunWith(AndroidJUnit4::class)
class VpnLoopbackTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun realLocalVpnBlocksIndependentUidThenRestoresAccess() {
        assumeTrue("Only disposable Android emulator", Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val target = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        if (Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.grantRuntimePermission(
            target.packageName, Manifest.permission.POST_NOTIFICATIONS)
        val probePackage = instrumentation.context.packageName
        val appUid = Process.myUid()
        fun probe(expected: Boolean) {
            // Launch a separate APK & UID over an explicit test activity.
            val component = "$probePackage/br.com.edson.wifilimit.ui.LoopbackProbeActivity"
            device.executeShellCommand("am start -W -f 0x10008000 -n $component")
            val found = device.wait(Until.findObject(By.text(java.util.regex.Pattern.compile("PROBE_(OK|FAILED):[0-9]+"))), 12_000)
                ?: throw AssertionError("Independent network probe did not return")
            val result = found.text
            assertNotEquals("Probe must use separate UID", appUid, result.substringAfter(':').toInt())
            assertEquals(if (expected) "PROBE_OK" else "PROBE_FAILED", result.substringBefore(':'))
            device.pressBack()
            device.waitForIdle()
        }
        fun click(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
        val wifi = NetworkReader.read(target)
        assumeTrue("Emulator must expose validated physical Wi-Fi", wifi.quotaConnection == Connection.WIFI)
        // Never touch a real device or a real network; endpoint is host loopback.
        probe(true)
        // Real PIN-configured flow; no fake state or direct service starts.
        compose.onNodeWithTag("tab_settings").performClick()
        compose.onNodeWithText("Configurar PIN").performScrollTo().performClick()
        compose.onNode(hasText("PIN de 6 números") and hasSetTextAction()).performTextInput("492815")
        compose.onNode(hasText("Confirme o PIN") and hasSetTextAction()).performTextInput("492815")
        compose.onNodeWithText("Salvar PIN").performClick()
        compose.waitUntil(15_000) { runCatching { compose.onAllNodesWithText("Alterar PIN").fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false) }
        compose.onNodeWithTag("tab_home").performClick()
        compose.onNodeWithContentDescription("Bloquear área do responsável").assertDoesNotExist()
        try {
            compose.onNodeWithTag("control_toggle").performScrollTo().performClick()
            val consentNeeded = VpnService.prepare(target) != null
            compose.onNodeWithText("Autorizar e iniciar").performClick()
            if (consentNeeded) {
                val cancel = device.wait(Until.findObject(By.res("android","button2").pkg("com.android.vpndialogs")), 12_000)
                    ?: throw AssertionError("Expected Android VPN consent dialog on test emulator")
                // Cancel the real platform consent, then immediately retry.
                // The toggle must turn off and explain why, without asking PIN.
                cancel.click()
                compose.waitUntil(15_000) { !QuotaRuntime.state.value.pending }
                compose.onNodeWithTag("control_toggle").assertIsOff().assertIsEnabled()
                compose.onNodeWithText("O controle não foi iniciado.", substring = true).assertIsDisplayed()
                compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
                compose.onNodeWithTag("control_toggle").performClick()
                val retry = device.wait(Until.findObject(By.res("android","button1").pkg("com.android.vpndialogs")), 12_000)
                    ?: throw AssertionError("VPN consent must be re-requestable")
                retry.click()
            }
            compose.waitUntil(15_000) { QuotaRuntime.state.value.running && QuotaRuntime.state.value.protectionArmed }
            compose.onNodeWithTag("pause_toggle").performScrollTo().performClick()
            compose.waitUntil(15_000) { QuotaRuntime.state.value.blocking }
            probe(false)
            compose.onNodeWithTag("pause_toggle").assertIsOn().performScrollTo().performClick()
            compose.waitUntil(15_000) { !QuotaRuntime.state.value.manualPaused }
            compose.waitUntil(15_000) { !QuotaRuntime.state.value.blocking }
            probe(true)
            compose.onNodeWithTag("pause_toggle").performScrollTo().performClick()
            compose.waitUntil(15_000) { QuotaRuntime.state.value.blocking }
            probe(false)
            compose.onNodeWithTag("control_toggle").performScrollTo().performClick()
            compose.waitUntil(15_000) { !QuotaRuntime.state.value.blocking && !QuotaRuntime.state.value.running }
            probe(true)
            // Re-enable after explicit stop: disclosure already accepted, VPN
            // permission still valid, session retained and control actually runs.
            compose.onNodeWithTag("control_toggle").assertIsOff().performClick()
            compose.waitUntil(15_000) { QuotaRuntime.state.value.running && QuotaRuntime.state.value.protectionArmed }
            compose.onNodeWithText("Entre com seu PIN").assertDoesNotExist()
            compose.onNodeWithTag("control_toggle").assertIsOn().performClick()
            compose.waitUntil(15_000) { !QuotaRuntime.state.value.running }
        } finally {
            // Emergency test cleanup, only the isolated emulator service.
            target.stopService(Intent(target, WifiUsageService::class.java))
        }
    }
}
