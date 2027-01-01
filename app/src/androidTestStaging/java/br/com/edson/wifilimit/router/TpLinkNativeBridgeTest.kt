package br.com.edson.wifilimit.router

import android.app.Activity
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ScrollView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Isolated WebView fixture: no socket, no physical router, no real identifiers. */
@RunWith(AndroidJUnit4::class)
class TpLinkNativeBridgeTest {
    @get:Rule val ui=createEmptyComposeRule()
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val launcher=requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
    private val target="02:00:00:00:00:11"
    private val controller="02:00:00:00:00:12"
    private val name="WL-020000000011"
    private val origin="http://192.168.1.1"
    private fun rule(enabled:Boolean)=JSONObject().put("name",name).put("hostMac",target)
        .put("hostKind","single-mac").put("action","deny").put("destination","any")
        .put("schedule","always").put("protocol","all").put("direction","internet-outbound")
        .put("hostName","Host").put("ownershipConfirmed",true).put("enabled",enabled)
    private fun scope(enabled:Boolean)=JSONObject().put("hardware","TL-WR840N v6 00000006")
        .put("firmware","0.9.1 3.16 v004c.0 Build 171225 Rel.78450n")
        .put("mode","Roteador").put("identityConfirmed",true).put("controller",controller)
        .put("origin",origin).put("route","fixture-route").put("session","fixture-session")
        .put("challenge","fixture-choice").put("aclComplete",true).put("defaultAllow",true)
        .put("globalEnabled",true).put("independentControlVerified",true)
        .put("authorizedTargets",JSONArray().put(target)).put("foreignOverlap",false)
        .put("allPagesVerified",true).put("hostsComplete",true).put("directionVerified",true)
        .put("clients",JSONArray().put(JSONObject().put("mac",target).put("present",true).put("associated",true)))
        .put("hosts",JSONArray().put(JSONObject().put("mac",target).put("name","Host").put("kind","single-mac"))
            .put(JSONObject().put("mac","02:00:00:00:00:13").put("name","Other").put("kind","single-mac")))
        .put("rules",JSONArray().put(rule(enabled)).put(rule(false).put("name","Foreign").put("hostName","Other")
            .put("hostMac","02:00:00:00:00:13").put("ownershipConfirmed",false)))
        .put("ownedRule",rule(enabled))
    private fun request(enable:Boolean)=JSONObject().put("kind",if(enable)"enable-owned" else "disable-owned")
        .put("target",target).put("name",name).put("origin",origin).put("route","fixture-route")
        .put("session","fixture-session").put("challenge","fixture-choice").put("explicitIntent",true)
    private fun rows(enabled:Boolean)=JSONArray().put(JSONObject().put("nome","Celular de teste").put("tipo","internet")
        .put("estado",if(enabled)"ligado" else "desligado").put("periodo","integral").put("ref","fixture-owned").put("tpIntent",request(!enabled)))
    private val html="""
      <html><head><meta charset="utf-8"></head><body><input type="checkbox" id="selAll">
      <table id="fwtbl"><tr><td><input type="checkbox" id="fwid1"></td><td>WL-020000000011</td><td>Host</td>
      <td>Qualquer Host</td><td>Qualquer Horário</td><td>Negar</td><td id="status">Desabilitado</td><td>Editar</td></tr>
      <tr><td><input type="checkbox" id="fwid2"></td><td>Foreign</td><td>Other</td><td>Qualquer Host</td>
      <td>Qualquer Horário</td><td>Negar</td><td id="other">Desabilitado</td><td>Editar</td></tr></table>
      <input type="button" value="Habilitar Selecionado" onclick="change(true)">
      <input type="button" value="Desabilitar Selecionado" onclick="change(false)">
      <script>window.writes=0;function change(on){
      if(document.getElementById('fwid1').checked&&!document.getElementById('fwid2').checked){
      document.getElementById('status').textContent=on?'Habilitado':'Desabilitado';
      document.getElementById('fwid1').checked=false;window.writes++;}}</script></body></html>
    """.trimIndent()
    @Test fun wlanFilterReviewOffline() {
        val source=InstrumentationRegistry.getInstrumentation().context.assets.open("wlan_filter_lab.js")
            .bufferedReader().use { it.readText() }
        fun waitFor(label:String) {
            ui.waitUntil(15000){ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()}
        }
        for(fault in listOf("disconnect","controller","reject-enable","lost-readback")) {
            ActivityScenario.launch<Activity>(launcher).use { scenario ->
                lateinit var web:WebView
                lateinit var bridge:WlanReview
                val loaded=CountDownLatch(1)
                scenario.onActivity { a ->
                    web=WebView(a)
                    web.settings.javaScriptEnabled=true
                    web.settings.blockNetworkLoads=true
                    web.settings.allowFileAccess=false
                    web.settings.allowContentAccess=false
                    val frame=FrameLayout(a)
                    frame.addView(web,FrameLayout.LayoutParams(1,1))
                    val cards=RouterCardsView(a,true)
                    frame.addView(cards,FrameLayout.LayoutParams(-1,-1))
                    a.setContentView(frame)
                    val url="https://wlan.invalid/"
                    bridge=WlanReview(cards,web)
                    web.webViewClient=object:WebViewClient(){
                        override fun onPageFinished(v:WebView,u:String) {
                            if(u==url && loaded.count>0) {
                                v.evaluateJavascript("!!window.fixture") { value ->
                                    if(value=="true" && loaded.count>0) {
                                        bridge.bind()
                                        loaded.countDown()
                                    }
                                }
                            }
                        }
                    }
                    val page="<html><body><script>"+source+"\nwindow.fixture=openFixture('"+fault+"');</script></body></html>"
                    web.loadDataWithBaseURL(url,page,"text/html","UTF-8",url)
                }
                try {
                    assertTrue("Offline WLAN fixture",loaded.await(20,TimeUnit.SECONDS))
                    waitFor("Filtro inativo")
                    val toggle=ui.onNodeWithContentDescription("Regra de bloqueio de Celular de teste")
                    toggle.performClick()
                    if(fault=="controller") {
                        waitFor("Aparelho não autorizado.")
                        ui.onNodeWithText("Confirmar").assertDoesNotExist()
                    } else {
                        waitFor("Aplicar filtro Wi-Fi?")
                        if(fault=="disconnect") {
                            ui.onNodeWithText("Cancelar").performClick()
                            waitFor("Operação cancelada.")
                            toggle.performClick()
                            waitFor("Aplicar filtro Wi-Fi?")
                        }
                        ui.onNodeWithText("Confirmar").performClick()
                        when(fault) {
                            "reject-enable" -> waitFor("Estado anterior restaurado.")
                            "lost-readback" -> waitFor("Alteração não confirmada.")
                            else -> {
                                waitFor("Filtro ativo")
                                toggle.performClick()
                                waitFor("Remover filtro Wi-Fi?")
                                ui.onNodeWithText("Confirmar").performClick()
                                waitFor("Filtro inativo")
                                val checked=CountDownLatch(1)
                                scenario.onActivity {
                                    web.evaluateJavascript("fixture.inspect().writes===3 && !fixture.inspect().associated && !fixture.inspect().enabled"){
                                        if(it=="true")checked.countDown()
                                    }
                                }
                                assertTrue(checked.await(5,TimeUnit.SECONDS))
                            }
                        }
                    }
                    ui.onNodeWithText("Filtro ativo").assertDoesNotExist()
                    ui.onNodeWithText("Bloqueado").assertDoesNotExist()
                } finally {
                    scenario.onActivity { bridge.close();web.destroy() }
                }
            }
        }
    }

