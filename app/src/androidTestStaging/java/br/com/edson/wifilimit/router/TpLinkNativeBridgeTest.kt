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
import java.util.concurrent.atomic.AtomicBoolean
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
        .put("ownershipConfirmed",true).put("enabled",enabled)
    private fun scope(enabled:Boolean)=JSONObject().put("hardware","TL-WR840N v6 00000006")
        .put("firmware","0.9.1 3.16 v004c.0 Build 171225 Rel.78450n")
        .put("mode","Roteador").put("identityConfirmed",true).put("controller",controller)
        .put("origin",origin).put("route","fixture-route").put("session","fixture-session")
        .put("challenge","fixture-choice").put("aclComplete",true).put("defaultAllow",true)
        .put("globalEnabled",true).put("independentControlVerified",true)
        .put("authorizedTargets",JSONArray().put(target)).put("foreignOverlap",false)
        .put("ownedRule",rule(enabled))
    private fun request(enable:Boolean)=JSONObject().put("kind",if(enable)"enable-owned" else "disable-owned")
        .put("target",target).put("name",name).put("origin",origin).put("route","fixture-route")
        .put("session","fixture-session").put("challenge","fixture-choice").put("explicitIntent",true)
    private fun rows(enabled:Boolean)=JSONArray().put(JSONObject().put("nome","Celular de teste").put("tipo","internet")
        .put("estado",if(enabled)"ligado" else "desligado").put("periodo","integral").put("ref","fixture-owned"))
    private val html="""
      <html><body><input type="checkbox" id="selAll">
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
    @Test fun nativeToggleRoundTripThroughWebViewFixture(){
        ActivityScenario.launch<Activity>(launcher).use { scenario ->
            val loaded=CountDownLatch(1);val count=AtomicInteger();val failed=AtomicBoolean()
            lateinit var web:WebView;lateinit var cards:RouterCardsView;lateinit var commands:TpLinkWebViewCommands
            val epoch=AtomicInteger()
            var current=false
            scenario.onActivity{a->
                val frame=FrameLayout(a);web=WebView(a)
                web.settings.javaScriptEnabled=true;web.settings.blockNetworkLoads=true
                web.settings.allowFileAccess=false;web.settings.allowContentAccess=false
                web.webViewClient=object:WebViewClient(){override fun onPageFinished(v:WebView,u:String){loaded.countDown()}}
                frame.addView(web,FrameLayout.LayoutParams(-1,-1))
                cards=RouterCardsView(a,true)
                frame.addView(ScrollView(a).apply{addView(cards)},FrameLayout.LayoutParams(-1,-1))
                a.setContentView(frame)
                commands=TpLinkWebViewCommands(a,web,{true},{epoch.get()})
                cards.setRows(rows(false));cards.setInteractivity(true,null,false)
                cards.setToggleListener { _,desired ->
                    cards.setInteractivity(true,"fixture-owned",desired)
                    val lease=scope(current)
                    commands.prepare(request(desired),lease){staged->
                        if(!staged.optBoolean("ok")){failed.set(true);cards.setInteractivity(true,null,false)}
                        else commands.commit(lease){result->
                            if(!result.optBoolean("ok")||!result.optBoolean("readbackRequired")){failed.set(true);cards.setInteractivity(true,null,false)}
                            else web.evaluateJavascript("(document.getElementById('status').textContent==='Habilitado')==="+desired+
                              "&&document.getElementById('other').textContent==='Desabilitado'&&!document.getElementById('fwid2').checked"){raw->
                                if(raw!="true"){failed.set(true);cards.setInteractivity(true,null,false)}
                                else {current=desired;count.incrementAndGet();cards.setRows(rows(current));cards.setInteractivity(true,null,false)}
                            }
                        }
                    }
                    true
                }
                web.loadDataWithBaseURL(origin+"/mainFrame.htm",html,"text/html","UTF-8",null)
            }
            assertTrue("Fixture loaded",loaded.await(20,TimeUnit.SECONDS))
            val toggle=ui.onNodeWithContentDescription("Regra de bloqueio de Celular de teste")
            ui.onNodeWithText("Desbloqueado").assertExists()
            toggle.performClick()
            ui.waitUntil(timeoutMillis=15000){count.get()==1||failed.get()}
            assertFalse("Block command must pass readback",failed.get())
            ui.onNodeWithText("Bloqueado").assertExists()
            ui.onNodeWithTag("router_wifi_glyph_locked_0",useUnmergedTree=true).assertExists()
            toggle.performClick()
            ui.waitUntil(timeoutMillis=15000){count.get()==2||failed.get()}
            assertFalse("Release command must pass readback",failed.get())
            ui.onNodeWithText("Desbloqueado").assertExists()
            assertEquals(2,count.get())
            scenario.onActivity{commands.clear();web.destroy()}
        }
    }
}
