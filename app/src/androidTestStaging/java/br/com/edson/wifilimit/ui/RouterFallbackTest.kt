package br.com.edson.wifilimit.ui

import android.app.Activity
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import br.com.edson.wifilimit.BuildConfig
import br.com.edson.wifilimit.router.RouterUnavailableView
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** Real Android WebView with every request intercepted by test-only code.
 * No physical router, login, Internet request or real credential. */
@RunWith(AndroidJUnit4::class)
class RouterFallbackTest {
    @Test fun unknownLoginAtNewGatewayNeverReceivesCredentials() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val target=instrumentation.targetContext
        val launcher=requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))
        val tp=target.assets.open("router/tplink_wr840n_v6.js").bufferedReader().use { it.readText() }
        val zte=target.assets.open("router/zte_f670l.js").bufferedReader().use { it.readText() }
        // Same adapter order and fallback as production RouterActivity.
        val reader="(function(...args){const result=$tp(...args);return result||$zte(...args);})"
        val html="""<!doctype html><html><body>
            <form action="/login" onsubmit="window.submits++;return false;">
            <input type="text"><input type="password"><button type="submit">Entrar</button>
            </form><script>window.submits=0;</script></body></html>"""
        for ((ix,host) in listOf("192.168.1.1","10.0.0.1","192.168.3.1","192.168.15.1").withIndex()) {
            val url="http://$host/"
            ActivityScenario.launch<Activity>(launcher).use { scenario ->
                val ready=CountDownLatch(1)
                val familyOpened=AtomicBoolean(false)
                lateinit var web:WebView
                scenario.onActivity { activity ->
                    web=WebView(activity)
                    web.settings.javaScriptEnabled=true
                    web.settings.allowFileAccess=false
                    web.settings.allowContentAccess=false
                    web.webViewClient=object:WebViewClient() {
                        override fun shouldInterceptRequest(view:WebView,request:WebResourceRequest):WebResourceResponse {
                            return if(request.isForMainFrame && request.url.toString()==url)
                                WebResourceResponse("text/html","UTF-8",200,"OK",emptyMap(),ByteArrayInputStream(html.toByteArray(Charsets.UTF_8)))
                            else WebResourceResponse("text/plain","UTF-8",403,"Blocked",emptyMap(),ByteArrayInputStream(byteArrayOf()))
                        }
                        override fun onPageFinished(view:WebView,loaded:String) {
                            if(loaded==url)ready.countDown()
                        }
                    }
                    activity.setContentView(web)
                    web.loadUrl(url)
                }
                assertTrue("Exact synthetic gateway must load",ready.await(15,TimeUnit.SECONDS))
                fun eval(script:String):String {
                    val response=AtomicReference<String>()
                    val done=CountDownLatch(1)
                    scenario.onActivity { web.evaluateJavascript(script) { result -> response.set(result);done.countDown() } }
                    assertTrue("WebView callback required",done.await(10,TimeUnit.SECONDS))
                    return requireNotNull(response.get())
                }
                fun read(action:String)=JSONObject(eval("$reader(0,null,null,0,$action)"))
                val attempt="{mode:'native',usuario:'fixture-user',senha:'fixture-password'}"
                assertEquals("incompativel",read("{mode:'probe'}").getString("tipo"))
                assertEquals("incompativel",read(attempt).getString("tipo"))
                assertEquals("true",eval("Array.from(document.querySelectorAll('input')).every(x=>x.value==='') && window.submits===0"))
                eval("document.body.insertAdjacentHTML('beforeend','<footer id=page_footer>F670L V9.0.11P3N10-beta</footer>'); true")
                assertEquals("incompativel",read(attempt).getString("tipo"))
                assertEquals("true",eval("Array.from(document.querySelectorAll('input')).every(x=>x.value==='') && window.submits===0"))
                // Verify the existing native fallback, rather than revealing the vendor page.
                scenario.onActivity { activity ->
                    activity.setContentView(RouterUnavailableView(activity,ix%2==0,Runnable { familyOpened.set(true) }))
                    web.stopLoading()
                    web.destroy()
                }
                val ui=UiDevice.getInstance(instrumentation)
                val family=ui.wait(Until.findObject(By.text("Abrir Família")),10_000)
                assertNotNull("Native family alternative at "+host,family)
                assertFalse(ui.hasObject(By.text("Painel original")))
                assertFalse(ui.hasObject(By.text("Entrar")))
                family.click()
                ui.waitForIdle()
                assertTrue(familyOpened.get())
            }
        }
    }
}
