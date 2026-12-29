package br.com.edson.wifilimit.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Process
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import br.com.edson.wifilimit.BuildConfig
import br.com.edson.wifilimit.domain.Connection
import br.com.edson.wifilimit.domain.WeeklySchedule
import br.com.edson.wifilimit.family.*
import br.com.edson.wifilimit.monitor.NetworkReader
import br.com.edson.wifilimit.monitor.QuotaRuntime
import br.com.edson.wifilimit.monitor.WifiUsageService
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetSocketAddress
import java.net.Socket
import java.util.regex.Pattern

/** Only this test APK speaks raw HTTP to the isolated host loopback.
 * Production staging always uses HttpsFamilyTransport and rejects cleartext. */
@RunWith(AndroidJUnit4::class)
class RemoteLabTest {
    private fun fixtureTransport() = FamilyTransport { path, token, body ->
        require(path.startsWith("/v1/"))
        Socket().use { socket ->
            socket.connect(InetSocketAddress("10.0.2.2",8766),3500)
            socket.soTimeout = 3500
            val payload = body?.toByteArray(Charsets.UTF_8) ?: ByteArray(0)
            val headers = (if(body == null) "GET" else "POST") + " $path HTTP/1.1\r\n" +
                "Host: 10.0.2.2:8766\r\nAuthorization: Bearer $token\r\n" +
                "Connection: close\r\nContent-Type: application/json\r\nContent-Length: ${payload.size}\r\n\r\n"
            socket.getOutputStream().apply { write(headers.toByteArray(Charsets.US_ASCII)); write(payload); flush() }
            val result = socket.getInputStream().readBytes().toString(Charsets.UTF_8)
            val status = result.substringBefore("\r\n").split(" ")[1].toInt()
            FamilyResponse(status,result.substringAfter("\r\n\r\n"))
        }
    }
    private fun await(description: String, timeout: Long = 45_000, condition: () -> Boolean) {
        val start = SystemClock.elapsedRealtime()
        while (SystemClock.elapsedRealtime() - start < timeout) {
            if (runCatching(condition).getOrDefault(false)) return
            Thread.sleep(300)
        }
        fail(description)
    }