    @Test fun nativeToggleRoundTripThroughWebViewFixture(){
        ActivityScenario.launch<Activity>(launcher).use { scenario ->
            val loaded=CountDownLatch(1);val count=AtomicInteger();val failed=AtomicReference<String?>(null)
            lateinit var web:WebView;lateinit var cards:RouterCardsView;lateinit var commands:TpLinkWebViewCommands
            val epoch=AtomicInteger()
            lateinit var tx:TpLinkTransaction
            scenario.onActivity{a->
                val frame=FrameLayout(a);web=WebView(a)
                web.settings.javaScriptEnabled=true;web.settings.blockNetworkLoads=true
                web.settings.allowFileAccess=false;web.settings.allowContentAccess=false
                web.webViewClient=object:WebViewClient(){
                    override fun onPageFinished(v:WebView,u:String){
                        if(u==origin+"/mainFrame.htm") v.evaluateJavascript(
                            "document.readyState==='complete' && !!document.querySelector('#fwid1') && window.writes===0"
                        ){ if(it=="true") loaded.countDown() }
                    }
                }
                frame.addView(web,FrameLayout.LayoutParams(-1,-1))
                cards=RouterCardsView(a,true)
                frame.addView(ScrollView(a).apply{addView(cards)},FrameLayout.LayoutParams(-1,-1))
                a.setContentView(frame)
                commands=TpLinkWebViewCommands(a,web,{true},{epoch.get()})
                cards.setRows(rows(false));cards.setInteractivity(true,null,false)
                val writesSeen=AtomicInteger()
                val inventory=TpLinkTransaction.Inventory { reply ->
                    web.evaluateJavascript("""(function(){
                        const status=document.getElementById('status').textContent;
                        if(document.getElementById('other').textContent!=='Desabilitado' ||
                           document.getElementById('fwid2').checked ||
                           !['Habilitado','Desabilitado'].includes(status))return null;
                        return {enabled:status==='Habilitado',writes:window.writes};
                    })()"""){raw->
                        val actual=runCatching{JSONObject(raw)}.getOrNull()
                        reply.accept(actual?.let {
                            writesSeen.set(it.getInt("writes"))
                            scope(it.getBoolean("enabled"))
                        })
                    }
                }
                tx=RouterActivity.bindTpLink(cards,commands,inventory){result->
                    if(result!="rule-confirmed") failed.set(result)
                    else if(writesSeen.get()!=count.get()+1) failed.set("unexpected-write-count")
                    else {
                        val next=count.get()+1
                        cards.setRows(rows(next==1))
                        cards.setInteractivity(true,null,false)
                        count.incrementAndGet()
                    }
                }
                val url=origin+"/mainFrame.htm"
                web.loadDataWithBaseURL(url,html,"text/html","UTF-8",url)
            }
            assertTrue("Fixture loaded",loaded.await(20,TimeUnit.SECONDS))
            val toggle=ui.onNodeWithContentDescription("Regra de bloqueio de Celular de teste")
            ui.onNodeWithText("Desbloqueado").assertExists()
            toggle.performClick()
            ui.waitUntil(timeoutMillis=15000){count.get()==1||failed.get()!=null}
            assertNull("Block phase: ${failed.get()}",failed.get())
            ui.onNodeWithText("Bloqueado").assertExists()
            ui.onNodeWithTag("router_wifi_glyph_locked_0",useUnmergedTree=true).assertExists()
            toggle.performClick()
            ui.waitUntil(timeoutMillis=15000){count.get()==2||failed.get()!=null}
            assertNull("Release phase: ${failed.get()}",failed.get())
            ui.onNodeWithText("Desbloqueado").assertExists()
            assertEquals(2,count.get())
            scenario.onActivity{tx.cancel();web.destroy()}
        }
    }
}
