package br.com.edson.wifilimit.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.content.ComponentName
import android.security.NetworkSecurityPolicy
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject
import androidx.core.content.ContextCompat
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import org.junit.Rule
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
    @get:Rule val compose = createEmptyComposeRule()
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
            visible("Detectar roteador").click()
            visible("Roteador da rede atual")
            visible("Atualizar rede")
            assertFalse(ui.hasObject(By.text("Pausar Wi-Fi")))
            val adapter = visible("Controlar roteador ZTE")
            // Compose text semantics may report the child as enabled even while
            // its parent button is disabled. Verify no navigation/action occurs.
            assertNotEquals("192.168.1.1", NetworkReader.read(target).routerAddress)
            adapter.click()
            ui.waitForIdle()
            visible("Roteador da rede atual")
            assertFalse(ui.hasObject(By.text("Entrar e salvar login")))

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

    @Test fun routerFixtureExercisesRealWebViewAndScopedCleartext() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        val instrument = InstrumentationRegistry.getInstrumentation()
        val target = instrument.targetContext
        val policy = NetworkSecurityPolicy.getInstance()
        assertTrue(policy.isCleartextTrafficPermitted("192.168.1.1"))
        assertFalse(policy.isCleartextTrafficPermitted("192.168.0.1"))
        assertFalse(policy.isCleartextTrafficPermitted("example.invalid"))
        val router = target.packageManager.getActivityInfo(ComponentName(target.packageName,
            "br.com.edson.wifilimit.router.RouterActivity"), 0)
        assertFalse(router.exported)
        assertTrue(router.processName.endsWith(":router"))
        val source = target.assets.open("router/zte_f670l.js").bufferedReader().use { it.readText() }
        val html = instrument.context.assets.open("zte-fixture.html").bufferedReader().use { it.readText() }
        val launcher = requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))
        ActivityScenario.launch<Activity>(launcher).use { scenario ->
            val ready = CountDownLatch(1)
            lateinit var web: WebView
            scenario.onActivity { activity ->
                web = WebView(activity)
                web.settings.javaScriptEnabled = true
                web.settings.allowFileAccess = false
                web.settings.allowContentAccess = false
                web.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                        // Only test instrumentation serves the exact origin. All
                        // requests are intercepted, no connection to a real router.
                        return if (request.isForMainFrame && request.url.toString() == "http://192.168.1.1/")
                            WebResourceResponse("text/html", "UTF-8", 200, "OK", emptyMap(),
                                ByteArrayInputStream(html.toByteArray(Charsets.UTF_8)))
                        else WebResourceResponse("text/plain","UTF-8",403,"Blocked", emptyMap(),ByteArrayInputStream(byteArrayOf()))
                    }
                    override fun onPageFinished(view: WebView, url: String) {
                        if (url == "http://192.168.1.1/") ready.countDown()
                    }
                }
                activity.addContentView(web, ViewGroup.LayoutParams(-1,-1))
                // Navigate to the synthetic page; the test WebViewClient intercepts
                // the exact origin before network I/O. Production remains unchanged.
                web.loadUrl("http://192.168.1.1/")
            }
            assertTrue("Fixture page must load",ready.await(15,TimeUnit.SECONDS))
            fun eval(script: String): String {
                val result = AtomicReference<String>()
                val done = CountDownLatch(1)
                scenario.onActivity { web.evaluateJavascript(script) { value -> result.set(value);done.countDown() } }
                assertTrue("WebView callback required",done.await(10,TimeUnit.SECONDS))
                return requireNotNull(result.get())
            }
            fun read(args: String = "0") = JSONObject(eval("$source($args)"))
            try {
                assertEquals("http://192.168.1.1",org.json.JSONTokener(eval("location.origin")).nextValue())
                await("Synthetic login form must render",10_000) { read().getString("tipo") == "login" }
                assertEquals("login",read().getString("tipo"))
                val capture = read("0,null,null,0,{mode:'capture'}")
                assertEquals("login_capturado",capture.getString("tipo"))
                assertEquals("senha-ficticia",capture.getString("senha"))
                assertEquals("login_enviado",read("0,null,null,0,{mode:'submit',usuario:'adulto-ficticio',senha:'senha-ficticia',auto:false}").getString("tipo"))
                val before = read().getJSONArray("regras")
                assertEquals(2,before.length())
                val ref = before.getJSONObject(0).getString("ref")
                assertTrue(ref.isNotEmpty())
                fun action(phase: String, expected: String) = read("0,"+JSONObject()
                    .put("ref",ref).put("esperado",expected).put("fase",phase).toString())
                assertEquals("aberto",action("abrir","desligado").getString("tipo"))
                assertEquals("pronto",action("pronto","desligado").getString("tipo"))
                assertEquals("enviado",action("aplicar","desligado").getString("tipo"))
                assertEquals("mudou",action("aplicar","desligado").getString("tipo"))
                assertEquals("1",eval("applies"))
                eval("panel(8); true")
                val after=read().getJSONArray("regras")
                assertEquals(ref,after.getJSONObject(0).getString("ref"))
                assertEquals("ligado",after.getJSONObject(0).getString("estado"))
                assertEquals("desligado",after.getJSONObject(1).getString("estado"))
                assertEquals("enviado",action("aplicar","ligado").getString("tipo"))
                eval("panel(9); true")
                assertEquals("desligado",read().getJSONArray("regras").getJSONObject(0).getString("estado"))
                assertEquals("2",eval("applies"))
            } finally {
                scenario.onActivity {
                    (web.parent as? ViewGroup)?.removeView(web)
                    web.destroy()
                }
            }
        }
    }

    @Test fun routerVaultIsEncryptedAndScopedToRecognizedNetwork() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        assertTrue("Disposable emulator required", Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        // The staging-only class is not added to the local APK solely for a test.
        val type = Class.forName("br.com.edson.wifilimit.router.LoginVault")
        val ctor = type.getDeclaredConstructor(android.content.Context::class.java).apply { isAccessible = true }
        val vault = ctor.newInstance(target)
        val save = type.getDeclaredMethod("save",String::class.java,JSONObject::class.java).apply { isAccessible = true }
        val load = type.getDeclaredMethod("load",String::class.java).apply { isAccessible = true }
        val clear = type.getDeclaredMethod("clear").apply { isAccessible = true }
        val identity = type.getDeclaredMethod("networkId",String::class.java,String::class.java).apply { isAccessible = true }
        val first = identity.invoke(null,"Rede-fictícia","02:11:22:33:44:55") as String
        val other = identity.invoke(null,"Outra rede","02:11:22:33:44:56") as String
        val value = JSONObject().put("usuario","adulto-ficticio").put("senha","segredo-apenas-fixture")
        val prefs = target.getSharedPreferences("wifi_limit_router_login_v1",android.content.Context.MODE_PRIVATE)
        try {
            assertNotEquals(first,other)
            assertNull(identity.invoke(null,"Rede-fictícia","02:00:00:00:00:00"))
            assertEquals(true,save.invoke(vault,first,value))
            assertNotNull(load.invoke(vault,first))
            assertEquals(value.getString("senha"),(load.invoke(vault,first) as JSONObject).getString("senha"))
            assertNull(load.invoke(vault,other))
            val stored = requireNotNull(prefs.getString(first,null))
            assertFalse(stored.contains("segredo-apenas-fixture"))
            assertFalse(prefs.all.toString().contains("Rede-fictícia"))
            assertTrue(prefs.edit().putString(other,stored).commit())
            assertNull("Ciphertext copied to another network fails associated-data authentication",load.invoke(vault,other))
        } finally { clear.invoke(vault) }
        assertNull(load.invoke(vault,first))
    }

    @Test fun routerActivityOpensWithoutContactingUnsupportedGateway() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        val instrument = InstrumentationRegistry.getInstrumentation()
        val target = instrument.targetContext
        val ui = UiDevice.getInstance(instrument)
        // The default emulator gateway is not 192.168.1.1. This proves the
        // non-exported local activity starts safely rather than probing it.
        assertNotEquals("192.168.1.1",NetworkReader.read(target).routerAddress)
        val component = ComponentName(target.packageName,"br.com.edson.wifilimit.router.RouterActivity")
        val launcher = requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))
        ActivityScenario.launch<Activity>(launcher).use { scenario ->
            scenario.onActivity { it.startActivity(Intent().setComponent(component)) }
            try {
                assertNotNull(ui.wait(Until.findObject(By.text("Conecte-se ao Wi-Fi de casa")),15_000))
                assertFalse(ui.hasObject(By.text("Gerenciar regras")))
            } finally {
                val back = ui.wait(Until.findObject(By.text("Voltar")),8_000)
                if (back != null) back.click() else ui.pressBack()
            }
        }
    }

    @Test fun routerCardsKeepCompactAlignedTogglesInBothThemes() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        val instrument = InstrumentationRegistry.getInstrumentation()
        val target = instrument.targetContext
        val ui = UiDevice.getInstance(instrument)
        val type = Class.forName("br.com.edson.wifilimit.router.RouterCardsView")
        val ctor = type.getConstructor(android.content.Context::class.java, Boolean::class.javaPrimitiveType)
        val setRows = type.getMethod("setRows", org.json.JSONArray::class.java)
        val interactivity = type.getMethod("setInteractivity", Boolean::class.javaPrimitiveType,
            String::class.java, Boolean::class.javaPrimitiveType)
        val rows = org.json.JSONArray()
        for (i in 1..4) rows.put(JSONObject().put("nome","Aparelho $i").put("tipo","internet")
            .put("estado",if(i==4) "ligado" else "desligado").put("ref","fixture-$i"))
        val launcher = requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))
        for (dark in listOf(true, false)) ActivityScenario.launch<Activity>(launcher).use { scenario ->
            lateinit var cards: android.view.View
            scenario.onActivity { activity ->
                cards = ctor.newInstance(activity,dark) as android.view.View
                val container = android.widget.ScrollView(activity).apply {
                    setPadding(16,16,16,16)
                    addView(cards)
                }
                activity.setContentView(container)
                setRows.invoke(cards,rows)
                interactivity.invoke(cards,true,null,false)
            }
            fun toggle(i: Int) = ui.wait(Until.findObject(By.desc("Regra de bloqueio de Aparelho $i")), 10_000)
                ?: error("Toggle ausente para aparelho $i")
            assertNotNull(ui.wait(Until.findObject(By.text("Regra inativa")),10_000))
            assertNotNull(ui.wait(Until.findObject(By.text("Regra ativa")),10_000))
            assertFalse(ui.hasObject(By.text("Bloqueio")))
            val switches = (1..4).map { toggle(it) }
            for (sw in switches) {
                assertTrue(sw.isEnabled)
                assertEquals(switches.first().visibleBounds.width(),sw.visibleBounds.width())
                assertEquals(switches.first().visibleBounds.height(),sw.visibleBounds.height())
                assertEquals(switches.first().visibleBounds.centerX(),sw.visibleBounds.centerX())
            }
            fun semanticToggle(i: Int) = compose.onNodeWithContentDescription("Regra de bloqueio de Aparelho $i")
            semanticToggle(1).assertIsOff().assertIsEnabled()
            semanticToggle(4).assertIsOn().assertIsEnabled()
            scenario.onActivity { interactivity.invoke(cards,true,"fixture-1",true) }
            assertNotNull(ui.wait(Until.findObject(By.text("Confirmando alteração…")),10_000))
            semanticToggle(1).assertIsOn().assertIsNotEnabled()
            semanticToggle(4).assertIsNotEnabled()
            scenario.onActivity { interactivity.invoke(cards,true,null,false) }
            semanticToggle(1).assertIsOff().assertIsEnabled()
            scenario.onActivity { interactivity.invoke(cards,false,null,false) }
            assertNotNull(ui.wait(Until.findObject(By.text("Último estado consultado")),10_000))
            semanticToggle(1).assertIsNotEnabled()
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