    @Test fun entryOffersBothModesWithoutPretendingRouterControlIsReady() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        val instrument = InstrumentationRegistry.getInstrumentation()
        val target = instrument.targetContext
        val ui = UiDevice.getInstance(instrument)
        val launcher = requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))
        ActivityScenario.launch<Activity>(launcher).use {
            fun visible(text: String) = ui.wait(Until.findObject(By.text(text)), 10_000)
                ?: error("Missing mode UI: $text")
            visible("Como deseja usar?")
            visible("Preparar roteador").click()
            visible("Integração em preparação")
            visible("Atualizar rede")
            assertFalse(ui.hasObject(By.text("Pausar Wi-Fi")))
            ui.pressBack()
            visible("Controle familiar").click()
            visible("Acesso de teste")
            visible("Credencial temporária")
            ui.pressBack()
            visible("Como deseja usar?")
            val theme = ui.wait(Until.findObject(By.desc("Ativar tema claro")), 10_000)
                ?: error("Theme toggle absent")
            theme.click()
            assertNotNull(ui.wait(Until.findObject(By.desc("Ativar tema escuro")), 10_000))
            visible("Controle familiar")
        }
    }

    @Test fun actualServiceReceivesReportsAndReleasesRemotely() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        assertTrue("Disposable emulator required", Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
        val instrument = InstrumentationRegistry.getInstrumentation()
        val target = instrument.targetContext
        val ui = UiDevice.getInstance(instrument)
        val parent = FamilyClient(fixtureTransport()) { "fixture-parent-not-a-credential" }
        val child = FamilyClient(fixtureTransport()) { "fixture-device-not-a-credential" }
        val other = FamilyClient(fixtureTransport()) { "fixture-other-parent-not-a-credential" }
        assertEquals(FamilyRole.PARENT,parent.register(true))
        assertEquals(FamilyRole.DEVICE,child.register(true))
        assertEquals(FamilyRole.PARENT,other.register(true))
        val profiles = (1..3).map { parent.createChild("Perfil fictício $it") }
        val invite = parent.issueInvite()
        child.claimInvite(invite.id,invite.secretForTransfer(),true)
        val link = parent.approveInvite(invite.id)
        parent.assignChild(profiles[1].id,link)
        assertEquals(profiles[1].id,parent.links().single().childId)
        assertTrue(other.links().isEmpty())
        assertEquals(1L,parent.publishPolicy(link,0,120,WeeklySchedule(),true))
        assertNull(parent.links().single().report)
        if(Build.VERSION.SDK_INT >= 33) instrument.uiAutomation.grantRuntimePermission(target.packageName,Manifest.permission.POST_NOTIFICATIONS)
        val launcher = requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))
        ActivityScenario.launch<Activity>(launcher).use { scenario ->
            fun probe(expected: Boolean) {
                val component = "${instrument.context.packageName}/br.com.edson.wifilimit.ui.LoopbackProbeActivity"
                ui.executeShellCommand("am start -W -f 0x10008000 -n $component")
                val result = ui.wait(Until.findObject(By.text(Pattern.compile("PROBE_(OK|FAILED):[0-9]+"))),12_000)
                    ?: error("No separate UID result")
                assertNotEquals(Process.myUid(),result.text.substringAfter(':').toInt())
                assertEquals(if (expected) "PROBE_OK" else "PROBE_FAILED",result.text.substringBefore(':'))
                ui.pressBack()
                ui.waitForIdle()
            }
            try {
                await("Expected physical Wi-Fi",30_000) { NetworkReader.read(target).quotaConnection == Connection.WIFI }
                probe(true)
                val request = VpnService.prepare(target)
                if (request != null) {
                    scenario.onActivity { it.startActivityForResult(request,891) }
                    val ok = ui.wait(Until.findObject(By.res("android","button1").pkg("com.android.vpndialogs")),12_000)
                        ?: error("OS consent absent")
                    ok.click()
                    await("VPN consent not granted",10_000) { VpnService.prepare(target) == null }
                }
                // Exercise the actual service after explicit OS consent; identities
                // and transport are the loopback test fixture, not real accounts.
                scenario.onActivity {
                    RemoteMonitorSession.begin(child,DeviceCheckpointStore(target),link)
                    assertTrue(QuotaRuntime.pendingStart())
                    ContextCompat.startForegroundService(it,Intent(it,WifiUsageService::class.java)
                        .setAction(WifiUsageService.ACTION_START).putExtra(WifiUsageService.EXTRA_PROTECTION,true))
                }
                await("Remote pause not physically applied") { QuotaRuntime.state.value.blocking }
                probe(false)
                // This report traverses actual loopback socket from the excluded
                // target UID while independent UID traffic remains blocked.
                await("No report while VPN blocked") {
                    parent.links().single().report?.let { it.revision == 1L && it.status == DeviceStatus.BLOCKED } == true
                }
                assertEquals(2L,parent.publishPolicy(link,1,120,WeeklySchedule(),false))
                await("Remote unpause did not release") { !QuotaRuntime.state.value.blocking && !QuotaRuntime.state.value.manualPaused }
                probe(true)
                await("No unpause confirmation") { parent.links().single().report?.let { it.revision == 2L && it.status != DeviceStatus.BLOCKED } == true }
                assertEquals(3L,parent.publishPolicy(link,2,120,WeeklySchedule(),true))
                await("Second remote pause not applied") { QuotaRuntime.state.value.blocking }
                probe(false)
                parent.revokeLink(link)
                await("Remote revocation did not stop the monitor") { !QuotaRuntime.state.value.running && !QuotaRuntime.state.value.blocking }
                probe(true)
                assertTrue(parent.links().isEmpty())
                assertNull(DeviceCheckpointStore(target).read())
            } finally {
                target.stopService(Intent(target,WifiUsageService::class.java))
                RemoteMonitorSession.end()
            }
        }
    }
}
