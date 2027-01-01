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
import java.util.regex.Pattern

/** Disposable AOSP emulator only. First establishes that both virtual Wi-Fi
 * and virtual mobile data can independently reach the host fixture.
 */
@RunWith(AndroidJUnit4::class)
class VpnMobileTransitionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun quotaExhaustionReleasesOnMobileAndReappliesOnWifi() {
        assumeTrue("Only disposable Android emulator", Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val target = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        if (Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.grantRuntimePermission(target.packageName, Manifest.permission.POST_NOTIFICATIONS)
        val probePackage = instrumentation.context.packageName
        val appUid = Process.myUid()
        fun probe(expected: Boolean) {
            val component = "$probePackage/br.com.edson.wifilimit.ui.LoopbackProbeActivity"
            device.executeShellCommand("am start -W -f 0x10008000 -n $component")
            val found = device.wait(Until.findObject(By.text(Pattern.compile("PROBE_(OK|FAILED):[0-9]+"))),12_000)
                ?: throw AssertionError("Independent network probe did not return")
            val result = found.text
            assertNotEquals("Separate UID required",appUid,result.substringAfter(':').toInt())
            assertEquals(if(expected) "PROBE_OK" else "PROBE_FAILED", result.substringBefore(':'))
            device.pressBack()
            device.waitForIdle()
        }
        fun waitForNetwork(connection: Connection) : Boolean {
            val start=android.os.SystemClock.elapsedRealtime()
            while(android.os.SystemClock.elapsedRealtime()-start<30_000) {
                val network=NetworkReader.read(target)
                if(network.connection==connection && network.validated && !network.vpn) return true
                Thread.sleep(250)
            }
            return false
        }
        fun click(text:String) = compose.onNodeWithText(text).performScrollTo().performClick()
        try {
            device.executeShellCommand("svc data enable")
            device.executeShellCommand("svc wifi disable")
            assumeTrue("Fixture does not expose validated virtual cellular data",waitForNetwork(Connection.CELLULAR))
            probe(true)
            device.executeShellCommand("svc wifi enable")
            assumeTrue("Fixture does not expose validated virtual Wi-Fi",waitForNetwork(Connection.WIFI))
            probe(true)
            compose.onNodeWithTag("tab_settings").performClick()
            click("Ferramentas de teste")
            compose.onNodeWithText("Teste 1 min").performClick()
            compose.onNodeWithTag("control_toggle").performScrollTo().performClick()
            val consentNeeded = VpnService.prepare(target) != null
            compose.onNodeWithText("Autorizar e iniciar").performClick()
            if(consentNeeded) {
                val ok=device.wait(Until.findObject(By.res("android","button1").pkg("com.android.vpndialogs")),12_000)
                    ?:throw AssertionError("Expected Android VPN consent dialog")
                ok.click()
            }
            compose.waitUntil(15_000){QuotaRuntime.state.value.running && QuotaRuntime.state.value.protectionArmed}
            // A real minute passes with no manual pause request.
            compose.waitUntil(90_000){QuotaRuntime.state.value.quota.exhausted && QuotaRuntime.state.value.blocking}
            probe(false)

            device.executeShellCommand("svc wifi disable")
            assertTrue("Virtual cellular data should return after Wi-Fi disconnects",waitForNetwork(Connection.CELLULAR))
            compose.waitUntil(15_000){!QuotaRuntime.state.value.blocking}
            assertTrue(QuotaRuntime.state.value.quota.exhausted)
            probe(true)

            device.executeShellCommand("svc wifi enable")
            assertTrue("Virtual Wi-Fi returns",waitForNetwork(Connection.WIFI))
            compose.waitUntil(15_000){QuotaRuntime.state.value.blocking}
            assertTrue("Cota não pode ser renovada pela troca de rede",QuotaRuntime.state.value.quota.exhausted)
            probe(false)

            compose.onNodeWithTag("tab_limits").performClick()
            compose.onNodeWithTag("extra_button").performScrollTo().performClick()
            // The underlying card also says Adicionar; target the dialog only.
            compose.onNode(hasText("Adicionar") and hasAnyAncestor(isDialog())).performClick()
            compose.waitUntil(15_000){!QuotaRuntime.state.value.quota.exhausted && !QuotaRuntime.state.value.blocking}
            probe(true)
            compose.onNodeWithTag("tab_home").performClick()
            compose.onNodeWithTag("control_toggle").performScrollTo().performClick()
            compose.waitUntil(15_000){!QuotaRuntime.state.value.running}
        } finally {
            target.stopService(Intent(target,WifiUsageService::class.java))
            device.executeShellCommand("svc wifi enable")
        }
    }
}
