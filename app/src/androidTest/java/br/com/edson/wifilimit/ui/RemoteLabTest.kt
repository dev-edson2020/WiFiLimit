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
    private fun fixtureTransport(dropRenewalResponse:Boolean=false,dropDeletionResponse:Boolean=false) = FamilyTransport { path, token, body ->
        require(path.startsWith("/v1/"))
        Socket().use { socket ->
            socket.connect(InetSocketAddress("10.0.2.2",8766),3500)
            socket.soTimeout = 3500
            val payload = body?.toByteArray(Charsets.UTF_8) ?: ByteArray(0)
            val headers = (if(body == null) "GET" else "POST") + " $path HTTP/1.1\r\n" +
                "Host: 10.0.2.2:8766\r\nAuthorization: Bearer $token\r\n" +
                (if(dropRenewalResponse && path=="/v1/auth/renew-safe") "X-QA-Drop-Renewal-Response: 1\r\n" else "") +
                (if(dropDeletionResponse && path=="/v1/auth/account-delete") "X-QA-Drop-Deletion-Response: 1\r\n" else "") +
                "Connection: close\r\nContent-Type: application/json\r\nContent-Length: ${payload.size}\r\n\r\n"
            socket.getOutputStream().apply { write(headers.toByteArray(Charsets.US_ASCII)); write(payload); flush() }
            val result = socket.getInputStream().readBytes().toString(Charsets.UTF_8)
            if(result.isEmpty())throw java.io.IOException("Fixture socket closed before response")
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
            visible("WiFi Limit")
            visible("Meu Wi-Fi")
            visible("Meu Wi-Fi").click()
            visible("Meu Wi-Fi")
            visible("Roteador da sua rede")
            visible("Atualizar rede")
            assertFalse(ui.hasObject(By.text("Pausar Wi-Fi")))
            val adapter = visible("Acessar roteador")
            // Compose text semantics may report the child as enabled even while
            // its parent button is disabled. Verify no navigation/action occurs.
            assertNotEquals("192.168.1.1", NetworkReader.read(target).routerAddress)
            adapter.click()
            ui.waitForIdle()
            visible("Roteador da sua rede")
            assertFalse(ui.hasObject(By.text("Entrar e lembrar senha")))

            ui.pressBack()
            visible("Família").click()
            visible("Acesso de teste")
            visible("Credencial temporária")
            ui.pressBack()
            visible("WiFi Limit")
            val theme = ui.wait(Until.findObject(By.desc("Ativar tema claro")), 10_000)
                ?: error("Theme toggle absent")
            theme.click()
            assertNotNull(ui.wait(Until.findObject(By.desc("Ativar tema escuro")), 10_000))
            visible("Família")
            ui.findObject(By.desc("Ativar tema escuro")).click()
            assertNotNull(ui.wait(Until.findObject(By.desc("Ativar tema claro")), 10_000))
        }
    }

    @Test fun oneUseInviteQrContainsOnlyThePairingSecret() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        val id=java.util.UUID.fromString("12345678-1234-4123-a123-123456789abc")
        val secret="Q".repeat(32)
        val ticket=PairingTicket(id,secret,300)
        val type=Class.forName("br.com.edson.wifilimit.staging.FamilyInviteQr")
        val instance=type.getDeclaredField("INSTANCE").apply { isAccessible=true }.get(null)
        val bitmap=type.getDeclaredMethod("render",PairingTicket::class.java).apply {isAccessible=true}
            .invoke(instance,ticket) as android.graphics.Bitmap
        val pixels=IntArray(bitmap.width*bitmap.height)
        bitmap.getPixels(pixels,0,bitmap.width,0,0,bitmap.width,bitmap.height)
        val sourceType=Class.forName("com.google.zxing.LuminanceSource")
        val source=Class.forName("com.google.zxing.RGBLuminanceSource")
            .getConstructor(Int::class.javaPrimitiveType!!,Int::class.javaPrimitiveType!!,IntArray::class.java)
            .newInstance(bitmap.width,bitmap.height,pixels)
        val binarizerType=Class.forName("com.google.zxing.Binarizer")
        val binarizer=Class.forName("com.google.zxing.common.HybridBinarizer").getConstructor(sourceType).newInstance(source)
        val bitmapType=Class.forName("com.google.zxing.BinaryBitmap")
        val qr=bitmapType.getConstructor(binarizerType).newInstance(binarizer)
        val reader=Class.forName("com.google.zxing.qrcode.QRCodeReader").getConstructor().newInstance()
        val decoded=reader.javaClass.getMethod("decode",bitmapType).invoke(reader,qr)
        val text=decoded.javaClass.getMethod("getText").invoke(decoded) as String
        assertEquals("$id:$secret",text)
        assertNotNull(PairingInput.parse(text))
        bitmap.recycle()
    }

    @Test fun routerFixtureExercisesRealWebViewAndScopedCleartext() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        val instrument = InstrumentationRegistry.getInstrumentation()
        val target = instrument.targetContext
        val policy = NetworkSecurityPolicy.getInstance()
        assertTrue(policy.isCleartextTrafficPermitted("192.168.1.1"))
        // Exact documented candidates, with selection restricted in RouterScope.
        assertTrue(policy.isCleartextTrafficPermitted("192.168.0.1"))
        assertFalse(policy.isCleartextTrafficPermitted("192.168.0.2"))
        assertFalse(policy.isCleartextTrafficPermitted("192.168.1.2"))
        assertTrue(policy.isCleartextTrafficPermitted("10.0.0.1"))
        assertTrue(policy.isCleartextTrafficPermitted("192.168.3.1"))
        assertTrue(policy.isCleartextTrafficPermitted("192.168.15.1"))
        assertFalse(policy.isCleartextTrafficPermitted("10.0.0.2"))
        assertFalse(policy.isCleartextTrafficPermitted("192.168.68.1")) // Deco uses HTTPS
        assertFalse(policy.isCleartextTrafficPermitted("192.168.3.2"))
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
                assertTrue(read("0,null,null,1").getBoolean("tema"))
                assertTrue(eval("getComputedStyle(document.body).backgroundColor").contains("rgb(3, 4, 6)"))
                assertTrue(eval("getComputedStyle(document.getElementById('loginHeader')).display").contains("none"))
                assertTrue(eval("getComputedStyle(document.getElementById('loginShell')).backgroundColor").contains("rgba(0, 0, 0, 0)"))
                assertFalse("Aviso do roteador precisa continuar visível",
                    eval("getComputedStyle(document.getElementById('loginNotice')).display").contains("none"))
                assertTrue(read("0,null,null,2").getBoolean("tema"))
                assertTrue(eval("getComputedStyle(document.body).backgroundColor").contains("rgb(248, 251, 255)"))
                assertFalse(read("0,null,null,-1").getBoolean("tema"))
                assertFalse(eval("getComputedStyle(document.getElementById('loginHeader')).display").contains("none"))
                val capture = read("0,null,null,0,{mode:'capture'}")
                assertEquals("login_capturado",capture.getString("tipo"))
                assertEquals("senha-ficticia",capture.getString("senha"))
                assertEquals("login_nativo",read("0,null,null,0,{mode:'probe'}").getString("tipo"))
                assertEquals("login_enviado",read("0,null,null,0,{mode:'native',usuario:'adulto-nativo',senha:'senha-de-fixture'}").getString("tipo"))
                assertTrue(read().getBoolean("identidadeConfirmada"))
                eval("document.getElementById('page_footer').textContent='F670L V9.0.11P3N10-beta'; true")
                assertEquals("incompativel",read().getString("tipo"))
                assertEquals("0",eval("applies"))
                eval("document.getElementById('page_footer').textContent='F670L V9.0.11P3N10'; true")
                assertTrue(read().getBoolean("identidadeConfirmada"))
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
        val hasSaved = type.getDeclaredMethod("hasSavedLogin").apply { isAccessible = true }
        val auto = type.getDeclaredMethod("loadForAutomaticLogin",String::class.java).apply { isAccessible = true }
        val suspendAuto = type.getDeclaredMethod("suspendAutomaticLogin",String::class.java).apply { isAccessible = true }
        val resumeAuto = type.getDeclaredMethod("resumeAutomaticLogin",String::class.java).apply { isAccessible = true }
        val identity = type.getDeclaredMethod("networkId",String::class.java,String::class.java).apply { isAccessible = true }
        val first = identity.invoke(null,"Rede-fictícia","02:11:22:33:44:55") as String
        val other = identity.invoke(null,"Outra rede","02:11:22:33:44:56") as String
        val value = JSONObject().put("usuario","adulto-ficticio").put("senha","segredo-apenas-fixture")
        val prefs = target.getSharedPreferences("wifi_limit_router_login_v1",android.content.Context.MODE_PRIVATE)
        try {
            assertEquals(false,hasSaved.invoke(vault))
            assertNotEquals(first,other)
            assertNull(identity.invoke(null,"Rede-fictícia","02:00:00:00:00:00"))
            assertEquals(true,save.invoke(vault,first,value))
            assertEquals(true,hasSaved.invoke(vault))
            assertNotNull(load.invoke(vault,first))
            assertNotNull(auto.invoke(vault,first))
            suspendAuto.invoke(vault,first)
            assertNull("Sair impede nova entrada automática",auto.invoke(vault,first))
            assertNotNull("A credencial criptografada não é apagada ao sair",load.invoke(vault,first))
            val reopenedVault=ctor.newInstance(target)
            assertNull("Bloqueio automático sobrevive à recriação",auto.invoke(reopenedVault,first))
            resumeAuto.invoke(reopenedVault,first)
            assertNotNull(auto.invoke(reopenedVault,first))
            assertEquals(value.getString("senha"),(load.invoke(vault,first) as JSONObject).getString("senha"))
            assertNull(load.invoke(vault,other))
            val stored = requireNotNull(prefs.getString(first,null))
            assertFalse(stored.contains("segredo-apenas-fixture"))
            assertFalse(prefs.all.toString().contains("Rede-fictícia"))
            assertTrue(prefs.edit().putString(other,stored).commit())
            assertNull("Ciphertext copied to another network fails associated-data authentication",load.invoke(vault,other))
        } finally { clear.invoke(vault) }
        assertNull(load.invoke(vault,first))
        assertEquals(false,hasSaved.invoke(vault))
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
                assertFalse(ui.hasObject(By.text("Gerenciar bloqueios")))
                assertFalse(ui.hasObject(By.text("Opções de login")))
                assertFalse(ui.hasObject(By.text("Formulário original")))
                assertFalse(ui.hasObject(By.text("Voltar")))
            } finally {
                ui.pressBack()
            }
        }
    }

    @Test fun encryptedRenewalJournalSurvivesReopenAndRejectsStaleOrCorruptState() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        assertTrue("Disposable emulator required",Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val origin=java.net.URI("https://fixture-${java.util.UUID.randomUUID()}.invalid")
        val other=java.net.URI("https://other-${java.util.UUID.randomUUID()}.invalid")
        fun namespace(uri:java.net.URI)=java.security.MessageDigest.getInstance("SHA-256")
            .digest(uri.toASCIIString().toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it.toInt() and 255)}
        fun prefs(uri:java.net.URI)=context.getSharedPreferences("family_renewal_journal_v1_"+namespace(uri),android.content.Context.MODE_PRIVATE)
        fun removeFixture(uri:java.net.URI) {
            prefs(uri).edit().remove("sealed").commit()
            java.security.KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
                .deleteEntry("wifilimit.family.renewal.v1."+namespace(uri))
        }
        val now=java.time.Instant.now()
        val legacy=CommercialFamilySession(FamilyRole.PARENT,"A".repeat(43),now.plusSeconds(86400))
        val candidate=java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32){11})
        // Exercise unchanged v1 vault on the disposable emulator with a fake token.
        val type=Class.forName("br.com.edson.wifilimit.staging.CommercialSessionVault")
        val vault=type.getDeclaredConstructor(android.content.Context::class.java,java.net.URI::class.java)
            .newInstance(context,origin)
        val readLegacy=type.getDeclaredMethod("read")
        val saveLegacy=type.getDeclaredMethod("save",CommercialFamilySession::class.java)
        val clearLegacy=type.getDeclaredMethod("clear")
        assertNull(readLegacy.invoke(vault))
        try{
            assertEquals(true,saveLegacy.invoke(vault,legacy))
            val decrypted=readLegacy.invoke(vault) as CommercialFamilySession
            val journal=EncryptedRenewalJournal(context,origin)
            assertTrue(journal.seedLegacy(decrypted))
            assertFalse(journal.seedLegacy(decrypted))
            val first=requireNotNull(journal.read())
            assertEquals(legacy.tokenForServer(),first.session.tokenForServer())
            var loseResponse=true
            val api=object:SafeRenewalTransport{
                override fun renew(old:String,candidateToken:String):RenewalProof{
                    assertEquals(legacy.tokenForServer(),old);assertEquals(candidate,candidateToken)
                    assertEquals(candidate,EncryptedRenewalJournal(context,origin).read()?.pending?.tokenForServer())
                    if(loseResponse)throw FamilyApiException(0,"fixture lost response")
                    return RenewalProof(FamilyRole.PARENT,now.plusSeconds(30L*86400))
                }
                override fun status(candidate:String)=error("Unexpected status request")
            }
            assertEquals(RenewalOutcome.RETRY_LATER,SessionRenewalCoordinator(journal,api,{now},{candidate}).renewIfDue())
            val pending=requireNotNull(EncryptedRenewalJournal(context,origin).read())
            assertEquals(candidate,pending.pending!!.tokenForServer())
            val ciphertext=requireNotNull(prefs(origin).getString("sealed",null))
            assertFalse(ciphertext.contains(legacy.tokenForServer()))
            assertFalse(ciphertext.contains(candidate))
            assertFalse(journal.replace(first.version,pending.copy(version=java.util.UUID.randomUUID())))
            loseResponse=false
            val reopened=EncryptedRenewalJournal(context,origin)
            assertEquals(RenewalOutcome.RENEWED,SessionRenewalCoordinator(reopened,api,{now},{candidate}).renewIfDue())
            val current=requireNotNull(reopened.read())
            assertEquals(candidate,current.session.tokenForServer());assertNull(current.pending)
            assertEquals(legacy.tokenForServer(),(readLegacy.invoke(vault) as CommercialFamilySession).tokenForServer())
            assertFalse(reopened.clear(pending.version))
            val signedOut=current.copy(version=java.util.UUID.randomUUID(),logoutPending=true)
            assertTrue(reopened.replace(current.version,signedOut))
            val afterRestart=EncryptedRenewalJournal(context,origin)
            assertTrue(requireNotNull(afterRestart.read()).logoutPending)
            assertEquals(RenewalOutcome.REAUTH_REQUIRED,SessionRenewalCoordinator(afterRestart,api,{now},{candidate}).renewIfDue())
            assertFalse(afterRestart.replace(signedOut.version,current.copy(version=java.util.UUID.randomUUID())))
            assertFalse(afterRestart.clear(current.version))
            assertTrue(afterRestart.clear(signedOut.version))
            assertNull(reopened.read())
            assertTrue(reopened.seedLegacy(decrypted)) // explicitly new local record
            assertFalse(reopened.clear(current.version))
            val sealed=requireNotNull(prefs(origin).getString("sealed",null))
            assertTrue(prefs(other).edit().putString("sealed",sealed).commit())
            val otherJournal=EncryptedRenewalJournal(context,other)
            assertTrue(runCatching{otherJournal.read()}.isFailure)
            // Corruption cannot become an implicit empty journal or seed replacement.
            val parts=sealed.split('.',limit=2)
            val bytes=android.util.Base64.decode(parts[1],android.util.Base64.NO_WRAP)
            bytes[0]=(bytes[0].toInt() xor 1).toByte()
            assertTrue(prefs(origin).edit().putString("sealed",parts[0]+"."+android.util.Base64.encodeToString(bytes,android.util.Base64.NO_WRAP)).commit())
            assertTrue(runCatching{reopened.read()}.isFailure)
            assertFalse(reopened.seedLegacy(decrypted))
        }finally{
            removeFixture(origin);removeFixture(other)
            clearLegacy.invoke(vault)
        }
    }

    @Test fun encryptedLifecycleMigratesLegacyAndRemembersPendingLogout() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        assertTrue("Disposable emulator required",Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val origin=java.net.URI("https://lifecycle-${java.util.UUID.randomUUID()}.invalid")
        val type=Class.forName("br.com.edson.wifilimit.staging.CommercialSessionVault")
        val vault=type.getDeclaredConstructor(android.content.Context::class.java,java.net.URI::class.java)
            .newInstance(context,origin) as LegacyCommercialSession
        val save=type.getDeclaredMethod("save",CommercialFamilySession::class.java)
        val now=java.time.Instant.now()
        val old="A".repeat(43);val candidate="E".repeat(43)
        val session=CommercialFamilySession(FamilyRole.PARENT,old,now.plusSeconds(20L*86400))
        val transport=object:SafeRenewalTransport {
            override fun renew(old:String,candidate:String):RenewalProof=error("Renewal not expected")
            override fun status(candidate:String):RenewalProof=error("Status not expected")
        }
        var online=false;val attempts=mutableListOf<String>()
        val revoke:(String)->Unit={token->
            assertTrue(requireNotNull(EncryptedRenewalJournal(context,origin).read()).logoutPending)
            attempts+=token;if(token==candidate&&!online)error("Test connection interrupted")
        }
        fun lifecycle(journal:EncryptedRenewalJournal)=CommercialSessionLifecycle(vault,journal,transport,revoke,{now})
        val journal=EncryptedRenewalJournal(context,origin)
        try {
            assertFalse(vault.hasStoredValue());assertEquals(true,save.invoke(vault,session))
            val restored=lifecycle(journal).open() as SessionAccessResult.Ready
            assertEquals(old,restored.session.tokenForServer());assertFalse(vault.hasStoredValue())
            val seeded=requireNotNull(journal.read());assertTrue(journal.replace(seeded.version,
                seeded.copy(version=java.util.UUID.randomUUID(),pending=PendingRenewal(candidate))))
            assertEquals(SessionAccessResult.LogoutPending,lifecycle(journal).logout())
            assertEquals(listOf(old,candidate),attempts)
            val reopened=EncryptedRenewalJournal(context,origin)
            assertTrue(requireNotNull(reopened.read()).logoutPending)
            online=true;attempts.clear()
            assertEquals(SessionAccessResult.Empty,lifecycle(reopened).open())
            assertEquals(listOf(old,candidate),attempts);assertNull(reopened.read())
            assertFalse(vault.hasStoredValue())
            assertEquals(SessionAccessResult.Empty,lifecycle(EncryptedRenewalJournal(context,origin)).open())
        }finally{
            runCatching{journal.read()?.let{journal.clear(it.version)}}
            vault.clearStored()
        }
    }

    @Test fun renewalRecoversCommittedRotationAfterSocketLoss() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        assertTrue("Disposable emulator required",Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val origin=java.net.URI("https://renewal-loopback-${java.util.UUID.randomUUID()}.invalid")
        val raw=fixtureTransport()
        val auth=CommercialAuthClient(CommercialAuthTransport { path,bearer,body ->
            raw.exchange(path,bearer?:"fixture-no-bearer",body)
        })
        val session=auth.google("fixture-assertion-"+auth.challenge(),true)
        val old=session.tokenForServer()
        val parent=FamilyClient(raw){old}
        val profile=parent.createChild("Perfil renovação")
        val journal=EncryptedRenewalJournal(context,origin)
        assertTrue(journal.seedLegacy(session))
        val namespace=java.security.MessageDigest.getInstance("SHA-256")
            .digest(origin.toASCIIString().toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it.toInt() and 255)}
        // Force renewal due with an injected clock; server and OS keep real time.
        val due=session.expiresAt.minusSeconds(86400)
        var candidate:String?=null
        fun proof(response:FamilyResponse):RenewalProof{
            if(response.status!=200)throw FamilyApiException(response.status,"fixture response")
            val j=JSONObject(response.json)
            return RenewalProof(FamilyRole.valueOf(j.getString("role").uppercase(java.util.Locale.ROOT)),
                java.time.Instant.parse(j.getString("expiresAt")))
        }
        fun transport(drop:Boolean)=object:SafeRenewalTransport{
            override fun renew(old:String,candidate:String):RenewalProof{
                assertEquals(candidate,EncryptedRenewalJournal(context,origin).read()?.pending?.tokenForServer())
                return proof(fixtureTransport(drop).exchange("/v1/auth/renew-safe",old,
                    JSONObject().put("candidate",candidate).toString()))
            }
            override fun status(candidate:String)=proof(raw.exchange("/v1/auth/session-status",candidate,"{}"))
        }
        try{
            assertEquals(RenewalOutcome.RETRY_LATER,SessionRenewalCoordinator(journal,transport(true),{due}).renewIfDue())
            val reopened=EncryptedRenewalJournal(context,origin)
            candidate=requireNotNull(reopened.read()?.pending).tokenForServer()
            val next=requireNotNull(candidate)
            assertEquals(401,raw.exchange("/v1/children",old,null).status)
            val committed=transport(false).status(next)
            assertEquals(FamilyRole.PARENT,committed.role)
            assertEquals(profile.id,FamilyClient(raw){next}.children().single().id)
            assertEquals(RenewalOutcome.RENEWED,SessionRenewalCoordinator(reopened,transport(false),{due}).renewIfDue())
            val current=requireNotNull(reopened.read())
            assertEquals(next,current.session.tokenForServer())
            assertEquals(committed.expiresAt,current.session.expiresAt)
            assertNull(current.pending)
            assertEquals(profile.id,FamilyClient(raw){current.session.tokenForServer()}.children().single().id)
            auth.logout(current.session)
            assertEquals(401,raw.exchange("/v1/children",next,null).status)
            assertTrue(reopened.clear(current.version))
            assertNull(reopened.read())
        }finally{
            // This is a disposable test account. Best-effort revoke in any failure path.
            val pending=candidate?:runCatching{journal.read()?.pending?.tokenForServer()}.getOrNull()
            if(pending!=null)runCatching{raw.exchange("/v1/auth/logout",pending,"{}")}
            runCatching{raw.exchange("/v1/auth/logout",old,"{}")}
            context.getSharedPreferences("family_renewal_journal_v1_"+namespace,android.content.Context.MODE_PRIVATE)
                .edit().remove("sealed").commit()
            java.security.KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
                .deleteEntry("wifilimit.family.renewal.v1."+namespace)
        }
    }

    @Test fun actualServiceReceivesReportsAndReleasesRemotely() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        assertTrue("Disposable emulator required", Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
        val instrument = InstrumentationRegistry.getInstrumentation()
        val target = instrument.targetContext
        val ui = UiDevice.getInstance(instrument)
        val parent = FamilyClient(fixtureTransport()) { "fixture-parent-not-a-credential" }
        val offline = java.util.concurrent.atomic.AtomicBoolean(false)
        val failedPolls = java.util.concurrent.atomic.AtomicInteger(0)
        val leaseClock = java.util.concurrent.atomic.AtomicLong(1L)
        val childTransport = fixtureTransport()
        val child = FamilyClient(FamilyTransport { path, token, body ->
            if (offline.get()) {
                if (path == "/v1/links") failedPolls.incrementAndGet()
                throw java.io.IOException("fixture server unavailable")
            }
            childTransport.exchange(path, token, body)
        }) { "fixture-device-not-a-credential" }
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
            val pinStore=br.com.edson.wifilimit.security.ParentPinStore(target)
            val record=requireNotNull(pinStore.save("583729"))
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
                    RemoteMonitorSession.begin(child,DeviceCheckpointStore(target),link,leaseClock::get)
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
                // The same remote rule must not block or consume cellular data.
                ui.executeShellCommand("svc data enable")
                ui.executeShellCommand("svc wifi disable")
                await("Cellular did not become the validated default") {
                    NetworkReader.read(target).let { it.connection == Connection.CELLULAR && it.validated && !it.vpn }
                }
                await("Remote Wi-Fi block did not release on cellular") {
                    QuotaRuntime.state.value.let { it.running && it.manualPaused && !it.blocking &&
                        it.network.connection==Connection.CELLULAR }
                }
                val usedOnCellular=QuotaRuntime.state.value.quota.usedMs
                probe(true)
                Thread.sleep(2_000)
                assertEquals(usedOnCellular,QuotaRuntime.state.value.quota.usedMs)
                ui.executeShellCommand("svc wifi enable")
                await("Remote rule did not reapply on Wi-Fi") {
                    NetworkReader.read(target).quotaConnection==Connection.WIFI && QuotaRuntime.state.value.blocking
                }
                probe(false)

                // Test-only one minute quota: exercise the real remote bonus path
                // with an exhausted policy, actual VPN and confirmation revision.
                assertEquals(2L,parent.publishPolicy(link,1,1,WeeklySchedule(),false))
                await("Remote one-minute quota not applied") {
                    QuotaRuntime.state.value.let { it.quota.limitMinutes==1 && !it.manualPaused }
                }
                await("Remote quota did not exhaust",120_000) {
                    QuotaRuntime.state.value.let { it.quota.exhausted && it.blocking }
                }
                probe(false)
                await("Exhausted quota did not report eligibility") {
                    parent.links().single().let { it.bonusCapable && it.eligibleDay!=null &&
                        it.report?.revision==2L && it.report.status==DeviceStatus.BLOCKED }
                }
                val eligible=parent.links().single()
                assertEquals(3L,parent.grantToday(eligible,15,java.util.UUID.randomUUID()))
                await("Remote extra time did not release Wi-Fi") {
                    QuotaRuntime.state.value.let { it.quota.extraMinutes==15 && !it.quota.exhausted && !it.blocking }
                }
                probe(true)
                await("No extra time confirmation") {
                    parent.links().single().report?.let { it.revision==3L && it.status!=DeviceStatus.BLOCKED }==true
                }
                assertEquals(4L,parent.publishPolicy(link,3,120,WeeklySchedule(),true))
                await("Second remote pause not applied") { QuotaRuntime.state.value.blocking }
                probe(false)
                await("No second pause confirmation") {
                    parent.links().single().report?.let { it.revision == 4L && it.status == DeviceStatus.BLOCKED } == true
                }
                offline.set(true)
                await("Offline poll not observed") { failedPolls.get() > 0 }
                val lastFailure = failedPolls.get()
                leaseClock.set(86_400_000L) // one millisecond before expiry
                await("Offline policy did not survive another failed poll") { failedPolls.get() > lastFailure }
                assertTrue(QuotaRuntime.state.value.blocking)
                probe(false)
                leaseClock.set(86_400_001L) // exact 24h from last verified proof
                await("Expired remote lease did not release the tunnel") {
                    QuotaRuntime.state.value.running && !QuotaRuntime.state.value.blocking
                }
                probe(true)
                offline.set(false)
                await("Fresh authenticated policy did not regain control") {
                    QuotaRuntime.state.value.running && QuotaRuntime.state.value.blocking
                }
                probe(false)
                // A protected supervised device must reject the old boolean shortcut.
                scenario.onActivity {
                    it.startService(Intent(it,WifiUsageService::class.java).setAction(WifiUsageService.ACTION_STOP)
                        .putExtra(WifiUsageService.EXTRA_AUTHORIZED_STOP,true))
                }
                Thread.sleep(2_000)
                assertTrue(QuotaRuntime.state.value.running && QuotaRuntime.state.value.blocking)
                probe(false)
                assertTrue(pinStore.verify("583728") is br.com.edson.wifilimit.security.PinResult.Incorrect)
                val verified=pinStore.verify("583729") as br.com.edson.wifilimit.security.PinResult.Success
                val grant=br.com.edson.wifilimit.security.StagingStopAuthorization.issue(verified)
                scenario.onActivity {
                    it.startService(Intent(it,WifiUsageService::class.java).setAction(WifiUsageService.ACTION_STOP)
                        .putExtra(WifiUsageService.EXTRA_STOP_GRANT,grant))
                }
                await("Verified local PIN did not release VPN") { !QuotaRuntime.state.value.running && !QuotaRuntime.state.value.blocking }
                probe(true)
                // Restart on the still-approved link; the consumed grant is not reusable.
                scenario.onActivity {
                    RemoteMonitorSession.begin(child,DeviceCheckpointStore(target),link,leaseClock::get)
                    assertTrue(QuotaRuntime.pendingStart())
                    ContextCompat.startForegroundService(it,Intent(it,WifiUsageService::class.java)
                        .setAction(WifiUsageService.ACTION_START).putExtra(WifiUsageService.EXTRA_PROTECTION,true))
                }
                await("Restart did not restore authenticated rule") { QuotaRuntime.state.value.blocking }
                scenario.onActivity {
                    it.startService(Intent(it,WifiUsageService::class.java).setAction(WifiUsageService.ACTION_STOP)
                        .putExtra(WifiUsageService.EXTRA_STOP_GRANT,grant))
                }
                Thread.sleep(2_000)
                assertTrue(QuotaRuntime.state.value.running && QuotaRuntime.state.value.blocking)
                probe(false)
                parent.revokeLink(link)
                await("Remote revocation did not stop the monitor") { !QuotaRuntime.state.value.running && !QuotaRuntime.state.value.blocking }
                probe(true)
                assertTrue(parent.links().isEmpty())
                assertNull(RemoteMonitorSession.get())
                assertNull(DeviceCheckpointStore(target).read())
            } finally {
                target.stopService(Intent(target,WifiUsageService::class.java))
                RemoteMonitorSession.end()
                pinStore.remove(record)
                ui.executeShellCommand("svc wifi enable")
            }
        }
    }

    @Test fun deletedAccountReleasesActualVpnAfterLostDeviceRenewal(){
        assumeTrue(BuildConfig.FAMILY_STAGING)
        assertTrue("Disposable emulator required",Build.HARDWARE.contains("ranchu")||Build.HARDWARE.contains("goldfish"))
        val instrument=InstrumentationRegistry.getInstrumentation()
        val target=instrument.targetContext;val ui=UiDevice.getInstance(instrument)
        val origin=java.net.URI("https://deletion-loopback-${java.util.UUID.randomUUID()}.invalid")
        val raw=fixtureTransport()
        val auth=CommercialAuthClient(CommercialAuthTransport{path,bearer,body->raw.exchange(path,bearer?:"fixture-no-bearer",body)})
        val loginNonce=auth.challenge()
        val adult=auth.google("fixture-assertion-"+loginNonce,true)
        val parent=FamilyClient(raw){adult.tokenForServer()}
        val ticket=parent.issueInvite()
        val qr=requireNotNull(PairingInput.parse(ticket.id.toString()+":"+ticket.secretForTransfer()))
        val device=auth.claim(qr,true)
        val link=parent.approveInvite(ticket.id)
        assertEquals(1L,parent.publishPolicy(link,0,120,WeeklySchedule(),true))
        val vault=Class.forName("br.com.edson.wifilimit.staging.CommercialSessionVault")
            .getDeclaredConstructor(android.content.Context::class.java,java.net.URI::class.java)
            .newInstance(target,origin) as LegacyCommercialSession
        val journal=EncryptedRenewalJournal(target,origin)
        assertTrue(journal.seedLegacy(device))
        val lifecycle=CommercialSessionLifecycle(vault,journal,auth.safeRenewalTransport(),auth::logoutToken)
        val offline=java.util.concurrent.atomic.AtomicBoolean(false)
        val child=FamilyClient(raw,{!offline.get()&&lifecycle.verifyRelease(raw)}){
            if(offline.get())throw FamilyApiException(0,"fixture offline")
            (lifecycle.open() as? SessionAccessResult.Ready)?.session?.tokenForServer()
        }
        val namespace=java.security.MessageDigest.getInstance("SHA-256")
            .digest(origin.toASCIIString().toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it.toInt() and 255)}
        if(Build.VERSION.SDK_INT>=33)instrument.uiAutomation.grantRuntimePermission(target.packageName,Manifest.permission.POST_NOTIFICATIONS)
        val launcher=requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))
        ActivityScenario.launch<Activity>(launcher).use { scenario ->
            fun probe(expected:Boolean){
                val component="${instrument.context.packageName}/br.com.edson.wifilimit.ui.LoopbackProbeActivity"
                ui.executeShellCommand("am start -W -f 0x10008000 -n $component")
                val result=ui.wait(Until.findObject(By.text(Pattern.compile("PROBE_(OK|FAILED):[0-9]+"))),12_000)
                    ?:error("No separate UID result")
                assertNotEquals(Process.myUid(),result.text.substringAfter(':').toInt())
                assertEquals(if(expected)"PROBE_OK" else "PROBE_FAILED",result.text.substringBefore(':'))
                ui.pressBack();ui.waitForIdle()
            }
            try{
                await("Wi-Fi unavailable",30_000){NetworkReader.read(target).quotaConnection==Connection.WIFI}
                probe(true)
                val request=VpnService.prepare(target)
                if(request!=null){
                    scenario.onActivity{it.startActivityForResult(request,892)}
                    val ok=ui.wait(Until.findObject(By.res("android","button1").pkg("com.android.vpndialogs")),12_000)
                        ?:error("OS consent absent")
                    ok.click();await("VPN consent not granted",10_000){VpnService.prepare(target)==null}
                }
                scenario.onActivity {
                    RemoteMonitorSession.begin(child,DeviceCheckpointStore(target),link)
                    assertTrue(QuotaRuntime.pendingStart())
                    ContextCompat.startForegroundService(it,Intent(it,WifiUsageService::class.java)
                        .setAction(WifiUsageService.ACTION_START).putExtra(WifiUsageService.EXTRA_PROTECTION,true))
                }
                await("Deletion fixture did not block Wi-Fi"){QuotaRuntime.state.value.blocking}
                probe(false)
                offline.set(true)
                val seeded=requireNotNull(journal.read())
                val candidate=java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(java.security.SecureRandom()::nextBytes))
                assertTrue(journal.replace(seeded.version,seeded.copy(version=java.util.UUID.randomUUID(),pending=PendingRenewal(candidate))))
                // Server commits rotation but client's encrypted record still has pending candidate.
                auth.safeRenewalTransport().renew(device.tokenForServer(),candidate)
                val nonce=auth.deletionChallenge(adult)
                val assertion="fixture-delete-"+loginNonce+"."+nonce
                auth.deleteAccount(adult,assertion,true)
                auth.deleteAccount(adult,assertion,true) // exact confirmation retry
                assertEquals(401,raw.exchange("/v1/links",device.tokenForServer(),null).status)
                assertEquals(401,raw.exchange("/v1/children",candidate,null).status)
                assertTrue(QuotaRuntime.state.value.blocking)
                offline.set(false)
                await("Authenticated release proof did not stop VPN"){!QuotaRuntime.state.value.running&&!QuotaRuntime.state.value.blocking}
                probe(true)
                assertNull(RemoteMonitorSession.get());assertNull(DeviceCheckpointStore(target).read())
            }finally{
                target.stopService(Intent(target,WifiUsageService::class.java));RemoteMonitorSession.end()
                runCatching{journal.read()?.let{journal.clear(it.version)}};vault.clearStored()
                target.getSharedPreferences("family_renewal_journal_v1_"+namespace,android.content.Context.MODE_PRIVATE).edit().remove("sealed").commit()
                runCatching{java.security.KeyStore.getInstance("AndroidKeyStore").apply{load(null)}.deleteEntry("wifilimit.family.renewal.v1."+namespace)}
            }
        }
    }

    @Test fun accountDeletionRecoveryFromEncryptedJournalAfterSocketLoss(){
        assumeTrue(BuildConfig.FAMILY_STAGING)
        assertTrue("Disposable emulator required",Build.HARDWARE.contains("ranchu")||Build.HARDWARE.contains("goldfish"))
        val target=InstrumentationRegistry.getInstrumentation().targetContext
        val origin=java.net.URI("https://deletion-recovery-${java.util.UUID.randomUUID()}.invalid")
        val raw=fixtureTransport()
        fun api(channel:FamilyTransport)=CommercialAuthClient(CommercialAuthTransport{path,bearer,body->channel.exchange(path,bearer?:"fixture-no-bearer",body)})
        val auth=api(raw);val loginNonce=auth.challenge()
        val session=auth.google("fixture-assertion-"+loginNonce,true)
        val parent=FamilyClient(raw){session.tokenForServer()}
        parent.createChild("Perfil fictício")
        val nonce=auth.deletionChallenge(session)
        val assertion="fixture-delete-"+loginNonce+"."+nonce
        val vault=Class.forName("br.com.edson.wifilimit.staging.CommercialSessionVault")
            .getDeclaredConstructor(android.content.Context::class.java,java.net.URI::class.java)
            .newInstance(target,origin) as LegacyCommercialSession
        val journal=EncryptedRenewalJournal(target,origin)
        val ns=java.security.MessageDigest.getInstance("SHA-256").digest(origin.toASCIIString().toByteArray(Charsets.UTF_8))
            .joinToString(""){"%02x".format(it.toInt() and 255)}
        val dropping=api(fixtureTransport(dropDeletionResponse=true))
        val transport=object:AccountDeletionTransport{
            override fun request(s:CommercialFamilySession,a:String){
                assertEquals(nonce,EncryptedRenewalJournal(target,origin).read()?.deletion?.nonceForServer())
                dropping.deleteAccount(s,a,true)
            }
            override fun resolve(session:CommercialFamilySession,nonce:String):DeletionStatus=throw java.io.IOException("test offline after commit")
        }
        try{
            assertTrue(journal.seedLegacy(session))
            val first=CommercialSessionLifecycle(vault,journal,auth.safeRenewalTransport(),auth::logoutToken,deletionTransport=transport)
            assertEquals(SessionAccessResult.DeletionPending,first.deleteAccount(session,nonce,assertion))
            assertEquals(401,raw.exchange("/v1/children",session.tokenForServer(),null).status)
            val reopened=EncryptedRenewalJournal(target,origin)
            assertEquals(nonce,reopened.read()?.deletion?.nonceForServer())
            assertFalse(reopened.read().toString().contains(nonce))
            assertFalse(target.getSharedPreferences("family_renewal_journal_v1_"+ns,android.content.Context.MODE_PRIVATE)
                .getString("sealed","")!!.contains(assertion))
            val recovering=CommercialSessionLifecycle(vault,reopened,auth.safeRenewalTransport(),auth::logoutToken,
                deletionTransport=auth.accountDeletionTransport())
            assertEquals(SessionAccessResult.AccountDeleted,recovering.open());assertNull(reopened.read())
            assertEquals(SessionAccessResult.Empty,recovering.open())
        }finally{
            runCatching{journal.read()?.let{journal.clear(it.version)}};vault.clearStored()
            target.getSharedPreferences("family_renewal_journal_v1_"+ns,android.content.Context.MODE_PRIVATE).edit().remove("sealed").commit()
            runCatching{java.security.KeyStore.getInstance("AndroidKeyStore").apply{load(null)}.deleteEntry("wifilimit.family.renewal.v1."+ns)}
        }
    }
}
